package de.rakhman.cooking.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import java.util.*
import kotlin.test.Test
import kotlin.test.assertEquals

class InspirationScreenTest {
    private val titles = listOf("Pasta", "Pizza", "Curry", "Soup", "Salad")

    private fun ComposeUiTest.setUp() {
        // The UI strings below are the English ones.
        Locale.setDefault(Locale.US)
        val states = States()
        states.setState(
            RecipesState,
            RecipesState.Success(
                recipes = listOf(
                    RecipeDto.create(1, "Pasta", null, 0, setOf("Italian")),
                    RecipeDto.create(2, "Pizza", null, 0, setOf("Italian")),
                    RecipeDto.create(3, "Curry", null, 0, setOf("Indian")),
                    RecipeDto.create(4, "Soup", null, 0, emptySet()),
                    RecipeDto.create(5, "Salad", null, 0, emptySet()),
                ),
                plan = emptyList(),
                shop = emptyList(),
            )
        )
        setContent {
            installEvas(Events(), states) {
                MaterialTheme {
                    InspirationScreen(Modifier)
                }
            }
        }
    }

    private fun ComposeUiTest.shownTitles() =
        titles.filter { onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }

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
}

/** The suggested recipes show their tags too, but the tag selector of the Inspiration screen comes first. */
internal fun ComposeUiTest.tagInSelector(tag: String) = onAllNodesWithText(tag).onFirst()
