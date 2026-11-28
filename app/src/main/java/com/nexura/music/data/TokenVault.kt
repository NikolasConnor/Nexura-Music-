package com.nexura.music.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.securePrefs by preferencesDataStore(name = "nexura_secure")
private val TOKEN_CIPHER = stringPreferencesKey("oauth_ciphertext")
private val TOKEN_IV = stringPreferencesKey("oauth_iv")
private val MUSIC_TOKEN_CIPHER = stringPreferencesKey("music_oauth_ciphertext")
private val MUSIC_TOKEN_IV = stringPreferencesKey("music_oauth_iv")

/** Stores identity and music credentials separately, encrypted with Android Keystore AES/GCM. */
class TokenVault(private val context: Context) {
    suspend fun save(token: String) = saveEncrypted(token, TOKEN_CIPHER, TOKEN_IV)
    suspend fun read(): String? = readEncrypted(TOKEN_CIPHER, TOKEN_IV)
    suspend fun clear() = clearEncrypted(TOKEN_CIPHER, TOKEN_IV)

    /** A Yandex Music API token is distinct from a Yandex ID LoginSDK token. */
    suspend fun saveMusicToken(token: String) = saveEncrypted(token, MUSIC_TOKEN_CIPHER, MUSIC_TOKEN_IV)
    suspend fun readMusicToken(): String? = readEncrypted(MUSIC_TOKEN_CIPHER, MUSIC_TOKEN_IV)
    suspend fun clearMusicToken() = clearEncrypted(MUSIC_TOKEN_CIPHER, MUSIC_TOKEN_IV)

    private suspend fun saveEncrypted(token: String, cipherKey: androidx.datastore.preferences.core.Preferences.Key<String>, ivKey: androidx.datastore.preferences.core.Preferences.Key<String>) {
        require(token.isNotBlank())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        context.securePrefs.edit { prefs ->
            prefs[cipherKey] = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs[ivKey] = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        }
    }

    private suspend fun readEncrypted(cipherKey: androidx.datastore.preferences.core.Preferences.Key<String>, ivKey: androidx.datastore.preferences.core.Preferences.Key<String>): String? {
        val prefs = context.securePrefs.data.first()
        val encoded = prefs[cipherKey] ?: return null
        val iv = prefs[ivKey]?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(Base64.decode(encoded, Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (_: Exception) {
            clearEncrypted(cipherKey, ivKey)
            null
        }
    }

    private suspend fun clearEncrypted(cipherKey: androidx.datastore.preferences.core.Preferences.Key<String>, ivKey: androidx.datastore.preferences.core.Preferences.Key<String>) {
        context.securePrefs.edit { it.remove(cipherKey); it.remove(ivKey) }
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(
            KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private companion object { const val KEY_ALIAS = "nexura_music_oauth_v1" }
}
