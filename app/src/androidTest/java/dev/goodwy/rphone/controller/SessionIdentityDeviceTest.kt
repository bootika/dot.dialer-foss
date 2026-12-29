package dev.goodwy.rphone.controller

import android.app.PendingIntent
import android.content.Intent
import android.telecom.Call
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class SessionIdentityDeviceTest {
    @Test fun androidSeparatesSessionsAndPhasesWithoutDispatch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val actions = mutableSetOf<PendingIntent>()
        fun command(token: String, ringing: Boolean) = Intent(context, CallService::class.java).apply {
            action = "DECLINE_CALL"
            data = callActionUri(token, ringing)
        }
        fun pending(intent: Intent) = PendingIntent.getService(context, 2, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).also { actions.add(it) }
        try {
            val original = command("test/first", true)
            val first = pending(original)
            assertEquals(first, pending(command("test/first", true)))
            assertNotEquals(first, pending(command("test/second", true)))
            assertNotEquals(first, pending(command("test/first", false)))
            assertTrue(original.targetsCall("test/first", Call.STATE_RINGING))
            assertFalse(original.targetsCall("test/first", Call.STATE_ACTIVE))
            assertFalse(original.targetsCall("test/second", Call.STATE_RINGING))
            assertFalse(canApplyBlockLookup("first", "second", true, Call.STATE_RINGING))
        } finally {
            actions.forEach { it.cancel() }
        }
    }
}
