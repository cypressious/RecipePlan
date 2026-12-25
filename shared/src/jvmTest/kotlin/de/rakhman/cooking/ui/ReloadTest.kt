package de.rakhman.cooking.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import de.rakhman.cooking.events.ReloadEvent
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import de.rakhman.cooking.states.SyncState
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import recipeplan.shared.generated.resources.*
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

class ReloadTest {
    private val states = States()
    private val reloads = AtomicInteger()

    private fun string(resource: StringResource) = runBlocking { getString(resource) }

    private fun setRecipes(vararg titles: String) {
        val recipes = titles.mapIndexed { i, title -> RecipeDto.create(i + 1L, title, null, 0, emptySet()) }
        states.setState(RecipesState, RecipesState.Success(recipes, plan = recipes.map { it.id }, shop = emptyList()))
    }

    private fun ComposeUiTest.setUp(pullToRefresh: Boolean) {
        setContent {
            installEvas(Events(), states) {
                CollectEvents<ReloadEvent> { reloads.incrementAndGet() }
                CompositionLocalProvider(LocalPullToRefreshSupported provides pullToRefresh) { App() }
            }
        }
    }

    private fun ComposeUiTest.pullDown() {
        onRoot().performTouchInput { swipe(start = center, end = bottomCenter.copy(y = bottom - 100), 500) }
        waitForIdle()
    }

    private fun ComposeUiTest.openRecipes() =
        onNode(hasText(string(Res.string.recipes)) and hasClickAction()).performClick()

    private fun ComposeUiTest.reloadButton() = onNodeWithContentDescription(string(Res.string.reload))

    @Test
    fun pullingReloads() = runComposeUiTest {
        setRecipes("Pancakes")
        setUp(pullToRefresh = true)
        reloadButton().assertDoesNotExist()

        pullDown()
        assertEquals(1, reloads.get())

        openRecipes()
        pullDown()
        assertEquals(2, reloads.get())
    }

    @Test
    fun pullingReloadsWithoutRecipes() = runComposeUiTest {
        setRecipes()
        setUp(pullToRefresh = true)

        pullDown()
        assertEquals(1, reloads.get())

        openRecipes()
        pullDown()
        assertEquals(2, reloads.get())
    }

    @Test
    fun pullingReloadsBeforeRecipesAreLoaded() = runComposeUiTest {
        setUp(pullToRefresh = true)
        pullDown()
        assertEquals(1, reloads.get())
    }

    @Test
    fun buttonReloadsWithoutPullToRefresh() = runComposeUiTest {
        setRecipes("Pancakes")
        setUp(pullToRefresh = false)

        pullDown()
        assertEquals(0, reloads.get())

        reloadButton().performClick()
        waitForIdle()
        assertEquals(1, reloads.get())
    }

    @Test
    fun progressBarIsShownWhileSyncingWithoutMovingTheContent() = runComposeUiTest {
        setRecipes("Pancakes")
        setUp(pullToRefresh = true)
        val progressBar = hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)
        onNode(progressBar).assertDoesNotExist()
        val before = onNodeWithText("Pancakes").getBoundsInRoot()

        // The progress bar is animated forever, so the clock would never be idle.
        mainClock.autoAdvance = false
        states.setState(SyncState, SyncState.Syncing)
        mainClock.advanceTimeBy(500)
        onNode(progressBar).assertIsDisplayed()
        assertEquals(before, onNodeWithText("Pancakes").getBoundsInRoot())

        states.setState(SyncState, SyncState.NotSyncing)
        mainClock.advanceTimeBy(500)
        onNode(progressBar).assertDoesNotExist()
    }
}
