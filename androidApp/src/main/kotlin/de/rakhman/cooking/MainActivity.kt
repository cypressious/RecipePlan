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
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.coroutineScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.gms.auth.api.identity.Identity
import de.rakhman.cooking.backend.GoogleServices
import de.rakhman.cooking.backend.buildGoogleServices
import de.rakhman.cooking.database.DriverFactory
import de.rakhman.cooking.events.ErrorEvent
import de.rakhman.cooking.events.ReloadEvent
import de.rakhman.cooking.states.ScreenState
import de.rakhman.cooking.states.launchRecipesState
import de.rakhman.cooking.ui.App
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.collectEventsAsync
import io.sellmair.evas.compose.installEvas
import io.sellmair.evas.emit
import kotlinx.coroutines.*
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

        setContent {
            installEvas(events, states) {
                App()
            }
        }

        intent
            ?.takeIf { it.action == ACTION_SEND }
            ?.getStringExtra(EXTRA_TEXT)?.let {
                states.setState(ScreenState, ScreenState.Add(Recipes, initialData = it))
                intent = null
            }
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == REQUEST_CODE_AUTHZ) {
            val authorizationResult = Identity
                .getAuthorizationClient(this)
                .getAuthorizationResultFromIntent(data)
            Log.d("MainActivity", "onActivityResult, completing servicesDeferred.")
            servicesDeferred.complete(buildGoogleServices(authorizationResult.toCredentials()))
        }
    }

    private fun launchStateHandler(database: Database) {
        lifecycle.coroutineScope.launch {
            launch {
                val authorizationResult = handleAuthz().await() ?: return@launch
                Log.d("MainActivity", "authZ successful, completing servicesDeferred.")
                servicesDeferred.complete(buildGoogleServices(authorizationResult.toCredentials()))
            }

            withContext(Dispatchers.Main + events + states) {
                launchRecipesState(database, servicesDeferred, this@MainActivity)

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

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
