package dev.goodwy.rphone.view.screen

import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import android.provider.ContactsContract
import dev.goodwy.rphone.modal.data.Contact
import dev.goodwy.rphone.modal.data.ContactPhoneDetail
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DialpadActionsTest {
    @org.junit.After fun cleanup() = org.koin.core.context.stopKoin()

    @Test fun missingOrBlockedHandlerTriggersFallbackExactlyOnce() {
        for (error in listOf(ActivityNotFoundException(), SecurityException(), null)) {
            val context = object : ContextWrapper(null) {
                override fun startActivity(intent: Intent) {
                    if (error != null) throw error
                }
            }
            val add = addNumberIntent("123")
            assertEquals(Intent.ACTION_INSERT_OR_EDIT, add.action)
            assertEquals(ContactsContract.Contacts.CONTENT_ITEM_TYPE, add.type)
            assertEquals("123", add.getStringExtra(ContactsContract.Intents.Insert.PHONE))
            for (intent in listOf(add, Intent(Intent.ACTION_VIEW), Intent(Intent.ACTION_CHOOSER))) {
                var count = 0
                context.launchDialpadAction(intent) { count++ }
                assertEquals(if (error == null) 0 else 1, count)
            }
        }
    }

    @Test fun editingPreservesPrimaryAndLabelAndAvoidsFormattedDuplicates() {
        val old = ContactPhoneDetail(type = 0, label = "Work", number = "123 456", isPrimary = true)
        val contact = Contact(id = "1", phoneDetails = listOf(old))
        assertEquals(listOf(old), initialDialpadPhones(contact, "123-456"))
        assertEquals(listOf(old, ContactPhoneDetail(number = "123456,7")), initialDialpadPhones(contact, "123456,7"))
        assertEquals(listOf(old), initialDialpadPhones(contact, null))
    }

    @Test fun existingWithoutDetailsAndNewContacts() {
        val contact = Contact(id = "1", phoneNumbers = listOf("123"))
        assertEquals(listOf("123", "456"), initialDialpadPhones(contact, "456").map { it.number })
        assertEquals("456", initialDialpadPhones(null, "456").single().number)
        assertEquals("", initialDialpadPhones(null, null).single().number)
    }
}
