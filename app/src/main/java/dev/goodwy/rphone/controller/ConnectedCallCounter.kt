package dev.goodwy.rphone.controller

import android.content.Context
import android.telecom.Call
import android.telecom.TelecomManager
import dev.goodwy.rphone.controller.util.PreferenceManager
import dev.goodwy.rphone.controller.util.isTelecomConference
import dev.goodwy.rphone.controller.util.isAlreadyDefaultDialer
import io.github.bootika.dotdialer.observability.ProductStatistics
import java.util.Collections
import java.util.IdentityHashMap

internal class ConnectedCallCounter(private val context: Context, private val preferences: PreferenceManager) {
    private val connected = Collections.newSetFromMap(IdentityHashMap<Call, Boolean>())

    fun onAdded(call: Call, initialState: Int) {
        // Telecom can return an already connected call when it rebinds the service.
        if (initialState == Call.STATE_ACTIVE || initialState == Call.STATE_HOLDING) connected.add(call)
    }

    fun onActive(call: Call) {
        if (call.parent != null || call.isTelecomConference() || !connected.add(call)) return
        val statistics = ProductStatistics.get(context, preferences)
        statistics.record(ProductStatistics.Event.ConnectedCall)
        val details = call.details ?: return
        if (details.callDirection == Call.Details.DIRECTION_OUTGOING &&
            !details.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) &&
            isAlreadyDefaultDialer(context) && isAppPlacedCall(details.intentExtras)
        ) {
            statistics.observeActivation(configured = true, success = true)
        }
    }

    fun onRemoved(call: Call) {
        connected.remove(call)
    }
}

internal const val APP_PLACED_CALL_EXTRA = "ro.dotdesign.dotdialer.extra.ACTIVATION_CALL"

internal fun isAppPlacedCall(extras: android.os.Bundle?): Boolean =
    extras?.getBoolean(APP_PLACED_CALL_EXTRA) == true ||
        extras?.getBundle(TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS)?.getBoolean(APP_PLACED_CALL_EXTRA) == true
