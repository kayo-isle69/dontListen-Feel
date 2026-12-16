package com.dontlistenufeel.app.data.importer

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyPlaylistParserTest {
    private val parser = SpotifyPlaylistParser(OkHttpClient())

    @Test
    fun `extractSpotifyPlaylistId supports standard URLs, query params, and spotify URIs`() {
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyPlaylistParser.extractSpotifyPlaylistId("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc123"),
        )
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyPlaylistParser.extractSpotifyPlaylistId("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M"),
        )
        assertNull(SpotifyPlaylistParser.extractSpotifyPlaylistId("https://example.com/not-spotify"))
    }

    @Test
    fun `parseEmbedHtml extracts playlist name and trackList from __NEXT_DATA__`() {
        val html = """
            <html><body>
            <script id="__NEXT_DATA__" type="application/json">
            {
              "props": {
                "pageProps": {
                  "state": {
                    "data": {
                      "entity": {
                        "name": "Night Drive",
                        "trackList": [
                          { "title": "Midnight City", "subtitle": "M83", "duration": 243000 },
                          { "title": "Nightcall", "subtitle": "Kavinsky", "duration": 258000 }
                        ]
                      }
                    }
                  }
                }
              }
            }
            </script>
            </body></html>
        """.trimIndent()

        val parsed = parser.parseEmbedHtml(html)
        assertEquals("Night Drive", parsed.name)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Midnight City", parsed.tracks[0].title)
        assertEquals("M83", parsed.tracks[0].artist)
        assertEquals(243_000L, parsed.tracks[0].durationMs)
    }

    @Test
    fun `parseCsv handles Exportify quoted commas and escaped quotes`() {
        val csv = listOf(
            "Track URI,Track Name,Artist Name(s),Album Name,Duration (ms)",
            "spotify:track:1,\"Blinding Lights\",\"The Weeknd\",\"After Hours\",200040",
            "spotify:track:2,\"Hello, \"\"World\"\"\",\"Artist A, Artist B\",\"Single\",185000",
        ).joinToString("\n")

        val parsed = parser.parseCsv(csv, defaultName = "liked_songs.csv")
        assertEquals("liked_songs", parsed.name)
        assertEquals(2, parsed.tracks.size)
        assertEquals("Blinding Lights", parsed.tracks[0].title)
        assertEquals("The Weeknd", parsed.tracks[0].artist)
        assertEquals(200_040L, parsed.tracks[0].durationMs)
        assertEquals("Hello, \"World\"", parsed.tracks[1].title)
        assertEquals("Artist A, Artist B", parsed.tracks[1].artist)
    }
}
