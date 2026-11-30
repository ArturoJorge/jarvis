package com.arturojorge.jarvis.claude

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class ClaudeErrorsTest {
    @Test fun io_exception_is_no_connection() {
        assertEquals("Sin conexión. Revisa tu internet.", userMessageFor(IOException()))
    }

    @Test fun google_http_error_is_not_no_connection() {
        assertEquals(
            "Google respondió con un error (403). Revisa que Calendar y Gmail API estén habilitadas en tu proyecto de Google Cloud.",
            userMessageFor(com.arturojorge.jarvis.google.GoogleHttpException(403)),
        )
    }

    @Test fun google_auth_failure_points_to_settings() {
        assertEquals(
            "No se pudo autorizar con Google. Revisa la configuración en Ajustes (Conectar Google).",
            userMessageFor(com.arturojorge.jarvis.google.GoogleAuthFailedException(null)),
        )
    }

    @Test fun incomplete_summary_has_specific_message() {
        assertEquals("El resumen quedó incompleto. Toca Actualizar para reintentar.", userMessageFor(MailSummaryIncompleteException()))
    }

    @Test fun unknown_error_uses_fallback() {
        assertEquals("Algo salió mal hablando con Claude.", userMessageFor(IllegalStateException()))
        assertEquals("neutral", userMessageFor(IllegalStateException(), "neutral"))
    }

    @Test fun rethrowFatal_rethrows_cancellation_and_vm_errors_only() {
        org.junit.Assert.assertThrows(kotlinx.coroutines.CancellationException::class.java) { kotlinx.coroutines.CancellationException("x").rethrowFatal() }
        org.junit.Assert.assertThrows(OutOfMemoryError::class.java) { OutOfMemoryError().rethrowFatal() }
        LinkageError().rethrowFatal()
    }

    @Test fun missing_key_points_to_settings() {
        assertEquals("Falta tu clave de Claude. Agrégala en Ajustes.", userMessageFor(MissingApiKeyException()))
    }

    @Test fun low_credit_points_to_billing() {
        val e = Exception("400: {\"error\":{\"message\":\"Your credit balance is too low to access the Anthropic API.\"}}")
        assertEquals("Tu cuenta de Claude no tiene crédito. Cárgalo en console.anthropic.com.", userMessageFor(e))
    }
}
