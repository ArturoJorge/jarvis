package com.arturojorge.jarvis.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import androidx.core.content.ContextCompat
import com.arturojorge.jarvis.MainActivity
import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.tomorrow.DayWindow
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException

private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
private const val RECONNECT = "Reconecta Google para ver tu agenda"
private const val FAILED = "No pude revisar tu agenda. Ábrela en Jarvis"

fun createChannels(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(NotificationChannel("evening", "Aviso nocturno", NotificationManager.IMPORTANCE_DEFAULT))
    nm.createNotificationChannel(NotificationChannel("morning", "Resumen de la mañana", NotificationManager.IMPORTANCE_DEFAULT))
}

/** Lee eventos como Result, pero deja pasar la cancelación del worker. */
suspend fun CalendarRepository.eventsResult(w: DayWindow): Result<List<CalendarEvent>> = try {
    Result.success(listEvents(w.from, w.to))
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

fun postEvening(context: Context, msg: EveningMessage) {
    val (title, text) = when (msg) {
        is EveningMessage.Alarm -> "Mañana: ${msg.title} a las ${msg.start.format(hhmm)}" to "Pon la alarma a las ${msg.alarmAt.format(hhmm)}"
        EveningMessage.Free -> "Mañana no tienes nada temprano" to null
        EveningMessage.ReconnectGoogle -> RECONNECT to null
        EveningMessage.Failed -> FAILED to null
    }
    show(context, "evening", 1, title, text)
}

fun postMorning(context: Context, msg: MorningMessage) {
    val (title, text) = when (msg) {
        is MorningMessage.Agenda -> {
            val n = msg.events.size
            "Hoy: $n ${if (n == 1) "evento" else "eventos"}" to msg.events.joinToString("\n") {
                if (it.allDay) "Todo el día · ${it.title}" else "${it.start?.format(hhmm).orEmpty()} ${it.title}"
            }
        }
        MorningMessage.Empty -> "Hoy no tienes eventos" to null
        MorningMessage.ReconnectGoogle -> RECONNECT to null
        MorningMessage.Failed -> FAILED to null
    }
    show(context, "morning", 2, title, text)
}

private fun show(context: Context, channel: String, id: Int, title: String, text: String?) {
    val granted = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    if (!granted) return
    // "tomorrow" es la ruta de inicio, así que basta con abrir MainActivity.
    val open = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val b = NotificationCompat.Builder(context, channel)
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle(title).setContentText(text)
        .setContentIntent(open).setAutoCancel(true)
    if (text != null) b.setStyle(NotificationCompat.BigTextStyle().bigText(text))
    context.getSystemService(NotificationManager::class.java).notify(id, b.build())
}

/** Solo se usa en API < 31, donde el trabajo expedited corre como servicio en primer plano. */
fun workingInfo(context: Context) = ForegroundInfo(
    3,
    NotificationCompat.Builder(context, "evening").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle("Revisando tu agenda").setSilent(true).build(),
)
