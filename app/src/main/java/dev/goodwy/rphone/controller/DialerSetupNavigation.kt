package dev.goodwy.rphone.controller

import androidx.navigation.NavController
import com.ramcosta.composedestinations.generated.destinations.ContactScreenDestination
import com.ramcosta.composedestinations.generated.destinations.DefaultDialerScreenDestination

/** Called on the main thread when permissions or the active destination change. */
internal fun navigateToDialerSetupWhenReady(controller: NavController) {
    val current = controller.currentBackStackEntry ?: return
    val setupRoute = DefaultDialerScreenDestination.route
    if (current.destination.route == setupRoute || controller.graph.findNode(setupRoute) == null) return
    controller.navigate(setupRoute) {
        launchSingleTop = true
        popUpTo(ContactScreenDestination.route) { inclusive = true }
    }
}
