package com.arturojorge.jarvis.claude

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class ClaudeErrorsTest {
    @Test fun io_exception_is_no_connection() {
        assertEquals("Sin conexión. Revisa tu internet.", userMessageFor(IOException()))
    }

    @Test fun missing_key_points_to_settings() {
        assertEquals("Falta tu clave de Claude. Agrégala en Ajustes.", userMessageFor(MissingApiKeyException()))
    }

    @Test fun low_credit_points_to_billing() {
        val e = Exception("400: {\"error\":{\"message\":\"Your credit balance is too low to access the Anthropic API.\"}}")
        assertEquals("Tu cuenta de Claude no tiene crédito. Cárgalo en console.anthropic.com.", userMessageFor(e))
    }
}
