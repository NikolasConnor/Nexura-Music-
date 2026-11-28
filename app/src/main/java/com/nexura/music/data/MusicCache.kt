package com.nexura.music.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.flow.first

private val Context.musicCacheStore by preferencesDataStore(name = "nexura_music_cache")

/**
 * Small persistent response cache. It contains catalogue metadata only, never
 * OAuth credentials or stream URLs. Expired entries are ignored and refreshed
 * by the repository.
 */
class MusicCache(private val context: Context) {
    suspend fun read(key: String, maxAgeMs: Long): JsonObject? {
        val prefs = context.musicCacheStore.data.first()
        val raw = prefs[stringPreferencesKey(key)] ?: return null
        val split = raw.indexOf('\n')
        if (split <= 0) return null
        val savedAt = raw.substring(0, split).toLongOrNull() ?: return null
        if (System.currentTimeMillis() - savedAt > maxAgeMs) return null
        return try {
            JsonParser.parseString(raw.substring(split + 1)).takeIf { it.isJsonObject }?.asJsonObject
        } catch (_: Exception) {
            null
        }
    }

    suspend fun write(key: String, value: JsonObject) {
        context.musicCacheStore.edit { prefs ->
            prefs[stringPreferencesKey(key)] = "${System.currentTimeMillis()}\n${value}"
        }
    }

    suspend fun remove(key: String) {
        context.musicCacheStore.edit { it.remove(stringPreferencesKey(key)) }
    }

    suspend fun clearLibrary() {
        context.musicCacheStore.edit { prefs ->
            prefs.asMap().keys.filter {
                it.name == "liked_tracks" || it.name == "playlists" || it.name.startsWith("playlist_tracks_")
            }.forEach { prefs.remove(it) }
        }
    }

    suspend fun clear() {
        context.musicCacheStore.edit { it.clear() }
    }
}
