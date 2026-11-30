package com.arturojorge.jarvis.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.arturojorge.jarvis.JarvisApp
import kotlinx.coroutines.launch

/** Alarma exacta (evening/morning), no exportada: lanza el worker y programa la del día siguiente. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val isEvening = when (intent.action) {
            ACTION_EVENING -> true
            ACTION_MORNING -> false
            else -> return
        }
        runCatching {
            if (isEvening) enqueue<EveningWorker>(context, "evening-run") else enqueue<MorningWorker>(context, "morning-run")
        }
        val pending = goAsync()
        (context.applicationContext as JarvisApp).container.appScope.launch {
            try {
                rescheduleAlarms(context, evening = isEvening, morning = !isEvening)
            } finally {
                pending.finish()
            }
        }
    }

    private inline fun <reified W : ListenableWorker> enqueue(context: Context, name: String) {
        val req = OneTimeWorkRequestBuilder<W>().setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, req)
    }
}
