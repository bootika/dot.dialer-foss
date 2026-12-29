package dev.goodwy.rphone.controller.util

import android.os.ParcelUuid
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.InCallService
import dev.goodwy.rphone.modal.`interface`.TelecomCallRepository
import dev.goodwy.rphone.modal.repository.CallRepositoryImpl
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 33, 34, 36], application = android.app.Application::class)
class CallAudioRepositoryCompatibilityTest {
    class AudioFixtureService : InCallService()
    @Test fun legacySnapshotAndServiceResetRemainSupportedAcrossAndroidVersions() {
        val repository: TelecomCallRepository = CallRepositoryImpl()
        val service = Robolectric.buildService(AudioFixtureService::class.java).create().get()
        repository.bindService(service)
        val legacy = CallAudioState(true, 1, 9)
        repository.updateAudioState(legacy)
        assertSame(legacy, repository.audioState.value)
        repository.unbindService()
        assertNull(repository.audioState.value)
        repository.bindService(service)
        repository.updateAudioState(CallAudioState(false, 8, 9))
        assertEquals(8, repository.audioState.value!!.route)
        assertFalse(repository.audioState.value!!.isMuted)
    }

    @Test
    @Config(sdk = [34, 36])
    fun endpointAndMuteCallbacksShareStateAndStopAfterUnbind() {
        val repository: TelecomCallRepository = CallRepositoryImpl()
        val service = Robolectric.buildService(AudioFixtureService::class.java).create().get()
        repository.bindService(service)
        val handset = CallEndpoint("Handset", CallEndpoint.TYPE_EARPIECE, ParcelUuid(UUID.randomUUID()))
        val speaker = CallEndpoint("Speaker", CallEndpoint.TYPE_SPEAKER, ParcelUuid(UUID.randomUUID()))
        repository.updateAvailableAudioEndpoints(listOf(handset, speaker))
        repository.updateCurrentAudioEndpoint(speaker)
        repository.updateMuteState(true)
        val confirmed = requireNotNull(repository.audioState.value)
        assertEquals(CallAudioState.ROUTE_SPEAKER, confirmed.route)
        assertEquals(CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER, confirmed.supportedRouteMask)
        assertTrue(confirmed.isMuted)
        repository.unbindService()
        repository.updateAvailableAudioEndpoints(listOf(handset))
        repository.updateCurrentAudioEndpoint(handset)
        repository.updateMuteState(false)
        assertNull(repository.audioState.value)
    }
}
