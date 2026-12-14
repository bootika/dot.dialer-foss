package dev.goodwy.rphone.view.screen

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class CallerNameFadeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun leftToRight() = checkEdges(LayoutDirection.Ltr)
    @Test fun rightToLeft() = checkEdges(LayoutDirection.Rtl)

    private fun checkEdges(direction: LayoutDirection) {
        val scroll = ScrollState(0)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Box(Modifier.size(160.dp, 40.dp).testTag("viewport").background(Color.Black)
                    .callerNameFade(scroll).horizontalScroll(scroll, enabled = false)) {
                    Box(Modifier.size(320.dp, 40.dp).background(Color.White))
                }
            }
        }
        fun check(left: Boolean, right: Boolean) {
            val rect = rule.onNodeWithTag("viewport").fetchSemanticsNode().boundsInWindow
            rule.runOnIdle {
                val view = rule.activity.window.decorView
                val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
                fun bright(x: Int) = android.graphics.Color.red(bitmap.getPixel(x, rect.center.y.toInt()))
                val l = bright(rect.left.toInt() + 1)
                val r = bright(rect.right.toInt() - 2)
                assertTrue("center", bright(rect.center.x.toInt()) > 240)
                assertTrue("left $l expected fade=$left", if (left) l < 64 else l > 240)
                assertTrue("right $r expected fade=$right", if (right) r < 64 else r > 240)
                bitmap.recycle()
            }
        }
        val rtl = direction == LayoutDirection.Rtl
        check(rtl, !rtl)
        rule.runOnIdle { scroll.dispatchRawDelta(scroll.maxValue / 2f) }
        check(true, true)
        rule.runOnIdle { scroll.dispatchRawDelta(scroll.maxValue.toFloat()) }
        check(!rtl, rtl)
    }
}
