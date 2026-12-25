package de.rakhman.cooking.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import de.rakhman.cooking.events.AddEvent
import de.rakhman.cooking.events.UpdateEvent
import de.rakhman.cooking.navigation.NavigationRequest
import de.rakhman.cooking.navigation.Screen
import de.rakhman.cooking.navigation.Tab
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import io.sellmair.evas.Event
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import recipeplan.shared.generated.resources.*
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals

class AddScreenTagsTest {
    private val submitted = CopyOnWriteArrayList<Event>()

    private fun string(resource: StringResource) = runBlocking { getString(resource) }

    private fun ComposeUiTest.setUp(screen: Screen = Screen.Add(Tab.Recipes)) {
        val states = States()
        val recipe = RecipeDto.create(1, "Pancakes", null, 0, setOf("Sweet"))
        states.setState(RecipesState, RecipesState.Success(listOf(recipe), plan = emptyList(), shop = emptyList()))
        states.setState(NavigationRequest, NavigationRequest(screen))
        setContent {
            installEvas(Events(), states) {
                CollectEvents<AddEvent> { submitted += it }
                CollectEvents<UpdateEvent> { submitted += it }
                App()
            }
        }
    }

    private fun ComposeUiTest.titleField() = onNode(hasSetTextAction() and hasText(string(Res.string.title)))

    private fun ComposeUiTest.tagField() = onNode(
        hasSetTextAction() and !hasText(string(Res.string.title)) and !hasText(string(Res.string.url))
    )

    /** Enters the characters one by one, like a keyboard. */
    private fun ComposeUiTest.typeTag(text: String) {
        for (char in text) tagField().performTextInput(char.toString())
    }

    private fun ComposeUiTest.submit(button: StringResource) {
        onNode(hasText(string(button)) and hasClickAction()).performClick()
        waitUntil { submitted.isNotEmpty() }
    }

    private fun ComposeUiTest.submittedTagsOfNewRecipe(): Set<String> {
        titleField().performTextInput("Waffles")
        submit(Res.string.add)
        return (submitted.single() as AddEvent).tags
    }

    @Test
    fun blankTagsAreIgnored() = runComposeUiTest {
        setUp()
        tagField().performImeAction()
        typeTag("  ")
        tagField().performImeAction()

        assertEquals(emptySet(), submittedTagsOfNewRecipe())
    }

    @Test
    fun tagsCanContainSpaces() = runComposeUiTest {
        setUp()
        typeTag(" Low carb ")
        tagField().performImeAction()

        onNodeWithText("Low carb").assertExists()
        assertEquals(setOf("Low carb"), submittedTagsOfNewRecipe())
    }

    @Test
    fun tagsCannotContainTheSeparator() = runComposeUiTest {
        setUp()
        typeTag("a;b")
        tagField().performImeAction()

        assertEquals(setOf("ab"), submittedTagsOfNewRecipe())
    }

    @Test
    fun unconfirmedTagIsAddedToNewRecipe() = runComposeUiTest {
        setUp()
        typeTag("Quick ")

        assertEquals(setOf("Quick"), submittedTagsOfNewRecipe())
    }

    @Test
    fun unconfirmedTagIsAddedToEditedRecipe() = runComposeUiTest {
        setUp(Screen.Add(Tab.Recipes, editingRecipeId = 1))
        typeTag("Quick")
        submit(Res.string.update)

        assertEquals(setOf("Sweet", "Quick"), (submitted.single() as UpdateEvent).tags)
    }
}
