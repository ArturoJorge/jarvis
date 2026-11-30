package com.arturojorge.jarvis.google

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class GoogleHttpException(val code: Int) : IOException("Google HTTP $code")
class GoogleAuthFailedException(cause: Throwable?) : IOException("Google auth failed", cause)

/** Llama a una API de Google con el token: 401 → AuthRequiredException(null), otro no-2xx → IOException. */
suspend fun GoogleAuth.call(http: OkHttpClient, req: Request.Builder, readBody: Boolean = true): String {
    val token = when (val r = token()) {
        is AuthResult.Token -> r.value
        is AuthResult.NeedsConsent -> throw AuthRequiredException(r.intent)
        is AuthResult.Failed -> throw GoogleAuthFailedException(r.cause)
    }
    return withContext(Dispatchers.IO) {
        http.newCall(req.header("Authorization", "Bearer $token").build()).execute().use { resp ->
            if (resp.code == 401) throw AuthRequiredException(null)
            if (!resp.isSuccessful) throw GoogleHttpException(resp.code)
            if (readBody) resp.body.string() else ""
        }
    }
}
