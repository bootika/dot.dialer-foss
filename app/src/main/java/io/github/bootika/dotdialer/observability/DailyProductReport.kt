package io.github.bootika.dotdialer.observability

import android.content.Context
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.AtomicFile
import dev.goodwy.rphone.BuildConfig
import dev.goodwy.rphone.controller.util.PreferenceManager
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** Daily technical breakdowns use a rotating pseudonym, separate from installation activity. */
internal class DailyProductReport(private val app: Context, private val prefs: PreferenceManager) {
    enum class Event(val key: String) { Favorite("favorites"), Swipe("swipes"), Dialpad("dialpad") }

    private val file = AtomicFile(File(app.noBackupFilesDir, "daily-product-breakdown-v1.json"))
    private var sentSnapshot: String? = null

    fun clear() {
        file.delete()
        sentSnapshot = null
    }

    fun report(event: Event?, flush: Boolean, qualifyingAction: Boolean = false, allowed: () -> Boolean) {
        if (!allowed()) return
        try {
            val saved = try { JSONObject(String(file.readFully(), Charsets.UTF_8)) }
                catch (_: java.io.IOException) { JSONObject() }
                catch (_: org.json.JSONException) { JSONObject() }
            val day = LocalDate.now(ZoneOffset.UTC).toString()
            val seed = saved.optString("seed").ifBlank { UUID.randomUUID().toString() }
            val sameDay = saved.optString("day") == day
            val previous = saved.optJSONObject("counts").takeIf { sameDay }
            val counts = JSONObject()
            Event.entries.forEach { kind ->
                val increment = if (kind == event) 1 else 0
                counts.put(kind.key, ((previous?.optInt(kind.key) ?: 0) + increment).coerceIn(0, 10_000))
            }
            val alreadyUsed = sameDay && saved.optBoolean("used")
            val used = alreadyUsed || qualifyingAction || counts.getInt(Event.Favorite.key) > 0 ||
                counts.getInt(Event.Swipe.key) > 0
            val state = JSONObject().put("day", day).put("seed", seed).put("counts", counts).put("used", used)
            if (saved.toString() != state.toString()) {
                val stream = file.startWrite()
                try {
                    stream.write(state.toString().toByteArray(Charsets.UTF_8))
                    file.finishWrite(stream)
                } catch (error: Exception) {
                    file.failWrite(stream)
                    throw error
                }
            }
            if (!flush && !(used && !alreadyUsed)) return
            val body = payload(state, day).toString()
            if (sentSnapshot != body && allowed() && send(body, allowed)) sentSnapshot = body
        } catch (error: Exception) {
            failure("daily_report", error)
        }
    }

    private fun failure(operation: String, error: Exception) {
        android.util.Log.w("DotStatistics", "$operation: ${error.javaClass.simpleName}")
    }

    private fun dailyId(seed: String, day: String): String =
        MessageDigest.getInstance("SHA-256").digest("$seed|$day".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(Locale.ROOT, it) }

    private fun sims(): JSONArray {
        val result=JSONArray()
        fun add(manager: TelephonyManager) {
            val country=manager.simCountryIso.orEmpty().uppercase(Locale.ROOT).takeIf { it in Locale.getISOCountries() }.orEmpty()
            val operator=manager.simOperator.orEmpty().takeIf { it.matches(Regex("[0-9]{5,6}")) }.orEmpty()
            if (country.isNotEmpty() || operator.isNotEmpty()) result.put(JSONObject().put("country",country).put("operator",operator))
        }
        try {
            val manager=app.getSystemService(TelephonyManager::class.java)
            val subscriptions=try { app.getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList }
                catch (error: SecurityException) { failure("subscriptions", error); null }
            if (subscriptions.isNullOrEmpty()) add(manager)
            else subscriptions.take(2).forEach { add(manager.createForSubscriptionId(it.subscriptionId)) }
        } catch (error: Exception) { failure("sim", error) /* no new permission or inferred location */ }
        return result
    }
    private fun payload(state: JSONObject, day: String): JSONObject {
        val region=prefs.getString(PreferenceManager.KEY_OUTGOING_NUMBER_REGION_ISO, "").orEmpty().uppercase(Locale.ROOT).takeIf { it in Locale.getISOCountries() }.orEmpty()
        fun safe(text: String, maximum: Int) = text.replace(Regex("[\\p{Cntrl}@]"), "").take(maximum).ifBlank { "Unknown" }
        val body=JSONObject().put("package",app.packageName).put("day",day).put("daily_id",dailyId(state.getString("seed"),day))
            .put("version",BuildConfig.VERSION_NAME).put("android",Build.VERSION.SDK_INT).put("used",state.getBoolean("used"))
            .put("manufacturer",safe(Build.MANUFACTURER,40)).put("model",safe(Build.MODEL,80))
            .put("language",app.resources.configuration.locales[0].toLanguageTag()).put("sim",sims()).put("region",region).put("counts",state.getJSONObject("counts"))
            .put("appearance",JSONObject()
                .put("accent",prefs.getString(PreferenceManager.KEY_ACCENT_COLOR,"jade").takeIf {it in setOf("jade","blue","violet","coral")} ?: "jade")
                .put("plan",dev.goodwy.rphone.controller.license.PlanAccessManager.get(app).effective.name.lowercase(Locale.ROOT)))
        return body
    }

    private fun send(body: String, allowed: () -> Boolean): Boolean {
        val connection = URL("https://dialer.dotdesign.ro/api/v1/statistics").openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            if (!allowed()) return false
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            connection.responseCode == 200
        } finally {
            connection.disconnect()
        }
    }
}
