package de.rakhman.cooking.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import de.rakhman.cooking.states.RecipesState
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import recipeplan.shared.generated.resources.*
import kotlin.test.Test
import kotlin.test.assertTrue

class FabTransitionTest {
    private fun string(resource: StringResource) = runBlocking { getString(resource) }

    private fun ComposeUiTest.assertFabDoesNotMoveDown(open: SemanticsNodeInteraction) {
        val fab = hasContentDescription(string(Res.string.add_recipe))
        fun fabCenter() = onAllNodes(fab).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.center?.y
        val before = fabCenter()!!

        mainClock.autoAdvance = false
        open.performClick()
        repeat(30) { frame ->
            mainClock.advanceTimeByFrame()
            val now = fabCenter()
            assertTrue(now == null || now <= before + 1, "The button moved from $before to $now in frame $frame")
        }
        mainClock.autoAdvance = true
        onNode(fab).assertDoesNotExist()
    }

    private fun ComposeUiTest.setUp() {
        val states = States()
        states.setState(RecipesState, RecipesState.Success(emptyList(), plan = emptyList(), shop = emptyList()))
        setContent { installEvas(Events(), states) { App() } }
    }

    @Test
    fun openingAddScreen() = runComposeUiTest {
        setUp()
        assertFabDoesNotMoveDown(onNodeWithContentDescription(string(Res.string.add_recipe)))
    }

    @Test
    fun openingSettings() = runComposeUiTest {
        setUp()
        assertFabDoesNotMoveDown(onNodeWithContentDescription(string(Res.string.settings)))
    }
}
