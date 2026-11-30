package com.arturojorge.jarvis.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

// En memoria: el DataStore con archivo falla en Windows al reescribir (renameTo no sobrescribe).
fun inMemoryDataStore() = object : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
        transform(state.value).also { state.value = it }
}
