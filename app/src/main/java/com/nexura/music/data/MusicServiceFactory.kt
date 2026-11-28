package com.nexura.music.data

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object MusicServiceFactory {
    // Deliberately no HTTP logging interceptor: authorization headers are sensitive.
    fun create(): YandexMusicApi = Retrofit.Builder()
        .baseUrl(YandexMusicApi.BASE_URL)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(YandexMusicApi::class.java)

    fun createIdentity(): YandexIdentityApi = Retrofit.Builder()
        .baseUrl(YandexIdentityApi.BASE_URL)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(YandexIdentityApi::class.java)
}
