package de.rakhman.cooking.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import androidx.compose.ui.unit.dp
import de.rakhman.cooking.navigation.NavigationRequest
import de.rakhman.cooking.navigation.Screen
import de.rakhman.cooking.navigation.Tab
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import recipeplan.shared.generated.resources.*
import kotlin.test.Test

class TagAccessibilityTest {
    private val tags = listOf("A", "Pasta", "Quick")

    private fun string(resource: StringResource) = runBlocking { getString(resource) }

    private fun ComposeUiTest.setUp(screen: Screen? = null) {
        val states = States()
        val recipe = RecipeDto.create(1, "Spaghetti", null, 0, tags.toSet())
        states.setState(RecipesState, RecipesState.Success(listOf(recipe), plan = emptyList(), shop = emptyList()))
        states.setState(NavigationRequest, screen?.let(::NavigationRequest))
        setContent {
            installEvas(Events(), states) { App() }
        }
    }

    private fun ComposeUiTest.assertTagsAreEasyToTap() {
        for (tag in tags) {
            onNode(hasText(tag) and isSelectable())
                .assertTouchHeightIsEqualTo(48.dp)
                .assertHeightIsAtLeast(32.dp)
                .assertIsNotSelected()
        }
    }

    @Test
    fun tagFilterOnRecipesScreen() = runComposeUiTest {
        setUp()
        onNode(hasText(string(Res.string.recipes)) and hasClickAction()).performClick()
        onNodeWithContentDescription(string(Res.string.sort)).assertExists()
        onNodeWithContentDescription(string(Res.string.filter_by_tags)).performClick()

        assertTagsAreEasyToTap()

        onNode(hasText("Pasta") and isSelectable()).performClick().assertIsSelected()
    }

    @Test
    fun tagsOnAddScreen() = runComposeUiTest {
        setUp(Screen.Add(Tab.Plan))
        assertTagsAreEasyToTap()
    }

    @Test
    fun tagsOnInspirationScreen() = runComposeUiTest {
        setUp(Screen.Inspiration)
        assertTagsAreEasyToTap()
    }
}
