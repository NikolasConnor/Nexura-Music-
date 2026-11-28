package com.nexura.music.data

import com.google.gson.JsonObject
import java.io.IOException
import retrofit2.HttpException

sealed interface MusicResult {
    data class Success(val payload: JsonObject) : MusicResult
    data class Failure(val message: String) : MusicResult
}

class MusicRepository(
    private val api: YandexMusicApi,
    private val identityApi: YandexIdentityApi,
    private val tokenVault: TokenVault
) {
    /** Confirms Yandex ID identity only; it is never reused as a Music API credential. */
    suspend fun verifyConnection(): MusicResult {
        val token = tokenVault.read() ?: return MusicResult.Failure("Сначала подключите аккаунт Яндекса")
        return try {
            val profile = identityApi.userInfo("OAuth $token")
            val id = profile.get("id")?.takeUnless { it.isJsonNull }?.asString
            if (id.isNullOrBlank()) MusicResult.Failure("Яндекс ID не подтвердил профиль: в ответе нет ID пользователя.")
            else MusicResult.Success(profile)
        } catch (error: Exception) {
            MusicResult.Failure(identityError(error))
        }
    }

    suspend fun verifyMusicAccess(): MusicResult {
        val token = tokenVault.readMusicToken()
            ?: return MusicResult.Failure("Не подключён отдельный токен Яндекс Музыки")
        return try {
            MusicResult.Success(api.accountStatus("OAuth $token"))
        } catch (error: Exception) {
            MusicResult.Failure(musicError(error))
        }
    }

    suspend fun likedTracks(): MusicResult {
        val token = tokenVault.readMusicToken()
            ?: return MusicResult.Failure("Подключите отдельный токен Яндекс Музыки в настройках")
        val authorization = "OAuth $token"
        return try {
            val account = api.accountStatus(authorization)
            val accountObject = account.getAsJsonObject("result")?.getAsJsonObject("account")
            val userId = accountObject?.get("uid")?.takeUnless { it.isJsonNull }?.asString
                ?: accountObject?.get("user_id")?.takeUnless { it.isJsonNull }?.asString
                ?: return MusicResult.Failure("Музыкальный API не вернул ID аккаунта. Проверьте токен.")
            MusicResult.Success(api.likedTracks(authorization, userId))
        } catch (error: Exception) {
            MusicResult.Failure(musicError(error))
        }
    }

    suspend fun search(query: String): MusicResult {
        if (query.isBlank()) return MusicResult.Failure("Введите название трека или исполнителя")
        val token = tokenVault.readMusicToken()
            ?: return MusicResult.Failure("Подключите отдельный токен Яндекс Музыки в настройках")
        return try {
            MusicResult.Success(api.search(authorization = "OAuth $token", text = query.trim()))
        } catch (error: Exception) {
            MusicResult.Failure(musicError(error))
        }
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
        else -> "Не удалось связаться с API Яндекс Музыки: ${error.javaClass.simpleName}."
    }
}
