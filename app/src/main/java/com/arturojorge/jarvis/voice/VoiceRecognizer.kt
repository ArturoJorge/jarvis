package com.arturojorge.jarvis.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/** Envoltorio de [SpeechRecognizer]; usar solo desde el hilo principal. */
class VoiceRecognizer(private val context: Context, private val listener: Listener) {
    interface Listener {
        fun onPartial(text: String)
        fun onLevel(level: Float)
        fun onFinal(text: String?)
        fun onError(message: String?)
    }

    private val recognizer: SpeechRecognizer =
        if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }

    init {
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) = listener.onLevel(rmsToLevel(rmsdB))
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) = listener.onError(voiceErrorMessage(error))
            override fun onResults(results: Bundle?) = listener.onFinal(
                finalText(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
            )

            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(listener::onPartial)
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    fun start() {
        recognizer.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, recognizerLanguage(Locale.getDefault()))
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        )
    }

    fun cancel() = recognizer.cancel()

    fun destroy() = recognizer.destroy()

    companion object {
        fun isAvailable(context: Context): Boolean = SpeechRecognizer.isRecognitionAvailable(context)
    }
}

class VoiceInput internal constructor(val available: Boolean) {
    var listening by mutableStateOf(false); private set
    var level by mutableFloatStateOf(0f); private set
    var partial by mutableStateOf(""); private set
    /** Sube con cada texto parcial nuevo: hace latir el círculo aunque el reconocedor no informe el volumen. */
    var partials by mutableIntStateOf(0); private set
    var error by mutableStateOf<String?>(null); private set

    internal var recognizer: VoiceRecognizer? = null
    internal var onText: (String) -> Unit = {}
    internal var create: (() -> VoiceRecognizer)? = null

    internal val listener = object : VoiceRecognizer.Listener {
        override fun onPartial(text: String) { if (listening && text != partial) { partial = text; partials++ } }
        override fun onLevel(level: Float) { if (listening) this@VoiceInput.level = level }
        override fun onFinal(text: String?) {
            if (!listening) return
            finish()
            if (text != null) onText(text)
        }
        override fun onError(message: String?) {
            if (!listening) return
            finish()
            error = message
        }
    }

    private fun finish() {
        listening = false
        level = 0f
        partial = ""
    }

    fun start() {
        val r = recognizer
        if (listening || r == null) return
        error = null
        listening = true
        r.start()
    }

    /** Cancela sin enviar; se recrea el reconocedor para que callbacks tardíos de esta sesión no afecten a la siguiente. */
    fun stop() {
        recognizer?.destroy()
        recognizer = create?.invoke()
        finish()
    }

    fun clearError() { error = null }
}

@Composable
fun rememberVoiceInput(onFinal: (String) -> Unit): VoiceInput {
    val context = LocalContext.current
    val currentOnFinal by rememberUpdatedState(onFinal)
    val input = remember { VoiceInput(VoiceRecognizer.isAvailable(context)) }
    input.onText = { currentOnFinal(it) }
    DisposableEffect(input) {
        if (input.available) {
            input.create = { VoiceRecognizer(context, input.listener) }
            input.recognizer = input.create?.invoke()
        }
        onDispose {
            input.create = null
            input.recognizer?.destroy()
            input.recognizer = null
        }
    }
    return input
}
