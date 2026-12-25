package de.rakhman.cooking.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import recipeplan.shared.generated.resources.*
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/** The bottom bar isn't shown on every screen. Nothing may move while screens with and without it fade. */
class ScreenTransitionTest {
    private fun string(resource: StringResource) = runBlocking { getString(resource) }

    private fun ComposeUiTest.setUp() {
        val states = States()
        val recipe = RecipeDto.create(1, "Pancakes", null, 0, emptySet())
        states.setState(RecipesState, RecipesState.Success(listOf(recipe), plan = emptyList(), shop = listOf(1)))
        setContent { installEvas(Events(), states) { App() } }
    }

    private fun addRecipe() = hasContentDescription(string(Res.string.add_recipe))
    private fun settings() = hasContentDescription(string(Res.string.settings))
    private fun back() = hasContentDescription(string(Res.string.back))
    private fun submit() = hasText(string(Res.string.add)) and hasClickAction()
    // The button only exposes the description of its icon, not its text.
    private fun transferAll() = hasContentDescription(string(Res.string.next)) and hasClickAction()

    private fun ComposeUiTest.centerOf(matcher: SemanticsMatcher) =
        onAllNodes(matcher).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.center?.y

    /** Clicks [click] and checks in every frame that [element] is at [expected], or gone. */
    private fun ComposeUiTest.assertStaysInPlace(
        element: SemanticsMatcher,
        click: SemanticsMatcher,
        expected: Float = centerOf(element)!!,
    ) {
        mainClock.autoAdvance = false
        onNode(click).performClick()
        repeat(60) { frame ->
            mainClock.advanceTimeByFrame()
            val now = centerOf(element)
            assertTrue(now == null || abs(now - expected) <= 1, "Moved from $expected to $now in frame $frame")
        }
        mainClock.autoAdvance = true
        waitForIdle()
    }

    @Test
    fun addButtonWhenOpeningAddScreen() = runComposeUiTest {
        setUp()
        assertStaysInPlace(addRecipe(), click = addRecipe())
        onNode(addRecipe()).assertDoesNotExist()
    }

    @Test
    fun addButtonWhenOpeningSettings() = runComposeUiTest {
        setUp()
        assertStaysInPlace(addRecipe(), click = settings())
        onNode(addRecipe()).assertDoesNotExist()
    }

    @Test
    fun submitButtonWhenLeavingAddScreen() = runComposeUiTest {
        setUp()
        onNode(addRecipe()).performClick()
        assertStaysInPlace(submit(), click = back())
        onNode(submit()).assertDoesNotExist()
    }

    @Test
    fun screenContentWhenOpeningAndLeavingAddScreen() = runComposeUiTest {
        setUp()
        onNode(hasText(string(Res.string.shop)) and hasClickAction()).performClick()
        val expected = centerOf(transferAll())!!

        assertStaysInPlace(transferAll(), click = addRecipe(), expected)
        assertStaysInPlace(transferAll(), click = back(), expected)
        onNode(transferAll()).assertExists()
    }
}
