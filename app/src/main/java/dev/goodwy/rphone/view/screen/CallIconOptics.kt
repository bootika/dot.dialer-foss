package dev.goodwy.rphone.view.screen

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.goodwy.rphone.view.components.DotDialerHandsetIcon
import dev.goodwy.rphone.view.components.DotDialerHangupIcon
import dev.goodwy.rphone.view.components.CallControlIconStyle
import dev.goodwy.rphone.view.components.CallControlIcons

/** Optical viewport sizes, not button sizes. Sparse glyphs need more room than dense ones.
 * All incoming modes use the same handset pair; gestures, hit targets and colors are independent.
 * Do not scale with fontScale: the label may grow but the symbol and its circle stay stable.
 */
internal fun callActionIconSize(icon: ImageVector): Dp = when (icon) {
    DotDialerHandsetIcon, DotDialerHangupIcon -> CallControlIconStyle.PhoneSizeDp.dp
    else -> icon.defaultWidth
}

// Use the painted edge, not the transparent padding in the vector viewport.
// Line glyphs have round caps. The filled handset spans ~25 units from its 54-unit pivot.
internal fun callIndicatorOffset(icon: ImageVector): Dp {
    val size = callActionIconSize(icon)
    val cap = (CallControlIconStyle.StrokeWidthDp / 2f).dp
    val edge = when (icon) {
        CallControlIcons.Bluetooth -> size * (6f / 24f) + cap
        CallControlIcons.Headset -> size * (9f / 24f) + cap
        CallControlIcons.Speaker -> size * (10f / 24f) + cap
        DotDialerHandsetIcon -> size * (25f * 1.45f / 108f)
        CallControlIcons.Message, CallControlIcons.Reminder -> size * (9f / 24f) + cap
        CallControlIcons.More -> 2.15.dp
        CallControlIcons.MoreHorizontal -> size * (6.5f / 24f) + 2.15.dp
        else -> size / 2
    }
    return (CALL_SCREEN_ACTION_DIAMETER_DP.dp / 2 + edge) / 2
}
