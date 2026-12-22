package dev.goodwy.rphone.controller.util

import android.annotation.SuppressLint
import android.os.Build
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One session only. Never take over an already active call after a service restart. */
internal class AudioStartGate<T : Any> {
    private var candidate: T? = null
    private var blocked = false
    private var lastRequest: Long? = null
    private var attempts = 0
    private var answered = false
    var selected: String? = null
        private set

    fun update(single: T?, count: Int, starting: Boolean, active: Boolean) {
        if (count == 0) {
            candidate = null
            blocked = false
            selected = null
            answered = false
            resetAttempts()
        } else if (count != 1 || single == null) {
            cancel()
        } else if (candidate == null && starting && !blocked) {
            candidate = single
        } else if (candidate !== single || (!starting && !active) || (answered && !active)) {
            cancel()
        } else if (active && !answered) {
            answered = true
            resetAttempts()
        }
    }

    fun cancel() { blocked = true }
    fun valid(call: T) = !blocked && candidate === call
    fun select(id: String) {
        if (selected != id) resetAttempts()
        selected = id
    }
    private fun resetAttempts() { attempts = 0; lastRequest = null }
    fun allowRequest(now: Long): Boolean {
        if (blocked || candidate == null) return false
        val elapsed = lastRequest?.let { now - it }
        if (elapsed != null && elapsed < 400L) return false
        if (elapsed == null || elapsed >= 3000L) attempts = 0
        if (attempts >= 3) return false
        lastRequest = now
        attempts++
        return true
    }
}

internal fun automaticTarget(choice: AudioChoice, current: Int, mask: Int,
    deviceAvailable: Boolean, deviceActive: Boolean): Int? {
    val target = when (choice) {
        AudioChoice.AUTO -> return null
        AudioChoice.PHONE -> CallAudioState.ROUTE_EARPIECE
        AudioChoice.SPEAKER -> CallAudioState.ROUTE_SPEAKER
        AudioChoice.DEVICE -> CallAudioState.ROUTE_BLUETOOTH
    }
    if (mask and target == 0 || (choice == AudioChoice.DEVICE && !deviceAvailable)) return null
    if (current == target && (choice != AudioChoice.DEVICE || deviceActive)) return null
    return target
}

internal class BluetoothCallRouting(
    private val service: InCallService,
    private val prefs: PreferenceManager,
    private val scope: CoroutineScope,
) {
    var confirmedAudio: () -> CallAudioState? = { null }
    var onSpeakerRule: (Boolean) -> Unit = {}
    var requestRoute: (Int) -> Boolean = { false }
    private val gate = AudioStartGate<Call>()
    private var watcher: Job? = null
    private var pending: Job? = null
    private var current: Call? = null
    private var rules = emptyList<BluetoothRule>()
    private var connected = emptySet<String>()
    private var ready = false
    private var wasActive = false

    fun cancel() {
        gate.cancel()
        clear()
    }

    private fun clear() {
        onSpeakerRule(false)
        watcher?.cancel()
        pending?.cancel()
        watcher = null
        pending = null
        current = null
        rules = emptyList()
        connected = emptySet()
        ready = false
        wasActive = false
    }

    fun observe(calls: List<Call>) {
        val call = calls.singleOrNull()
        val state = call?.currentTelecomState()
        val start = state == Call.STATE_RINGING || state == Call.STATE_DIALING ||
            state == Call.STATE_CONNECTING || state == Call.STATE_SELECT_PHONE_ACCOUNT
        gate.update(call, calls.size, start, state == Call.STATE_ACTIVE)
        if (call == null || !gate.valid(call)) return clear()
        if (state == Call.STATE_ACTIVE && !wasActive) {
            wasActive = true
            pending?.cancel()
            pending = null
        }
        if (current === call) return audioChanged()
        current = call
        watcher = scope.launch {
            try {
                if (!prefs.hasRouting() || !service.bluetoothAllowed()) return@launch
                rules = BluetoothRules.read(service).filter { it.choice != AudioChoice.AUTO }
                if (rules.isEmpty()) return@launch
                launch {
                    // Let the different Bluetooth profile proxies supply their initial snapshots.
                    delay(300)
                    ready = true
                    audioChanged()
                }
                service.audioAccessories(emptySet(), false).collect { devices ->
                    connected = devices.mapTo(mutableSetOf()) { it.id }
                    audioChanged()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                cancel()
            } catch (error: RuntimeException) {
                reportAudioFailure(error)
                cancel()
            }
        }
    }

    fun audioChanged() {
        val call = current ?: return
        if (!ready || !gate.valid(call) || pending?.isActive == true) return
        pending = scope.launch {
            delay(65)
            try {
                applyRoute(call)
            } catch (error: RuntimeException) {
                reportAudioFailure(error)
                // A revoked permission or lost session must not interrupt a call.
                this@BluetoothCallRouting.cancel()
            }
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun applyRoute(call: Call) {
        if (!prefs.hasRouting() || !service.bluetoothAllowed()) return cancel()
        if (!gate.valid(call) ||
            service.calls.singleOrNull() !== call) return
        val state = call.currentTelecomState()
        if (state != Call.STATE_DIALING && state != Call.STATE_ACTIVE) return
        val details = call.details ?: return
        if (details.hasProperty(Call.Details.PROPERTY_CONFERENCE) ||
            details.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) ||
            details.hasProperty(Call.Details.PROPERTY_IS_EXTERNAL_CALL) ||
            (Build.VERSION.SDK_INT >= 30 && details.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL))
        ) return cancel()
        val legacy = service.callAudioState
        val audio = confirmedAudio() ?: legacy ?: return
        val devices = (legacy ?: audio).supportedBluetoothDevices.mapNotNull { device ->
            deviceKey(device.address)?.let { it to device }
        }.toMap()
        val available = connected + devices.keys
        if (gate.selected?.let { it !in available } == true) return cancel()
        val rule = preferredRule(rules, available) ?: return
        gate.select(rule.id)
        onSpeakerRule(rule.choice == AudioChoice.SPEAKER &&
            audio.supportedRouteMask and CallAudioState.ROUTE_SPEAKER != 0)
        val device = devices[rule.id]
        val target = automaticTarget(rule.choice, audio.route, audio.supportedRouteMask,
            device != null, device != null && (legacy ?: audio).activeBluetoothDevice == device) ?: return
        val bluetooth = target == CallAudioState.ROUTE_BLUETOOTH
        if (!gate.allowRequest(SystemClock.elapsedRealtime())) return
        if (bluetooth) {
            // CallEndpoint lacks a hardware address. Do not select by display name or list order.
            service.requestBluetoothAudio(device ?: return)
        } else if (Build.VERSION.SDK_INT < 34 || !requestRoute(target)) {
            service.setAudioRoute(target)
        }
        // Some car kits switch to HFP after the initial answer callback.
        pending = scope.launch {
            delay(500)
            pending = null
            audioChanged()
        }
    }
}
