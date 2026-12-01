package com.arturojorge.jarvis.settings

import androidx.lifecycle.ViewModel
import com.arturojorge.jarvis.claude.UsageStore
import com.arturojorge.jarvis.google.GoogleAuth

class SettingsViewModel(
    val settings: SettingsStore,
    val rules: UrgencyRulesStore,
    val apiKey: ApiKeyStore,
    val google: GoogleAuth,
    val usage: UsageStore,
) : ViewModel()
