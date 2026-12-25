package de.rakhman.cooking.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState

/**
 * While [enabled], calls [onBack] instead of leaving the screen, both for the system's back gesture and for the back
 * button in the top bar.
 */
@Composable
fun InterceptBack(enabled: Boolean, onBack: () -> Unit) {
    val navigator = LocalNavigator.current
    val currentOnBack by rememberUpdatedState(onBack)

    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = enabled,
        onBackCompleted = { currentOnBack() },
    )

    DisposableEffect(navigator, enabled) {
        if (enabled) navigator.backInterceptor = { currentOnBack() }
        onDispose { navigator.backInterceptor = null }
    }
}
