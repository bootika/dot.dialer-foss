package dev.goodwy.rphone.view.screen

import android.telephony.PhoneNumberUtils
import android.widget.Toast
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.goodwy.rphone.R
import dev.goodwy.rphone.view.components.rememberClipboardAccess
import kotlin.math.roundToInt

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
    val haptic = LocalHapticFeedback.current
    val pasteLabel = stringResource(R.string.paste)
    var menuOpen by remember { mutableStateOf(false) }
    var press by remember { mutableStateOf<Offset?>(null) }
    fun openMenu(position: Offset?): Boolean {
        if (!clipboard.hasText()) return false
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        press = position
        menuOpen = true
        return true
    }
    Box(
        Modifier.fillMaxWidth().height(48.dp)
            .semantics { onLongClick(label = pasteLabel) { openMenu(null) } }
            .pointerInput(clipboard, haptic) { detectTapGestures(onLongPress = { openMenu(it) }) },
    ) {
        if (menuOpen) {
            DialpadPasteMenu(
                touch = press,
                onPaste = onPaste,
                onDismiss = {
                    menuOpen = false
                    press = null
                },
            )
        }
    }
}

@Composable
internal fun DialpadPasteMenu(
    touch: Offset? = null,
    fromOverflow: Boolean = false,
    onPaste: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val clipboard = rememberClipboardAccess()
    val context = LocalContext.current
    val inset = with(LocalDensity.current) { 8.dp.roundToPx() }
    val position = remember(touch, fromOverflow, inset) {
        PastePopupPosition(touch, fromOverflow, inset, inset)
    }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = Modifier.width(IntrinsicSize.Max),
            shape = MaterialTheme.shapes.small,
            color = MenuDefaults.containerColor,
            tonalElevation = MenuDefaults.TonalElevation,
            shadowElevation = MenuDefaults.ShadowElevation,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.paste)) },
                contentPadding = PaddingValues(horizontal = 24.dp),
                onClick = {
                    onDismiss()
                    val number = dialpadPasteNumber(clipboard.plainText())
                    if (number != null) onPaste(number)
                    else Toast.makeText(context, R.string.dialpad_clipboard_not_number, Toast.LENGTH_SHORT).show()
                },
            )
        }
    }
}

internal class PastePopupPosition(
    private val touch: Offset?,
    private val fromOverflow: Boolean,
    private val edge: Int,
    private val gap: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = anchorBounds.left + (touch?.x?.roundToInt() ?: anchorBounds.width / 2)
        val y = anchorBounds.top + (touch?.y?.roundToInt() ?: if (fromOverflow) 0 else anchorBounds.height / 2)
        val maxX = (windowSize.width - popupContentSize.width - edge).coerceAtLeast(edge)
        val maxY = (windowSize.height - popupContentSize.height - edge).coerceAtLeast(edge)
        return IntOffset(
            (x - popupContentSize.width / 2).coerceIn(edge, maxX),
            (y - popupContentSize.height - gap).coerceIn(edge, maxY),
        )
    }
}
