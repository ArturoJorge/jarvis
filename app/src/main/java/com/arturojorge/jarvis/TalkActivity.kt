package com.arturojorge.jarvis

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.arturojorge.jarvis.voice.ACTION_TALK

/** Destino del atajo "Hablar": los atajos estáticos arrancan con CLEAR_TASK, que recrearía MainActivity y perdería la conversación. */
class TalkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // NEW_TASK trae al frente la tarea existente (o crea una); CLEAR_TOP|SINGLE_TOP entrega onNewIntent sin recrear.
        startActivity(
            Intent(this, MainActivity::class.java).setAction(ACTION_TALK)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        finish()
    }
}
