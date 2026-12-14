package dev.goodwy.rphone

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class ExternalDialNavigationTest {
    @Test fun consecutiveLinksReplaceTheOnlyNumberAndRepeatCanReopenIt() {
        val state = SavedStateHandle()
        val number = state.getStateFlow<String?>(RECENTS_DIAL_NUMBER, null)
        val repeats = state.getStateFlow(RECENTS_DIAL_REPEAT, 0)
        state.acceptExternalNumber("12025550144")
        state.acceptExternalNumber("12025550178")
        assertEquals("12025550178", number.value)
        assertEquals(0, repeats.value)
        state.acceptExternalNumber("12025550178")
        assertEquals(1, repeats.value)
        state[RECENTS_DIAL_NUMBER] = null
        assertNull(number.value)
        state.acceptExternalNumber("12025550133")
        assertEquals("12025550133", number.value)
    }
}
