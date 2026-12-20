package com.dontlistenufeel.app.data.cache

import com.dontlistenufeel.app.data.download.DownloadProgressState
import com.dontlistenufeel.app.data.remote.ResolvedAudioStream
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class ChunkedAudioDownloaderTest {
    private lateinit var server: MockWebServer
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        tempDir = Files.createTempDirectory("chunked-dl-test").toFile()
    }

    @After
    fun tearDown() {
        server.shutdown()
        tempDir.deleteRecursively()
    }

    private fun fakeM4aPayload(size: Int): ByteArray {
        val bytes = ByteArray(size) { i -> ((i * 31) and 0xFF).toByte() }
        // Valid ISO BMFF / M4A ftyp header at offset 4..7
        bytes[0] = 0x00
        bytes[1] = 0x00
        bytes[2] = 0x00
        bytes[3] = 0x18
        bytes[4] = 'f'.code.toByte()
        bytes[5] = 't'.code.toByte()
        bytes[6] = 'y'.code.toByte()
        bytes[7] = 'p'.code.toByte()
        bytes[8] = 'M'.code.toByte()
        bytes[9] = '4'.code.toByte()
        bytes[10] = 'A'.code.toByte()
        bytes[11] = ' '.code.toByte()
        return bytes
    }

    @Test
    fun `downloads full file across multiple Range chunks and reports progress`() = runTest {
        val payload = fakeM4aPayload(12_000)
        val rangeHeaders = mutableListOf<String>()
        val userAgents = mutableListOf<String>()

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val range = request.getHeader("Range") ?: return MockResponse().setResponseCode(400)
                rangeHeaders.add(range)
                request.getHeader("User-Agent")?.let { userAgents.add(it) }
                val match = Regex("""bytes=(\d+)-(\d+)""").matchEntire(range)!!
                val start = match.groupValues[1].toInt()
                val end = minOf(match.groupValues[2].toInt(), payload.lastIndex)
                val slice = payload.copyOfRange(start, end + 1)
                return MockResponse()
                    .setResponseCode(206)
                    .addHeader("Content-Range", "bytes $start-$end/${payload.size}")
                    .setBody(Buffer().write(slice))
            }
        }

        val target = File(tempDir, "song.m4a")
        val progressEvents = mutableListOf<Pair<Long, Long>>()
        val stream = ResolvedAudioStream(
            videoId = "vid1",
            url = server.url("/audio.m4a").toString(),
            mimeType = "audio/mp4",
            fileExtension = "m4a",
            bitrateBps = 128_000,
            contentLengthBytes = payload.size.toLong(),
            userAgent = "TestVR/1.0",
        )

        val result = ChunkedAudioDownloader.downloadToFile(
            okHttpClient = OkHttpClient(),
            stream = stream,
            targetFile = target,
            chunkBytes = 4_096L,
            onProgress = { dl, total -> progressEvents.add(dl to total) },
        )

        assertEquals(3, rangeHeaders.size)
        assertEquals("bytes=0-4095", rangeHeaders[0])
        assertEquals("bytes=4096-8191", rangeHeaders[1])
        assertEquals("bytes=8192-11999", rangeHeaders[2])
        assertTrue(userAgents.all { it == "TestVR/1.0" })
        assertArrayEquals(payload, result.readBytes())
        assertTrue(progressEvents.any { (dl, total) -> dl == payload.size.toLong() && total == payload.size.toLong() })
        assertFalse(File(tempDir, "song.m4a.part").exists())
    }

    @Test
    fun `rejects truncated response and deletes partial file`() = runTest {
        val payload = fakeM4aPayload(8_000)
        // Server returns only 2000 bytes even though the resolved stream reports 8000 bytes
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return MockResponse()
                    .setResponseCode(200)
                    .setBody(Buffer().write(payload.copyOfRange(0, 2_000)))
            }
        }

        val target = File(tempDir, "truncated.m4a")
        val stream = ResolvedAudioStream(
            videoId = "vid2",
            url = server.url("/truncated.m4a").toString(),
            mimeType = "audio/mp4",
            fileExtension = "m4a",
            bitrateBps = 128_000,
            contentLengthBytes = 8_000L,
        )

        var threw = false
        try {
            ChunkedAudioDownloader.downloadToFile(
                okHttpClient = OkHttpClient(),
                stream = stream,
                targetFile = target,
                chunkBytes = 4_096L,
            )
        } catch (_: IOException) {
            threw = true
        }

        assertTrue("Truncated stream must fail instead of saving corrupt audio", threw)
        assertFalse(target.exists())
        assertFalse(File(tempDir, "truncated.m4a.part").exists())
    }

    @Test
    fun `rejects HTML error page masquerading as audio`() = runTest {
        val html = "<html><body>403 Forbidden</body></html>".toByteArray()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(html))
        )

        val target = File(tempDir, "bad.m4a")
        val stream = ResolvedAudioStream(
            videoId = "vid3",
            url = server.url("/bad.m4a").toString(),
            mimeType = "audio/mp4",
            fileExtension = "m4a",
            bitrateBps = 128_000,
            contentLengthBytes = html.size.toLong(),
        )

        var threw = false
        try {
            ChunkedAudioDownloader.downloadToFile(
                okHttpClient = OkHttpClient(),
                stream = stream,
                targetFile = target,
            )
        } catch (_: IOException) {
            threw = true
        }

        assertTrue(threw)
        assertFalse(target.exists())
    }

    @Test
    fun `validates WebM EBML header and rejects mismatched container`() {
        val webmFile = File(tempDir, "track.webm")
        webmFile.writeBytes(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + ByteArray(32))
        assertTrue(ChunkedAudioDownloader.isValidAudioContainer(webmFile, "webm"))
        assertFalse(ChunkedAudioDownloader.isValidAudioContainer(webmFile, "m4a"))
    }

    @Test
    fun `DownloadProgressState computes overall batch progress and MB label`() {
        val state = DownloadProgressState(
            activeTrackIds = setOf("t1", "t2"),
            trackProgress = mapOf("t1" to 0.5f),
            currentTrackId = "t1",
            currentBytesDownloaded = 2L * 1024L * 1024L,
            currentTotalBytes = 4L * 1024L * 1024L,
            batchLabel = "My Mix",
            batchCompleted = 1,
            batchTotal = 4,
        )
        assertTrue(state.isDownloading)
        assertTrue(state.isBatchRunning)
        assertEquals(0.375f, state.overallProgress, 0.001f)
        assertEquals("50% · 2.0 MB / 4.0 MB", state.formattedBytesLabel())
    }
}
