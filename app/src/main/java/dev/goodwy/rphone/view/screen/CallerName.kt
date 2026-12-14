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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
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

// Keep the mask on the viewport, outside the scrolling content.
internal fun Modifier.callerNameFade(scroll: ScrollState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val edge = minOf(16.dp.toPx(), size.width / 4f).coerceAtLeast(1f)
            val left = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), 0f, edge)
            val right = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), size.width - edge, size.width)
            onDrawWithContent {
                drawContent()
                val start = scroll.value
                val end = scroll.maxValue - start
                val rtl = layoutDirection == LayoutDirection.Rtl
                val leftHidden = if (rtl) end else start
                val rightHidden = if (rtl) start else end
                if (leftHidden > 0) drawRect(left, alpha = minOf(1f, leftHidden / edge), blendMode = BlendMode.DstOut)
                if (rightHidden > 0) drawRect(right, alpha = minOf(1f, rightHidden / edge), blendMode = BlendMode.DstOut)
            }
        }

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
        modifier = Modifier
            .then(if (distance in 1 until Int.MAX_VALUE) Modifier.callerNameFade(scroll) else Modifier)
            .horizontalScroll(scroll, enabled = false),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        softWrap = false,
        maxLines = 1,
    )
}
