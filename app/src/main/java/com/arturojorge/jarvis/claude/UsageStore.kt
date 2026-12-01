package com.arturojorge.jarvis.claude

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class UsageStore(private val dataStore: DataStore<Preferences>) : UsageRecorder {
    private val key = stringPreferencesKey("month")
    private val json = Json { ignoreUnknownKeys = true }

    private fun decode(p: Preferences): MonthUsage? =
        p[key]?.let { runCatching { json.decodeFromString<MonthUsage>(it) }.getOrNull() }

    val usage: Flow<MonthUsage?> = dataStore.data.map(::decode)

    // Dentro de edit para que dos registros simultáneos no se pisen.
    override suspend fun record(kind: UsageKind, model: String, t: Tokens) = record(kind, model, t, YearMonth.now())

    suspend fun record(kind: UsageKind, model: String, t: Tokens, month: YearMonth) {
        dataStore.edit { it[key] = json.encodeToString(addUsage(decode(it), kind, model, t, month)) }
    }
}
