package com.arturojorge.jarvis

import android.app.Application
import androidx.work.WorkManager
import com.arturojorge.jarvis.notify.createChannels
import com.arturojorge.jarvis.notify.rescheduleAlarms
import kotlinx.coroutines.launch

class JarvisApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        createChannels(this)
        // Pendientes de versiones anteriores que usaban WorkManager con retraso.
        WorkManager.getInstance(this).run { cancelUniqueWork("evening"); cancelUniqueWork("morning") }
        container.appScope.launch { rescheduleAlarms(this@JarvisApp) }
    }
}
