package io.github.bootika.dotdialer.observability

import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import dev.goodwy.rphone.BuildConfig
import dev.goodwy.rphone.controller.license.scopedLicenseInstallationId
import dev.goodwy.rphone.controller.util.PreferenceManager
import dev.goodwy.rphone.controller.util.isFreshDefaultsInstallation
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

internal fun Context.recordConnectedUsage(preferences: PreferenceManager) {
    ProductStatistics.get(this, preferences).recordUsage()
}

/** Reports setup and confirmed use of an opted-in Play installation. */
class ProductStatistics private constructor(context: Context, private val prefs: PreferenceManager) {
    private val app = context.applicationContext as android.app.Application
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val breakdownMutex = Mutex()
    private val breakdown = DailyProductReport(app, prefs)
    private var scheduledBreakdown: Job? = null
    private val state by lazy { app.getSharedPreferences("product_activation_consent", Context.MODE_PRIVATE) }
    @Volatile private var consentAvailable = true

    private fun eligible() = BuildConfig.FLAVOR == "gplay" && !BuildConfig.DEBUG &&
        app.packageName == "ro.dotdesign.dotdialer" &&
        app.getSystemService(android.os.UserManager::class.java)?.isUserUnlocked == true

    private fun automatic() = automaticGate &&
        ReportingMode.parse(prefs.getString(AppTelemetry.REPORTING_KEY, null)) == ReportingMode.Automatic

    private fun allowed() = automatic() && activationConsentEnabled()

    fun activationConsentEnabled() = eligible() && consentAvailable && state.getBoolean(USAGE_ENABLED, false)

    fun activationChoiceForWelcome(): Boolean? {
        if (!eligible() || !automatic() ||
            !isFreshDefaultsInstallation(app, existingFile = false, legacyPreferences = false)
        ) return null
        return state.getBoolean(USAGE_ENABLED, true)
    }

    @android.annotation.SuppressLint("UseKtx", "ApplySharedPref")
    fun setActivationConsent(enabled: Boolean, welcome: Boolean = false): Boolean {
        if (!eligible()) return false
        val saved = state.edit().putBoolean(USAGE_ENABLED, enabled).commit()
        consentAvailable = saved
        if (enabled && saved) {
            if (welcome) observe(PhoneRole.WELCOME)
            homeVisible()
        } else clearPendingActivity()
        return saved
    }

    @Synchronized fun clearPendingActivity() {
        if (!eligible()) return
        // The old job ID is reused. Pending call counters never enter this queue.
        state.edit {
            state.all.keys.filter { it.startsWith(PENDING_DAY) || it.startsWith(ROLE_PREFIX) }.forEach { remove(it) }
        }
        InstallationActivityJob.cancel(app)
        scope.launch { breakdownMutex.withLock {
            if (!allowed()) {
                scheduledBreakdown?.cancel()
                scheduledBreakdown = null
                breakdown.clear()
            }
        } }
    }

    internal fun record(event: DailyProductReport.Event) = reportBreakdown(event)

    internal fun recordUsage() = reportBreakdown(null, qualifyingAction = true)

    private fun reportBreakdown(event: DailyProductReport.Event?, qualifyingAction: Boolean = false) {
        if (!eligible()) return
        if (qualifyingAction || event == DailyProductReport.Event.Favorite || event == DailyProductReport.Event.Swipe) {
            observe(PhoneRole.USE)
        }
        scope.launch { breakdownMutex.withLock {
            if (!allowed()) return@withLock
            breakdown.report(event, flush = event == null, qualifyingAction = qualifyingAction, allowed = ::allowed)
            if (event != null && scheduledBreakdown?.isActive != true) {
                scheduledBreakdown = scope.launch {
                    delay(60_000)
                    breakdownMutex.withLock { breakdown.report(null, flush = true, allowed = ::allowed) }
                }
            }
        } }
    }

    fun homeVisible() {
        if (!eligible()) return
        reportBreakdown(null)
        observe(PhoneRole.OPEN)
    }

    private val observations = Dispatchers.IO.limitedParallelism(1)
    private var flushRole: Job? = null

    internal fun observe(event: PhoneRole) {
        if (!eligible() || !allowed()) return
        scope.launch(observations) {
            if (!allowed()) return@launch
            val held = try {
                dev.goodwy.rphone.controller.util.isAlreadyDefaultDialer(app)
            } catch (error: RuntimeException) {
                android.util.Log.w("DotStatistics", "role: " + error.javaClass.simpleName)
                return@launch
            }
            val now = System.currentTimeMillis()
            synchronized(this@ProductStatistics) {
                if (!allowed()) return@launch
                val last = state.getString(ROLE_LAST, null)?.let { decodeRole(it) }
                val row = RoleDay.observe(last, event, held, now)
                val day = now / 86400000
                if (last != null && last.flags == row.flags && last.held == held &&
                    last.at / 86400000 == day && now - last.at in 0 until 3600000L) return@launch
                val value = JSONObject().put("flags", row.flags).put("held", held).put("at", now)
                    .put("first", row.first).put("changed", row.changed).toString()
                state.edit {
                    putString(ROLE_LAST, value)
                    putString(ROLE_DAY + day, value)
                    if (event == PhoneRole.USE) putLong(PENDING_DAY + day, now / 1000)
                }
                InstallationActivityJob.schedule(app)
            }
            flushRole?.cancel()
            flushRole = scope.launch {
                delay(750)
                mutex.withLock { sendPending() }
            }
        }
    }

    private fun decodeRole(value: String): RoleDay? = try {
        val data = JSONObject(value)
        RoleDay(data.getInt("flags"), data.getBoolean("held"), data.getLong("at"),
            data.getLong("first"), data.getLong("changed"))
    } catch (error: org.json.JSONException) {
        null
    }

    private fun removeIfSent(key: String, sent: Any?) = synchronized(this) {
        if (state.all[key] == sent) state.edit { remove(key) }
    }

    internal suspend fun retryPendingActivity(): Boolean = mutex.withLock { sendPending() }

    private fun sendPending(): Boolean {
        if (!allowed()) return false
        File(app.noBackupFilesDir, "product-statistics-v1.json").delete()
        val now = System.currentTimeMillis() / 1000
        val days = state.all.filterKeys { it.startsWith(PENDING_DAY) }.entries.sortedByDescending { it.value as? Long ?: 0 }
        for ((key, storedAt) in days) {
            val at = storedAt as? Long ?: 0
            if (!allowed()) return false
            if (at in (now - 30 * 86400L)..(now + 120) && !sendActivity(at)) return allowed()
            removeIfSent(key, storedAt)
        }
        for ((key, raw) in state.all.filterKeys { it.startsWith(ROLE_DAY) }.toSortedMap().entries.reversed()) {
            val role = (raw as? String)?.let { decodeRole(it) }
            if (role != null && role.at / 1000 in (now - 30 * 86400L)..(now + 120) &&
                !sendActivity(0, JSONObject(raw as String))) return allowed()
            removeIfSent(key, raw)
        }
        synchronized(this) {
            if (state.all.keys.any { it.startsWith(ROLE_DAY) || it.startsWith(PENDING_DAY) }) return allowed()
            InstallationActivityJob.cancel(app)
        }
        return false
    }
    @android.annotation.SuppressLint("HardwareIds")
    private fun sendActivity(action: Long, role: JSONObject? = null): Boolean {
        if (!allowed()) return false
        val androidId = Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID)
        if (androidId.isNullOrBlank()) return false
        var connection: HttpURLConnection? = null
        return try {
            val body = JSONObject().put("installation", scopedLicenseInstallationId(androidId, app.packageName))
            if (role == null) body.put("acted_at", action) else body.put("role_report", role)
            connection = URL("https://dialer.dotdesign.ro/api/v1/installation-activity").openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            if (!allowed()) return false
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            connection.responseCode == 200
        } catch (error: Exception) {
            android.util.Log.w("DotStatistics", "activity: "+error.javaClass.simpleName)
            false
        } finally { connection?.disconnect() }
    }
    companion object {
        private const val ROLE_PREFIX = "phone_role_"
        private const val ROLE_LAST = ROLE_PREFIX + "last"
        private const val ROLE_DAY = ROLE_PREFIX + "day_"
        private const val PENDING_DAY = "pending_day_"
        // The former anonymous activation opt-in did not cover the license-linked report.
        private const val USAGE_ENABLED = "usage_enabled"
        @Volatile private var automaticGate = true
        internal fun setReportingGate(mode: ReportingMode) { automaticGate = mode == ReportingMode.Automatic }
        @Volatile private var instance: ProductStatistics? = null
        @Synchronized fun get(context: Context, prefs: PreferenceManager): ProductStatistics =
            instance ?: ProductStatistics(context, prefs).also { instance = it }
    }
}
