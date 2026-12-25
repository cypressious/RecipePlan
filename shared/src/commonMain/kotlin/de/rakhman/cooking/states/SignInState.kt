package de.rakhman.cooking.states

import io.sellmair.evas.State

/** Whether the user has to sign in again, e.g. because they cancelled Google's sign-in prompt. */
enum class SignInState : State {
    NotRequired, Required;

    companion object : State.Key<SignInState> {
        override val default: SignInState get() = NotRequired
    }
}
