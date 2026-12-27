package de.rakhman.cooking.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.*
import de.rakhman.cooking.backend.GoogleServices
import de.rakhman.cooking.backend.buildGoogleServices
import de.rakhman.cooking.events.SignInEvent
import de.rakhman.cooking.navigation.NavigationRequest
import de.rakhman.cooking.navigation.Screen
import de.rakhman.cooking.states.SignInState
import de.rakhman.cooking.states.onSignInFailed
import de.rakhman.cooking.states.onSignedIn
import io.sellmair.evas.Events
import io.sellmair.evas.States
import io.sellmair.evas.compose.installEvas
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import recipeplan.shared.generated.resources.*
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test

class SignInBannerTest {
    private val states = States()
    private val signInRequests = AtomicInteger()

    private fun string(resource: StringResource) = runBlocking { getString(resource) }

    private fun ComposeUiTest.setUp() {
        setContent {
            installEvas(Events(), states) {
                CollectEvents<SignInEvent> { signInRequests.incrementAndGet() }
                App()
            }
        }
    }

    @Test
    fun isHiddenByDefault() = runComposeUiTest {
        setUp()
        onNodeWithText(string(Res.string.sign_in)).assertDoesNotExist()
    }

    @Test
    fun requestsSignInAfterLeavingSettings() = runComposeUiTest {
        states.setState(SignInState, SignInState.Required)
        states.setState(NavigationRequest, NavigationRequest(Screen.Settings))
        setUp()
        onNodeWithText(string(Res.string.sign_in)).assertIsDisplayed()

        onNodeWithContentDescription(string(Res.string.back)).performClick()
        onNodeWithText(string(Res.string.sign_in)).performClick()

        waitUntil { signInRequests.get() == 1 }
    }

    @Test
    fun disappearsAfterSigningIn() = runComposeUiTest {
        val servicesDeferred = CompletableDeferred<GoogleServices>()
        states.onSignInFailed(servicesDeferred)
        setUp()
        onNodeWithText(string(Res.string.sign_in)).assertIsDisplayed()

        states.onSignedIn(buildGoogleServices {}, servicesDeferred)
        waitForIdle()
        onNodeWithText(string(Res.string.sign_in)).assertDoesNotExist()

        // A second prompt was cancelled.
        states.onSignInFailed(servicesDeferred)
        waitForIdle()
        onNodeWithText(string(Res.string.sign_in)).assertDoesNotExist()
    }
}
