package dev.goodwy.rphone.view.screen

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.goodwy.rphone.view.components.phoneDisplayText
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

// Smooth acceleration at the ends with an even reading speed in the middle.
internal val callerNameEasing = Easing { t ->
    when {
        t < .1f -> t * t / .18f
        t > .9f -> 1f - (1f - t) * (1f - t) / .18f
        else -> (t - .05f) / .9f
    }
}

internal fun callerNameTravelMillis(distanceDp: Float): Int =
    (distanceDp * 1000f / 28f).toInt().coerceAtLeast(1600)

@Composable
internal fun CallerName(name: String) = key(name) {
    val scroll = remember { ScrollState(0) }
    val distance = scroll.maxValue
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (distance in 1 until Int.MAX_VALUE) {
        LaunchedEffect(scroll, distance, density, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val motion = coroutineContext[MotionDurationScale]
                val duration = callerNameTravelMillis(distance / density)
                scroll.scrollTo(0)
                while (isActive && (motion?.scaleFactor ?: 1f) > 0f) {
                    delay(2200)
                    if (motion?.scaleFactor == 0f) break
                    scroll.animateScrollTo(distance, tween(duration, easing = callerNameEasing))
                    delay(1800)
                    scroll.animateScrollTo(0, tween(duration, easing = callerNameEasing))
                }
            }
        }
    }
    Text(
        text = phoneDisplayText(name),
        modifier = Modifier.horizontalScroll(scroll, enabled = false),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        softWrap = false,
        maxLines = 1,
    )
}
