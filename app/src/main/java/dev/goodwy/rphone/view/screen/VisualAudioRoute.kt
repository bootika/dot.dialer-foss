package dev.goodwy.rphone.view.screen

import android.telecom.CallAudioState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/** Only the indicator waits. Telecom state and tap routing stay live. Scope this to a single call. */
@Composable
internal fun rememberVisualRoute(route: Int, automaticSpeaker: Boolean): Int {
    var shown by remember { mutableIntStateOf(route) }
    val hold = automaticSpeaker && shown == CallAudioState.ROUTE_SPEAKER &&
        route == CallAudioState.ROUTE_BLUETOOTH
    LaunchedEffect(route, automaticSpeaker) {
        if (hold) delay(500)
        shown = route
    }
    return if (hold) shown else route
}
