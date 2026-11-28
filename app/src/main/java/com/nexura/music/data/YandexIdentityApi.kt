package com.nexura.music.data

import com.google.gson.JsonObject
import retrofit2.http.GET
import retrofit2.http.Header

/**
 * Official Yandex ID user information API.
 * This endpoint verifies the signed-in Yandex identity, not Yandex Music entitlements.
 */
interface YandexIdentityApi {
    @GET("info")
    suspend fun userInfo(
        @Header("Authorization") authorization: String
    ): JsonObject

    companion object {
        const val BASE_URL = "https://login.yandex.ru/"
    }
}
