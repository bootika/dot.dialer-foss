package dev.goodwy.rphone.controller.util

import android.app.Application
import android.Manifest
import android.telecom.CallAudioState
import io.github.bootika.dotdialer.core.license.AppPlan
import io.github.bootika.dotdialer.core.license.PlanEntitlements
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

class BluetoothRoutingTest {
    private val car = BluetoothRule("car", AudioChoice.SPEAKER)
    private val buds = BluetoothRule("buds", AudioChoice.DEVICE)
    private val watch = BluetoothRule("watch", AudioChoice.PHONE)

    @Test fun mediaOnlyCarCanKeepSpeakerEvenWithoutBluetoothVoiceEndpoint() {
        val speaker = CallAudioState.ROUTE_SPEAKER
        val bt = CallAudioState.ROUTE_BLUETOOTH
        val mask = speaker or bt
        assertEquals(speaker, automaticTarget(car.choice, CallAudioState.ROUTE_EARPIECE, speaker, false, false))
        assertNull(automaticTarget(car.choice, speaker, mask, true, false))
        assertEquals(speaker, automaticTarget(car.choice, bt, mask, true, true))
        assertNull(automaticTarget(watch.choice, bt, mask, false, false))
        assertNull(automaticTarget(buds.choice, speaker, mask, false, false))
        assertEquals(bt, automaticTarget(buds.choice, bt, mask, true, false))
        assertNull(automaticTarget(buds.choice, bt, mask, true, true))
        assertNull(automaticTarget(AudioChoice.AUTO, bt, mask, true, true))
    }

    @Test fun onlyConnectedExplicitRulesCompete() {
        val rules = listOf(BluetoothRule("auto"), car, buds, watch)
        assertNull(preferredRule(rules, setOf("auto", "unknown")))
        assertEquals(car, preferredRule(rules, setOf("buds", "car", "auto")))
        assertEquals(buds, preferredRule(rules.moveDevice("buds", -1), setOf("car", "buds")))
        assertEquals(watch, preferredRule(rules, setOf("watch")))
        assertEquals(rules, rules.moveDevice("watch", 1))
        assertEquals(rules, rules.moveDevice("unknown", -1))
    }

    @Test fun carDuringDiallingAnswerAndLateHandoffThenManualOverride() {
        val gate = AudioStartGate<Any>()
        val call = Any()
        gate.update(call, 1, true, false)
        gate.select("car")
        assertTrue(gate.allowRequest(10))
        assertFalse(gate.allowRequest(11))
        gate.update(call, 1, false, true)
        assertTrue(gate.allowRequest(100))
        assertTrue(gate.allowRequest(700))
        assertTrue(gate.allowRequest(1400))
        assertFalse(gate.allowRequest(2000))
        assertTrue(gate.allowRequest(5000))
        gate.cancel()
        gate.update(call, 1, false, true)
        assertFalse(gate.valid(call))
        assertFalse(gate.allowRequest(9000))
        gate.update(null, 0, false, false)
        assertNull(gate.selected)
        val next = Any()
        gate.update(next, 1, true, false)
        assertTrue(gate.valid(next))
        assertFalse(gate.valid(call))
    }

    @Test fun retriesObserveSpacingAndQuietWindowEvenWithRepeatedCallbacks() {
        val gate = AudioStartGate<Any>()
        val call = Any()
        gate.update(call, 1, starting = true, active = false)
        gate.select(car.id)
        assertTrue(gate.allowRequest(0))
        assertFalse(gate.allowRequest(399))
        assertTrue(gate.allowRequest(400))
        assertTrue(gate.allowRequest(800))
        gate.update(call, 1, starting = true, active = false)
        gate.select(car.id)
        assertFalse(gate.allowRequest(1200))
        assertFalse(gate.allowRequest(3799))
        assertTrue(gate.allowRequest(3800))
    }

    @Test fun firstAnswerRestartsBudgetOnceAndManualOverrideSurvivesLateCallbacks() {
        val call = Any()
        val gate = AudioStartGate<Any>()
        gate.update(call, 1, starting = true, active = false)
        gate.select(car.id)
        assertTrue(gate.allowRequest(100))
        gate.update(call, 1, starting = false, active = true)
        assertTrue(gate.allowRequest(101))
        gate.update(call, 1, starting = false, active = true)
        assertFalse(gate.allowRequest(102))
        gate.cancel()
        gate.update(call, 1, starting = false, active = true)
        assertFalse(gate.valid(call))
        assertFalse(gate.allowRequest(5000))
    }

    @Test fun equalLookingReplacementIsNotTheOriginalTelecomSession() {
        data class Session(val label: String)
        val first = Session("incoming")
        val second = first.copy()
        val gate = AudioStartGate<Session>()
        gate.update(first, 1, starting = true, active = false)
        gate.select(car.id)
        assertTrue(gate.valid(first))
        assertFalse(gate.valid(second))
        gate.update(second, 1, starting = true, active = false)
        assertFalse(gate.valid(first))
        assertFalse(gate.valid(second))
        assertFalse(gate.allowRequest(1000))
        gate.update(null, 0, starting = false, active = false)
        assertNull(gate.selected)
        gate.update(second, 1, starting = true, active = false)
        assertTrue(gate.valid(second))
        assertFalse(gate.valid(first))
    }

    @Test fun noTakeoverAfterRestartHoldOrSecondCall() {
        val call = Any()
        val gate = AudioStartGate<Any>()
        gate.update(call, 1, false, true)
        assertFalse(gate.valid(call))
        for (count in listOf(1, 2)) {
            gate.update(null, 0, false, false)
            gate.update(call, 1, true, false)
            gate.update(call, 1, false, true)
            gate.update(if (count == 1) call else null, count, false, false)
            gate.update(call, 1, false, true)
            assertFalse(gate.valid(call))
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 33, 36], application = Application::class)
class BluetoothStorageTest {
    @Test fun localRulesSurviveDowngradeButCannotBeEditedWithoutGrant() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        var plan = AppPlan.FREE
        val prefs = PreferenceManager(app, featureAllowed = { PlanEntitlements(plan).allows(it, 1) })
        val id = requireNotNull(deviceKey("AA:BB:CC:DD:EE:FF"))
        assertNull(deviceKey("02:00:00:00:00:00"))
        assertFalse(id.contains(":"))
        val rules = listOf(BluetoothRule(id, AudioChoice.SPEAKER))
        assertFalse(prefs.hasRouting())
        assertFalse(BluetoothRules.save(app, prefs, rules))
        plan = AppPlan.PLUS
        assertTrue(BluetoothRules.save(app, prefs, rules))
        plan = AppPlan.PREMIUM
        assertTrue(prefs.hasRouting())
        assertEquals(rules, BluetoothRules.read(app))
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            shadowOf(app).denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)
            assertFalse(BluetoothRules.save(app, prefs, emptyList()))
        }
        plan = AppPlan.FREE
        assertFalse(prefs.hasRouting())
        assertEquals(rules, BluetoothRules.read(app))
    }
}
