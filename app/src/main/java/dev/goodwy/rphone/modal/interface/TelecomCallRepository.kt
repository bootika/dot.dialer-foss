package dev.goodwy.rphone.modal.`interface`

import android.telecom.CallEndpoint
import android.telecom.InCallService
import androidx.annotation.RequiresApi
import dev.goodwy.rphone.controller.util.BluetoothCallRouting

/** Service-only entry points into the same call state observed through ICallRepository. */
internal interface TelecomCallRepository : ICallRepository {
    fun bindService(service: InCallService, automatic: BluetoothCallRouting? = null)
    fun unbindService()

    @RequiresApi(34)
    fun updateAvailableAudioEndpoints(endpoints: List<CallEndpoint>)

    @RequiresApi(34)
    fun updateCurrentAudioEndpoint(endpoint: CallEndpoint)

    @RequiresApi(34)
    fun updateMuteState(muted: Boolean)
}
