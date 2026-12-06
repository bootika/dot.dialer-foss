package dev.goodwy.rphone.controller.util

import android.app.Notification
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Explicit snapshot only: dismissed notifications cannot be recovered or fabricated. */
internal class ManualNotificationAvatarScan(
    private val contacts: WhatsAppAvatarContactStore, private val reviews: WhatsAppAvatarReviewStore,
    private val allowed: () -> Boolean,
    private val capture: (String, Notification, String?) -> PendingContactAvatar?,
    private val queue: (WhatsAppAvatarContactTarget, CapturedWhatsAppAvatar, String) -> Unit,
    private val ambiguous: (String, WhatsAppSenderIdentity, CapturedWhatsAppAvatar, String) -> Unit,
) {
    suspend fun run(
        account: String,
        notifications: () -> List<StatusBarNotification> = { WhatsAppAvatarNotificationListener.currentNotifications() },
    ): Boolean {
        if (!allowed()) return true
        reviews.beginSearch(account, "whatsapp")
        val saved: Boolean
        try {
            for (notification in notifications()) {
                currentCoroutineContext().ensureActive()
                if (!allowed()) break
                val event = capture(notification.packageName, notification.notification, notification.tag) ?: continue
                val avatar = event.avatar ?: continue
                val identity = event.identity
                val target = if (identity.phoneNumber != null) contacts.resolveByPhone(identity.phoneNumber, account)
                    else if (identity.senderIdentity) identity.displayName?.let { contacts.resolveByUniqueName(it, account) }
                    else null
                if (!allowed()) break
                if (target != null) queue(target, avatar, event.packageName)
                else ambiguous(account, identity, avatar, event.packageName)
            }
        } finally {
            saved = reviews.finishBatch(account)
        }
        return saved
    }
}
