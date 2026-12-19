package dev.goodwy.rphone.controller

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.PhoneAccountHandle
import android.telephony.PhoneNumberUtils
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import dev.goodwy.rphone.controller.util.normalizedContactNumber
import dev.goodwy.rphone.controller.util.resolveContactLookupRegion

internal data class MissedContact(val name: String, val photo: Bitmap?) {
    fun identity(number: String, fallback: Bitmap?): CallNotificationIdentity {
        val avatar = notificationAvatar(photo ?: fallback, name.take(1).uppercase(), name)
        val person = Person.Builder().setName(name).setKey(callConversationKey(number))
            .setIcon(IconCompat.createWithBitmap(avatar)).setUri("tel:" + number).build()
        return CallNotificationIdentity(name, number, avatar, person)
    }
}

internal fun canReadMissedContact(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED &&
        context.getSystemService(android.os.UserManager::class.java)?.isUserUnlocked == true

internal fun sameMissedNumber(a: String, b: String, region: String?): Boolean {
    if (a.isBlank() || b.isBlank()) return false
    if (a == b) return true
    if (listOf(a, b).any { value -> value.any { !it.isDigit() && it !in "+ ().-" } }) return false
    val digits = PhoneNumberUtils.normalizeNumber(a)
    if (digits.isNotEmpty() && digits == PhoneNumberUtils.normalizeNumber(b)) return true
    val canonical = normalizedContactNumber(a, region) ?: return false
    return canonical == normalizedContactNumber(b, region)
}

/** PhoneLookup can return suffix matches. Require one distinct contact with the full number. */
internal fun lookupMissedContact(context: Context, number: String, account: PhoneAccountHandle?): MissedContact? {
    if (number.isBlank() || !canReadMissedContact(context)) return null
    val resolver = context.contentResolver
    val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
    val region = resolveContactLookupRegion(context, account)
    val fields = arrayOf(ContactsContract.PhoneLookup.CONTACT_ID, ContactsContract.PhoneLookup.NUMBER,
        ContactsContract.PhoneLookup.NORMALIZED_NUMBER, ContactsContract.PhoneLookup.DISPLAY_NAME,
        ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI)
    var id: String? = null
    var name = ""
    var thumbnail: String? = null
    resolver.query(uri, fields, null, null, null)?.use { cursor ->
        val columns = fields.map { cursor.getColumnIndex(it) }
        fun field(i: Int) = columns[i].takeIf { it >= 0 }?.let { cursor.getString(it) }.orEmpty()
        while (cursor.moveToNext()) {
            if (!sameMissedNumber(number, field(1), region) && !sameMissedNumber(number, field(2), region)) continue
            val candidate = field(0)
            if (candidate.isBlank() || (id != null && id != candidate)) return null
            id = candidate
            name = field(3).trim()
            thumbnail = field(4)
        }
    }
    if (name.isBlank()) return null
    val photo = thumbnail?.takeIf { it.startsWith("content://com.android.contacts/") }?.let {
        try {
            resolver.openInputStream(it.toUri())?.use { input -> BitmapFactory.decodeStream(input) }
        } catch (error: java.io.IOException) { null }
        catch (error: RuntimeException) { null }
    }
    return MissedContact(name, photo)
}
