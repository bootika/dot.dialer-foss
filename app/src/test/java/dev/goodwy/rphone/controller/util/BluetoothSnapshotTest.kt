package dev.goodwy.rphone.controller.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BluetoothSnapshotTest {
    private val car = AudioAccessory("car", "", connected = true, calls = false)

    @Test fun failedReadsDoNotPublishAFakeDisconnectBeforeRecovery() = runTest {
        var reads = 0
        val result = readAudioSnapshot({}) {
            if (++reads < 3) error("profile temporarily unavailable")
            listOf(car)
        }
        assertEquals(listOf(car), result)
        assertEquals(300L, currentTime)
    }

    @Test fun successfulEmptySnapshotIsImmediateEvenAfterAnError() = runTest {
        assertTrue(readAudioSnapshot({}) { emptyList() }.isEmpty())
        assertEquals(0L, currentTime)
        var reads = 0
        assertTrue(readAudioSnapshot({}) {
            if (++reads == 1) error("busy")
            emptyList()
        }.isEmpty())
        assertEquals(100L, currentTime)
        assertEquals(2, reads)
    }

    @Test fun revokedPermissionAndSustainedFailureDoNotKeepStaleDevices() = runTest {
        val failures = mutableListOf<RuntimeException>()
        assertTrue(readAudioSnapshot({ failures.add(it) }) { throw SecurityException() }.isEmpty())
        assertEquals(0L, currentTime)
        assertEquals(1, failures.size)
        var reads = 0
        assertTrue(readAudioSnapshot({ failures.add(it) }) { reads++; error("unavailable") }.isEmpty())
        assertEquals(3, reads)
        assertEquals(300L, currentTime)
        assertEquals(2, failures.size)
    }

    @Test fun manualOverrideCancelsObservationWithoutAnotherReadOrEmission() = runTest {
        var reads = 0
        val watcher = launch {
            readAudioSnapshot({ fail() }) { reads++; error("busy") }
            fail("cancelled watcher produced a snapshot")
        }
        runCurrent()
        watcher.cancelAndJoin()
        assertEquals(1, reads)
        assertEquals(0L, currentTime)
        try {
            readAudioSnapshot({ fail() }) { throw CancellationException() }
            fail("cancellation was swallowed")
        } catch (_: CancellationException) {
            assertEquals(0L, currentTime)
        }
    }
}
