package dev.goodwy.rphone.view.screen

import android.telephony.PhoneNumberUtils
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
internal fun DialpadEmptyNumberPaste(
    onPaste: (String) -> Unit,
    openedFromOverflow: Boolean,
    onDismissOverflow: () -> Unit,
) {
    val clipboard = rememberClipboardAccess()
    val context = LocalContext.current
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
    fun dismissMenu() {
        menuOpen = false
        press = null
        if (openedFromOverflow) onDismissOverflow()
    }
    Box(
        Modifier.fillMaxWidth().height(48.dp)
            .semantics { onLongClick(label = pasteLabel) { openMenu(null) } }
            .pointerInput(clipboard, haptic) { detectTapGestures(onLongPress = { openMenu(it) }) },
    ) {
        if (menuOpen || openedFromOverflow) {
            val density = LocalDensity.current
            val edge = with(density) { 8.dp.roundToPx() }
            val gap = with(density) { 8.dp.roundToPx() }
            val position = remember(press, openedFromOverflow, edge, gap) {
                PastePopupPosition(press, openedFromOverflow, edge, gap)
            }
            Popup(
                popupPositionProvider = position,
                onDismissRequest = ::dismissMenu,
                properties = PopupProperties(focusable = true),
            ) {
                Surface(
                    onClick = {
                        dismissMenu()
                        val number = dialpadPasteNumber(clipboard.plainText())
                        if (number != null) onPaste(number)
                        else Toast.makeText(context, R.string.dialpad_clipboard_not_number, Toast.LENGTH_SHORT).show()
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 4.dp,
                ) {
                    Row(
                        Modifier.heightIn(min = 40.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(pasteLabel, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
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
        val x = anchorBounds.left + (touch?.x?.roundToInt() ?: if (fromOverflow) 0 else anchorBounds.width / 2)
        val y = anchorBounds.top + (touch?.y?.roundToInt() ?: anchorBounds.height / 2)
        val maxX = (windowSize.width - popupContentSize.width - edge).coerceAtLeast(edge)
        val maxY = (windowSize.height - popupContentSize.height - edge).coerceAtLeast(edge)
        return IntOffset(
            (x - popupContentSize.width / 2).coerceIn(edge, maxX),
            (y - popupContentSize.height - gap).coerceIn(edge, maxY),
        )
    }
}
