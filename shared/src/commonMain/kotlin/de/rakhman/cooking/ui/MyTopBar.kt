package de.rakhman.cooking.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.*
import androidx.compose.ui.tooling.preview.Preview
import de.rakhman.cooking.navigation.LocalNavigator
import de.rakhman.cooking.navigation.Screen
import de.rakhman.cooking.navigation.rememberNavigator
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import org.jetbrains.compose.resources.stringResource
import recipeplan.shared.generated.resources.*

@Composable
@Preview
fun MyTopBarPreview() {
    installEvas(Events(), States()) {
        CompositionLocalProvider(LocalNavigator provides rememberNavigator()) {
            MyTopBar()
        }
    }
}

@Composable
fun MyTopBar() {
    val navigator = LocalNavigator.current
    val screen = navigator.currentScreen
    val isTabRoot = screen == navigator.currentTab.screen

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            titleContentColor = MaterialTheme.colorScheme.primary,
        ),
        title = { Text(stringResource(screen.title)) },
        navigationIcon = {
            if (!isTabRoot) {
                IconButton(onClick = navigator::onBackPressed) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(Res.string.back),
                    )
                }
            }
        },
        actions = {
            if (isTabRoot) {
                if (!LocalPullToRefreshSupported.current) {
                    IconButton(onClick = reload()) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(Res.string.reload),
                        )
                    }
                }

                IconButton(onClick = { navigator.navigate(Screen.Inspiration) }) {
                    Icon(
                        imageVector = CasinoIcon,
                        contentDescription = stringResource(Res.string.inspiration),
                    )
                }

                IconButton(onClick = { navigator.navigate(Screen.Settings) }) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(Res.string.settings),
                    )
                }
            }
        },
    )
}
