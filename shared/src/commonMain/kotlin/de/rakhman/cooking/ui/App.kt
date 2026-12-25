package de.rakhman.cooking.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.tooling.preview.Preview
import de.rakhman.cooking.events.DeleteEvent
import de.rakhman.cooking.events.DeleteRequestEvent
import de.rakhman.cooking.events.NotificationEvent
import de.rakhman.cooking.getColorScheme
import de.rakhman.cooking.states.RecipeDto
import de.rakhman.cooking.navigation.LocalNavigator
import de.rakhman.cooking.navigation.NavigationRequest
import de.rakhman.cooking.navigation.NavigatorDisplay
import de.rakhman.cooking.navigation.Screen
import de.rakhman.cooking.navigation.rememberNavigator
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.EvasLaunching
import io.sellmair.evas.compose.composeValue
import io.sellmair.evas.compose.installEvas
import io.sellmair.evas.compose.rememberEvasCoroutineScope
import io.sellmair.evas.compose.statesOrThrow
import io.sellmair.evas.emitAsync
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import recipeplan.shared.generated.resources.*

@Composable
@Preview
fun AppPreview() {
    installEvas(Events(), States()) {
        App()
    }
}

@Composable
fun App() {
    MaterialTheme(getColorScheme()) {
        val navigator = rememberNavigator()
        val currentScreen = navigator.currentScreen

        val states = statesOrThrow()
        val navigationRequest = NavigationRequest.composeValue()
        LaunchedEffect(navigationRequest) {
            if (navigationRequest != null) {
                navigator.navigate(navigationRequest.screen)
                states.setState(NavigationRequest, null)
            }
        }

        val snackbarHostState = remember { SnackbarHostState() }
        var recipeToBeDeleted by remember { mutableStateOf<RecipeDto?>(null) }

        val scope = rememberEvasCoroutineScope()
        var snackbarJob by remember { mutableStateOf<Job?>(null) }
        CollectEvents<NotificationEvent> { event ->
            // Replaces the current message, so that the undo button always belongs to the latest change.
            snackbarJob?.cancel()
            snackbarJob = scope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = event.message,
                    actionLabel = event.undoEvent?.let { getString(Res.string.undo) },
                    duration = if (event.undoEvent != null) SnackbarDuration.Long else SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) event.undoEvent?.emitAsync()
            }
        }
        CollectEvents<DeleteRequestEvent> {
            recipeToBeDeleted = it.recipe
        }

        recipeToBeDeleted?.let {
            AlertDialog(
                onDismissRequest = { recipeToBeDeleted = null },
                text = { Text(stringResource(Res.string.confirm_delete_recipe, it.title)) },
                confirmButton = {
                    TextButton(
                        onClick = EvasLaunching {
                            NotificationEvent(getString(Res.string.recipe_deleted, it.title)).emitAsync()
                            DeleteEvent(it.id).emitAsync()
                            recipeToBeDeleted = null
                        }
                    ) {
                        Text(stringResource(Res.string.delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { recipeToBeDeleted = null }) {
                        Text(stringResource(Res.string.cancel))
                    }
                }
            )
        }

        CompositionLocalProvider(LocalNavigator provides navigator) {
            val isTabRoot = currentScreen == navigator.currentTab.screen
            Scaffold(
                topBar = {
                    Column {
                        MyTopBar()
                        SignInBanner()
                        if (isTabRoot) SyncProgressBar()
                    }
                },
                bottomBar = { if (currentScreen.hasBottomBar) MyBottomBar() },
                floatingActionButton = {
                    AnimatedVisibility(
                        visible = isTabRoot,
                        enter = scaleIn(),
                        exit = ExitTransition.None,
                    ) {
                        // AnimatedVisibility keeps its content for one more frame, even without an exit animation. The
                        // bottom bar may already be gone in that frame, so the button would jump down.
                        if (isTabRoot) {
                            FloatingActionButton(onClick = { navigator.navigate(Screen.Add(navigator.currentTab)) }) {
                                Icon(Icons.Default.Add, contentDescription = stringResource(Res.string.add_recipe))
                            }
                        }
                    }
                },
                snackbarHost = { SwipeableSnackbarHost(hostState = snackbarHostState) },
                modifier = Modifier.imePadding()
            ) { innerPadding ->
                val paddings = remember(innerPadding) {
                    ScreenPaddings(innerPadding, isBottomBarShown = { navigator.currentScreen.hasBottomBar })
                }
                NavigatorDisplay(navigator) { screen ->
                    val modifier = Modifier.padding(paddings.forScreen(screen.hasBottomBar))
                    when (screen) {
                        Plan -> PlanScreen(modifier, false)
                        Shop -> PlanScreen(modifier, true)
                        Screen.Recipes -> RecipesScreen(modifier)
                        is Add -> AddScreen(modifier, screen.target, screen.editingRecipeId, screen.initialData)
                        Settings -> SettingsScreen(modifier)
                        Inspiration -> InspirationScreen(modifier)
                    }
                }
            }
        }
    }
}

private val Screen.hasBottomBar get() = this != Screen.Settings && this !is Screen.Add

@Composable
fun SwipeableSnackbarHost(hostState: SnackbarHostState) {
    SnackbarHost(hostState = hostState) { data ->
        SwipeToDismissBox(
            state = rememberSwipeToDismissBoxState(),
            backgroundContent = {},
            content = { Snackbar(snackbarData = data) },
            onDismiss = { data.dismiss() }
        )
    }
}

