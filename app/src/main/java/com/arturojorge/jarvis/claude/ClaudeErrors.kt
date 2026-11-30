package com.arturojorge.jarvis.claude

import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.arturojorge.jarvis.google.GoogleHttpException
import java.io.IOException

class MissingApiKeyException : Exception()
class ClaudeRefusalException : Exception()

fun userMessageFor(e: Throwable): String = when {
    e is MissingApiKeyException -> "Falta tu clave de Claude. Agrégala en Ajustes."
    e is ClaudeRefusalException -> "Claude no pudo responder a eso."
    e is AnthropicServiceException && e.statusCode() == 401 -> "Tu clave de Claude no es válida. Revísala en Ajustes."
    // La API responde 400 invalid_request_error; solo el mensaje distingue la falta de crédito.
    e.message?.contains("credit balance is too low") == true -> "Tu cuenta de Claude no tiene crédito. Cárgalo en console.anthropic.com."
    e is AnthropicServiceException && e.statusCode() in setOf(429, 529) -> "Claude está saturado. Intenta en un momento."
    e is GoogleHttpException ->
        "Google respondió con un error (${e.code}). Revisa que Calendar y Gmail API estén habilitadas en tu proyecto de Google Cloud."
    e is IOException || e is AnthropicIoException -> "Sin conexión. Revisa tu internet."
    else -> "Algo salió mal hablando con Claude."
}
