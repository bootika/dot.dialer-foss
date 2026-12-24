package dev.goodwy.rphone.view.screen

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.telecom.CallAudioState.*
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.goodwy.rphone.controller.util.supportedCallAudioRoutes
import dev.goodwy.rphone.view.theme.DotDialerTheme
import java.io.File
import org.junit.Assert.assertEquals
import androidx.compose.foundation.layout.Column
import dev.goodwy.rphone.view.components.CallControlIcons
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "en-w360dp-h800dp-mdpi")
class CallAudioActionTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val pair = ROUTE_EARPIECE or ROUTE_SPEAKER
    private val audio = mutableStateOf(CallScreenAudioSnapshot(supportedRouteMask = pair))
    private val requests = mutableListOf<Int>()


    private val speakerRule = mutableStateOf(false)

    private fun mount() {
        rule.setContent {
            DotDialerTheme(systemDark = false) {
                val state = audio.value
                CallAudioAction(state, supportedCallAudioRoutes(state.supportedRouteMask), true, false, false, 20f, speakerRule.value) {
                    requests.add(it)
                }
            }
        }
    }

    private fun button() = rule.onNodeWithTag("callRoundActionSurface")

    @Test fun automaticSpeakerFiltersTransientHandoffOnly() {
        speakerRule.value = true
        audio.value = CallScreenAudioSnapshot(route = ROUTE_SPEAKER, supportedRouteMask = pair or ROUTE_BLUETOOTH,
            bluetoothDeviceName = "Audio 1")
        mount()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        fun change(route: Int, elapsed: Long, label: String) {
            audio.value = audio.value.copy(route = route)
            rule.mainClock.advanceTimeBy(32)
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(elapsed - 32)
            rule.onNodeWithText(label).assertExists()
        }
        change(ROUTE_BLUETOOTH, 400, "Speaker")
        change(ROUTE_SPEAKER, 200, "Speaker")
        change(ROUTE_BLUETOOTH, 600, "Audio 1")
        change(ROUTE_SPEAKER, 48, "Speaker")
        change(ROUTE_BLUETOOTH, 100, "Speaker")
        button().performClick()
        assertEquals(listOf(ROUTE_SPEAKER), requests)
        speakerRule.value = false
        change(ROUTE_BLUETOOTH, 48, "Audio 1")
        rule.mainClock.autoAdvance = true
    }

    @Test fun directToggleWaitsForTelecomAndDoesNotOpenPicker() {
        mount()
        rule.onNodeWithText("Speaker").assertExists()
        button().assertIsOff().performClick()
        button().assertIsOff()
        rule.onNodeWithText("Audio Output").assertDoesNotExist()
        assertEquals(listOf(ROUTE_SPEAKER), requests)
        audio.value = audio.value.copy(route = ROUTE_SPEAKER)
        rule.onNodeWithText("Speaker").assertExists()
        button().assertIsOn().performClick()
        assertEquals(listOf(ROUTE_SPEAKER, ROUTE_EARPIECE), requests)
        audio.value = CallScreenAudioSnapshot(supportedRouteMask = ROUTE_EARPIECE)
        button().assertIsNotEnabled()
    }

    @Test fun cycleWithoutPickerAndReturnToToggleAfterDisconnect() {
        val mask = pair or ROUTE_BLUETOOTH
        audio.value = CallScreenAudioSnapshot(supportedRouteMask = mask)
        mount()
        for ((from, to) in listOf(
            ROUTE_EARPIECE to ROUTE_BLUETOOTH,
            ROUTE_BLUETOOTH to ROUTE_SPEAKER,
            ROUTE_SPEAKER to ROUTE_EARPIECE,
        )) {
            audio.value = CallScreenAudioSnapshot(route = from, supportedRouteMask = mask, bluetoothDeviceName = "Audio 1")
            if (from == ROUTE_BLUETOOTH) rule.onNodeWithText("Audio 1").assertExists()
            val count = requests.size
            button().performClick()
            rule.onNodeWithText("Audio Output").assertDoesNotExist()
            assertEquals(count + 1, requests.size)
            assertEquals(to, requests.last())
        }
        audio.value = CallScreenAudioSnapshot(route = ROUTE_WIRED_HEADSET,
            supportedRouteMask = ROUTE_SPEAKER or ROUTE_WIRED_HEADSET)
        rule.onNodeWithText("Headset").assertExists()
        button().performClick()
        assertEquals(ROUTE_SPEAKER, requests.last())
        audio.value = CallScreenAudioSnapshot(supportedRouteMask = pair)
        button().assertIsOff().performClick()
        assertEquals(5, requests.size)
        assertEquals(ROUTE_SPEAKER, requests.last())
    }

    @Test fun renderRouteStates() = renderIndicators(false)
    @Test fun renderDarkRouteStates() = renderIndicators(true)

    private fun renderIndicators(dark: Boolean) {
        rule.setContent {
            DotDialerTheme(systemDark = dark) {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                  for (mask in listOf(pair or ROUTE_BLUETOOTH, pair or ROUTE_BLUETOOTH or ROUTE_WIRED_HEADSET,
                      ROUTE_WIRED_HEADSET or ROUTE_SPEAKER, pair)) {
                      Row {
                          val order = if (mask == (ROUTE_SPEAKER or ROUTE_WIRED_HEADSET)) {
                              listOf(ROUTE_SPEAKER, ROUTE_WIRED_HEADSET)
                          } else listOf(ROUTE_EARPIECE, ROUTE_WIRED_HEADSET, ROUTE_BLUETOOTH, ROUTE_SPEAKER)
                          for (route in order) {
                              if (route and mask != 0) {
                                  CallAudioAction(CallScreenAudioSnapshot(route = route, supportedRouteMask = mask),
                                      supportedCallAudioRoutes(mask), true, false, false, 20f) {}
                              }
                          }
                      }
                  }
                  Row {
                      IncomingCallSecondaryActionCells(false, false, 20f, true, {}, {}, {})
                      CallScreenActionButton(CallControlIcons.More, "More") {}
                  }
                }
            }
        }
        rule.onAllNodesWithTag("callRoundActionSurface").assertCountEquals(15)
        val centers = rule.onAllNodesWithTag("callRoundActionSurface").fetchSemanticsNodes()
            .map { it.boundsInWindow.center }
        rule.runOnIdle {
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            // Check the actual painted pixels, including stroke and transparent vector margins.
            for ((i, center) in centers.withIndex()) {
                val cx = center.x.toInt()
                val cy = center.y.toInt()
                val neutral = i == 0 || i == 3 || i == 9
                fun ink(x: Int) = (-12..12).any { dy ->
                    val red = android.graphics.Color.red(bitmap.getPixel(cx + x, cy + dy))
                    if ((neutral || i >= 11) != dark) red < 120 else red > 135
                }
                if (i < 11) {
                    val count = when (i) {
                        in 0..2 -> 3
                        in 3..6 -> 4
                        in 7..8 -> 2
                        else -> 0
                    }
                    val active = when (count) { 3 -> i; 4 -> i - 3; else -> i - 7 }
                    fun bright(x: Int) = android.graphics.Color.red(bitmap.getPixel(cx + x, cy + 19)) > 150
                    assertEquals("button $i background", neutral != dark, bright(20))
                    if (count == 0) {
                        assertEquals(false, (-15..15).any { bright(it) != bright(20) })
                    }
                    repeat(count) { dot ->
                        val x = 8 * dot - (count - 1) * 4
                        assertEquals("button $i dot $dot", ((dot == active) != neutral) != dark, bright(x))
                    }
                    continue
                }
                if (i >= 13) {
                    assertEquals("More should have no arrow", false, (14..28).any { ink(it) })
                    continue
                }
                val split = 15
                val glyphEnd = (0..split).last { ink(it) } + 1
                val arrow = (split+1..28).filter { ink(it) }
                org.junit.Assert.assertTrue("Compact menu mark", arrow.size in 5..8)
                val inner = arrow.first() - glyphEnd
                val outer = 34 - arrow.last() - 1
                assertEquals("route $i: inner and outer margins", inner.toDouble(), outer.toDouble(), 1.0)
            }
            File(if (dark) "build/audio-buttons-dark.png" else "build/audio-buttons.png").outputStream().use {
                Bitmap.createBitmap(bitmap, 0, 0, view.width, 475).compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
}
