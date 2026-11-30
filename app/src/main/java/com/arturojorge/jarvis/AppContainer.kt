package com.arturojorge.jarvis

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.arturojorge.jarvis.settings.ApiKeyStore
import com.arturojorge.jarvis.settings.SettingsStore
import com.arturojorge.jarvis.settings.UrgencyRulesStore

private val Context.settingsDataStore by preferencesDataStore("settings")
private val Context.rulesDataStore by preferencesDataStore("urgency_rules")

/** Contenedor de dependencias; se completa en las tareas siguientes. */
class AppContainer(private val context: Context) {
    val settingsStore by lazy { SettingsStore(context.settingsDataStore) }
    val urgencyRulesStore by lazy { UrgencyRulesStore(context.rulesDataStore) }
    val apiKeyStore by lazy { ApiKeyStore(context) }
}
