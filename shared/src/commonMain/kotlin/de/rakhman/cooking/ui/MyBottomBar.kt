package de.rakhman.cooking.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import de.rakhman.cooking.events.ChangeScreenEvent
import de.rakhman.cooking.navigation.LocalNavigator
import de.rakhman.cooking.navigation.Tab
import io.sellmair.evas.compose.EvasLaunching
import io.sellmair.evas.emit
import org.jetbrains.compose.resources.stringResource

private val Tab.icon
    get() = when (this) {
        Plan -> Icons.Default.DateRange
        Shop -> Icons.Default.ShoppingCart
        Tab.Recipes -> Icons.AutoMirrored.Filled.List
    }

@Composable
fun MyBottomBar() {
    BottomAppBar {
        NavigationBar(
            modifier = Modifier
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + Bottom)
                )
                .height(70.dp),
        ) {
            val navigator = LocalNavigator.current
            for (tab in Tab.entries) {
                NavigationBarItem(
                    selected = navigator.currentTab == tab,
                    onClick = EvasLaunching { ChangeScreenEvent(tab).emit(); navigator.selectTab(tab) },
                    icon = {
                        Icon(
                            imageVector = tab.icon,
                            modifier = Modifier.size(32.dp),
                            contentDescription = null
                        )
                    },
                    label = { Text(stringResource(tab.screen.title)) }
                )
            }
        }
    }
}
