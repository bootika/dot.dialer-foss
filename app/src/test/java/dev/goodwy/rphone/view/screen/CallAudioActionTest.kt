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
import dev.goodwy.rphone.controller.util.PreferenceManager
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.junit.After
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

    @After fun cleanup() { stopKoin() }

    private fun mount() {
        rule.setContent {
            DotDialerTheme(systemDark = false) {
                val state = audio.value
                CallAudioAction(state, supportedCallAudioRoutes(state.supportedRouteMask), true, false, false, 20f) {
                    requests.add(it)
                }
            }
        }
    }

    private fun button() = rule.onNodeWithTag("callRoundActionSurface")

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

    @Test fun accessoryOpensPickerAndDisconnectClosesIt() {
        val prefs = PreferenceManager(rule.activity.applicationContext)
        startKoin { modules(module { single { prefs } }) }
        audio.value = CallScreenAudioSnapshot(supportedRouteMask = pair or ROUTE_BLUETOOTH)
        mount()
        rule.onNodeWithText("Handset").assertExists()
        button().performClick()
        rule.onNodeWithText("Audio Output").assertExists()
        rule.onNodeWithText("Headset").assertDoesNotExist()
        rule.onNodeWithText("Bluetooth").performClick()
        assertEquals(listOf(ROUTE_BLUETOOTH), requests)
        audio.value = audio.value.copy(route = ROUTE_BLUETOOTH, bluetoothDeviceName = "Audio 1")
        rule.onNodeWithText("Audio 1").assertExists()
        button().performClick()
        rule.onNodeWithText("Speaker").performClick()
        assertEquals(listOf(ROUTE_BLUETOOTH, ROUTE_SPEAKER), requests)
        audio.value = CallScreenAudioSnapshot(route = ROUTE_WIRED_HEADSET,
            supportedRouteMask = ROUTE_SPEAKER or ROUTE_WIRED_HEADSET)
        rule.onNodeWithText("Headset").assertExists()
        button().performClick()
        rule.onNodeWithText("Audio Output").assertExists()
        rule.onNodeWithText("Bluetooth").assertDoesNotExist()
        audio.value = CallScreenAudioSnapshot(supportedRouteMask = pair)
        rule.onNodeWithText("Audio Output").assertDoesNotExist()
        button().assertIsOff()
        assertEquals(2, requests.size)
    }

    @Test fun renderRouteStates() {
        rule.setContent {
            DotDialerTheme(systemDark = false) {
                Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                    for (route in listOf(ROUTE_EARPIECE, ROUTE_SPEAKER, ROUTE_BLUETOOTH, ROUTE_WIRED_HEADSET)) {
                        val mask = pair or ROUTE_BLUETOOTH or route
                        CallAudioAction(CallScreenAudioSnapshot(route = route, supportedRouteMask = mask),
                            supportedCallAudioRoutes(mask), true, false, false, 20f) {}
                    }
                }
            }
        }
        rule.onAllNodesWithTag("callRoundActionSurface").assertCountEquals(4)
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
                fun ink(x: Int) = (-12..12).any { dy ->
                    val red = android.graphics.Color.red(bitmap.getPixel(cx + x, cy + dy))
                    if (i == 0) red < 110 else red > 150
                }
                val glyphEnd = (0..15).last { ink(it) } + 1
                val arrow = (16..28).filter { ink(it) }
                val inner = arrow.first() - glyphEnd
                val outer = 34 - arrow.last() - 1
                assertEquals("route $i: inner and outer margins", inner.toDouble(), outer.toDouble(), 1.0)
            }
            File("build/audio-buttons.png").outputStream().use {
                Bitmap.createBitmap(bitmap, 0, 0, view.width, 160).compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
}
