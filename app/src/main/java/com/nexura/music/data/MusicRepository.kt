package com.nexura.music.data

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import android.util.Xml
import com.google.gson.JsonObject
import java.io.StringReader
import java.security.MessageDigest
import java.io.IOException
import retrofit2.HttpException
import kotlinx.coroutines.CancellationException
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import android.util.Base64

sealed interface MusicResult {
    data class Success(val payload: JsonObject) : MusicResult
    data class Failure(val message: String) : MusicResult
}

sealed interface MusicStreamResult {
    data class Success(val url: String) : MusicStreamResult
    data class Failure(val message: String) : MusicStreamResult
}

sealed interface MusicLyricsResult {
    data class Success(val lines: List<LyricLine>) : MusicLyricsResult
    data class Failure(val message: String) : MusicLyricsResult
}

class MusicRepository(
    private val api: YandexMusicApi,
    private val identityApi: YandexIdentityApi,
    private val tokenVault: TokenVault,
    private val cache: MusicCache
) {
    /** Confirms Yandex ID identity only; it is never reused as a Music API credential. */
    suspend fun verifyConnection(): MusicResult {
        val token = tokenVault.read() ?: return MusicResult.Failure("Сначала подключите аккаунт Яндекса")
        return try {
            val profile = identityApi.userInfo("OAuth $token")
            val id = profile.get("id")?.takeUnless { it.isJsonNull }?.asString
            if (id.isNullOrBlank()) MusicResult.Failure("Яндекс ID не подтвердил профиль: в ответе нет ID пользователя.")
            else MusicResult.Success(profile)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            MusicResult.Failure(identityError(error))
        }
    }

    suspend fun refreshLibraryCache() {
        cache.clearLibrary()
    }

    suspend fun verifyMusicAccess(): MusicResult {
        val token = tokenVault.readMusicToken()
            ?: return MusicResult.Failure("Не подключён отдельный токен Яндекс Музыки")
        return try {
            val status = api.accountStatus(authorization(token))
            val account = status.asObjectOrNull()?.getAsJsonObject("result")?.getAsJsonObject("account")
            val uid = account?.get("uid")?.primitiveText() ?: account?.get("user_id")?.primitiveText()
            if (uid.isNullOrBlank()) {
                MusicResult.Failure("Музыкальный API ответил, но не вернул ID музыкального аккаунта. Доступ к библиотеке не подтверждён.")
            } else {
                MusicResult.Success(status.asObjectOrNull() ?: JsonObject())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            MusicResult.Failure(musicError(error))
        }
    }

    /**
     * The likes endpoint returns short references (track id + optional album id),
     * not complete track objects. Resolve those references through /tracks before
     * returning data to the UI.
     */
    suspend fun likedTracks(): MusicResult {
        val token = tokenVault.readMusicToken()
            ?: return MusicResult.Failure("Подключите отдельный токен Яндекс Музыки в настройках")
        cache.read("liked_tracks", 10 * 60 * 1000L)?.let { return MusicResult.Success(it) }
        val auth = authorization(token)
        return try {
            val account = api.accountStatus(auth)
            val accountObject = account.asObjectOrNull()?.getAsJsonObject("result")?.getAsJsonObject("account")
            val userId = accountObject?.get("uid")?.primitiveText()
                ?: accountObject?.get("user_id")?.primitiveText()
                ?: return MusicResult.Failure("Музыкальный API не вернул ID аккаунта. Проверьте токен.")

            val likesResponse = api.likedTracks(auth, userId)
            val shortTracks = likesResponse.getAsJsonObject("result")
                ?.getAsJsonObject("library")
                ?.getAsJsonArray("tracks")
                ?: likesResponse.getAsJsonObject("result")
                    ?.getAsJsonArray("tracks")
                ?: return MusicResult.Failure("API вернул неожиданный формат избранного: не найден список result.library.tracks.")

            val trackIds = shortTracks.mapNotNull { item ->
                if (!item.isJsonObject) return@mapNotNull null
                val shortTrack = item.asJsonObject
                val id = shortTrack.get("id")?.primitiveText() ?: return@mapNotNull null
                val albumId = shortTrack.get("albumId")?.primitiveText()
                if (albumId.isNullOrBlank()) id else "$id:$albumId"
            }.distinct()

            if (trackIds.isEmpty()) {
                val empty = JsonObject().apply {
                    add("result", JsonObject().apply { add("tracks", JsonArray()) })
                }
                cache.write("liked_tracks", empty)
                return MusicResult.Success(empty)
            }

            val fullTracks = JsonArray()
            // Keep requests small enough for URL and gateway limits on large libraries.
            trackIds.chunked(50).forEach { batch ->
                val response = try {
                    api.tracksPost(auth, batch)
                } catch (error: HttpException) {
                    if (error.code() == 404 || error.code() == 405 || error.code() == 501) {
                        api.tracksGet(auth, batch.joinToString(","))
                    } else {
                        throw error
                    }
                }
                val resolved = extractTrackArray(response)
                    ?: return MusicResult.Failure("Получены ID избранных треков, но API вернул неожиданный формат метаданных.")
                resolved.forEach { fullTracks.add(it) }
            }
            val payload = JsonObject().apply {
                add("result", JsonObject().apply { add("tracks", JsonObject().apply { add("results", fullTracks) }) })
            }
            cache.write("liked_tracks", payload)
            MusicResult.Success(payload)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            cache.read("liked_tracks", Long.MAX_VALUE)?.let { return MusicResult.Success(it) }
            MusicResult.Failure(musicError(error))
        }
    }

    suspend fun setTrackLiked(trackId: String, liked: Boolean): MusicResult {
        if (trackId.isBlank()) return MusicResult.Failure("Не указан ID трека")
        val token = tokenVault.readMusicToken()
            ?: return MusicResult.Failure("Подключите отдельный токен Яндекс Музыки в настройках")
        val auth = authorization(token)
        return try {
            val account = api.accountStatus(auth)
            val accountObject = account.asObjectOrNull()?.getAsJsonObject("result")?.getAsJsonObject("account")
            val userId = accountObject?.get("uid")?.primitiveText()
                ?: accountObject?.get("user_id")?.primitiveText()
                ?: return MusicResult.Failure("Музыкальный API не вернул ID аккаунта.")
            val response = if (liked) api.likeTrack(auth, userId, trackId)
                else api.unlikeTrack(auth, userId, trackId)
            cache.remove("liked_tracks")
            MusicResult.Success(response)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            MusicResult.Failure(musicError(error))
        }
    }

    suspend fun playlists(): MusicResult {
        val token = tokenVault.readMusicToken()
            ?: return MusicResult.Failure("Подключите отдельный токен Яндекс Музыки в настройках")
        cache.read("playlists", 30 * 60 * 1000L)?.let { return MusicResult.Success(it) }
        val auth = authorization(token)
        return try {
            val account = api.accountStatus(auth)
            val accountObject = account.asObjectOrNull()?.getAsJsonObject("result")?.getAsJsonObject("account")
            val userId = accountObject?.get("uid")?.primitiveText()
                ?: accountObject?.get("user_id")?.primitiveText()
                ?: return MusicResult.Failure("Музыкальный API не вернул ID аккаунта.")
            val payload = api.userPlaylists(auth, userId)
            cache.write("playlists", payload)
            MusicResult.Success(payload)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            cache.read("playlists", Long.MAX_VALUE)?.let { return MusicResult.Success(it) }
            MusicResult.Failure(musicError(error))
        }
    }

    suspend fun playlistTracks(kind: String): MusicResult {
        if (kind.isBlank()) return MusicResult.Failure("Не указан идентификатор плейлиста")
        val token = tokenVault.readMusicToken()
            ?: return MusicResult.Failure("Подключите отдельный токен Яндекс Музыки в настройках")
        cache.read("playlist_tracks_$kind", 30 * 60 * 1000L)?.let { return MusicResult.Success(it) }
        val auth = authorization(token)
        return try {
            val account = api.accountStatus(auth)
            val accountObject = account.asObjectOrNull()?.getAsJsonObject("result")?.getAsJsonObject("account")
            val userId = accountObject?.get("uid")?.primitiveText()
                ?: accountObject?.get("user_id")?.primitiveText()
                ?: return MusicResult.Failure("Музыкальный API не вернул ID аккаунта.")
            val response = api.playlist(auth, userId, kind)
            val result = response.getAsJsonObject("result")
                ?: return MusicResult.Failure("API вернул неожиданный формат плейлиста.")
            val tracks = result.get("tracks")?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()
            val fullTracks = JsonArray()
            tracks.forEach { item ->
                if (item.isJsonObject) {
                    val full = item.asJsonObject.get("track")
                    if (full != null && full.isJsonObject) fullTracks.add(full)
                    else fullTracks.add(item)
                }
            }
            val payload = JsonObject().apply {
                add("result", JsonObject().apply { add("tracks", JsonObject().apply { add("results", fullTracks) }) })
            }
            cache.write("playlist_tracks_$kind", payload)
            MusicResult.Success(payload)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            cache.read("playlist_tracks_$kind", Long.MAX_VALUE)?.let { return MusicResult.Success(it) }
            MusicResult.Failure(musicError(error))
        }
    }

    suspend fun lyrics(trackId: String): MusicLyricsResult {
        if (trackId.isBlank()) return MusicLyricsResult.Failure("Сначала выберите трек")
        val token = tokenVault.readMusicToken()
            ?: return MusicLyricsResult.Failure("Подключите музыкальный аккаунт в настройках")
        val cacheKey = "lyrics_$trackId"
        cache.read(cacheKey, 7L * 24L * 60L * 60L * 1000L)?.get("text")
            ?.takeIf { it.isJsonPrimitive }?.asString
            ?.let { cachedText ->
                val cachedLines = LyricsParser.parse(cachedText)
                if (cachedLines.isNotEmpty()) return MusicLyricsResult.Success(cachedLines)
            }
        return try {
            val timestamp = System.currentTimeMillis() / 1000L
            val signature = lyricsSignature(trackId, timestamp)
            val response = api.trackLyrics(authorization(token), trackId, "LRC", timestamp, signature)
            val result = response.get("result")?.takeIf { it.isJsonObject }?.asJsonObject ?: response
            val inlineText = (result.get("text") ?: result.get("lyrics"))?.takeIf { it.isJsonPrimitive }?.asString
            val rawText = if (!inlineText.isNullOrBlank()) {
                inlineText
            } else {
                val url = result.get("downloadUrl")?.takeIf { it.isJsonPrimitive }?.asString
                    ?: return MusicLyricsResult.Failure("Для этого трека текст песни недоступен.")
                val uri = android.net.Uri.parse(url)
                val host = uri.host.orEmpty()
                if (uri.scheme != "https" || !(host == "yandex.net" || host.endsWith(".yandex.net") ||
                            host == "yandex.ru" || host.endsWith(".yandex.ru"))) {
                    return MusicLyricsResult.Failure("Яндекс вернул небезопасную ссылку на текст песни.")
                }
                api.lyricsText(url).use { it.string() }
            }
            if (rawText.isBlank()) return MusicLyricsResult.Failure("Текст песни пуст.")
            cache.write(cacheKey, JsonObject().apply { addProperty("text", rawText) })
            val lines = LyricsParser.parse(rawText)
            if (lines.isEmpty()) MusicLyricsResult.Failure("Не удалось разобрать текст песни.")
            else MusicLyricsResult.Success(lines)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (error is HttpException && error.code() == 404) {
                MusicLyricsResult.Failure("Для этого трека текст песни не найден.")
            } else MusicLyricsResult.Failure(musicError(error))
        }
    }

    /**
     * Resolve only an unencrypted, full-length MP3 variant returned for the signed-in
     * account. Preview-only and encrypted transports are deliberately not used.
     */
    suspend fun resolvePlayableUrl(trackId: String): MusicStreamResult {
        if (trackId.isBlank()) return MusicStreamResult.Failure("Не указан ID трека")
        val token = tokenVault.readMusicToken()
            ?: return MusicStreamResult.Failure("Подключите музыкальный токен в настройках")
        return try {
            val downloadInfoBody = api.trackDownloadInfo(authorization(token), trackId)
            val downloadInfoRaw = downloadInfoBody.use { it.string() }
            val variants = MusicJsonParser.downloadVariants(downloadInfoRaw)
                ?: return MusicStreamResult.Failure("Яндекс вернул неожиданный формат данных аудиопотока.")
            val variant = variants.mapNotNull { item ->
                if (!item.isJsonObject) return@mapNotNull null
                val obj = item.asJsonObject
                val isFullLength = obj.get("preview")?.takeIf { it.isJsonPrimitive }?.asBoolean == false
                val isMp3 = obj.get("codec")?.takeIf { it.isJsonPrimitive }?.asString == "mp3"
                if (!isFullLength || !isMp3) return@mapNotNull null
                obj
            }.maxByOrNull { it.get("bitrateInKbps")?.takeIf { v -> v.isJsonPrimitive }?.asInt ?: 0 }
                ?: return MusicStreamResult.Failure("Яндекс не предоставил полный MP3-поток. Проверьте подписку и доступность трека. Превью и защищённые потоки не используются.")

            val infoUrl = variant.get("downloadInfoUrl")?.takeIf { it.isJsonPrimitive }?.asString
                ?.takeIf(StreamUrlPolicy::isTrustedDownloadInfoUrl)
                ?: return MusicStreamResult.Failure("Яндекс не вернул ссылку на данные потока.")
            val xml = api.downloadInfoXml(infoUrl).string()
            val info = parseDownloadInfo(xml)
                ?: return MusicStreamResult.Failure("Не удалось прочитать параметры аудиопотока.")
            val host = info["host"].orEmpty()
            val path = info["path"].orEmpty()
            val timestamp = info["ts"].orEmpty()
            val salt = info["s"].orEmpty()
            if (!StreamUrlPolicy.isTrustedHost(host) ||
                !path.startsWith("/") || timestamp.isBlank() || salt.isBlank()
            ) {
                return MusicStreamResult.Failure("Яндекс вернул некорректные параметры аудиопотока.")
            }
            val signature = md5("XGRlBW9FXlekgbPrRHuSiA" + path.removePrefix("/") + salt)
            MusicStreamResult.Success("https://$host/get-mp3/$signature/$timestamp$path")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            MusicStreamResult.Failure(musicError(error))
        }
    }

    private fun parseDownloadInfo(xml: String): Map<String, String>? {
        val values = mutableMapOf<String, String>()
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))
        var event = parser.eventType
        while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (event == org.xmlpull.v1.XmlPullParser.START_TAG) {
                val key = parser.name
                if (key == "host" || key == "path" || key == "ts" || key == "s") {
                    values[key] = parser.nextText()
                }
            }
            event = parser.next()
        }
        return values.takeIf { listOf("host", "path", "ts", "s").all(it::containsKey) }
    }

    private fun lyricsSignature(trackId: String, timestamp: Long): String {
        val key = "p93jhgh689SBReK6ghtw62".toByteArray(Charsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        val digest = mac.doFinal("${trackId}${timestamp}".toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    private fun md5(value: String): String = MessageDigest.getInstance("MD5")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }

    suspend fun search(query: String, page: Int = 0): MusicResult {
        if (query.isBlank()) return MusicResult.Failure("Введите название трека или исполнителя")
        val token = tokenVault.readMusicToken()
            ?: return MusicResult.Failure("Подключите отдельный токен Яндекс Музыки в настройках")
        return try {
            MusicResult.Success(api.search(authorization = authorization(token), text = query.trim(), page = page.coerceAtLeast(0)))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            MusicResult.Failure(musicError(error))
        }
    }

    private fun JsonElement.asObjectOrNull(): JsonObject? =
        takeIf { it.isJsonObject }?.asJsonObject

    private fun authorization(token: String) = "OAuth $token"

    private fun com.google.gson.JsonElement.primitiveText(): String? =
        takeUnless { it.isJsonNull || !it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }

    private fun extractTrackArray(payload: JsonElement): JsonArray? {
        if (payload.isJsonArray) return payload.asJsonArray
        if (!payload.isJsonObject) return null
        val result = payload.asJsonObject.get("result") ?: return null
        if (result.isJsonArray) return result.asJsonArray
        if (!result.isJsonObject) return null
        val resultObject = result.asJsonObject
        val tracks = resultObject.get("tracks") ?: return null
        if (tracks.isJsonArray) return tracks.asJsonArray
        if (!tracks.isJsonObject) return null
        val trackObject = tracks.asJsonObject
        return trackObject.get("results")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: trackObject.get("items")?.takeIf { it.isJsonArray }?.asJsonArray
    }

    private fun identityError(error: Exception): String = when (error) {
        is HttpException -> when (error.code()) {
            401 -> "Яндекс ID отклонил токен (HTTP 401). Выполните вход заново."
            403 -> "Яндекс ID запретил чтение профиля (HTTP 403)."
            else -> "Ошибка проверки Яндекс ID: HTTP ${error.code()}."
        }
        is IOException -> "Нет соединения с login.yandex.ru. Проверьте интернет."
        else -> "Не удалось проверить Яндекс ID: ${error.javaClass.simpleName}."
    }

    private fun musicError(error: Exception): String = when (error) {
        is HttpException -> when (error.code()) {
            401 -> "Яндекс Музыка отклонила музыкальный токен (HTTP 401). Проверьте или обновите его."
            403 -> "Яндекс Музыка запретила доступ (HTTP 403)."
            404 -> "Музыкальный endpoint не найден (HTTP 404)."
            429 -> "Яндекс временно ограничил запросы (HTTP 429)."
            else -> "Ошибка API Яндекс Музыки: HTTP ${error.code()}."
        }
        is IOException -> "Нет соединения с API Яндекс Музыки. Проверьте интернет."
        is com.google.gson.JsonSyntaxException ->
            "Яндекс вернул ответ в неожиданном формате (JSON). Обновите экран и попробуйте снова."
        else -> "Не удалось связаться с API Яндекс Музыки: ${error.javaClass.simpleName}."
    }
}
