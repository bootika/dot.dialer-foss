package dev.goodwy.rphone.controller

import android.content.Context
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Best effort only. Never publish or update a notification from this worker. */
internal class ConversationShortcuts(
    private val publish: (Context, CallNotificationIdentity) -> Boolean,
) {
    // At most four waiting 192px avatars. Saturation must never run Binder work on the caller.
    private val worker = ThreadPoolExecutor(
        0, 1, 30, TimeUnit.SECONDS, ArrayBlockingQueue(4),
        { task -> Thread(task, "CallShortcuts").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardOldestPolicy(),
    )
    private class Published(val caller: CallNotificationIdentity, val time: Long)
    // The only worker expires after 30s idle, releasing the last avatar with it.
    private val recent = ThreadLocal<Published>()

    fun enqueue(app: Context, caller: CallNotificationIdentity): String? {
        if (caller.number.isBlank()) return null
        val id = caller.person.key ?: return null
        worker.execute {
            try {
                val last = recent.get()
                if (last != null && SystemClock.elapsedRealtime() - last.time < 30_000 &&
                    last.caller.number == caller.number && last.caller.name == caller.name &&
                    last.caller.avatar.sameAs(caller.avatar)
                ) return@execute
                if (publish(app, caller)) recent.set(Published(caller, SystemClock.elapsedRealtime()))
            } catch (error: RuntimeException) {
                Log.w("CallNotification", "Shortcut unavailable: " + error.javaClass.simpleName)
            }
        }
        // Stable association even if Android indexes the conversation later.
        return id
    }
}
