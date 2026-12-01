package dev.goodwy.rphone

import android.app.Application
import android.os.Build
import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.foundation.ExperimentalFoundationApi
import dev.goodwy.rphone.auto.AndroidAutoIntegration
import dev.goodwy.rphone.controller.util.PreferenceManager
import io.github.bootika.dotdialer.core.diagnostics.DiagnosticEvent
import io.github.bootika.dotdialer.diagnostics.AppDiagnostics
import io.github.bootika.dotdialer.observability.AppTelemetry
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

class RillApp : Application() {
    @OptIn(ExperimentalFoundationApi::class)
    override fun onCreate() {
        super.onCreate()
        // Keep lazy prefetch on its synchronous path while Compose 1.11.4 can crash during resume.
        ComposeFoundationFlags.isPausableCompositionInPrefetchEnabled = false
        if (BuildConfig.TEST_DISTRIBUTION && packageName == "dot.dialer.test") {
            dev.goodwy.rphone.controller.license.TestAccessManager.get(this)
        }
        AppDiagnostics.initialize(this)
        val koinApplication = startKoin {
            androidContext(this@RillApp)
            modules(appModule)
        }
        val preferences = koinApplication.koin.get<PreferenceManager>()
        val plans = dev.goodwy.rphone.controller.license.PlanAccessManager.get(this)
        plans.attach(koinApplication.koin.get<dev.goodwy.rphone.controller.PurchaseHelper>())
        observePlanChanges(plans, preferences)
        AppTelemetry.initialize(this, preferences)
        AppDiagnostics.record(
            DiagnosticEvent.AppStarted(
                versionName = BuildConfig.VERSION_NAME,
                versionCode = BuildConfig.VERSION_CODE.toLong(),
                flavor = BuildConfig.FLAVOR,
                apiLevel = Build.VERSION.SDK_INT,
                manufacturer = Build.MANUFACTURER,
                model = Build.MODEL,
            )
        )
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
            dev.goodwy.rphone.controller.util.CallBackReminderScheduler.recover(this@RillApp)
        }
        dev.goodwy.rphone.controller.util.ContactsOptimizerJob.schedule(this)
        if (AndroidAutoIntegration.isAvailable()) {
            AndroidAutoIntegration.setEnabled(
                this,
                preferences.getBoolean(PreferenceManager.KEY_ANDROID_AUTO_ENABLED, false),
            )
        }
    }
    private fun observePlanChanges(plans: dev.goodwy.rphone.controller.license.PlanAccessManager, prefs: PreferenceManager) {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main).launch {
            plans.state.map { plans.effective }.distinctUntilChanged().collect { prefs.notifyPlanChanged() }
        }
    }
}
