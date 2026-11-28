package com.nexura.music.data

import com.google.gson.JsonObject

sealed interface MusicResult {
    data class Success(val payload: JsonObject) : MusicResult
    data class Failure(val message: String) : MusicResult
}

class MusicRepository(private val api: YandexMusicApi, private val tokenVault: TokenVault) {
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
                ?: return MusicResult.Failure("Не удалось определить ID аккаунта в ответе API")
            MusicResult.Success(api.likedTracks(authorization, userId))
        } catch (_: Exception) {
            MusicResult.Failure("Не удалось загрузить избранное. Проверьте доступ API и авторизацию.")
        }
    }

    suspend fun search(query: String): MusicResult {
        if (query.isBlank()) return MusicResult.Failure("Введите название трека или исполнителя")
        val token = tokenVault.read() ?: return MusicResult.Failure("Сначала подключите аккаунт Яндекса")
        return try {
            MusicResult.Success(api.search(authorization = "OAuth $token", text = query.trim()))
        } catch (_: Exception) {
            MusicResult.Failure("Поиск не выполнен: сервис недоступен или запрос отклонён.")
        }
    }
}
