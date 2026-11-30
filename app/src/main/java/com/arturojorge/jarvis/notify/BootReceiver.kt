package com.arturojorge.jarvis.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.arturojorge.jarvis.JarvisApp
import kotlinx.coroutines.launch

/** Reinicio, cambio de hora o de zona: las alarmas se pierden o cambian, así que se vuelven a fijar. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) return
        val pending = goAsync()
        (context.applicationContext as JarvisApp).container.appScope.launch {
            try {
                rescheduleAlarms(context)
            } finally {
                pending.finish()
            }
        }
    }
}
