package dev.goodwy.rphone.view.screen

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.goodwy.rphone.R
import dev.goodwy.rphone.modal.data.Contact
import dev.goodwy.rphone.modal.data.ContactPhoneDetail
import dev.goodwy.rphone.modal.data.getDisplayName
import io.github.bootika.dotdialer.core.search.SearchTextNormalizer

internal fun addNumberIntent(number: String) = Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
    type = ContactsContract.Contacts.CONTENT_ITEM_TYPE
    putExtra(ContactsContract.Intents.Insert.PHONE, number)
}

internal fun Context.dialpadActionFailed() {
    Toast.makeText(this, R.string.operation_failed, Toast.LENGTH_SHORT).show()
}

internal fun Context.launchDialpadAction(intent: Intent, unavailable: () -> Unit = { dialpadActionFailed() }) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        unavailable()
    } catch (denied: SecurityException) {
        android.util.Log.w("Dialpad", "External action denied: " + denied.javaClass.simpleName)
        unavailable()
    }
}

// Ignore visual separators only. Keep pauses, waits, service codes and country prefixes.
private fun String.dialKey() = filterNot { it.isWhitespace() || it in "().-" }

internal fun List<String>.containsDialedNumber(phone: String) = any { it.dialKey() == phone.dialKey() }

internal fun initialDialpadPhones(contact: Contact?, phone: String?): List<ContactPhoneDetail> {
    val details = contact?.phoneDetails.orEmpty().ifEmpty {
        contact?.phoneNumbers.orEmpty().map { ContactPhoneDetail(number = it) }
    }
    if (!phone.isNullOrBlank() && !details.map { it.number }.containsDialedNumber(phone)) {
        return details + ContactPhoneDetail(number = phone)
    }
    return details.ifEmpty { listOf(ContactPhoneDetail(number = "")) }
}

@Composable
internal fun AddNumberPicker(
    contacts: List<Contact>,
    displayOrder: Int,
    foldDiacritics: Boolean,
    dismiss: () -> Unit,
    select: (Contact) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val candidates = remember(contacts, query, displayOrder, foldDiacritics) {
        contacts.filter { contact ->
            !contact.isPrivate && (contact.id.toLongOrNull() ?: 0L) > 0L &&
                (query.isBlank() || SearchTextNormalizer.contains(
                    getDisplayName(contact, displayOrder), query, foldDiacritics,
                ) || contact.phoneNumbers.any { it.contains(query) })
        }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.add_to_contact)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.search_contacts)) },
                    singleLine = true,
                )
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    if (candidates.isEmpty()) item {
                        Text(stringResource(R.string.no_contacts_found), Modifier.padding(12.dp))
                    }
                    items(candidates) { contact ->
                        Column(Modifier.fillMaxWidth().clickable { select(contact) }.padding(vertical = 14.dp)) {
                            Text(getDisplayName(contact, displayOrder))
                            contact.phoneNumbers.firstOrNull()?.let { Text(it) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
