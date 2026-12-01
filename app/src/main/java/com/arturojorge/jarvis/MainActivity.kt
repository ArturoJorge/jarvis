package com.arturojorge.jarvis

import com.arturojorge.jarvis.ui.theme.JarvisTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.content.Intent
import com.arturojorge.jarvis.ui.JarvisNav
import com.arturojorge.jarvis.voice.shouldListenOnLaunch
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val talkRequests = MutableStateFlow(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Tras una rotación el intent original sigue ahí: solo cuenta en un arranque nuevo.
        // El contador se restaura para seguir en sintonía con el último pedido atendido (rememberSaveable).
        if (savedInstanceState != null) talkRequests.value = savedInstanceState.getInt("talk")
        else if (shouldListenOnLaunch(intent.action, intent.flags)) talkRequests.value++
        val settings = (application as JarvisApp).container.settingsStore.settings
        setContent {
            // Hasta leer Ajustes no se dibuja nada: así un tema fijo no arranca animándose desde el de la hora.
            val s by settings.collectAsState(initial = null)
            s?.let { JarvisTheme(it.theme) { JarvisNav(talkRequests) } }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("talk", talkRequests.value)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (shouldListenOnLaunch(intent.action, intent.flags)) talkRequests.value++
    }
}
