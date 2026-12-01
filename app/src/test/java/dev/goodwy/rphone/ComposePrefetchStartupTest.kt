package dev.goodwy.rphone

import androidx.activity.ComponentActivity
import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31, 36], qualifiers = "w360dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalFoundationApi::class)
class ComposePrefetchStartupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun stopApplicationGraph() = stopKoin()

    @Test
    fun `application startup disables pausable lazy prefetch`() {
        ApplicationProvider.getApplicationContext<RillApp>()

        assertFalse(ComposeFoundationFlags.isPausableCompositionInPrefetchEnabled)
    }

    @Test
    fun `lazy list scrolls in both directions with synchronous prefetch`() {
        assertFalse(ComposeFoundationFlags.isPausableCompositionInPrefetchEnabled)
        val state = LazyListState()
        compose.setContent {
            LazyColumn(state = state, modifier = Modifier.fillMaxSize().testTag("directory")) {
                items(100) { index -> BasicText("Contact $index", Modifier.height(60.dp)) }
            }
        }

        val directory = compose.onNodeWithTag("directory")
        directory.performTouchInput { swipeUp() }
        val firstAfterScroll = compose.runOnIdle { state.firstVisibleItemIndex }
        assertTrue(firstAfterScroll > 0)

        directory.performTouchInput { swipeDown() }
        compose.runOnIdle { assertTrue(state.firstVisibleItemIndex < firstAfterScroll) }
    }
}
