package de.rakhman.cooking

import android.content.Intent
import android.content.Intent.ACTION_SEND
import android.content.Intent.EXTRA_TEXT
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.coroutineScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import de.rakhman.cooking.backend.GoogleServices
import de.rakhman.cooking.backend.buildGoogleServices
import de.rakhman.cooking.database.DriverFactory
import de.rakhman.cooking.events.ErrorEvent
import de.rakhman.cooking.events.ReloadEvent
import de.rakhman.cooking.events.SignInEvent
import de.rakhman.cooking.navigation.requestAddSharedText
import de.rakhman.cooking.photos.PhotoDownloader
import de.rakhman.cooking.photos.RecipePhotos
import de.rakhman.cooking.states.SignInState
import de.rakhman.cooking.states.launchRecipesState
import de.rakhman.cooking.states.onSignInFailed
import de.rakhman.cooking.states.onSignedIn
import de.rakhman.cooking.ui.App
import de.rakhman.cooking.ui.LocalRecipePhotos
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.collectEventsAsync
import io.sellmair.evas.compose.installEvas
import io.sellmair.evas.emit
import kotlinx.coroutines.*
import java.io.File
import kotlin.time.Duration.Companion.seconds


class MainActivity : ComponentActivity() {
    val events = Events()
    val states = States()
    val servicesDeferred = CompletableDeferred<GoogleServices>()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val driver = DriverFactory(this).createDriver()
        val database = Database(driver)
        launchStateHandler(database)

        // Initialize the daily background reload worker
        WorkManagerInitializer.initialize(applicationContext)

        // Not part of the backup, as the photos can be downloaded again.
        val photos = RecipePhotos(File(noBackupFilesDir, "photos"), PhotoDownloader(servicesDeferred)::download)
        setContent {
            installEvas(events, states) {
                CompositionLocalProvider(LocalRecipePhotos provides photos) {
                    App()
                }
            }
        }

        intent
            ?.takeIf { it.action == ACTION_SEND }
            ?.getStringExtra(EXTRA_TEXT)?.let {
                states.requestAddSharedText(it)
                intent = null
            }
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == REQUEST_CODE_AUTHZ) {
            val authorizationResult = try {
                Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data)
            } catch (e: ApiException) {
                // Also thrown if the user cancels the prompt.
                Log.w("MainActivity", "Sign-in failed or was cancelled.", e)
                states.onSignInFailed(servicesDeferred)
                return
            }
            Log.d("MainActivity", "onActivityResult, completing servicesDeferred.")
            lifecycle.coroutineScope.launch { onSignedIn(authorizationResult) }
        }
    }

    private suspend fun signIn() {
        states.setState(SignInState, SignInState.NotRequired)
        when (val outcome = handleAuthz()) {
            is AuthzOutcome.Authorized -> {
                Log.d("MainActivity", "authZ successful, completing servicesDeferred.")
                onSignedIn(outcome.result)
            }

            // Continues in onActivityResult.
            AuthzOutcome.PromptShown -> Unit
            AuthzOutcome.ConsentRequired, AuthzOutcome.Failed -> states.onSignInFailed(servicesDeferred)
        }
    }

    private suspend fun onSignedIn(result: AuthorizationResult) {
        states.onSignedIn(buildGoogleServices(result.toCredentials()), servicesDeferred)
        setWidgetSignInRequired(false)
    }

    private fun launchStateHandler(database: Database) {
        lifecycle.coroutineScope.launch {
            launch { signIn() }

            withContext(Dispatchers.Main + events + states) {
                launchRecipesState(database, servicesDeferred, this@MainActivity)

                collectEventsAsync<SignInEvent> { signIn() }

                collectEventsAsync<ErrorEvent> {
                    Toast.makeText(this@MainActivity, it.e.toString(), Toast.LENGTH_LONG).show()
                    it.e.printStackTrace()
                }

                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    Log.d("MainActivity", "Started reload loop")
                    while (true) {
                        delay(30.seconds)
                        Log.d("MainActivity", "Reloading")
                        ReloadEvent.emit()
                    }
                }
            }
        }
    }
}
