package com.arturojorge.jarvis.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalTime

data class Settings(
    val prepMinutes: Int = 60,
    val notifyAt: LocalTime = LocalTime.of(20, 0),
    val dayStart: LocalTime = LocalTime.of(6, 0),
    val model: String = "claude-haiku-5-5",
)

class SettingsStore(private val dataStore: DataStore<Preferences>) {
    private val prep = intPreferencesKey("prep_minutes")
    private val notify = stringPreferencesKey("notify_at")
    private val start = stringPreferencesKey("day_start")
    private val model = stringPreferencesKey("model")

    val settings: Flow<Settings> = dataStore.data.map { p ->
        val d = Settings()
        Settings(
            p[prep] ?: d.prepMinutes,
            p[notify]?.let(LocalTime::parse) ?: d.notifyAt,
            p[start]?.let(LocalTime::parse) ?: d.dayStart,
            p[model] ?: d.model,
        )
    }

    suspend fun update(transform: (Settings) -> Settings) {
        dataStore.edit { p ->
            val s = transform(
                Settings(
                    p[prep] ?: 60,
                    p[notify]?.let(LocalTime::parse) ?: LocalTime.of(20, 0),
                    p[start]?.let(LocalTime::parse) ?: LocalTime.of(6, 0),
                    p[model] ?: "claude-haiku-5-5",
                ),
            )
            p[prep] = s.prepMinutes
            p[notify] = s.notifyAt.toString()
            p[start] = s.dayStart.toString()
            p[model] = s.model
        }
    }
}
