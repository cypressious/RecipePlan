package de.rakhman.cooking

import android.content.Context
import de.rakhman.cooking.backend.buildGoogleServices
import de.rakhman.cooking.database.DriverFactory
import de.rakhman.cooking.states.BackgroundAuthorization
import de.rakhman.cooking.states.syncInBackground
import java.io.IOException

/**
 * If the user has to sign in again, the widget tells them.
 *
 * @throws IOException if the sync failed and should be retried.
 */
context(context: Context)
suspend fun syncInBackground() = syncInBackground(
    database = Database(DriverFactory(context).createDriver()),
    platformContext = context,
    authorize = {
        when (val outcome = handleAuthz()) {
            is AuthzOutcome.Authorized ->
                BackgroundAuthorization.Authorized(buildGoogleServices(outcome.result.toCredentials()).sheets)

            // The prompt is only shown if the context is an activity.
            AuthzOutcome.ConsentRequired, AuthzOutcome.PromptShown -> BackgroundAuthorization.ConsentRequired
            AuthzOutcome.Failed -> BackgroundAuthorization.Failed
        }
    },
    setSignInRequired = { setWidgetSignInRequired(it) },
)
