package com.arturojorge.jarvis.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.arturojorge.jarvis.JarvisApp
import com.arturojorge.jarvis.settings.Settings
import com.arturojorge.jarvis.tomorrow.tomorrowWindow
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

/** El AlarmReceiver programa la siguiente alarma; el worker solo hace el trabajo. */
class EveningWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as JarvisApp).container
        val s = runCatching { c.settingsStore.settings.first() }.getOrDefault(Settings())
        val window = tomorrowWindow(ZonedDateTime.now(), s.dayStart)
        postEvening(applicationContext, eveningMessage(c.calendarRepository.eventsResult(window), window, Duration.ofMinutes(s.prepMinutes.toLong())))
        return Result.success()
    }

    override suspend fun getForegroundInfo() = workingInfo(applicationContext)
}
