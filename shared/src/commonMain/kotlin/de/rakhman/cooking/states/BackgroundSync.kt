package de.rakhman.cooking.states

import com.google.api.services.sheets.v4.Sheets
import de.rakhman.cooking.Database
import de.rakhman.cooking.PlatformContext
import de.rakhman.cooking.repositories.DatabaseRepository
import de.rakhman.cooking.repositories.SheetsRepository
import java.io.IOException

sealed interface BackgroundAuthorization {
    class Authorized(val sheets: Sheets) : BackgroundAuthorization

    /** The user has to grant access in the app. Retrying doesn't help. */
    data object ConsentRequired : BackgroundAuthorization

    /** May be temporary, e.g. without a network connection. */
    data object Failed : BackgroundAuthorization
}

/**
 * Syncs without the app being open. Does nothing if no spreadsheet is set up.
 *
 * @param setSignInRequired called with whether the user has to sign in again, unless that can't be told now.
 * @throws IOException if the sync failed and should be retried.
 */
suspend fun syncInBackground(
    database: Database,
    platformContext: PlatformContext,
    authorize: suspend () -> BackgroundAuthorization,
    setSignInRequired: suspend (Boolean) -> Unit,
) {
    val repository = DatabaseRepository(database)
    val spreadSheetsId = repository.getSpreadSheetIdOrNull() ?: return

    when (val authorization = authorize()) {
        is BackgroundAuthorization.Authorized -> {
            setSignInRequired(false)
            context(RecipeContext(repository, SheetsRepository(authorization.sheets, spreadSheetsId), platformContext)) {
                syncWithSheets()
            }
        }

        BackgroundAuthorization.ConsentRequired -> setSignInRequired(true)
        BackgroundAuthorization.Failed -> throw IOException("Authorization failed")
    }
}
