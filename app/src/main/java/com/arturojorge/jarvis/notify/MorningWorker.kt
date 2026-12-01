package com.arturojorge.jarvis.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.arturojorge.jarvis.JarvisApp
import com.arturojorge.jarvis.claude.rethrowFatal
import com.arturojorge.jarvis.mail.generateDailySummary
import com.arturojorge.jarvis.settings.Settings
import java.time.ZonedDateTime
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** El AlarmReceiver programa la siguiente alarma; el worker solo hace el trabajo. */
class MorningWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as JarvisApp).container
        val now = ZonedDateTime.now()
        val s = runCatching { c.settingsStore.settings.first() }.getOrDefault(Settings())
        val window = todayWindow(now, s.dayStart)
        val msg = morningMessage(c.calendarRepository.eventsResult(window))
        val useClaude = try {
            c.useClaudeForMails()
        } catch (e: Throwable) {
            e.rethrowFatal()
            false // que un fallo de ajustes/Keystore nunca impida el aviso
        }
        // Android puede detener el trabajo expedito: el aviso de la agenda debe salir aunque Claude tarde.
        val mails = withTimeoutOrNull(60.seconds) {
            try {
                if (useClaude) morningMails(generateDailySummary(c.gmailRepository::recentInbox, c.mailSummarizer, c.urgencyRulesStore.rules.first(), c.dailySummaryStore, now))
                else unreadMorningMails(c.gmailRepository.recentInbox(now.minusHours(24)))
            } catch (e: Throwable) {
                e.rethrowFatal()
                if (useClaude) MorningMails.Failed else MorningMails.None
            }
        } ?: if (useClaude) MorningMails.Failed else MorningMails.None
        postMorning(applicationContext, msg, mails)
        return Result.success()
    }

    override suspend fun getForegroundInfo() = workingInfo(applicationContext)
}
