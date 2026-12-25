package de.rakhman.cooking.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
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

class DiscardChangesTest {
    private val states = States()
    private val systemBack = DirectNavigationEventInput()
    private val dispatcherOwner = object : NavigationEventDispatcherOwner {
        override val navigationEventDispatcher = NavigationEventDispatcher().apply { addInput(systemBack) }
    }

    private fun string(resource: StringResource) = runBlocking { getString(resource) }

    private fun setRecipe(title: String) {
        val recipe = RecipeDto.create(1, title, null, 0, setOf("Sweet"))
        states.setState(RecipesState, RecipesState.Success(listOf(recipe), plan = emptyList(), shop = emptyList()))
    }

    private fun ComposeUiTest.setUp(screen: Screen) {
        setRecipe("Pancakes")
        states.setState(NavigationRequest, NavigationRequest(screen))
        setContent {
            installEvas(Events(), states) {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides dispatcherOwner) { App() }
            }
        }
        assertFormIsShown()
    }

    private fun ComposeUiTest.titleField() = onNode(hasSetTextAction() and hasText(string(Res.string.title)))
    private fun ComposeUiTest.dialog() = onNodeWithText(string(Res.string.confirm_discard_changes))
    private fun ComposeUiTest.assertFormIsShown() = titleField().assertExists()
    private fun ComposeUiTest.pressBackInTopBar() =
        onNodeWithContentDescription(string(Res.string.back)).performClick()

    private fun ComposeUiTest.pressSystemBack() {
        runOnIdle {
            systemBack.backStarted(NavigationEvent())
            systemBack.backCompleted()
        }
        waitForIdle()
    }

    private fun ComposeUiTest.assertFormWasLeft() {
        dialog().assertDoesNotExist()
        titleField().assertDoesNotExist()
    }

    @Test
    fun bottomBarIsHidden() = runComposeUiTest {
        setUp(Screen.Add(Tab.Plan, editingRecipeId = 1))
        onNodeWithText(string(Res.string.shop)).assertDoesNotExist()
    }

    @Test
    fun unchangedFormIsLeftWithoutAsking() = runComposeUiTest {
        setUp(Screen.Add(Tab.Plan))
        pressBackInTopBar()
        assertFormWasLeft()
    }

    @Test
    fun unchangedFormIsLeftWithSystemBackWithoutAsking() = runComposeUiTest {
        setUp(Screen.Add(Tab.Plan))
        pressSystemBack()
        assertFormWasLeft()
    }

    @Test
    fun changesFromSyncingAreNotUnsavedChanges() = runComposeUiTest {
        setUp(Screen.Add(Tab.Plan, editingRecipeId = 1))
        runOnIdle { setRecipe("Waffles") }
        pressBackInTopBar()
        assertFormWasLeft()
    }

    @Test
    fun keepEditingKeepsTheChanges() = runComposeUiTest {
        setUp(Screen.Add(Tab.Plan))
        titleField().performTextInput("Waffles")

        pressBackInTopBar()
        dialog().assertExists()
        onNodeWithText(string(Res.string.keep_editing)).performClick()

        dialog().assertDoesNotExist()
        onNode(hasSetTextAction() and hasText("Waffles")).assertExists()
    }

    @Test
    fun systemBackAsksAndDiscards() = runComposeUiTest {
        setUp(Screen.Add(Tab.Plan))
        titleField().performTextInput("Waffles")

        pressSystemBack()
        dialog().assertExists()
        assertFormIsShown()
        onNodeWithText(string(Res.string.discard)).performClick()

        assertFormWasLeft()
    }

    @Test
    fun changedTagsAreUnsavedChanges() = runComposeUiTest {
        setUp(Screen.Add(Tab.Plan, editingRecipeId = 1))
        onNodeWithText("Sweet").performClick()
        pressBackInTopBar()
        dialog().assertExists()
    }

    @Test
    fun savingDoesNotAsk() = runComposeUiTest {
        setUp(Screen.Add(Tab.Plan))
        titleField().performTextInput("Waffles")
        onNode(hasText(string(Res.string.add)) and hasClickAction()).performClick()
        waitForIdle()
        assertFormWasLeft()
    }
}
