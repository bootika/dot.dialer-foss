package dev.goodwy.rphone.controller.util

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

internal data class AudioAccessory(val id: String, val label: String, val connected: Boolean, val calls: Boolean)

// An empty snapshot ends the call's routing rule. Retry a failed profile query
// before publishing, but never debounce a confirmed disconnect or permission loss.
internal suspend fun readAudioSnapshot(
    report: (RuntimeException) -> Unit,
    read: () -> List<AudioAccessory>,
): List<AudioAccessory> {
    var retries = 0
    while (true) {
        try {
            return read()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: RuntimeException) {
            if (error is SecurityException || retries == 2) {
                report(error)
                return emptyList()
            }
            retries++
            delay(100L * retries)
        }
    }
}

private val voiceServices = setOf("00001108", "0000111e", "0000184e", "0000fdf0")

@SuppressLint("MissingPermission")
private fun BluetoothDevice.describeAudio(voice: Boolean, media: Boolean, known: Set<String>): AudioAccessory? {
    val id = deviceKey(address) ?: return null
    val services = uuids.orEmpty().map { it.uuid.toString().take(8) }
    val supportsCalls = voice || services.any { it in voiceServices }
    if (!supportsCalls && !media && id !in known && "0000110b" !in services) return null
    val label = (if (Build.VERSION.SDK_INT >= 30) alias else null) ?: name ?: return null
    return AudioAccessory(id, label, voice || media, supportsCalls)
}

/** Profile events stay in this process only while the editor or a configured call is open. */
@SuppressLint("MissingPermission")
internal fun Context.audioAccessories(known: Set<String>, editor: Boolean) = callbackFlow {
    val adapter = getSystemService(BluetoothManager::class.java)?.adapter
    if (adapter == null || !bluetoothAllowed()) {
        trySend(emptyList<AudioAccessory>())
        close()
        return@callbackFlow
    }
    val profiles = ConcurrentHashMap<Int, BluetoothProfile>()
    val stopped = AtomicBoolean()
    fun release(id: Int, proxy: BluetoothProfile) {
        try { adapter.closeProfileProxy(id, proxy) } catch (error: RuntimeException) { reportAudioFailure(error) }
    }
    val events = Channel<Unit>(Channel.CONFLATED)
    fun refresh() { events.trySend(Unit) }
    launch {
        for (event in events) {
            val snapshot = readAudioSnapshot(::reportAudioFailure) {
                val connected = profiles.entries.map { it.key to it.value.connectedDevices.toList() }
                val voice = connected.filter { it.first != BluetoothProfile.A2DP }.flatMap { it.second }.toSet()
                val media = connected.firstOrNull { it.first == BluetoothProfile.A2DP }?.second.orEmpty()
                val paired = if (editor) adapter.bondedDevices.orEmpty() else emptySet()
                (voice + media + paired).mapNotNull { device ->
                    if (editor) device.describeAudio(device in voice, device in media, known)
                    else deviceKey(device.address)?.let { AudioAccessory(it, "", true, device in voice) }
                }
            }
            trySend(snapshot)
        }
    }
    val listener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            synchronized(profiles) {
                if (stopped.get()) return release(profile, proxy)
                profiles.put(profile, proxy)?.takeUnless { it === proxy }?.let { release(profile, it) }
            }
            refresh()
        }
        override fun onServiceDisconnected(profile: Int) {
            profiles.remove(profile)
            refresh()
        }
    }
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refresh()
        }
    }
    var registered = false
    try {
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(android.bluetooth.BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(android.bluetooth.BluetoothHearingAid.ACTION_CONNECTION_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= 33) addAction(android.bluetooth.BluetoothLeAudio.ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(this@audioAccessories, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        registered = true
        val ids = mutableListOf(BluetoothProfile.HEADSET, BluetoothProfile.A2DP, BluetoothProfile.HEARING_AID)
        if (Build.VERSION.SDK_INT >= 33) ids.add(BluetoothProfile.LE_AUDIO)
        for (id in ids) adapter.getProfileProxy(this@audioAccessories, listener, id)
        refresh()
    } catch (error: RuntimeException) { reportAudioFailure(error); trySend(emptyList()) }
    awaitClose {
        events.close()
        if (registered) unregisterReceiver(receiver)
        synchronized(profiles) {
            stopped.set(true)
            profiles.forEach { (id, proxy) -> release(id, proxy) }
            profiles.clear()
        }
    }
}.conflate().flowOn(Dispatchers.IO)

internal fun reportAudioFailure(error: RuntimeException) {
    android.util.Log.w("CallAudioRouting", "Bluetooth unavailable: " + error.javaClass.simpleName)
}
