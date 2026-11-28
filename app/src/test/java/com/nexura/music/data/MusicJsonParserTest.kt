package com.nexura.music.data

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicJsonParserTest {
    @Test
    fun parsesSearchTracksWithNestedTrackObjects() {
        val payload = JsonParser.parseString(
            """
            {
              "result": {
                "tracks": {
                  "results": [
                    {
                      "track": {
                        "id": "101",
                        "title": "Night Drive",
                        "artists": [{"name": "Example Artist"}],
                        "albums": [{"coverUri": "cover.example/album/%%"}],
                        "durationMs": 214000
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        ).asJsonObject

        val tracks = MusicJsonParser.tracks(payload)
        assertEquals(1, tracks.size)
        assertEquals("101", tracks[0].id)
        assertEquals("Night Drive", tracks[0].title)
        assertEquals("Example Artist", tracks[0].artists)
        assertEquals(214000L, tracks[0].durationMs)
        assertEquals("cover.example/album/%%", tracks[0].coverUri)
        assertEquals("https://cover.example/album/200x200", tracks[0].artworkUrl)
    }

    @Test
    fun parsesResolvedTracksArray() {
        val payload = JsonParser.parseString(
            """{"result":[{"id":"202","title":"Open Road","artists":[{"name":"Singer"}]}]}"""
        ).asJsonObject

        val tracks = MusicJsonParser.tracks(payload)
        assertEquals(1, tracks.size)
        assertEquals("Open Road", tracks.single().title)
    }

    @Test
    fun skipsMalformedTrackEntries() {
        val payload = JsonParser.parseString(
            """{"result":{"tracks":{"results":[{},{"title":"Valid","artists":[]}]}}}"""
        ).asJsonObject

        val tracks = MusicJsonParser.tracks(payload)
        assertEquals(1, tracks.size)
        assertEquals("Valid", tracks.single().title)
    }

    @Test
    fun parsesPlaylistList() {
        val payload = JsonParser.parseString(
            """{"result":[{"kind":7,"title":"Road Trip"},{"kind":8,"title":"Focus"}]}"""
        ).asJsonObject

        val playlists = MusicJsonParser.playlists(payload)
        assertEquals(2, playlists.size)
        assertEquals("7" to "Road Trip", playlists[0])
        assertEquals("8" to "Focus", playlists[1])
    }

    @Test
    fun parsesDirectDownloadInfoArray() {
        val raw = """[{"codec":"mp3","bitrateInKbps":192,"preview":false,"downloadInfoUrl":"https://storage.example/info"}]"""
        val variants = MusicJsonParser.downloadVariants(raw)
        assertEquals(1, variants?.size())
        assertEquals("mp3", variants?.get(0)?.asJsonObject?.get("codec")?.asString)
    }

    @Test
    fun parsesWrappedDownloadInfoAndLenientJson() {
        val raw = """{result:{variants:[{codec:'mp3',preview:false,downloadInfoUrl:'https://storage.example/info',}],},}"""
        val variants = MusicJsonParser.downloadVariants(raw)
        assertEquals(1, variants?.size())
        assertEquals(false, variants?.get(0)?.asJsonObject?.get("preview")?.asBoolean)
    }

    @Test
    fun rejectsNonJsonDownloadInfoBodyWithoutThrowing() {
        assertEquals(null, MusicJsonParser.downloadVariants("<html>temporarily unavailable</html>"))
    }

    @Test
    fun returnsEmptyListForUnexpectedPayload() {
        val payload = JsonParser.parseString("""{"result":{"unexpected":true}}""").asJsonObject
        assertTrue(MusicJsonParser.tracks(payload).isEmpty())
    }
}
