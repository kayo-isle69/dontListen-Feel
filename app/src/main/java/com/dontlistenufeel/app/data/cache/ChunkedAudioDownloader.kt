package com.dontlistenufeel.app.data.cache

import com.dontlistenufeel.app.data.remote.InnerTubeClient
import com.dontlistenufeel.app.data.remote.ResolvedAudioStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile

/**
 * Downloads YouTube / HTTP audio streams reliably using chunked HTTP Range requests.
 * Single un-ranged GETs to googlevideo.com adaptive streams are heavily throttled and frequently
 * drop mid-stream, leaving half-downloaded files that fail playback partway through.
 */
object ChunkedAudioDownloader {
    const val DEFAULT_CHUNK_BYTES: Long = 512L * 1024L
    private const val BUFFER_BYTES = 32 * 1024
    private const val MAX_CHUNK_RETRIES = 3
    private val CONTENT_RANGE_TOTAL_REGEX = Regex("""bytes\s+\d+-\d+/(\d+)""")

    suspend fun downloadToFile(
        okHttpClient: OkHttpClient,
        stream: ResolvedAudioStream,
        targetFile: File,
        chunkBytes: Long = DEFAULT_CHUNK_BYTES,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File {
        targetFile.parentFile?.mkdirs()
        val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
        if (partFile.exists()) partFile.delete()

        val userAgent = stream.userAgent?.takeIf { it.isNotBlank() }
            ?: InnerTubeClient.ANDROID_VR_USER_AGENT

        var expectedTotal = stream.contentLengthBytes?.takeIf { it > 0L } ?: -1L
        var downloaded = 0L

        try {
            FileOutputStream(partFile).use { output ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val rangeEnd = if (expectedTotal > 0L) {
                        minOf(downloaded + chunkBytes - 1L, expectedTotal - 1L)
                    } else {
                        downloaded + chunkBytes - 1L
                    }

                    val chunkResult = fetchRangeChunkWithRetry(
                        okHttpClient = okHttpClient,
                        url = stream.url,
                        userAgent = userAgent,
                        rangeStart = downloaded,
                        rangeEnd = rangeEnd,
                        output = output,
                        expectedTotalHint = expectedTotal,
                        onChunkBytes = { newlyWritten, discoveredTotal ->
                            val reportedTotal = when {
                                discoveredTotal > 0L -> discoveredTotal
                                expectedTotal > 0L -> expectedTotal
                                else -> -1L
                            }
                            onProgress(downloaded + newlyWritten, reportedTotal)
                        },
                    )

                    if (chunkResult.totalLength > 0L) {
                        expectedTotal = chunkResult.totalLength
                    }
                    downloaded += chunkResult.bytesWritten
                    onProgress(downloaded, expectedTotal)

                    if (chunkResult.fullResponseComplete) {
                        break
                    }
                    if (expectedTotal > 0L && downloaded >= expectedTotal) {
                        break
                    }
                    if (chunkResult.bytesWritten <= 0L) {
                        throw IOException("Empty partial audio chunk at offset $downloaded")
                    }
                }
                output.flush()
            }

            if (downloaded <= 0L || partFile.length() <= 0L) {
                throw IOException("Downloaded audio file is empty")
            }
            if (expectedTotal > 0L && partFile.length() != expectedTotal) {
                throw IOException(
                    "Incomplete audio download (${partFile.length()} of $expectedTotal bytes)"
                )
            }
            if (!isValidAudioContainer(partFile, stream.fileExtension)) {
                throw IOException("Downloaded data is not a valid ${stream.fileExtension} audio file")
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            return targetFile
        } catch (cancelled: CancellationException) {
            runCatching { partFile.delete() }
            throw cancelled
        } catch (error: Throwable) {
            runCatching { partFile.delete() }
            throw error
        }
    }

    private data class ChunkFetchResult(
        val bytesWritten: Long,
        val totalLength: Long,
        val fullResponseComplete: Boolean,
    )

    private suspend fun fetchRangeChunkWithRetry(
        okHttpClient: OkHttpClient,
        url: String,
        userAgent: String,
        rangeStart: Long,
        rangeEnd: Long,
        output: FileOutputStream,
        expectedTotalHint: Long,
        onChunkBytes: (bytesWrittenSoFarInChunk: Long, discoveredTotal: Long) -> Unit,
    ): ChunkFetchResult {
        var lastError: Throwable? = null
        val channelPosBeforeChunk = output.channel.position()

        for (attempt in 1..MAX_CHUNK_RETRIES) {
            currentCoroutineContext().ensureActive()
            // Rewind file position before retrying a partial chunk so bytes are never duplicated.
            output.channel.position(channelPosBeforeChunk)
            output.channel.truncate(channelPosBeforeChunk)

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Range", "bytes=$rangeStart-$rangeEnd")
                .header("Accept", "*/*")
                .build()

            val call = okHttpClient.newCall(request)
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause != null) call.cancel()
            }

            try {
                return call.execute().use { response ->
                    currentCoroutineContext().ensureActive()
                    if (response.code == 416 && rangeStart > 0L) {
                        return@use ChunkFetchResult(
                            bytesWritten = 0L,
                            totalLength = expectedTotalHint,
                            fullResponseComplete = true,
                        )
                    }
                    if (!response.isSuccessful) {
                        throw IOException("Audio chunk HTTP ${response.code} at byte $rangeStart")
                    }

                    val body = response.body ?: throw IOException("Empty audio response body")
                    val contentLength = body.contentLength()
                    val isPartial = response.code == 206
                    val parsedRangeTotal = parseTotalFromContentRange(response.header("Content-Range"))
                    val discoveredTotal = when {
                        isPartial && parsedRangeTotal > 0L -> parsedRangeTotal
                        !isPartial && contentLength > 0L -> maxOf(contentLength, expectedTotalHint)
                        else -> expectedTotalHint
                    }

                    if (!isPartial && rangeStart > 0L) {
                        throw IOException("Server ignored Range header at offset $rangeStart (HTTP ${response.code})")
                    }

                    val buffer = ByteArray(BUFFER_BYTES)
                    var chunkWritten = 0L
                    body.byteStream().use { input ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (read > 0) {
                                output.write(buffer, 0, read)
                                chunkWritten += read
                                onChunkBytes(chunkWritten, discoveredTotal)
                            }
                        }
                    }

                    // Verify we received every byte the server promised for this chunk/response.
                    if (contentLength > 0L && chunkWritten != contentLength) {
                        throw IOException(
                            "Truncated chunk at offset $rangeStart (got $chunkWritten of $contentLength bytes)"
                        )
                    }

                    ChunkFetchResult(
                        bytesWritten = chunkWritten,
                        totalLength = discoveredTotal,
                        fullResponseComplete = !isPartial,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                currentCoroutineContext().ensureActive()
                lastError = error
                if (attempt < MAX_CHUNK_RETRIES) {
                    delay(350L * attempt)
                }
            } finally {
                cancelHandle?.dispose()
            }
        }
        throw lastError ?: IOException("Failed to fetch audio chunk at offset $rangeStart")
    }

    internal fun parseTotalFromContentRange(header: String?): Long {
        if (header.isNullOrBlank()) return -1L
        return CONTENT_RANGE_TOTAL_REGEX.find(header)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: -1L
    }

    /**
     * Checks leading container magic bytes so HTML/JSON error pages or corrupted headers
     * are never promoted as playable audio files.
     */
    fun isValidAudioContainer(file: File, ext: String): Boolean {
        if (!file.exists() || file.length() < 16L) return false
        val header = ByteArray(16)
        val bytesRead = runCatching {
            RandomAccessFile(file, "r").use { raf -> raf.read(header) }
        }.getOrDefault(0)
        if (bytesRead < 12) return false

        // Reject obvious HTML/JSON/XML error payloads masquerading as audio
        val prefixAscii = String(header, 0, minOf(bytesRead, 12), Charsets.US_ASCII).trimStart()
        if (prefixAscii.startsWith("<") || prefixAscii.startsWith("{")) return false

        return when (ext.lowercase()) {
            "m4a", "mp4" -> {
                // ISO Base Media File Format: bytes 4..7 == "ftyp"
                header[4] == 'f'.code.toByte() &&
                    header[5] == 't'.code.toByte() &&
                    header[6] == 'y'.code.toByte() &&
                    header[7] == 'p'.code.toByte()
            }
            "webm" -> {
                // EBML header magic: 1A 45 DF A3
                (header[0].toInt() and 0xFF) == 0x1A &&
                    (header[1].toInt() and 0xFF) == 0x45 &&
                    (header[2].toInt() and 0xFF) == 0xDF &&
                    (header[3].toInt() and 0xFF) == 0xA3
            }
            "ogg", "opus" -> {
                // Ogg capture pattern: "OggS" (also allow EBML for legacy .opus cached files if any)
                (header[0] == 'O'.code.toByte() &&
                    header[1] == 'g'.code.toByte() &&
                    header[2] == 'g'.code.toByte() &&
                    header[3] == 'S'.code.toByte()) ||
                    ((header[0].toInt() and 0xFF) == 0x1A &&
                        (header[1].toInt() and 0xFF) == 0x45 &&
                        (header[2].toInt() and 0xFF) == 0xDF &&
                        (header[3].toInt() and 0xFF) == 0xA3)
            }
            "mp3" -> {
                // ID3 tag or MPEG frame sync (0xFF 0xE0 mask)
                (header[0] == 'I'.code.toByte() &&
                    header[1] == 'D'.code.toByte() &&
                    header[2] == '3'.code.toByte()) ||
                    ((header[0].toInt() and 0xFF) == 0xFF &&
                        (header[1].toInt() and 0xE0) == 0xE0)
            }
            else -> true
        }
    }
}
