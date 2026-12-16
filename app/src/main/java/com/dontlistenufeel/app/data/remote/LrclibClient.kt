package com.dontlistenufeel.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

data class LyricLine(
    val timestampMs: Long,
    val text: String,
)

@Serializable
data class LrclibResponse(
    val id: Long? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
    val instrumental: Boolean = false,
)

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?]")

    fun parse(lrc: String): List<LyricLine> {
        val parsed = mutableListOf<LyricLine>()
        lrc.lineSequence().forEach { rawLine ->
            val matches = TIMESTAMP_REGEX.findAll(rawLine).toList()
            if (matches.isEmpty()) return@forEach
            val text = rawLine.replace(TIMESTAMP_REGEX, "").trim()
            if (text.isEmpty()) return@forEach
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: continue
                val sec = m.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                parsed.add(LyricLine(timestampMs = (min * 60L + sec) * 1000L + ms, text = text))
            }
        }
        return parsed.sortedBy { it.timestampMs }
    }

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            if (lines[i].timestampMs <= positionMs + 150L) {
                active = i
            } else {
                break
            }
        }
        return active
    }
}

class LrclibClient(
    private val okHttpClient: OkHttpClient,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) {
    suspend fun fetchLyrics(
        title: String,
        artist: String,
        durationMs: Long = 0L,
    ): LrclibResponse? = withContext(Dispatchers.IO) {
        val getUrl = "$baseUrl/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .apply {
                if (durationMs > 0L) addQueryParameter("duration", (durationMs / 1000L).toString())
            }
            .build()

        executeGet(getUrl.toString())?.let { body ->
            return@withContext json.decodeFromString<LrclibResponse>(body)
        }

        // Fallback to fuzzy LRCLIB search if exact match returns 404
        val searchUrl = "$baseUrl/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$title $artist".trim())
            .build()

        val searchBody = executeGet(searchUrl.toString()) ?: return@withContext null
        val list = json.decodeFromString<List<LrclibResponse>>(searchBody)
        list.firstOrNull { !it.syncedLyrics.isNullOrBlank() } ?: list.firstOrNull()
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "DontListenUFeel/0.1.0 (https://github.com/dontListen-Feel)")
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (response.code == 404) return null
            if (!response.isSuccessful) throw IOException("LRCLIB HTTP ${response.code}")
            return response.body?.string()?.takeIf { it.isNotBlank() }
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://lrclib.net"
    }
}
