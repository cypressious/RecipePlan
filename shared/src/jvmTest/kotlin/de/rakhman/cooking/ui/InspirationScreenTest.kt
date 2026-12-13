package de.rakhman.cooking.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import java.util.*
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class InspirationScreenTest {
    private val titles = listOf("Pasta", "Pizza", "Curry", "Soup", "Salad")

    private fun ComposeUiTest.setUp(
        recipes: List<RecipeDto> = listOf(
            RecipeDto.create(1, "Pasta", null, 0, setOf("Italian")),
            RecipeDto.create(2, "Pizza", null, 0, setOf("Italian")),
            RecipeDto.create(3, "Curry", null, 0, setOf("Indian")),
            RecipeDto.create(4, "Soup", null, 0, emptySet()),
            RecipeDto.create(5, "Salad", null, 0, emptySet()),
        ),
        content: @Composable () -> Unit = { InspirationScreen(Modifier) },
    ) {
        // The UI strings below are the English ones.
        Locale.setDefault(Locale.US)
        val states = States()
        states.setState(RecipesState, RecipesState.Success(recipes, plan = emptyList(), shop = emptyList()))
        setContent {
            installEvas(Events(), states) {
                MaterialTheme {
                    content()
                }
            }
        }
    }

    private fun ComposeUiTest.shownTitles() =
        titles.filter { onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }

    // The suggested recipes show their tags too, but the tag selector comes first.
    private fun ComposeUiTest.tagInSelector(tag: String) = onAllNodesWithText(tag).onFirst()

    @Test
    fun selectingTagOnlySuggestsRecipesWithIt() = runComposeUiTest {
        setUp()
        assertEquals(3, shownTitles().size)

        tagInSelector("Indian").performClick()
        // Fewer recipes than a full set have the tag, but they are still suggested.
        assertEquals(listOf("Curry"), shownTitles())

        tagInSelector("Italian").performClick()
        assertEquals(setOf("Pasta", "Pizza"), shownTitles().toSet())
    }

    @Test
    fun tappingSelectedTagDeselectsIt() = runComposeUiTest {
        setUp()
        tagInSelector("Indian").performClick()
        assertEquals(listOf("Curry"), shownTitles())

        tagInSelector("Indian").performClick()
        assertEquals(3, shownTitles().size)
    }

    @Test
    fun nextShowsTheRemainingRecipes() = runComposeUiTest {
        setUp()
        val first = shownTitles()

        onNodeWithContentDescription("Next").performClick()
        val second = shownTitles()
        assertEquals(2, second.size)
        assertEquals(titles.toSet(), (first + second).toSet())
    }

    @Test
    fun scrolledSuggestionsWithSelectedTag() = runComposeUiTest {
        val tags = listOf("Asia", "Bake", "Bowls", "Burger", "Curry", "Soup", "Stew")
        val recipes = tags.mapIndexed { i, tag -> RecipeDto.create(i + 1L, "$tag recipe", null, 0, setOf(tag)) } +
                listOf(
                    RecipeDto.create(11, "Mushroom Burger", "https://example.com/mushroom-burger", 0, setOf("Burger")),
                    RecipeDto.create(12, "Bean Burger", null, 8, setOf("Burger")),
                )
        setUp(recipes) {
            // A fixed size and density, so that the screenshot doesn't depend on the machine's display.
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalRandom provides Random(0)) {
                Box(Modifier.testTag("screen").size(400.dp, 480.dp).background(MaterialTheme.colorScheme.background)) {
                    InspirationScreen(Modifier)
                }
            }
        }

        // Semantics actions instead of touch input, which would leave pressed or hovered items in the screenshot.
        tagInSelector("Burger").performSemanticsAction(SemanticsActions.OnClick)
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy -> val _ = scrollBy(0f, 150f) }

        onNodeWithTag("screen").assertMatchesGolden("inspiration-scrolled-with-selected-tag")
    }
}
