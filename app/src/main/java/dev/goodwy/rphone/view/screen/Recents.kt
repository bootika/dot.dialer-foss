package dev.goodwy.rphone.view.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import dev.goodwy.rphone.RECENTS_DIAL_NUMBER
import dev.goodwy.rphone.view.theme.TabTransitionStyle

/** Root route kept stable for shortcuts and upgrades; its UI is the unified Home surface. */
@Destination<RootGraph>(start = true, style = TabTransitionStyle::class)
@Composable
fun RecentScreen(
    navBackStackEntry: NavBackStackEntry,
    navigator: DestinationsNavigator,
) {
    val state = navBackStackEntry.savedStateHandle
    val numberFlow = remember(state) { state.getStateFlow<String?>(RECENTS_DIAL_NUMBER, null) }
    val externalNumber by numberFlow.collectAsStateWithLifecycle()
    val repeatFlow = remember(state) { state.getStateFlow(dev.goodwy.rphone.RECENTS_DIAL_REPEAT, 0) }
    val repeatId by repeatFlow.collectAsStateWithLifecycle()
    UnifiedHomeScreen(navigator, externalNumber, repeatId) { state[RECENTS_DIAL_NUMBER] = null }
}
