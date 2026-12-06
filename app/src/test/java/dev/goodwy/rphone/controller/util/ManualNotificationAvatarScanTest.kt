package dev.goodwy.rphone.controller.util

import android.app.Application
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ManualNotificationAvatarScanTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val directory = File(app.cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
    private val context = object : ContextWrapper(app) {
        override fun getNoBackupFilesDir(): File = directory
    }
    private val account = "Photo review fixture"
    private val reviews = WhatsAppAvatarReviewStore(context)
    private val scan = ManualNotificationAvatarScan(
        contacts = WhatsAppAvatarContactStore(context),
        reviews = reviews,
        allowed = { true },
        capture = { _, _, _ -> error("No notification in this fixture") },
        queue = { _, _, _ -> error("Unexpected photo proposal") },
        ambiguous = { _, _, _, _ -> error("Unexpected ambiguous proposal") },
    )

    @Test fun consecutiveEmptyScansBothComplete() = runTest {
        assertTrue(scan.run(account) { emptyList() })
        assertTrue(scan.run(account) { emptyList() })
    }

    @Test fun cancellationReleasesBatchAndPropagates() = runTest {
        try {
            scan.run(account) { throw CancellationException("Test scan cancelled") }
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {
            assertTrue(scan.run(account) { emptyList() })
        }
    }

    @Test fun providerFailureReleasesBatchForRetry() = runTest {
        try {
            scan.run(account) { throw SecurityException("Test permission revoked") }
            fail("Permission failure must reach the caller")
        } catch (_: SecurityException) {
            assertTrue(scan.run(account) { emptyList() })
        }
    }
}
