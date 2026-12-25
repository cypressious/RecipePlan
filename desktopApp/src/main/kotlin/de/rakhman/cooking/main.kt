package de.rakhman.cooking

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import de.rakhman.cooking.backend.SheetsQuickstart
import de.rakhman.cooking.database.DriverFactory
import de.rakhman.cooking.events.ErrorEvent
import de.rakhman.cooking.photos.PhotoDownloader
import de.rakhman.cooking.photos.RecipePhotos
import de.rakhman.cooking.states.launchRecipesState
import de.rakhman.cooking.ui.App
import de.rakhman.cooking.ui.LocalRecipePhotos
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.collectEventsAsync
import io.sellmair.evas.compose.installEvas
import kotlinx.coroutines.*
import java.io.File
import java.util.*

fun main() {
    System.setProperty(DEBUG_PROPERTY_NAME, DEBUG_PROPERTY_VALUE_ON)
    Locale.setDefault(US)
    val events = Events()
    val states = States()

    val scope = CoroutineScope(Dispatchers.Main + events + states)
    val services = scope.async(Dispatchers.IO) { SheetsQuickstart.getGoogleServices() }
    scope.launch {
        val driver = DriverFactory().createDriver()
        val database = Database(driver)

        System.getenv("SHEET")?.let {
            database.settingsQueries.insert(it)
        }

        collectEventsAsync<ErrorEvent> {
            it.e.printStackTrace()
        }

        launchRecipesState(
            database = database,
            services = services,
            platformContext = PlatformContext
        )
    }

    val photos = RecipePhotos(
        directory = File(System.getProperty("java.io.tmpdir"), "recipeplan-photos"),
        download = PhotoDownloader(services)::download,
    )
    singleWindowApplication(
        state = WindowState(width = 400.dp, height = 700.dp, position = WindowPosition(1100.dp, 50.dp)),
        title = "Recipe Plan",
        alwaysOnTop = true,
    ) {
        installEvas(events, states) {
            CompositionLocalProvider(LocalRecipePhotos provides photos) {
                App()
            }
        }
    }
}
