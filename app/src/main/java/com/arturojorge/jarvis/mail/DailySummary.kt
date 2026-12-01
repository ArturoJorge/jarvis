package com.arturojorge.jarvis.mail

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// MailItem no es serializable (ZonedDateTime): se guarda solo lo necesario para mostrar y abrir el mail.
@Serializable
data class SavedMail(
    val id: String,
    val threadId: String,
    val from: String,
    val subject: String,
    /** ISO; null en resúmenes guardados antes de que se guardara la fecha. */
    val date: String? = null,
    /** Estado al generar el resumen; al abrir la pestaña se consulta el actual a Gmail. */
    val unread: Boolean = true,
)

@Serializable
data class DailySummary(val summary: MailSummary, val mails: List<SavedMail>, val generatedAt: String) {
    val at: ZonedDateTime get() = ZonedDateTime.parse(generatedAt)
}

class DailySummaryStore(private val dataStore: DataStore<Preferences>) {
    private val key = stringPreferencesKey("daily")
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun load(): DailySummary? =
        dataStore.data.first()[key]?.let { runCatching { json.decodeFromString<DailySummary>(it).also { d -> d.at } }.getOrNull() }

    suspend fun save(d: DailySummary) {
        dataStore.edit { it[key] = json.encodeToString(d) }
    }
}

suspend fun generateDailySummary(
    fetch: suspend (ZonedDateTime) -> List<MailItem>,
    summarizer: MailSummarizer,
    rules: List<String>,
    store: DailySummaryStore,
    now: ZonedDateTime,
): DailySummary? {
    val batch = prepareBatch(fetch(now.minusHours(24)))
    if (batch.isEmpty()) return null
    val summary = summarizer.summarize(batch, rules)
    return DailySummary(summary, batch.toSaved(), now.toString()).also { store.save(it) }
}

/** Lista sin Claude (resumen especializado apagado): no guarda nada. */
fun simpleDaily(mails: List<MailItem>, now: ZonedDateTime): DailySummary? {
    val batch = prepareBatch(mails)
    if (batch.isEmpty()) return null
    return DailySummary(MailSummary("", emptyList()), batch.toSaved(), now.toString())
}

private fun List<MailItem>.toSaved() = map { SavedMail(it.id, it.threadId, it.from, it.subject, it.date.toString(), it.unread) }
