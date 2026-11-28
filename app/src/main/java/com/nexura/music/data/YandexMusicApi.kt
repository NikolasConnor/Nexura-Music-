package com.nexura.music.data

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import retrofit2.http.Path
import retrofit2.http.POST
import retrofit2.http.FormUrlEncoded
import retrofit2.http.Field
import retrofit2.http.Url
import okhttp3.ResponseBody

/**
 * Community-observed API contract. Yandex Music's full catalog API is undocumented
 * for third-party clients; keep it isolated and expect breaking changes.
 */
interface YandexMusicApi {
    @GET("search")
    suspend fun search(
        @Header("Authorization") authorization: String,
        @Query("text") text: String,
        @Query("type") type: String = "all",
        @Query("page") page: Int = 0,
        @Query("nocorrect") noCorrect: Boolean = false
    ): JsonObject

    @GET("account/status")
    suspend fun accountStatus(
        @Header("Authorization") authorization: String
    ): JsonElement

    /** Modern API contract: POST form fields, one track-ids value per item. */
    @FormUrlEncoded
    @POST("tracks")
    suspend fun tracksPost(
        @Header("Authorization") authorization: String,
        @Field("track-ids") trackIds: List<String>
    ): JsonElement

    /** Compatibility fallback for older API gateways. */
    @GET("tracks")
    suspend fun tracksGet(
        @Header("Authorization") authorization: String,
        @Query("track-ids") trackIds: String
    ): JsonObject

    @GET("tracks/{trackId}/lyrics")
    suspend fun trackLyrics(
        @Header("Authorization") authorization: String,
        @Path("trackId") trackId: String,
        @Query("format") format: String = "LRC",
        @Query("timeStamp") timestamp: Long,
        @Query("sign") signature: String
    ): JsonObject

    @GET
    suspend fun lyricsText(@Url url: String): ResponseBody

    @GET("tracks/{trackId}/download-info")
    suspend fun trackDownloadInfo(
        @Header("Authorization") authorization: String,
        @Path("trackId") trackId: String
    ): ResponseBody

    @GET
    suspend fun downloadInfoXml(@Url url: String): ResponseBody

    @GET("users/{userId}/likes/tracks")
    suspend fun likedTracks(
        @Header("Authorization") authorization: String,
        @Path("userId") userId: String
    ): JsonObject

    @FormUrlEncoded
    @POST("users/{userId}/likes/tracks/add-multiple")
    suspend fun likeTrack(
        @Header("Authorization") authorization: String,
        @Path("userId") userId: String,
        @Field("track-ids") trackIds: String
    ): JsonObject

    @FormUrlEncoded
    @POST("users/{userId}/likes/tracks/remove")
    suspend fun unlikeTrack(
        @Header("Authorization") authorization: String,
        @Path("userId") userId: String,
        @Field("track-ids") trackIds: String
    ): JsonObject

    @GET("users/{userId}/playlists/list")
    suspend fun userPlaylists(
        @Header("Authorization") authorization: String,
        @Path("userId") userId: String
    ): JsonObject

    @GET("users/{userId}/playlists/{kind}")
    suspend fun playlist(
        @Header("Authorization") authorization: String,
        @Path("userId") userId: String,
        @Path("kind") kind: String
    ): JsonObject

    companion object { const val BASE_URL = "https://api.music.yandex.net/" }
}
