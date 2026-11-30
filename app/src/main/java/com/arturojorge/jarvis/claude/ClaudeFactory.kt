package com.arturojorge.jarvis.claude

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.arturojorge.jarvis.settings.ApiKeyStore

object ClaudeFactory {
    suspend fun create(keyStore: ApiKeyStore): AnthropicClient? =
        keyStore.load()?.takeIf { it.isNotBlank() }?.let { AnthropicOkHttpClient.builder().apiKey(it).build() }
}
