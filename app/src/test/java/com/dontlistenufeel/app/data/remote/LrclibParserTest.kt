package com.dontlistenufeel.app.data.remote

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

class LrclibParserTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `LrcParser parses standard and multi-timestamp lines in sorted order and finds active line`() {
        val raw = """
            [00:05.50] First line
            [00:12.00][01:02.25] Chorus line
            [00:09.10] Second line
        """.trimIndent()

        val lines = LrcParser.parse(raw)
        assertEquals(4, lines.size)
        assertEquals(5_500L, lines[0].timestampMs)
        assertEquals("First line", lines[0].text)
        assertEquals(9_100L, lines[1].timestampMs)
        assertEquals(12_000L, lines[2].timestampMs)
        assertEquals("Chorus line", lines[2].text)
        assertEquals(62_250L, lines[3].timestampMs)

        assertEquals(-1, LrcParser.activeLineIndex(lines, 1_000L))
        assertEquals(0, LrcParser.activeLineIndex(lines, 6_000L))
        assertEquals(2, LrcParser.activeLineIndex(lines, 20_000L))
        assertEquals(3, LrcParser.activeLineIndex(lines, 70_000L))
    }

    @Test
    fun `LrclibClient falls back to api search when api get returns 404`() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                [
                  {
                    "id": 99,
                    "trackName": "Midnight City",
                    "artistName": "M83",
                    "syncedLyrics": "[00:10.00] Waiting in a car"
                  }
                ]
                """.trimIndent()
            )
        )

        val client = LrclibClient(
            okHttpClient = OkHttpClient(),
            baseUrl = server.url("").toString().trimEnd('/'),
        )
        val result = client.fetchLyrics("Midnight City", "M83", 243_000L)
        assertNotNull(result)
        assertEquals("[00:10.00] Waiting in a car", result?.syncedLyrics)
    }
}
