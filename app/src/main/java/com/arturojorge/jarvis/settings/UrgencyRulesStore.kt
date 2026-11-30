package com.arturojorge.jarvis.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class UrgencyRulesStore(private val dataStore: DataStore<Preferences>) {
    private val key = stringPreferencesKey("urgency_rules")

    val rules: Flow<List<String>> = dataStore.data.map { decode(it[key]) }

    suspend fun add(rule: String) {
        val r = rule.trim().replace(Regex("""\s*\R\s*"""), " ")
        if (r.isEmpty()) return
        dataStore.edit { p ->
            val cur = decode(p[key])
            if (cur.none { it.equals(r, ignoreCase = true) }) p[key] = encode(cur + r)
        }
    }

    suspend fun remove(rule: String) {
        dataStore.edit { p -> p[key] = encode(decode(p[key]) - rule) }
    }

    // Una regla por línea; add() colapsa saltos de línea internos.
    private fun decode(s: String?): List<String> = s?.lines()?.filter { it.isNotEmpty() } ?: emptyList()

    private fun encode(l: List<String>) = l.joinToString("\n")
}
