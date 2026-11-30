package com.arturojorge.jarvis.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.arturojorge.jarvis.JarvisApp
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

/** El AlarmReceiver programa la siguiente alarma; el worker solo hace el trabajo. */
class MorningWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as JarvisApp).container
        val window = todayWindow(ZonedDateTime.now(), c.settingsStore.settings.first().dayStart)
        postMorning(applicationContext, morningMessage(c.calendarRepository.eventsResult(window)))
        return Result.success()
    }

    override suspend fun getForegroundInfo() = workingInfo(applicationContext)
}
