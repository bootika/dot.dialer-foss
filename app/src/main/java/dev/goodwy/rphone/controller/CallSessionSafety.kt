package dev.goodwy.rphone.controller

import android.content.Intent
import android.net.Uri
import android.telecom.Call

// Extras do not participate in PendingIntent identity. A ringing decline must
// also be different from a hangup after the same call has been answered.
internal fun callActionUri(token: String, ringing: Boolean): Uri =
    Uri.Builder().scheme("dialer-action").authority("call").appendPath(token)
        .appendPath(if (ringing) "ringing" else "ongoing").build()

private fun live(state: Int) = state != Call.STATE_DISCONNECTED && state != Call.STATE_DISCONNECTING

internal fun Intent.targetsCall(token: String?, state: Int): Boolean =
    token != null && live(state) && data == callActionUri(token, state == Call.STATE_RINGING)

internal fun canApplyBlockLookup(
    originalSession: String,
    currentSession: String?,
    wasRinging: Boolean,
    state: Int,
): Boolean = originalSession == currentSession && live(state) && (!wasRinging || state == Call.STATE_RINGING)
