package de.rakhman.cooking.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.rakhman.cooking.events.ReloadEvent
import de.rakhman.cooking.isPullToRefreshSupported
import de.rakhman.cooking.states.SyncState
import io.sellmair.evas.compose.EvasLaunching
import io.sellmair.evas.compose.composeValue
import io.sellmair.evas.emit

/** Tests, which run on the JVM, can enable it to test what Android shows. */
val LocalPullToRefreshSupported = staticCompositionLocalOf { isPullToRefreshSupported }

/** Emits a [ReloadEvent], unless the app is already syncing. */
@Composable
fun reload(): () -> Unit {
    val syncState = SyncState.composeValue()
    return EvasLaunching { if (!syncState.isSyncing) ReloadEvent.emit() }
}

/** Reloads when its content is pulled down, if the platform supports it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReloadableBox(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    if (!LocalPullToRefreshSupported.current) {
        Box(modifier, content = content)
        return
    }
    PullToRefreshBox(
        // SyncProgressBar shows the progress instead, also when the app syncs by itself.
        isRefreshing = false,
        onRefresh = reload(),
        modifier = modifier,
    ) {
        // Makes it possible to pull where the content doesn't scroll, e.g. if there are no recipes.
        Box(Modifier.matchParentSize().verticalScroll(rememberScrollState()))
        content()
    }
}

/** Is drawn over what is below it, so that nothing moves when syncing starts or ends. */
@Composable
fun SyncProgressBar() {
    if (!SyncState.composeValue().isSyncing) return
    Box(Modifier.fillMaxWidth().height(0.dp).wrapContentHeight(Alignment.Top, unbounded = true)) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
