package de.rakhman.cooking.navigation

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import kotlin.test.Test
import kotlin.test.assertEquals

class NavigatorTest {
    private lateinit var navigator: Navigator

    private fun ComposeUiTest.setUp() {
        setContent {
            navigator = rememberNavigator()
            NavigatorDisplay(navigator) { screen ->
                when (screen) {
                    // Stands in for the search field of the recipes screen.
                    Screen.Recipes -> {
                        val filter = rememberSaveable(saver = TextFieldState.Saver) { TextFieldState() }
                        BasicTextField(filter, Modifier.testTag("filter"))
                    }

                    else -> Text(screen.toString())
                }
            }
        }
    }

    @Test
    fun savedStateOfTabSurvivesSwitchingTabs() = runComposeUiTest {
        setUp()
        runOnIdle { navigator.selectTab(Tab.Recipes) }
        onNodeWithTag("filter").performTextInput("pasta")

        runOnIdle { navigator.selectTab(Tab.Shop) }
        onNodeWithText("Shop").assertExists()
        onNodeWithTag("filter").assertDoesNotExist()

        runOnIdle { navigator.selectTab(Tab.Recipes) }
        onNodeWithTag("filter").assertTextEquals("pasta")
    }

    @Test
    fun savedStateOfTabSurvivesOpeningAnotherScreen() = runComposeUiTest {
        setUp()
        runOnIdle { navigator.selectTab(Tab.Recipes) }
        onNodeWithTag("filter").performTextInput("pasta")

        runOnIdle { navigator.navigate(Screen.Settings) }
        onNodeWithText("Settings").assertExists()

        runOnIdle { navigator.goBack() }
        onNodeWithTag("filter").assertTextEquals("pasta")
    }

    @Test
    fun backReturnsToPlanFromOtherTabRoot() = runComposeUiTest {
        setUp()
        runOnIdle { navigator.selectTab(Tab.Shop) }
        runOnIdle { navigator.navigate(Screen.Add(Tab.Shop)) }

        runOnIdle { navigator.goBack() }
        runOnIdle { assertEquals(Screen.Shop, navigator.currentScreen) }

        runOnIdle { navigator.goBack() }
        runOnIdle {
            assertEquals(Tab.Plan, navigator.currentTab)
            assertEquals(Screen.Plan, navigator.currentScreen)
        }
        onNodeWithText("Plan").assertExists()
    }

    @Test
    fun leavingTabReturnsItToItsRoot() = runComposeUiTest {
        setUp()
        runOnIdle { navigator.navigate(Screen.Add(Tab.Plan)) }
        runOnIdle { navigator.selectTab(Tab.Recipes) }

        runOnIdle { navigator.selectTab(Tab.Plan) }
        runOnIdle { assertEquals(Screen.Plan, navigator.currentScreen) }
        onNodeWithText("Plan").assertExists()
    }

    @Test
    fun backFromOtherTabRootDoesNotShowScreenLeftOpenOnPlan() = runComposeUiTest {
        setUp()
        runOnIdle { navigator.navigate(Screen.Add(Tab.Plan)) }
        runOnIdle { navigator.selectTab(Tab.Recipes) }

        runOnIdle { navigator.goBack() }
        runOnIdle {
            assertEquals(Tab.Plan, navigator.currentTab)
            assertEquals(Screen.Plan, navigator.currentScreen)
        }
    }

    @Test
    fun selectingCurrentTabReturnsToItsRoot() = runComposeUiTest {
        setUp()
        runOnIdle { navigator.navigate(Screen.Inspiration) }
        runOnIdle { navigator.selectTab(Tab.Plan) }
        runOnIdle { assertEquals(Screen.Plan, navigator.currentScreen) }
    }
}
