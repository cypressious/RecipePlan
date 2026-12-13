package de.rakhman.cooking.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.rakhman.cooking.navigation.NavigationRequest
import de.rakhman.cooking.navigation.Screen
import de.rakhman.cooking.navigation.Tab
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.states.RecipesState
import de.rakhman.cooking.states.SettingsState
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import java.util.*
import kotlin.random.Random
import kotlin.test.Test

/**
 * Screenshots of every screen of the whole app, including the top and bottom bars.
 *
 * Navigation uses semantics actions instead of touch input, which would leave pressed or hovered items in the
 * screenshots.
 */
class AppScreenshotTest {
    private val recipes = listOf(
        RecipeDto.create(1, "Spaghetti Carbonara", "https://example.com/carbonara", 5, setOf("Pasta", "Quick")),
        RecipeDto.create(2, "Chicken Curry", null, 2, setOf("Curry")),
        RecipeDto.create(3, "Mushroom Burger", "https://example.com/mushroom-burger", 8, setOf("Burger")),
        RecipeDto.create(4, "Lentil Soup", null, 0, setOf("Soup", "Vegetarian")),
        RecipeDto.create(5, "Greek Salad", "https://example.com/greek-salad", 1, setOf("Salad", "Vegetarian")),
        RecipeDto.create(6, "Lasagna", null, 3, setOf("Pasta", "Bake")),
        RecipeDto.create(7, "Pad Thai", "https://example.com/pad-thai", 0, setOf("Asia", "Quick")),
        RecipeDto.create(8, "Shakshuka", null, 4, setOf("Vegetarian")),
    )

    private fun ComposeUiTest.setUpApp(): States {
        // The UI strings are the English ones.
        Locale.setDefault(Locale.US)
        val states = States()
        states.setState(RecipesState, RecipesState.Success(recipes, plan = listOf(1, 2, 3), shop = listOf(4, 5)))
        states.setState(SettingsState, SettingsState("1AbCdEfGhIjKlMnOpQrStUvWxYz"))
        setContent {
            installEvas(Events(), states) {
                // A fixed size and density, so that the screenshots don't depend on the machine's display.
                CompositionLocalProvider(LocalDensity provides Density(1f), LocalRandom provides Random(0)) {
                    Box(Modifier.testTag("app").size(400.dp, 720.dp)) {
                        App()
                    }
                }
            }
        }
        return states
    }

    private fun ComposeUiTest.click(matcher: SemanticsMatcher) {
        onNode(matcher and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun ComposeUiTest.assertAppMatchesGolden(name: String) {
        onNodeWithTag("app").assertMatchesGolden("app-$name")
    }

    @Test
    fun plan() = runComposeUiTest {
        setUpApp()
        assertAppMatchesGolden("plan")
    }

    @Test
    fun shop() = runComposeUiTest {
        setUpApp()
        click(hasText("Shopping"))
        assertAppMatchesGolden("shop")
    }

    @Test
    fun recipes() = runComposeUiTest {
        setUpApp()
        click(hasText("Recipes"))
        assertAppMatchesGolden("recipes")
    }

    @Test
    fun add() = runComposeUiTest {
        setUpApp()
        click(hasContentDescription("Add Recipe"))
        assertAppMatchesGolden("add")
    }

    @Test
    fun edit() = runComposeUiTest {
        val states = setUpApp()
        states.setState(NavigationRequest, NavigationRequest(Screen.Add(Tab.Plan, editingRecipeId = 1)))
        assertAppMatchesGolden("edit")
    }

    @Test
    fun settings() = runComposeUiTest {
        setUpApp()
        click(hasContentDescription("Settings"))
        assertAppMatchesGolden("settings")
    }

    @Test
    fun inspiration() = runComposeUiTest {
        setUpApp()
        click(hasContentDescription("Inspiration"))
        assertAppMatchesGolden("inspiration")
    }
}
