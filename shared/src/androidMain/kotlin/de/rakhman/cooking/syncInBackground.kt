package de.rakhman.cooking

import android.content.Context
import de.rakhman.cooking.backend.buildGoogleServices
import de.rakhman.cooking.database.DriverFactory
import de.rakhman.cooking.repositories.DatabaseRepository
import de.rakhman.cooking.repositories.SheetsRepository
import de.rakhman.cooking.states.RecipeContext
import de.rakhman.cooking.states.syncWithSheets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

context(context: Context)
suspend fun syncInBackground() {
    val authz = handleAuthz() as? AuthzOutcome.Authorized ?: return

    val driver = DriverFactory(context).createDriver()
    val database = Database(driver)

    val spreadSheetsId =
        database.settingsQueries.selectFirst().executeAsOneOrNull() ?: return

    withContext(Dispatchers.IO) {
        val recipeContext = RecipeContext(
            database = DatabaseRepository(database),
            sheets = SheetsRepository(buildGoogleServices(authz.result.toCredentials()).sheets, spreadSheetsId),
            platformContext = context
        )
        context(recipeContext) {
            syncWithSheets()
        }
    }
}