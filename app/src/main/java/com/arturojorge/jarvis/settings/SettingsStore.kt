package com.arturojorge.jarvis.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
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
    val morningMails: Boolean = true,
    val theme: ThemeChoice = ThemeChoice.AUTO,
    /** Horas ocupadas por día a partir de las cuales la pestaña Semana marca el día. */
    val dailyLimitHours: Int = 6,
)

/** AUTO = según la hora; SYSTEM = Material You (Android 12+); el resto, un tema fijo. */
enum class ThemeChoice { AUTO, MANANA, MEDIODIA, ATARDECER, NOCHE, SYSTEM }

class SettingsStore(private val dataStore: DataStore<Preferences>) {
    private val prep = intPreferencesKey("prep_minutes")
    private val notify = stringPreferencesKey("notify_at")
    private val start = stringPreferencesKey("day_start")
    private val model = stringPreferencesKey("model")
    private val morningMails = booleanPreferencesKey("morning_mails")
    private val theme = stringPreferencesKey("theme")
    private val limit = intPreferencesKey("daily_limit_hours")

    private fun read(p: Preferences): Settings {
        val d = Settings()
        return Settings(
            p[prep] ?: d.prepMinutes,
            p[notify]?.let(LocalTime::parse) ?: d.notifyAt,
            p[start]?.let(LocalTime::parse) ?: d.dayStart,
            p[model] ?: d.model,
            p[morningMails] ?: d.morningMails,
            ThemeChoice.entries.firstOrNull { it.name == p[theme] } ?: d.theme,
            p[limit] ?: d.dailyLimitHours,
        )
    }

    val settings: Flow<Settings> = dataStore.data.map(::read)

    suspend fun update(transform: (Settings) -> Settings) {
        dataStore.edit { p ->
            val s = transform(read(p))
            p[prep] = s.prepMinutes
            p[notify] = s.notifyAt.toString()
            p[start] = s.dayStart.toString()
            p[model] = s.model
            p[morningMails] = s.morningMails
            p[theme] = s.theme.name
            p[limit] = s.dailyLimitHours
        }
    }
}
