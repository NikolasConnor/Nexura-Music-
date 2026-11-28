package com.nexura.music.auth

import android.net.Uri
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues

object YandexOAuth {
    private val serviceConfiguration = AuthorizationServiceConfiguration(
        Uri.parse("https://oauth.yandex.ru/authorize"),
        Uri.parse("https://oauth.yandex.ru/token")
    )

    fun authorizationRequest(clientId: String): AuthorizationRequest {
        require(clientId.isNotBlank()) { "YANDEX_CLIENT_ID is not configured" }
        return AuthorizationRequest.Builder(
            serviceConfiguration,
            clientId,
            ResponseTypeValues.CODE,
            Uri.parse("com.nexura.music:/oauth2redirect")
        )
            // Minimal Yandex ID scope. Music catalogue access is not part of the public Yandex ID API.
            // Any additional scope must be explicitly available to the registered OAuth application.
            .setScope("login:info")
            .build()
    }
}
