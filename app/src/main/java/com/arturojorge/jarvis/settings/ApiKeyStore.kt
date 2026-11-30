package com.arturojorge.jarvis.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.apiKeyDataStore by preferencesDataStore("api_key", corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() })

/** Guarda la clave de Claude cifrada con AES-GCM; la clave AES vive en el AndroidKeyStore. */
class ApiKeyStore(context: Context) {
    private val dataStore = context.applicationContext.apiKeyDataStore
    private val entry = stringPreferencesKey("claude_key")

    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    suspend fun save(key: String) {
        val c = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        val blob = c.iv + c.doFinal(key.toByteArray())
        dataStore.edit { it[entry] = Base64.encodeToString(blob, Base64.NO_WRAP) }
    }

    suspend fun load(): String? {
        val blob = dataStore.data.first()[entry]?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return null
        return runCatching {
            val c = Cipher.getInstance(TRANSFORM).apply {
                init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, blob, 0, IV_SIZE))
            }
            String(c.doFinal(blob, IV_SIZE, blob.size - IV_SIZE))
        }.getOrNull() // clave del Keystore perdida o dato corrupto: se trata como "sin clave"
    }

    suspend fun clear() {
        dataStore.edit { it.remove(entry) }
    }

    private companion object {
        const val ALIAS = "jarvis_claude_key"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
    }
}
