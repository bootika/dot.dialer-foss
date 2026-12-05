package dev.goodwy.rphone.view.screen

import android.telephony.PhoneNumberUtils
import android.widget.Toast
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.goodwy.rphone.R
import dev.goodwy.rphone.view.components.rememberClipboardAccess

private val dialableNumber = Regex("\\+?[0-9*#]+(?:[,;pPwW]+[0-9*#]+)*[,;pPwW]*")
private val vanityNumber = Regex("\\+?[0-9(][0-9().\\u00a0 -]*[0-9]-?[A-Za-z]+(?:-[A-Za-z]+)*")

internal fun dialpadPasteNumber(text: CharSequence?): String? {
    val raw = text?.toString()?.trim()?.takeIf { it.length in 1..128 } ?: return null
    val number = if (raw.startsWith("tel:", ignoreCase = true)) raw.substring(4) else raw
    val ascii = buildString {
        number.forEach { char -> append(when {
            char.isDigit() -> Character.digit(char, 10).digitToChar()
            char in '\u2010'..'\u2014' -> '-'
            char == '\u202f' -> ' '
            else -> char
        }) }
    }
    val compact = ascii.filterNot { it in " ()-.\u00a0" }
    if (dialableNumber.matches(compact)) {
        return compact.replace('p', ',', ignoreCase = true).replace('w', ';', ignoreCase = true)
    }
    if (vanityNumber.matches(ascii) && compact.count(Char::isDigit) >= 3) {
        return PhoneNumberUtils.convertKeypadLettersToDigits(compact)
    }
    return null
}

@Composable
internal fun DialpadEmptyNumberPaste(onPaste: (String) -> Unit) {
    val clipboard = rememberClipboardAccess()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val pasteLabel = stringResource(R.string.paste)
    var menuOpen by remember { mutableStateOf(false) }
    fun openMenu(): Boolean {
        if (!clipboard.hasText()) return false
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        menuOpen = true
        return true
    }
    Box(
        Modifier.fillMaxWidth().height(48.dp)
            .semantics { onLongClick(label = pasteLabel, action = ::openMenu) }
            .pointerInput(clipboard, haptic) { detectTapGestures(onLongPress = { openMenu() }) },
    ) {
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(text = { Text(pasteLabel) }, onClick = {
                menuOpen = false
                val number = dialpadPasteNumber(clipboard.plainText())
                if (number != null) onPaste(number)
                else Toast.makeText(context, R.string.dialpad_clipboard_not_number, Toast.LENGTH_SHORT).show()
            })
        }
    }
}
