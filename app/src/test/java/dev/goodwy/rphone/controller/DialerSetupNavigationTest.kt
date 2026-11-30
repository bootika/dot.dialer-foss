package dev.goodwy.rphone.controller

import android.app.Application
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.test.core.app.ApplicationProvider
import com.ramcosta.composedestinations.generated.destinations.ContactScreenDestination
import com.ramcosta.composedestinations.generated.destinations.DefaultDialerScreenDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 36], application = Application::class)
class DialerSetupNavigationTest {
    private val setup = DefaultDialerScreenDestination.route
    private val home = ContactScreenDestination.route
    private val controller = NavHostController(ApplicationProvider.getApplicationContext()).apply {
        navigatorProvider.addNavigator(ComposeNavigator())
    }

    @Test fun setupRequestWaitsForGraphAndDoesNotDuplicateDestination() {
        navigateToDialerSetupWhenReady(controller)
        assertNull(controller.currentDestination)

        attachGraph(includeSetup = true)
        assertEquals(home, controller.currentDestination?.route)
        navigateToDialerSetupWhenReady(controller)
        val setupEntry = controller.currentBackStackEntry
        assertEquals(setup, setupEntry?.destination?.route)

        navigateToDialerSetupWhenReady(controller)
        assertEquals(setupEntry, controller.currentBackStackEntry)
    }

    @Test fun graphWithoutSetupRouteDoesNotCrash() {
        attachGraph(includeSetup = false)
        navigateToDialerSetupWhenReady(controller)
        assertEquals(home, controller.currentDestination?.route)
    }

    private fun attachGraph(includeSetup: Boolean) {
        controller.graph = controller.createGraph(startDestination = home) {
            composable(home) {}
            if (includeSetup) composable(setup) {}
        }
    }
}
