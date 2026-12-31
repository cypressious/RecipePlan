package de.rakhman.cooking

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.*
import androidx.datastore.core.DataStore
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.*
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.cash.sqldelight.coroutines.asFlow
import de.rakhman.cooking.database.DriverFactory
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.io.File

class MyAppWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MyAppWidget()
}

private class WidgetState(val recipes: List<Recipe>, val signInRequired: Boolean)

class MyAppWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*>
        get() = object : GlanceStateDefinition<WidgetState> {
            override suspend fun getDataStore(context: Context, fileKey: String): DataStore<WidgetState> {
                val driver = DriverFactory(context).createDriver()
                val database = Database(driver)

                return object : DataStore<WidgetState> {
                    override val data: Flow<WidgetState>
                        get() = database.recipesQueries.selectAll().asFlow()
                            .combine(database.planQueries.selectAll().asFlow()) { recipeQuery, planQuery ->
                                val allRecipes = recipeQuery.executeAsList().associateBy { it.id }
                                WidgetState(
                                    recipes = planQuery.executeAsList().mapNotNull { allRecipes[it] },
                                    signInRequired = context.isWidgetSignInRequired,
                                )
                            }

                    override suspend fun updateData(transform: suspend (WidgetState) -> WidgetState): WidgetState {
                        throw NotImplementedError()
                    }
                }
            }

            override fun getLocation(context: Context, fileKey: String): File {
                throw NotImplementedError()
            }
        }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            GlanceTheme {
                WidgetLayout(currentState())
            }
        }
    }

    /** Starting the app also shows Google's sign-in prompt if needed. */
    @Composable
    private fun openApp() =
        actionStartActivity(ComponentName(LocalContext.current.packageName, "de.rakhman.cooking.MainActivity"))

    @Composable
    private fun WidgetLayout(state: WidgetState) {
        val recipes = state.recipes
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
        ) {
            Row(
                modifier = GlanceModifier
                    .background(GlanceTheme.colors.primaryContainer)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .clickable(openApp())
            ) {
                Text(
                    text = LocalContext.current.getString(R.string.app_name),
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(fontSize = 16.sp, color = GlanceTheme.colors.primary)
                )
                Button(
                    text = LocalContext.current.getString(R.string.reload),
                    onClick = actionRunCallback<RefreshAction>()
                )
            }

            if (state.signInRequired) {
                Text(
                    text = LocalContext.current.getString(R.string.sign_in_again),
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(GlanceTheme.colors.errorContainer)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clickable(openApp()),
                    style = TextStyle(color = GlanceTheme.colors.onErrorContainer)
                )
            }

            if (recipes.isEmpty()) {
                Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Center) {
                    Text(text = LocalContext.current.getString(R.string.no_items), style = TextStyle(fontSize = 20.sp, color = GlanceTheme.colors.onBackground))
                }
                return@Column
            }

            LazyColumn {
                items(
                    count = recipes.size,
                    itemId = { recipes[it].id }
                ) { i ->
                    val (title, url) = recipes[i]
                    var modifier: GlanceModifier = GlanceModifier
                    if (url != null) {
                        modifier = modifier.clickable(actionStartActivity(intent = url.toUrlIntent()))
                    }
                    Row(modifier = modifier) {
                        Column(
                            modifier = GlanceModifier.fillMaxWidth().padding(16.dp, 6.dp),
                        ) {
                            Text(
                                text = title,
                                modifier = GlanceModifier.padding(bottom = 6.dp),
                                style = TextStyle(fontSize = 16.sp, color = GlanceTheme.colors.onBackground)
                            )
                            if (url != null) {
                                Text(
                                    text = siteName(url),
                                    maxLines = 1,
                                    style = TextStyle(color = GlanceTheme.colors.secondary)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context(context) {
            coroutineScope {
                syncInBackground()
            }
        }
    }
}
