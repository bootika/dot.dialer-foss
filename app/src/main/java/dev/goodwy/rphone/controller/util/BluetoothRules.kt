package dev.goodwy.rphone.controller.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.AtomicFile
import io.github.bootika.dotdialer.core.license.PlanFeature
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class AudioChoice { AUTO, DEVICE, PHONE, SPEAKER }
internal data class BluetoothRule(val id: String, val choice: AudioChoice = AudioChoice.AUTO)

internal fun Context.bluetoothAllowed() = Build.VERSION.SDK_INT < 31 ||
    checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

internal fun PreferenceManager.hasRouting() = allowsFeature(PlanFeature.CALL_PRODUCTIVITY)

internal fun deviceKey(address: String): String? {
    if (address == "02:00:00:00:00:00" || address == "00:00:00:00:00:00" ||
        !android.bluetooth.BluetoothAdapter.checkBluetoothAddress(address)) return null
    return android.util.Base64.encodeToString(
        MessageDigest.getInstance("SHA-256").digest(address.toByteArray()), android.util.Base64.NO_WRAP)
}

// Only explicit choices compete. A device left on Android defaults never masks a rule.
internal fun preferredRule(rules: List<BluetoothRule>, connected: Set<String>) =
    rules.firstOrNull { it.choice != AudioChoice.AUTO && it.id in connected }

internal fun List<BluetoothRule>.moveDevice(id: String, step: Int): List<BluetoothRule> {
    val index = indexOfFirst { it.id == id }
    if (index !in indices || index + step !in indices) return this
    return toMutableList().apply { add(index + step, removeAt(index)) }
}

// Local to this Android installation. No device names, raw addresses or portable backup.
internal object BluetoothRules {
    private val lock = Mutex()
    private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, "call-audio-v1"))
    suspend fun read(context: Context): List<BluetoothRule> = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                file(context).openRead().bufferedReader().useLines { lines ->
                    lines.mapNotNull { line ->
                        val id = line.substringBefore(' ')
                        val choice = AudioChoice.entries.find { it.name == line.substringAfter(' ') }
                        if (id.length == 44 && choice != null) BluetoothRule(id, choice) else null
                    }.distinctBy { it.id }.toList()
                }
            } catch (_: FileNotFoundException) { emptyList() }
        }
    }

    suspend fun save(context: Context, prefs: PreferenceManager, rules: List<BluetoothRule>) =
        withContext(Dispatchers.IO) {
            lock.withLock {
                if (!prefs.hasRouting() || !context.bluetoothAllowed()) return@withLock false
                val target = file(context)
                val data = rules.joinToString("\n") { "${it.id} ${it.choice.name}" }.toByteArray()
                val output = target.startWrite()
                try {
                    output.write(data)
                    target.finishWrite(output)
                } catch (error: IOException) {
                    target.failWrite(output)
                    throw error
                }
                true
            }
        }
}
