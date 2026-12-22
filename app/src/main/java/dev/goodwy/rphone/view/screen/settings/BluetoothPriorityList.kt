package dev.goodwy.rphone.view.screen.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.goodwy.rphone.R
import dev.goodwy.rphone.controller.util.BluetoothRule

private class PriorityDrag(val index: Int, val tops: List<Int>, val height: Int, val initialScroll: Int) {
    var distance by mutableFloatStateOf(0f)
    fun top(scroll: Int) = tops[index] - initialScroll + distance + scroll
    fun destination(scroll: Int): Int {
        val start = top(scroll)
        return (0 until tops.lastIndex).count { i ->
            val middle = (tops[i] + tops[i + 1]) / 2f
            (i < index && start > middle) || (i > index && start + height > middle)
        }
    }
}

// Paired devices are a small, bounded editor list. Keep the handle composed even when
// the original row scrolls off screen. Change the draft order only on release.
@Composable
internal fun BluetoothPriorityList(
    rules: List<BluetoothRule>, move: (String, Int) -> Unit,
    content: @Composable RowScope.(BluetoothRule) -> Unit,
) {
    val scroll = rememberScrollState()
    val ids = rules.map { it.id }
    val heights = remember { mutableStateMapOf<String, Int>() }
    var drag by remember(ids) { mutableStateOf<PriorityDrag?>(null) }
    val currentMove by rememberUpdatedState(move)
    val up = stringResource(R.string.bt_up)
    val down = stringResource(R.string.bt_down)
    val edge = with(LocalDensity.current) { 56.dp.toPx() }
    val active = drag
    val destination by remember(active, scroll) {
        derivedStateOf { active?.destination(scroll.value) }
    }
    LaunchedEffect(active) {
        if (active == null) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceAtMost(.05f)
            last = now
            val top = active.top(0)
            val zone = minOf(edge, (scroll.viewportSize - active.height).coerceAtLeast(0) / 2f)
            val bottom = scroll.viewportSize - top - active.height
            val overlap = when {
                top < zone -> top - zone
                bottom < zone -> zone - bottom
                else -> 0f
            }
            if (overlap != 0f) scroll.scrollBy(overlap.coerceIn(-edge, edge) * 10f * dt)
        }
    }
    Column(Modifier.fillMaxWidth().heightIn(max = 350.dp).padding(vertical = 8.dp)
        .verticalScroll(scroll, enabled = active == null)) {
        rules.forEachIndexed { index, rule -> key(rule.id) {
            val moving = active?.index == index
            val target = destination
            val shift = when {
                active == null || target == null -> 0
                index > active.index && index <= target -> -1
                index < active.index && index >= target -> 1
                else -> 0
            }
            val offset by animateFloatAsState(shift * (active?.height ?: 0).toFloat(),
                tween(130), label = "Priority placement")
            val shape = MaterialTheme.shapes.medium
            Row(Modifier.fillMaxWidth().heightIn(min = 76.dp)
                .onSizeChanged { heights[rule.id] = it.height }
                .zIndex(if (moving) 1f else 0f)
                .graphicsLayer {
                    translationY = when {
                        active == null -> 0f
                        moving -> active.top(scroll.value).coerceIn(scroll.value.toFloat(),
                            (scroll.value + scroll.viewportSize - active.height).coerceAtLeast(scroll.value).toFloat()) - active.tops[index]
                        else -> offset
                    }
                    this.shape = shape
                    shadowElevation = if (moving) 3.dp.toPx() else 0f
                }
                .then(if (moving) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, shape) else Modifier)
                .semantics {
                    customActions = buildList {
                        if (index > 0) add(CustomAccessibilityAction(up) { move(rule.id, -1); true })
                        if (index < rules.lastIndex) add(CustomAccessibilityAction(down) { move(rule.id, 1); true })
                    }
                }, verticalAlignment = Alignment.CenterVertically) {
                val position = if (moving) target ?: index else index + shift
                Text("${position + 1}", Modifier.width(28.dp), color = MaterialTheme.colorScheme.primary)
                content(rule)
                if (rules.size > 1) Box(Modifier.size(48.dp).pointerInput(ids) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            val sizes = ids.map { heights[it] ?: 0 }
                            if (sizes.all { it > 0 }) {
                                drag = PriorityDrag(index, sizes.runningFold(0, Int::plus), sizes[index], scroll.value)
                            }
                        },
                        onDragCancel = { drag = null },
                        onDragEnd = {
                            val from = drag
                            drag = null
                            if (from != null) {
                                val step = from.destination(scroll.value) - index
                                if (step != 0) currentMove(rule.id, step)
                            }
                        }
                    ) { change, amount ->
                        change.consume()
                        drag?.let { it.distance += amount }
                    }
                }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.DragHandle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } }
    }
}
