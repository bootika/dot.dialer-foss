package dev.goodwy.rphone.controller

import android.app.Application
import android.app.PendingIntent
import android.net.Uri
import android.os.Build
import android.telecom.Call
import android.telecom.TelecomManager
import dev.goodwy.rphone.controller.util.PreferenceManager
import java.util.Collections
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers

/** PendingIntent identity and command execution must both be session-bound. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36], application = Application::class)
class CallSessionSafetyTest {
    @Test fun separateDeclineFromHangupAndOtherSessions() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val prefs = PreferenceManager(context)
        prefs.getPersistedPreferences()
        val manager = CallNotificationManager(context, prefs)
        suspend fun declineAction(call: Call, token: String): PendingIntent {
            val notification = manager.buildCallNotification(call, "Test Alexandru Butica", null, null, actionToken = token)
            return notification.actions.single {
                shadowOf(it.actionIntent).savedIntent.action == "DECLINE_CALL"
            }.actionIntent
        }
        val callA = call("0700000001", state = Call.STATE_RINGING)
        val callB = call("0700000002", state = Call.STATE_ACTIVE)
        val declineA = declineAction(callA, "first")
        val hangUpB = declineAction(callB, "second")
        assertNotSame(callA, callB)
        assertEquals(declineA, declineAction(callA, "first"))
        assertNotEquals(declineA, declineAction(callA, "second"))
        assertNotEquals(declineA, declineAction(callB, "first"))
        val intent = shadowOf(declineA).savedIntent
        assertTrue(intent.targetsCall("first", Call.STATE_RINGING))
        assertFalse(intent.targetsCall("second", Call.STATE_RINGING))
        assertFalse(intent.targetsCall("first", Call.STATE_ACTIVE))
        assertFalse(intent.targetsCall("first", Call.STATE_DISCONNECTED))
        assertFalse(intent.targetsCall(null, Call.STATE_RINGING))
        assertFalse(android.content.Intent("DECLINE_CALL").targetsCall("first", Call.STATE_RINGING))
        assertNotEquals(declineA, hangUpB)
        assertFalse(shadowOf(declineA).savedIntent.filterEquals(shadowOf(hangUpB).savedIntent))
        assertTrue(shadowOf(declineA).savedIntent.extras?.isEmpty != false)
    }

    @Test fun delayedChecksRequireTheOriginalLiveSession() {
        assertTrue(canApplyBlockLookup("first", "first", true, Call.STATE_RINGING))
        assertTrue(canApplyBlockLookup("first", "first", false, Call.STATE_DIALING))
        assertFalse(canApplyBlockLookup("first", null, true, Call.STATE_RINGING))
        assertFalse(canApplyBlockLookup("first", "second", true, Call.STATE_RINGING))
        assertFalse(canApplyBlockLookup("first", "first", true, Call.STATE_ACTIVE))
        assertFalse(canApplyBlockLookup("first", "first", false, Call.STATE_DISCONNECTING))
        assertFalse(canApplyBlockLookup("first", "first", true, Call.STATE_DISCONNECTED))
    }

    private fun call(number: String, presentation: Int = TelecomManager.PRESENTATION_ALLOWED, state: Int): Call {
        val call = Shadow.newInstanceOf(Call::class.java)
        val details = Shadow.newInstanceOf(Call.Details::class.java)
        ReflectionHelpers.setField(details, "mHandle", Uri.fromParts("tel", number, null))
        ReflectionHelpers.setField(details, "mHandlePresentation", presentation)
        if (Build.VERSION.SDK_INT >= 31) ReflectionHelpers.setField(details, "mState", state)
        ReflectionHelpers.setField(details, "mConnectTimeMillis", 1_000L)
        ReflectionHelpers.setField(call, "mDetails", details)
        ReflectionHelpers.setField(call, "mState", state)
        ReflectionHelpers.setField(call, "mChildren", ArrayList<Call>())
        ReflectionHelpers.setField(call, "mUnmodifiableChildren", Collections.emptyList<Call>())
        ReflectionHelpers.setField(call, "mChildrenIds", ArrayList<String>())
        ReflectionHelpers.setField(call, "mChildrenCached", true)
        return call
    }
}
