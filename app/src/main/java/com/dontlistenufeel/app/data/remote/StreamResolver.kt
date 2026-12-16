package com.dontlistenufeel.app.data.remote

import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap

class StreamResolver(
    private val primary: AudioStreamSource,
    private val fallback: AudioStreamSource,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val cache = ConcurrentHashMap<String, ResolvedAudioStream>()

    suspend fun resolve(videoId: String, forceRefresh: Boolean = false): ResolvedAudioStream? {
        if (videoId.isBlank()) return null
        val now = nowProvider()
        if (!forceRefresh) {
            cache[videoId]?.let { cached ->
                if (!cached.isExpired(now)) return cached
                cache.remove(videoId)
            }
        }

        val resolved = runCatchingNonCancellable { primary.resolve(videoId) }
            ?: runCatchingNonCancellable { fallback.resolve(videoId) }

        if (resolved != null) {
            cache[videoId] = resolved
        }
        return resolved
    }

    fun invalidate(videoId: String) {
        cache.remove(videoId)
    }

    fun clearCache() {
        cache.clear()
    }

    private suspend inline fun <T> runCatchingNonCancellable(block: () -> T?): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Throwable) {
        null
    }
}
