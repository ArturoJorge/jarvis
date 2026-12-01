package com.arturojorge.jarvis

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.arturojorge.jarvis.calendar.GoogleCalendarRepository
import com.arturojorge.jarvis.chat.ChatEngine
import com.arturojorge.jarvis.chat.ChatTools
import com.arturojorge.jarvis.claude.ClaudeFactory
import com.arturojorge.jarvis.claude.UsageStore
import com.arturojorge.jarvis.google.GoogleAuth
import com.arturojorge.jarvis.mail.DailySummaryStore
import com.arturojorge.jarvis.mail.GmailRepository
import com.arturojorge.jarvis.mail.MailSummarizer
import com.arturojorge.jarvis.settings.ApiKeyStore
import com.arturojorge.jarvis.settings.SettingsStore
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import com.arturojorge.jarvis.tasks.GoogleTasksRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import java.time.ZoneId
import java.time.ZonedDateTime

private val Context.settingsDataStore by preferencesDataStore("settings", corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() })
private val Context.rulesDataStore by preferencesDataStore("urgency_rules", corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() })
private val Context.mailSummaryDataStore by preferencesDataStore("mail_summary", corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() })
private val Context.usageDataStore by preferencesDataStore("usage", corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() })

/** Contenedor de dependencias; se completa en las tareas siguientes. */
class AppContainer(private val context: Context) {
    /** Para trabajo que debe sobrevivir a las pantallas (reprogramar avisos). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settingsStore by lazy { SettingsStore(context.settingsDataStore) }
    val urgencyRulesStore by lazy { UrgencyRulesStore(context.rulesDataStore) }
    val dailySummaryStore by lazy { DailySummaryStore(context.mailSummaryDataStore) }
    val usageStore by lazy { UsageStore(context.usageDataStore) }
    val apiKeyStore by lazy { ApiKeyStore(context) }
    val httpClient by lazy { OkHttpClient() }
    val googleAuth by lazy { GoogleAuth(context) }
    val calendarRepository by lazy { GoogleCalendarRepository(googleAuth, httpClient) }
    val tasksRepository by lazy { GoogleTasksRepository(googleAuth, httpClient) }
    val gmailRepository by lazy { GmailRepository(googleAuth, httpClient) }
    val mailSummarizer by lazy { MailSummarizer({ ClaudeFactory.create(apiKeyStore) }, settingsStore, usageStore) }
    /** Sin clave de Claude, el interruptor encendido se comporta como apagado. */
    val useClaudeForMails: suspend () -> Boolean = { settingsStore.settings.first().mailSummary && apiKeyStore.load() != null }
    val chatEngine by lazy {
        ChatEngine({ ClaudeFactory.create(apiKeyStore) }, ChatTools(calendarRepository, urgencyRulesStore, ZoneId.systemDefault()), settingsStore, { ZonedDateTime.now() }, usageStore)
    }
}
