package dev.goodwy.rphone.view.screen.settings

import android.app.Application
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import java.util.Locale
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.goodwy.rphone.R
import dev.goodwy.rphone.controller.util.*
import dev.goodwy.rphone.view.theme.DotDialerTheme
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "w360dp-h800dp-mdpi")
@OptIn(ExperimentalTestApi::class)
class BluetoothRoutingUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun dragAcrossBothEdgesWithoutMovingSheet() {
        val devices = (1..12).map { AudioAccessory("$it", "Audio $it", true, true) }.associateBy { it.id }
        var rules by mutableStateOf(devices.keys.map { BluetoothRule(it, AudioChoice.SPEAKER) })
        rule.setContent {
            DotDialerTheme(systemDark = false) {
                BluetoothSheet({ error("Unexpected dismissal") }) {
                    Text(stringResource(R.string.bt_order))
                    Box(Modifier.weight(1f, fill = false)) {
                        BluetoothRows(rules, devices, {}) { id, step -> rules = rules.moveDevice(id, step) }
                    }
                    Text("Save")
                }
            }
        }
        rule.waitForIdle()
        val list = rule.onNode(hasScrollAction())
        val top = rule.onNodeWithText("Save").fetchSemanticsNode().boundsInRoot.top
        val item = rule.onNodeWithText("Audio 1").onParent()
        val width = list.fetchSemanticsNode().boundsInRoot.width
        val height = list.fetchSemanticsNode().boundsInRoot.height
        rule.mainClock.autoAdvance = false
        for (downward in listOf(true, false)) {
            item.assertIsDisplayed().performTouchInput {
                down(centerRight.copy(x = right - 22f))
            }
            list.performTouchInput {
                moveTo(Offset(width - 22f, height / 2f))
                moveTo(Offset(width - 22f, if (downward) height - 2 else 2f))
            }
            rule.mainClock.advanceTimeBy(64)
            rule.waitForIdle()
            rule.mainClock.advanceTimeBy(2700)
            assertEquals(top, rule.onNodeWithText("Save").fetchSemanticsNode().boundsInRoot.top, 1f)
            item.assertIsDisplayed()
            item.performTouchInput { up() }
            rule.mainClock.advanceTimeBy(320)
            rule.runOnIdle { assertEquals(rules.map { it.id }.toString(), "1", if (downward) rules.last().id else rules.first().id) }
        }
        rule.mainClock.autoAdvance = true
    }

    @Test fun localizedPriorities() {
        var language by mutableStateOf("en")
        val devices = listOf(AudioAccessory("a", "Car audio", true, true),
            AudioAccessory("b", "Headphones", false, true), AudioAccessory("c", "Watch", true, true)).associateBy { it.id }
        val rules = listOf(BluetoothRule("a", AudioChoice.SPEAKER),
            BluetoothRule("b", AudioChoice.DEVICE), BluetoothRule("c", AudioChoice.AUTO))
        fun localized(tag: String) = rule.activity.createConfigurationContext(
            Configuration(rule.activity.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
        rule.setContent {
            val context = remember(language) { localized(language) }
            CompositionLocalProvider(LocalContext provides context, LocalResources provides context.resources) {
                DotDialerTheme(systemDark = false) {
                    Surface {
                        Column {
                            Text(stringResource(R.string.bt_title), style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                            Text(stringResource(R.string.bt_order))
                            BluetoothRows(rules, devices, {}) { _, _ -> }
                        }
                    }
                }
            }
        }
        val titles = mutableSetOf<String>()
        for (tag in listOf("ro","de","fr","it","es","pt-BR","pl","tr","vi","id","en")) {
            rule.runOnIdle { language = tag }
            val context = localized(tag)
            val title = context.getString(R.string.bt_title)
            assertTrue(titles.add(title))
            rule.onNodeWithText(title).assertIsDisplayed()
            rule.onNodeWithText(context.getString(R.string.audio_route_speaker), substring = true).assertIsDisplayed()
            rule.onNodeWithText(context.getString(R.string.bt_auto), substring = true).assertIsDisplayed()
            rule.runOnIdle {
                val view = rule.activity.window.decorView
                val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
                val file = File(System.getProperty("user.dir"), "build/reports/visual/priority-$tag.png")
                file.parentFile?.mkdirs()
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    @Test fun reorderAndOpenDevice() {
        val devices = listOf(AudioAccessory("a", "Car audio", true, true),
            AudioAccessory("b", "Headphones", false, true), AudioAccessory("c", "Watch", true, true)).associateBy { it.id }
        var rules by mutableStateOf(listOf(BluetoothRule("a", AudioChoice.SPEAKER),
            BluetoothRule("b", AudioChoice.DEVICE), BluetoothRule("c", AudioChoice.PHONE)))
        var selected = ""
        rule.setContent {
            DotDialerTheme(systemDark = false) {
                Surface {
                    Column {
                        Text(stringResource(R.string.bt_order))
                        BluetoothRows(rules, devices, { selected = it }) { id, step -> rules = rules.moveDevice(id, step) }
                    }
                }
            }
        }
        rule.onNodeWithText("Car audio").assertIsDisplayed().performClick()
        rule.runOnIdle {
            assertEquals("a", selected)
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val file = File(System.getProperty("user.dir"), "build/reports/visual/bluetooth.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        rule.onNodeWithText("Headphones").onParent().performCustomAccessibilityActionWithLabel(rule.activity.getString(R.string.bt_up))
        rule.runOnIdle { assertEquals("b", rules.first().id) }
        rule.onNodeWithText("Headphones").onParent().performTouchInput {
            swipe(centerRight.copy(x = right - 22f), centerRight.copy(x = right - 22f, y = centerY + 92f), 400)
        }
        rule.runOnIdle { assertEquals("a", rules.first().id) }
    }
}
