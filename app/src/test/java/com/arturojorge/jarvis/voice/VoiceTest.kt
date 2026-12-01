package com.arturojorge.jarvis.voice

import android.content.Intent
import android.speech.SpeechRecognizer
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    @Test fun talk_intent() { assertTrue(isTalkIntent("com.arturojorge.jarvis.TALK")); assertFalse(isTalkIntent(Intent.ACTION_MAIN)); assertFalse(isTalkIntent(null)) }
    @Test fun launch_listens_only_fresh_talk() {
        assertTrue(shouldListenOnLaunch(ACTION_TALK, 0))
        assertFalse(shouldListenOnLaunch(ACTION_TALK, Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY or Intent.FLAG_ACTIVITY_NEW_TASK))
        assertFalse(shouldListenOnLaunch(Intent.ACTION_MAIN, 0))
    }
    @Test fun rms_level() { assertEquals(0f, rmsToLevel(-5f), 0f); assertEquals(0.5f, rmsToLevel(4f), 1e-6f); assertEquals(1f, rmsToLevel(20f), 0f) }
    @Test fun user_cancel_has_no_message() = assertNull(voiceErrorMessage(SpeechRecognizer.ERROR_CLIENT))
    @Test fun error_messages() {
        assertEquals("No te escuché. Intenta de nuevo.", voiceErrorMessage(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals("Sin conexión para reconocer la voz.", voiceErrorMessage(SpeechRecognizer.ERROR_NETWORK))
        assertEquals("Jarvis necesita el micrófono para escucharte.", voiceErrorMessage(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
        assertEquals("No pude reconocer la voz.", voiceErrorMessage(SpeechRecognizer.ERROR_SERVER))
    }
    @Test fun language() { assertEquals("es-AR", recognizerLanguage(Locale.forLanguageTag("es-AR"))); assertEquals("es", recognizerLanguage(Locale.US)) }
    @Test fun final_text() { assertEquals("hola", finalText(listOf("  hola ", "ola"))); assertNull(finalText(listOf("  "))); assertNull(finalText(null)) }
}
