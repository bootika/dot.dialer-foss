package dev.goodwy.rphone.view.screen.settings

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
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
