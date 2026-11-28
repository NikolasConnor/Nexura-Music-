package com.nexura.music.data

import java.net.URI
import java.util.Locale

/**
 * Restricts stream metadata and media hosts to HTTPS endpoints controlled by Yandex.
 * This is a defensive boundary around URLs returned by an unofficial API.
 */
internal object StreamUrlPolicy {
    fun isTrustedDownloadInfoUrl(raw: String): Boolean {
        return try {
            val uri = URI(raw)
            uri.scheme.equals("https", ignoreCase = true) &&
                uri.userInfo == null &&
                (uri.port == -1 || uri.port == 443) &&
                isTrustedHost(uri.host.orEmpty())
        } catch (_: Exception) {
            false
        }
    }

    fun isTrustedHost(rawHost: String): Boolean {
        val host = rawHost.trim().trimEnd('.').lowercase(Locale.ROOT)
        return host == "yandex.net" || host.endsWith(".yandex.net")
    }
}
