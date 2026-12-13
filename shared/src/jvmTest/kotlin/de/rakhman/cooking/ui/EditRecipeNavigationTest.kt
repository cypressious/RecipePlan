package de.rakhman.cooking.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import java.util.Locale
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class EditRecipeNavigationTest {
    private fun ComposeUiTest.setUpAppWithFilteredRecipes() {
        // The UI strings below are the English ones.
        Locale.setDefault(Locale.US)
        val states = States()
        states.setState(
            RecipesState,
            RecipesState.Success(
                recipes = listOf(
                    RecipeDto.create(1, "Pasta", null, 0, emptySet<String>()),
                    RecipeDto.create(2, "Pizza", null, 0, emptySet<String>()),
                ),
                plan = emptyList(),
                shop = emptyList(),
            )
        )
        setContent {
            installEvas(Events(), states) {
                App()
            }
        }

        onNodeWithText("Recipes").performClick()
        onAllNodes(hasSetTextAction()).onFirst().performTextInput("Pas")
        onNodeWithText("Pizza").assertDoesNotExist()

        onNodeWithContentDescription("Actions").performClick()
        onNodeWithText("Edit").performClick()
        onNodeWithText("Update").assertExists()
    }

    @Test
    fun filterSurvivesEditingARecipe() = runComposeUiTest {
        setUpAppWithFilteredRecipes()

        onNodeWithContentDescription("Back").performClick()

        assertRecipesStillFiltered()
    }

    @Test
    fun filterSurvivesSavingAnEditedRecipe() = runComposeUiTest {
        setUpAppWithFilteredRecipes()

        onNodeWithText("Update").performClick()

        assertRecipesStillFiltered()
    }

    private fun ComposeUiTest.assertRecipesStillFiltered() {
        onNodeWithText("Update").assertDoesNotExist()
        onNodeWithText("Search").assertExists()
        onNode(hasSetTextAction() and hasText("Pas")).assertExists()
        onNodeWithText("Pasta").assertExists()
        onNodeWithText("Pizza").assertDoesNotExist()
    }
}
