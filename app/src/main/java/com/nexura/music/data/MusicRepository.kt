package com.nexura.music.data

import com.google.gson.JsonObject
import java.io.IOException
import retrofit2.HttpException

sealed interface MusicResult {
    data class Success(val payload: JsonObject) : MusicResult
    data class Failure(val message: String) : MusicResult
}

class MusicRepository(private val api: YandexMusicApi, private val tokenVault: TokenVault) {
    suspend fun verifyConnection(): MusicResult {
        val token = tokenVault.read() ?: return MusicResult.Failure("Сначала подключите аккаунт Яндекса")
        return try {
            val status = api.accountStatus("OAuth $token")
            val account = status.getAsJsonObject("result")?.getAsJsonObject("account")
            val uid = account?.get("uid")?.takeUnless { it.isJsonNull }?.asString
            if (uid.isNullOrBlank()) {
                MusicResult.Failure("API ответил, но не вернул ID музыкального аккаунта. Доступ к Яндекс Музыке не подтверждён.")
            } else {
                MusicResult.Success(status)
            }
        } catch (error: Exception) {
            MusicResult.Failure(connectionError(error))
        }
    }

    suspend fun likedTracks(): MusicResult {
        val token = tokenVault.read() ?: return MusicResult.Failure("Сначала подключите аккаунт Яндекса")
        val authorization = "OAuth $token"
        return try {
            val account = api.accountStatus(authorization)
            val userId = account.getAsJsonObject("result")
                ?.getAsJsonObject("account")
                ?.get("uid")
                ?.takeUnless { it.isJsonNull }
                ?.asString
                ?: return MusicResult.Failure("API не вернул ID музыкального аккаунта")
            MusicResult.Success(api.likedTracks(authorization, userId))
        } catch (error: Exception) {
            MusicResult.Failure(connectionError(error))
        }
    }

    suspend fun search(query: String): MusicResult {
        if (query.isBlank()) return MusicResult.Failure("Введите название трека или исполнителя")
        val token = tokenVault.read() ?: return MusicResult.Failure("Сначала подключите аккаунт Яндекса")
        return try {
            MusicResult.Success(api.search(authorization = "OAuth $token", text = query.trim()))
        } catch (error: Exception) {
            MusicResult.Failure(connectionError(error))
        }
    }

    private fun connectionError(error: Exception): String = when (error) {
        is HttpException -> when (error.code()) {
            401 -> "Яндекс ID авторизован, но API Музыки отклонил токен (HTTP 401). Текущего разрешения Яндекс ID недостаточно для музыкального API."
            403 -> "API Музыки запретил доступ (HTTP 403). Для этого аккаунта или приложения доступ не разрешён."
            404 -> "Музыкальный endpoint не найден (HTTP 404). Возможно, Яндекс изменил API."
            429 -> "Яндекс временно ограничил запросы (HTTP 429). Попробуйте позже."
            else -> "Ошибка API Яндекс Музыки: HTTP ${error.code()}."
        }
        is IOException -> "Нет соединения с API Яндекс Музыки. Проверьте интернет."
        else -> "Не удалось связаться с API Яндекс Музыки: ${error.javaClass.simpleName}."
    }
}
