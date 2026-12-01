package com.arturojorge.jarvis.google

import android.app.PendingIntent
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.io.IOException
import kotlinx.coroutines.tasks.await

sealed interface AuthResult {
    data class Token(val value: String) : AuthResult
    data class NeedsConsent(val intent: PendingIntent) : AuthResult
    data class Failed(val cause: Throwable) : AuthResult
}

/** consent es null cuando el fallo es un 401 y no hay intent de consentimiento a mano. */
class AuthRequiredException(val consent: PendingIntent?) : Exception()

class GoogleAuth(private val context: Context) {
    private val request = AuthorizationRequest.builder()
        .setRequestedScopes(
            listOf(
                Scope("https://www.googleapis.com/auth/calendar.events"),
                Scope("https://www.googleapis.com/auth/gmail.readonly"),
                Scope("https://www.googleapis.com/auth/tasks"),
            ),
        )
        .build()

    suspend fun token(): AuthResult = try {
        val r = Identity.getAuthorizationClient(context).authorize(request).await()
        val pending = r.pendingIntent
        val token = r.accessToken
        when {
            r.hasResolution() && pending != null -> AuthResult.NeedsConsent(pending)
            token != null -> AuthResult.Token(token)
            else -> AuthResult.Failed(IOException("Sin access token"))
        }
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        AuthResult.Failed(e)
    }
}
