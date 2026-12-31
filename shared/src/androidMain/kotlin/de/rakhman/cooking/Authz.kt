package de.rakhman.cooking

import android.app.Activity
import android.content.Context
import android.content.IntentSender.SendIntentException
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import com.google.auth.http.HttpCredentialsAdapter
import com.google.auth.oauth2.AccessToken
import com.google.auth.oauth2.OAuth2CredentialsWithRefresh
import de.rakhman.cooking.backend.GOOGLE_SCOPES
import kotlinx.coroutines.CompletableDeferred
import java.util.*

const val REQUEST_CODE_AUTHZ = 12
const val TAG = "AUTHZ"

sealed interface AuthzOutcome {
    class Authorized(val result: AuthorizationResult) : AuthzOutcome

    /** Google's prompt is shown. Its result is delivered to the activity with [REQUEST_CODE_AUTHZ]. */
    data object PromptShown : AuthzOutcome

    /** The user has to grant access, but Google's prompt can only be shown by an activity. Retrying doesn't help. */
    data object ConsentRequired : AuthzOutcome

    /** May be temporary, e.g. without a network connection. */
    data object Failed : AuthzOutcome
}

/** Only shows Google's prompt if [context] is an [Activity]. */
context(context: Context)
suspend fun handleAuthz(): AuthzOutcome {
    val deferred = CompletableDeferred<AuthzOutcome>()
    Identity.getAuthorizationClient(context)
        .authorize(getAuthzRequest())
        .addOnSuccessListener { authorizationResult ->
            deferred.complete(
                if (authorizationResult.hasResolution()) {
                    // Access needs to be granted by the user
                    showPrompt(authorizationResult)
                } else {
                    AuthzOutcome.Authorized(authorizationResult)
                }
            )
        }
        .addOnFailureListener { e ->
            Log.e(TAG, "Failed to authorize", e)
            deferred.complete(AuthzOutcome.Failed)
        }

    return deferred.await()
}

context(context: Context)
private fun showPrompt(authorizationResult: AuthorizationResult): AuthzOutcome {
    val pendingIntent = authorizationResult.pendingIntent
    if (context !is Activity) return AuthzOutcome.ConsentRequired
    if (pendingIntent == null) return AuthzOutcome.Failed
    return try {
        context.startIntentSenderForResult(pendingIntent.intentSender, REQUEST_CODE_AUTHZ, null, 0, 0, 0, null)
        AuthzOutcome.PromptShown
    } catch (e: SendIntentException) {
        Log.e(TAG, "Couldn't start Authorization UI", e)
        AuthzOutcome.Failed
    }
}

context(context: Context)
fun AuthorizationResult.toCredentials(): HttpCredentialsAdapter {
    val credentials = OAuth2CredentialsWithRefresh
        .newBuilder()
        .setAccessToken(toAccessToken())
        .setRefreshHandler {
            Log.d("Authz", "Refreshing token")
            val task = Identity.getAuthorizationClient(context).authorize(getAuthzRequest())
            val result = Tasks.await(task)
            result.toAccessToken()
        }
        .build()
    return HttpCredentialsAdapter(credentials)
}

private fun AuthorizationResult.toAccessToken(): AccessToken {
    return AccessToken.newBuilder()
        .setTokenValue(accessToken)
        .setExpirationTime(Date(System.currentTimeMillis() + 1000 * 60 * 60))
        .build()
}

private fun getAuthzRequest(): AuthorizationRequest {
    val requestedScopes = GOOGLE_SCOPES.map(::Scope)
    return AuthorizationRequest.builder().setRequestedScopes(requestedScopes).build()
}
