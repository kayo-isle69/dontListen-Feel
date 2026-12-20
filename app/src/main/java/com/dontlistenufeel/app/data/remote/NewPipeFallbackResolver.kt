package com.dontlistenufeel.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.util.concurrent.atomic.AtomicBoolean

class NewPipeFallbackResolver(
    private val okHttpClient: OkHttpClient,
) : AudioStreamSource {

    override suspend fun resolve(videoId: String): ResolvedAudioStream? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        ensureInitialized()
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        val best = info.audioStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.isNotBlank() }
            .maxWithOrNull(
                compareBy<org.schabi.newpipe.extractor.stream.AudioStream> { stream ->
                    when (stream.format) {
                        MediaFormat.M4A -> 2
                        MediaFormat.WEBMA_OPUS, MediaFormat.WEBMA, MediaFormat.OPUS -> 1
                        else -> 0
                    }
                }.thenBy { it.averageBitrate }
            ) ?: return@withContext null

        val format = best.format
        val ext = when (format) {
            MediaFormat.M4A -> "m4a"
            MediaFormat.WEBMA_OPUS, MediaFormat.WEBMA -> "webm"
            MediaFormat.OPUS -> "ogg"
            else -> format?.suffix ?: "m4a"
        }

        ResolvedAudioStream(
            videoId = videoId,
            url = best.content,
            mimeType = format?.mimeType ?: "audio/mp4",
            fileExtension = ext,
            bitrateBps = best.averageBitrate.coerceAtLeast(0) * 1000,
            contentLengthBytes = best.itagItem?.contentLength?.takeIf { it > 0L },
        )
    }

    private fun ensureInitialized() {
        if (initialized.get()) return
        synchronized(initLock) {
            if (!initialized.get()) {
                NewPipe.init(OkHttpNewPipeDownloader(okHttpClient))
                initialized.set(true)
            }
        }
    }

    companion object {
        private val initLock = Any()
        private val initialized = AtomicBoolean(false)
    }
}
