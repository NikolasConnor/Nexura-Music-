package com.nexura.music.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamUrlPolicyTest {
    @Test
    fun acceptsHttpsYandexHosts() {
        assertTrue(StreamUrlPolicy.isTrustedDownloadInfoUrl("https://storage.mds.yandex.net/info"))
        assertTrue(StreamUrlPolicy.isTrustedDownloadInfoUrl("https://yandex.net/info"))
        assertTrue(StreamUrlPolicy.isTrustedHost("CDN.YANDEX.NET"))
    }

    @Test
    fun rejectsUntrustedOrUnsafeUrls() {
        assertFalse(StreamUrlPolicy.isTrustedDownloadInfoUrl("http://storage.mds.yandex.net/info"))
        assertFalse(StreamUrlPolicy.isTrustedDownloadInfoUrl("https://example.com/info"))
        assertFalse(StreamUrlPolicy.isTrustedDownloadInfoUrl("https://yandex.net.example.org/info"))
        assertFalse(StreamUrlPolicy.isTrustedDownloadInfoUrl("https://user@yandex.net/info"))
        assertFalse(StreamUrlPolicy.isTrustedDownloadInfoUrl("https://yandex.net:8443/info"))
        assertFalse(StreamUrlPolicy.isTrustedDownloadInfoUrl("not a url"))
        assertFalse(StreamUrlPolicy.isTrustedHost("notyandex.net"))
    }
}
