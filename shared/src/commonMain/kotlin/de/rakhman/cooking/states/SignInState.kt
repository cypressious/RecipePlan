package de.rakhman.cooking.states

import de.rakhman.cooking.backend.GoogleServices
import io.sellmair.evas.State
import io.sellmair.evas.States
import kotlinx.coroutines.CompletableDeferred

/** Whether the user has to sign in again, e.g. because they cancelled Google's sign-in prompt. */
enum class SignInState : State {
    NotRequired, Required;

    companion object : State.Key<SignInState> {
        override val default: SignInState get() = NotRequired
    }
}

fun States.onSignedIn(services: GoogleServices, servicesDeferred: CompletableDeferred<GoogleServices>) {
    servicesDeferred.complete(services)
    setState(SignInState, NotRequired)
}

fun States.onSignInFailed(servicesDeferred: CompletableDeferred<GoogleServices>) {
    // Google's prompt can be shown twice, e.g. after a double tap. Cancelling the second one doesn't sign the user out.
    if (!servicesDeferred.isCompleted) setState(SignInState, Required)
}
