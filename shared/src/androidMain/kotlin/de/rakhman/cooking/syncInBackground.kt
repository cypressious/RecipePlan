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
import java.io.IOException

/**
 * If the user has to sign in again, the widget tells them.
 *
 * @throws IOException if the sync failed and should be retried.
 */
context(context: Context)
suspend fun syncInBackground() {
    val driver = DriverFactory(context).createDriver()
    val database = Database(driver)

    val spreadSheetsId =
        database.settingsQueries.selectFirst().executeAsOneOrNull() ?: return

    val authz = when (val outcome = handleAuthz()) {
        is AuthzOutcome.Authorized -> outcome
        AuthzOutcome.ConsentRequired -> {
            setWidgetSignInRequired(true)
            return
        }

        AuthzOutcome.PromptShown -> return
        AuthzOutcome.Failed -> throw IOException("Authorization failed")
    }
    setWidgetSignInRequired(false)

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