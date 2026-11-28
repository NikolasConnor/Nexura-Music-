package com.nexura.music.data

import com.google.gson.JsonElement
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import java.io.StringReader

data class MusicTrack(
    val id: String,
    val title: String,
    val artists: String,
    val coverUri: String?,
    val durationMs: Long?
) {
    val artworkUrl: String?
        get() = coverUri?.takeIf { it.isNotBlank() }?.let { cover ->
            if (cover.startsWith("https://") || cover.startsWith("http://")) cover
            else "https://${cover.replace("%%", "200x200")}"
        }
}

/** Defensive parsing for the community-observed Yandex Music JSON shapes. */
object MusicJsonParser {
    /**
     * Yandex's download-info endpoint normally returns a JSON array, but some
     * gateways wrap it in result or return lenient JSON. Parse the raw body so
     * Retrofit's strict Gson converter cannot fail before we can inspect it.
     */
    fun downloadVariants(raw: String): JsonArray? {
        if (raw.isBlank()) return null
        return try {
            val reader = JsonReader(StringReader(raw)).apply { setStrictness(Strictness.LENIENT) }
            val root = JsonParser.parseReader(reader)
            when {
                root.isJsonArray -> root.asJsonArray
                !root.isJsonObject -> null
                else -> {
                    val obj = root.asJsonObject
                    val result = obj.get("result") ?: obj.get("downloadInfo") ?: obj.get("variants")
                    when {
                        result == null || result.isJsonNull -> null
                        result.isJsonArray -> result.asJsonArray
                        result.isJsonObject -> {
                            val nested = result.asJsonObject
                            (nested.get("downloadInfo") ?: nested.get("variants") ?: nested.get("items"))
                                ?.takeIf { it.isJsonArray }?.asJsonArray
                        }
                        else -> null
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun tracks(payload: JsonObject): List<MusicTrack> {
        val result = payload.get("result")?.takeUnless { it.isJsonNull } ?: return emptyList()
        val entries = when {
            result.isJsonArray -> result.asJsonArray
            result.isJsonObject -> {
                val resultObject = result.asJsonObject
                val tracks = resultObject.get("tracks") ?: resultObject.get("items")
                when {
                    tracks == null || tracks.isJsonNull -> return emptyList()
                    tracks.isJsonArray -> tracks.asJsonArray
                    tracks.isJsonObject -> {
                        val nested = tracks.asJsonObject
                        (nested.get("results") ?: nested.get("items"))
                            ?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
                    }
                    else -> return emptyList()
                }
            }
            else -> return emptyList()
        }
        return entries.mapNotNull(::parseTrack)
    }

    fun playlists(payload: JsonObject): List<Pair<String, String>> {
        val result = payload.get("result")?.takeUnless { it.isJsonNull } ?: return emptyList()
        val entries = when {
            result.isJsonArray -> result.asJsonArray
            result.isJsonObject -> {
                val obj = result.asJsonObject
                (obj.get("playlists") ?: obj.get("results"))
                    ?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
            }
            else -> return emptyList()
        }
        return entries.mapNotNull { item ->
            if (!item.isJsonObject) return@mapNotNull null
            val obj = item.asJsonObject
            val kind = obj.text("kind") ?: return@mapNotNull null
            kind to (obj.text("title") ?: "Плейлист")
        }
    }

    private fun parseTrack(item: JsonElement): MusicTrack? {
        if (!item.isJsonObject) return null
        val wrapper = item.asJsonObject
        val track = wrapper.get("track")
            ?.takeIf { it.isJsonObject }?.asJsonObject ?: wrapper
        val title = track.text("title") ?: return null
        val artists = track.get("artists")?.takeIf { it.isJsonArray }?.asJsonArray
            ?.mapNotNull { artist ->
                when {
                    artist.isJsonObject -> artist.asJsonObject.text("name")
                    artist.isJsonPrimitive -> artist.asString
                    else -> null
                }
            }?.joinToString(", ").orEmpty()
        val album = track.get("album")?.takeIf { it.isJsonObject }?.asJsonObject
        val firstAlbum = track.get("albums")?.takeIf { it.isJsonArray }?.asJsonArray
            ?.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
        val cover = album?.text("coverUri") ?: firstAlbum?.text("coverUri") ?: track.text("coverUri")
        val duration = track.get("durationMs")?.takeIf { it.isJsonPrimitive }?.asLong
        return MusicTrack(track.text("id") ?: track.text("realId").orEmpty(), title, artists, cover, duration)
    }

    private fun JsonObject.text(name: String): String? =
        get(name)?.takeUnless { it.isJsonNull || !it.isJsonPrimitive }
            ?.asString?.takeIf { it.isNotBlank() }
}
