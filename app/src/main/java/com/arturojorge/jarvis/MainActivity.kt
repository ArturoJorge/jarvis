package com.arturojorge.jarvis

import com.arturojorge.jarvis.ui.theme.JarvisTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.arturojorge.jarvis.ui.JarvisNav

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = (application as JarvisApp).container.settingsStore.settings
        setContent {
            // Hasta leer Ajustes no se dibuja nada: así un tema fijo no arranca animándose desde el de la hora.
            val s by settings.collectAsState(initial = null)
            s?.let { JarvisTheme(it.theme) { JarvisNav() } }
        }
    }
}
