package io.github.bootika.dotdialer.observability

import android.Manifest.permission

/** Stable wire flags. A bit means observed at least once on a UTC day. */
internal enum class PhoneRole(val bit: Int) {
    OPEN(1), REQUEST(2), ACCEPT(4), DECLINE(8), READY(16), USE(32),
    CONTACTS(64), HISTORY(128), PHONE(256), NOTIFICATIONS(512), BLUETOOTH(1024),
    FULL_SCREEN(2048), WELCOME(4096), LOST(8192), RESTORED(16384);

    companion object {
        fun denied(name: String): PhoneRole? = when (name) {
            permission.READ_CONTACTS, permission.WRITE_CONTACTS -> CONTACTS
            permission.READ_CALL_LOG, permission.WRITE_CALL_LOG -> HISTORY
            permission.CALL_PHONE, permission.READ_PHONE_STATE, permission.ANSWER_PHONE_CALLS -> PHONE
            permission.POST_NOTIFICATIONS -> NOTIFICATIONS
            permission.BLUETOOTH_CONNECT -> BLUETOOTH
            else -> null
        }
    }
}

internal data class RoleDay(val flags: Int, val held: Boolean, val at: Long, val first: Long, val changed: Long) {
    companion object {
        fun observe(last: RoleDay?, event: PhoneRole, held: Boolean, now: Long): RoleDay {
            val today = last?.takeIf { it.at / 86400000 == now / 86400000 }
            val first = last?.first?.takeIf { it > 0 } ?: if (held) now else 0L
            val change = last != null && last.held != held
            val transition = when {
                !change -> 0
                !held -> PhoneRole.LOST.bit
                last != null && last.first > 0 -> PhoneRole.RESTORED.bit
                else -> 0
            }
            return RoleDay((today?.flags ?: 0) or event.bit or transition, held, now, first,
                if (change) now else last?.changed ?: 0L)
        }
    }
}
