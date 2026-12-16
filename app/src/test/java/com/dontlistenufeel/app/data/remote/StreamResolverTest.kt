package com.dontlistenufeel.app.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.IOException

class StreamResolverTest {
    @Test
    fun `caches primary stream until TTL expires and honors invalidation`() = runTest {
        var nowMs = 1_000L
        var primaryCalls = 0
        val resolver = StreamResolver(
            primary = AudioStreamSource { videoId ->
                primaryCalls++
                ResolvedAudioStream(
                    videoId = videoId,
                    url = "https://primary.example/$videoId/$primaryCalls",
                    mimeType = "audio/mp4",
                    fileExtension = "m4a",
                    bitrateBps = 128_000,
                    expiresAtMs = nowMs + 60_000L,
                )
            },
            fallback = AudioStreamSource { null },
            nowProvider = { nowMs },
        )

        val first = resolver.resolve("abc")
        val second = resolver.resolve("abc")
        assertEquals(1, primaryCalls)
        assertEquals(first?.url, second?.url)

        nowMs += 61_000L
        val refreshed = resolver.resolve("abc")
        assertEquals(2, primaryCalls)
        assertEquals("https://primary.example/abc/2", refreshed?.url)

        resolver.invalidate("abc")
        val forced = resolver.resolve("abc")
        assertEquals(3, primaryCalls)
        assertEquals("https://primary.example/abc/3", forced?.url)
    }

    @Test
    fun `falls back to NewPipe source when primary throws IOException`() = runTest {
        var fallbackCalls = 0
        val resolver = StreamResolver(
            primary = AudioStreamSource { throw IOException("InnerTube 403") },
            fallback = AudioStreamSource { videoId ->
                fallbackCalls++
                ResolvedAudioStream(
                    videoId = videoId,
                    url = "https://newpipe.example/$videoId.opus",
                    mimeType = "audio/webm",
                    fileExtension = "opus",
                    bitrateBps = 160_000,
                )
            },
        )

        val stream = resolver.resolve("xyz")
        assertNotNull(stream)
        assertEquals(1, fallbackCalls)
        assertEquals("https://newpipe.example/xyz.opus", stream!!.url)
    }

    @Test(expected = CancellationException::class)
    fun `rethrows CancellationException without falling back`() = runTest {
        val resolver = StreamResolver(
            primary = AudioStreamSource { throw CancellationException("Cancelled") },
            fallback = AudioStreamSource {
                error("Fallback must not run on coroutine cancellation")
            },
        )
        resolver.resolve("abc")
    }
}
