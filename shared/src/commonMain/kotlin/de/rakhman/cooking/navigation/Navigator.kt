package de.rakhman.cooking.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.*
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.compose.serialization.serializers.SnapshotStateListSerializer
import androidx.compose.runtime.saveable.rememberSerializable

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No Navigator provided") }

/**
 * Holds one back stack per [Tab]. The root of each back stack is the tab's screen.
 *
 * Leaving a tab returns it to its root screen, but the root keeps its state while another tab is shown, so e.g. the
 * search on the recipes tab survives switching to the plan tab and back.
 */
@Stable
class Navigator internal constructor(
    internal val backStacks: Map<Tab, SnapshotStateList<Screen>>,
    private val currentTabState: MutableState<Tab>,
) {
    var currentTab: Tab
        get() = currentTabState.value
        private set(value) {
            currentTabState.value = value
        }

    private val currentBackStack get() = backStacks.getValue(currentTab)

    val currentScreen: Screen get() = currentBackStack.last()

    /** Pushes [screen] onto the back stack of the current tab. */
    fun navigate(screen: Screen) {
        if (currentBackStack.last() != screen) currentBackStack.add(screen)
    }

    /**
     * Shows [tab]. The tab that was shown before returns to its root screen, so e.g. an Add screen doesn't
     * reappear when the user comes back to that tab. If [tab] is already shown, it returns to its root screen.
     */
    fun selectTab(tab: Tab) {
        val backStack = currentBackStack
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        currentTab = tab
    }

    /** Called instead of [goBack] when the user wants to go back, see [InterceptBack]. */
    internal var backInterceptor: (() -> Unit)? = null

    /** The user pressed the back button in the app. */
    fun onBackPressed() {
        backInterceptor?.invoke() ?: goBack()
    }

    /** Pops the current back stack. At the root of a tab other than [Tab.Plan], goes back to [Tab.Plan]. */
    fun goBack() {
        val backStack = currentBackStack
        when {
            backStack.size > 1 -> backStack.removeAt(backStack.lastIndex)
            currentTab != Tab.Plan -> currentTab = Tab.Plan
        }
    }
}

@Composable
fun rememberNavigator(): Navigator {
    // Not in a loop, so that each back stack gets its own saveable key.
    val planBackStack = rememberBackStack(Tab.Plan)
    val shopBackStack = rememberBackStack(Tab.Shop)
    val recipesBackStack = rememberBackStack(Tab.Recipes)
    val currentTab = rememberSaveable { mutableStateOf(Tab.Plan) }
    return remember {
        Navigator(
            backStacks = mapOf(Tab.Plan to planBackStack, Tab.Shop to shopBackStack, Tab.Recipes to recipesBackStack),
            currentTabState = currentTab,
        )
    }
}

@Composable
private fun rememberBackStack(tab: Tab): SnapshotStateList<Screen> =
    rememberSerializable(serializer = SnapshotStateListSerializer<Screen>()) { mutableStateListOf(tab.screen) }

/**
 * Shows the top of the current tab's back stack. The plan tab's back stack is always below the current one, so
 * back at the root of another tab returns to the plan tab, and back at the root of the plan tab leaves the app.
 */
@Composable
fun NavigatorDisplay(
    navigator: Navigator,
    modifier: Modifier = Modifier,
    content: @Composable (Screen) -> Unit,
) {
    val currentContent by rememberUpdatedState(content)
    val entriesByTab = Tab.entries.associateWith { tab ->
        key(tab) {
            rememberDecoratedNavEntries(
                backStack = navigator.backStacks.getValue(tab),
                // Each back stack needs its own decorator, so the state of its entries is kept while it isn't shown.
                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                entryProvider = { screen ->
                    // The same screen can be on several back stacks, so the content key includes the tab.
                    NavEntry(screen, contentKey = "${tab.name}/$screen") { currentContent(it) }
                },
            )
        }
    }

    val planEntries = entriesByTab.getValue(Tab.Plan)
    val currentTab = navigator.currentTab
    val entries = if (currentTab == Tab.Plan) planEntries else planEntries + entriesByTab.getValue(currentTab)

    NavDisplay(
        entries = entries,
        modifier = modifier,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        popTransitionSpec = { fadeIn() togetherWith fadeOut() },
        predictivePopTransitionSpec = { fadeIn() togetherWith fadeOut() },
        onBack = navigator::goBack,
    )
}
