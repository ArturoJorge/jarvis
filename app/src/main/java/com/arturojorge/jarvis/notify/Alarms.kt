package com.arturojorge.jarvis.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.arturojorge.jarvis.JarvisApp
import com.arturojorge.jarvis.settings.Settings
import kotlinx.coroutines.flow.first
import java.time.LocalTime
import java.time.ZonedDateTime

const val ACTION_EVENING = "com.arturojorge.jarvis.EVENING"
const val ACTION_MORNING = "com.arturojorge.jarvis.MORNING"

fun scheduleEvening(context: Context, at: LocalTime) = setAlarm(context, ACTION_EVENING, 1, at)
fun scheduleMorning(context: Context, at: LocalTime) = setAlarm(context, ACTION_MORNING, 2, at)

// WorkManager delays are not time-precise on some devices (Samsung), so the trigger is an exact alarm.
// Re-setting replaces the previous alarm (same action + requestCode), so it is idempotent.
private fun setAlarm(context: Context, action: String, code: Int, at: LocalTime) {
    val now = ZonedDateTime.now()
    val triggerAt = now.plus(delayUntilNext(now, at)).toInstant().toEpochMilli()
    val pi = PendingIntent.getBroadcast(
        context, code, Intent(context, AlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val am = context.getSystemService(AlarmManager::class.java)
    if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
    } else {
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi) // fallback: inexact when exact alarms are denied
    }
}

/** Lee los ajustes y fija las alarmas indicadas; nunca lanza (si no hay ajustes usa los de por defecto). */
suspend fun rescheduleAlarms(context: Context, evening: Boolean = true, morning: Boolean = true) {
    runCatching {
        val container = (context.applicationContext as JarvisApp).container
        val s = runCatching { container.settingsStore.settings.first() }.getOrDefault(Settings())
        if (evening) scheduleEvening(context, s.notifyAt)
        if (morning) scheduleMorning(context, s.dayStart)
    }
}
