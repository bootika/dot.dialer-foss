package dev.goodwy.rphone.view.screen

import android.os.Looper
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, manifest = Config.NONE)
@LooperMode(LooperMode.Mode.PAUSED)
class ManualDtmfSenderTest {
    private var active = true
    private val events = mutableListOf<String>()
    private val sender = ManualDtmfSender({ active }, { events.add(it.toString()) }, { events.add("stop") })
    private fun tick(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    @Test fun rapidDigitsStayOrderedAndGetFullDuration() {
        val expected = mutableListOf<String>()
        "12*#".forEach { assertTrue(sender.send(it)) }
        for (digit in "12*#") {
            expected.add(digit.toString())
            tick(149)
            assertEquals(expected, events)
            tick(1)
            expected.add("stop")
            assertEquals(expected, events)
            tick(100)
        }
        assertFalse(sender.busy)
    }

    @Test fun cancelStopsOnceAndDropsQueuedDigits() {
        sender.send('1')
        sender.send('2')
        tick(70)
        sender.cancel()
        sender.cancel()
        tick(500)
        assertEquals(listOf("1", "stop"), events)
        assertFalse(sender.busy)
    }

    @Test fun inactiveCallCannotReceivePendingOrNewDigits() {
        sender.send('1')
        sender.send('2')
        tick(160)
        active = false
        tick(500)
        assertFalse(sender.send('3'))
        assertEquals(listOf("1", "stop"), events)
    }
}
