package dev.goodwy.rphone.view.screen

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dev.goodwy.rphone.R
import dev.goodwy.rphone.view.screen.onboarding.MorphingOnboardingScreen
import dev.goodwy.rphone.view.theme.DotDialerTheme
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class EssentialOnboardingDeviceTest {
    @Test fun essentialPageHasReachableStartInBothThemesAndLargeFonts() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val directory = File(context.cacheDir, "publication-audit-onboarding").apply { mkdirs() }
        var completed = 0
        for (dark in listOf(false, true)) for (scale in listOf(1.15f, 1.5f)) {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity -> activity.setContent {
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                        // Guarantee overflow even on tall devices without changing system settings.
                        Box(if (scale == 1.5f) Modifier.height(430.dp) else Modifier) {
                            DotDialerTheme(systemDark = dark) { MorphingOnboardingScreen { completed++ } }
                        }
                    }
                } }
                fun await(label: String, condition: (SemanticsNode) -> Boolean) {
                    val end = SystemClock.uptimeMillis() + 6000
                    do {
                        var ready = false
                        scenario.onActivity { activity ->
                            composeView(activity.window.decorView)?.let { ready = condition(root(it)) }
                        }
                        if (ready) return
                        SystemClock.sleep(60)
                    } while (SystemClock.uptimeMillis() < end)
                    error("Missing $label (dark=$dark scale=$scale)")
                }
                fun tagged(tree: SemanticsNode, tag: String) = find(tree) {
                    it.config.getOrElse(SemanticsProperties.TestTag) { "" } == tag && !it.boundsInRoot.isEmpty
                }
                fun click(tag: String) = await(tag) { tree ->
                    tagged(tree, tag)?.config?.getOrNull(SemanticsActions.OnClick)?.action?.invoke() == true
                }
                fun title() = await("essential title") { tree ->
                    find(tree) { node -> !node.boundsInRoot.isEmpty && node.config.getOrNull(SemanticsProperties.Text)
                        ?.any { it.text == context.getString(R.string.onboarding_essential_title) } == true } != null
                }
                fun capture(suffix: String) {
                    SystemClock.sleep(650)
                    val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                    val theme = if (dark) "dark" else "light"
                    File(directory, "intro-$theme-${(scale * 100).toInt()}$suffix.png")
                        .outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bitmap.recycle()
                }
                title()
                click("plan-guide-next")
                await("setup") { tagged(it, "call-style-setup") != null }
                click("plan-guide-back")
                title()
                capture("")
                if (scale == 1.5f) {
                    await("scrollable body") { tree ->
                        val body = find(tree) { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) } ?: return@await false
                        val range = body.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) ?: return@await false
                        range.maxValue() > 0 && body.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, range.maxValue()) == true
                    }
                    await("scroll and visible next") { tree ->
                        val range = find(tree) { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }?.config?.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
                        (range?.value?.invoke() ?: 0f) > 0 && tagged(tree, "plan-guide-next") != null
                    }
                    capture("-scrolled")
                }
            }
        }
        assertEquals(0, completed)
    }
}
