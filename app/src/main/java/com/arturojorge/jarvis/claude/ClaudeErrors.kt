package com.arturojorge.jarvis.claude

import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.arturojorge.jarvis.google.GoogleAuthFailedException
import com.arturojorge.jarvis.google.GoogleHttpException
import java.io.IOException
import kotlinx.coroutines.CancellationException

class MissingApiKeyException : Exception()
class ClaudeRefusalException : Exception()
class MailSummaryIncompleteException : Exception()

/** Para `catch (e: Throwable)`: relanza lo que nunca se debe tragar (cancelación, OOM...). */
fun Throwable.rethrowFatal() {
    if (this is CancellationException || this is VirtualMachineError) throw this
}

fun userMessageFor(e: Throwable, fallback: String = "Algo salió mal hablando con Claude."): String = when {
    e is MissingApiKeyException -> "Falta tu clave de Claude. Agrégala en Ajustes."
    e is ClaudeRefusalException -> "Claude no pudo responder a eso."
    e is MailSummaryIncompleteException -> "El resumen quedó incompleto. Toca Actualizar para reintentar."
    e is GoogleAuthFailedException -> "No se pudo autorizar con Google. Revisa la configuración en Ajustes (Conectar Google)."
    e is AnthropicServiceException && e.statusCode() == 401 -> "Tu clave de Claude no es válida. Revísala en Ajustes."
    // La API responde 400 invalid_request_error; solo el mensaje distingue la falta de crédito.
    e.message?.contains("credit balance is too low") == true -> "Tu cuenta de Claude no tiene crédito. Cárgalo en console.anthropic.com."
    e is AnthropicServiceException && e.statusCode() in setOf(429, 529) -> "Claude está saturado. Intenta en un momento."
    e is GoogleHttpException ->
        "Google respondió con un error (${e.code}). Revisa que Calendar y Gmail API estén habilitadas en tu proyecto de Google Cloud."
    e is IOException || e is AnthropicIoException -> "Sin conexión. Revisa tu internet."
    else -> fallback
}
