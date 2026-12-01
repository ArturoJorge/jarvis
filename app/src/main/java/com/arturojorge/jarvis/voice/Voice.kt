package com.arturojorge.jarvis.voice

import android.speech.SpeechRecognizer
import java.util.Locale

const val ACTION_TALK = "com.arturojorge.jarvis.TALK"

fun isTalkIntent(action: String?): Boolean = action == ACTION_TALK

/** Un relanzamiento desde Recientes conserva la acción original: no debe volver a escuchar. */
fun shouldListenOnLaunch(action: String?, flags: Int): Boolean =
    isTalkIntent(action) && flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0

/** Nivel 0..1 para animar el círculo a partir del RMS del reconocedor. */
fun rmsToLevel(rmsDb: Float): Float = ((rmsDb + 2f) / 12f).coerceIn(0f, 1f)

/** `null` = cancelado por el usuario, sin mensaje. */
fun voiceErrorMessage(code: Int): String? = when (code) {
    SpeechRecognizer.ERROR_CLIENT -> null
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No te escuché. Intenta de nuevo."
    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Sin conexión para reconocer la voz."
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Jarvis necesita el micrófono para escucharte."
    else -> "No pude reconocer la voz."
}

fun recognizerLanguage(locale: Locale): String = if (locale.language == "es") locale.toLanguageTag() else "es"

fun finalText(results: List<String>?): String? = results?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
