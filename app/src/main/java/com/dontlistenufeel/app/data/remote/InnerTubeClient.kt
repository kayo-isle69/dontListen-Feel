package com.dontlistenufeel.app.data.remote

import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.local.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

data class ArtistCard(
    val name: String,
    val artworkUrl: String? = null,
    val subtitle: String? = null,
    val browseId: String? = null,
)

class InnerTubeClient(
    private val okHttpClient: OkHttpClient,
    private val baseUrl: String = DEFAULT_MUSIC_BASE_URL,
    private val json: Json = defaultJson,
) : AudioStreamSource {

    suspend fun searchSongs(query: String): List<TrackEntity> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val payload = buildJsonObject {
            put("context", webRemixContext())
            put("query", trimmed)
            put("params", SONGS_FILTER_PARAMS)
        }
        val root = postJson("$baseUrl/youtubei/v1/search?prettyPrint=false", payload, WEB_REMIX_HEADERS)
        parseTrackItems(root)
    }

    suspend fun searchArtists(query: String): List<ArtistCard> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val payload = buildJsonObject {
            put("context", webRemixContext())
            put("query", trimmed)
            put("params", ARTISTS_FILTER_PARAMS)
        }
        val root = postJson("$baseUrl/youtubei/v1/search?prettyPrint=false", payload, WEB_REMIX_HEADERS)
        parseArtistItems(root)
    }

    suspend fun fetchHomeQuickPicks(): List<TrackEntity> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("context", webRemixContext())
            put("browseId", "FEmusic_home")
        }
        val root = postJson("$baseUrl/youtubei/v1/browse?prettyPrint=false", payload, WEB_REMIX_HEADERS)
        parseTrackItems(root).take(30)
    }

    suspend fun fetchExploreTrending(): List<TrackEntity> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("context", webRemixContext())
            put("browseId", "FEmusic_charts")
        }
        val root = runCatching {
            postJson("$baseUrl/youtubei/v1/browse?prettyPrint=false", payload, WEB_REMIX_HEADERS)
        }.getOrElse {
            val homePayload = buildJsonObject {
                put("context", webRemixContext())
                put("browseId", "FEmusic_home")
            }
            postJson("$baseUrl/youtubei/v1/browse?prettyPrint=false", homePayload, WEB_REMIX_HEADERS)
        }
        val tracks = parseTrackItems(root)
        if (tracks.isNotEmpty()) tracks.take(30) else searchSongs("top hits global 2026")
    }

    suspend fun fetchRadioUpNext(videoId: String): List<TrackEntity> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()
        val payload = buildJsonObject {
            put("context", webRemixContext())
            put("videoId", videoId)
            put("playlistId", "RDAMVM$videoId")
            put("isAudioOnly", true)
        }
        val root = postJson("$baseUrl/youtubei/v1/next?prettyPrint=false", payload, WEB_REMIX_HEADERS)
        parseRadioTracks(root).filter { it.streamId != videoId }
    }

    override suspend fun resolve(videoId: String): ResolvedAudioStream? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        val payload = buildJsonObject {
            put("context", androidVrContext())
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val root = postJson("$baseUrl/youtubei/v1/player?prettyPrint=false", payload, ANDROID_VR_HEADERS)
        parsePlayerAudioStream(videoId, root)
    }

    private fun postJson(
        url: String,
        body: JsonObject,
        headers: Map<String, String>,
    ): JsonElement {
        val requestBody = body.toString().toRequestBody(JSON_MEDIA_TYPE)
        val reqBuilder = Request.Builder()
            .url(url)
            .post(requestBody)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("InnerTube HTTP ${response.code} for $url")
            }
            val raw = response.body?.string().orEmpty()
            if (raw.isBlank()) throw IOException("Empty InnerTube response for $url")
            return json.parseToJsonElement(raw)
        }
    }

    private fun webRemixContext(): JsonObject = buildJsonObject {
        putJsonObject("client") {
            put("clientName", "WEB_REMIX")
            put("clientVersion", "1.20260101.01.00")
            put("hl", "en")
            put("gl", "US")
        }
    }

    private fun androidVrContext(): JsonObject = buildJsonObject {
        putJsonObject("client") {
            put("clientName", "ANDROID_VR")
            put("clientVersion", "1.61.48")
            put("deviceMake", "Oculus")
            put("deviceModel", "Quest 3")
            put("osName", "Android")
            put("osVersion", "12L")
            put("androidSdkVersion", 32)
            put("hl", "en")
            put("gl", "US")
        }
    }

    internal fun parseArtistItems(root: JsonElement): List<ArtistCard> {
        val found = LinkedHashMap<String, ArtistCard>()
        collectNodes(root) { obj ->
            obj["musicResponsiveListItemRenderer"]?.asObjectOrNull()?.let { renderer ->
                parseResponsiveArtistItem(renderer)?.let { artist ->
                    found.putIfAbsent(artist.name.lowercase(), artist)
                }
            }
            obj["musicCardShelfRenderer"]?.asObjectOrNull()?.let { shelf ->
                val title = shelf["title"]?.let(::extractRunsText)?.takeIf { it.isNotBlank() }
                val subtitle = shelf["subtitle"]?.let(::extractRunsText)
                val thumb = extractBestThumbnail(shelf["thumbnail"])
                if (title != null && (subtitle == null || subtitle.contains("Artist", ignoreCase = true) || subtitle.contains("subscriber", ignoreCase = true))) {
                    found.putIfAbsent(title.lowercase(), ArtistCard(name = title, artworkUrl = thumb, subtitle = subtitle))
                }
            }
        }
        return found.values.toList()
    }

    private fun parseResponsiveArtistItem(renderer: JsonObject): ArtistCard? {
        val columns = renderer["flexColumns"]?.asArrayOrNull().orEmpty()
        val name = columns.getOrNull(0)
            ?.asObjectOrNull()
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.asObjectOrNull()
            ?.get("text")?.let(::extractRunsText)
            ?.takeIf { it.isNotBlank() } ?: return null

        val subtitle = columns.getOrNull(1)
            ?.asObjectOrNull()
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.asObjectOrNull()
            ?.get("text")?.let(::extractRunsText)

        val browseId = renderer["navigationEndpoint"]?.asObjectOrNull()
            ?.get("browseEndpoint")?.asObjectOrNull()
            ?.get("browseId")?.asStringOrNull()

        return ArtistCard(
            name = name,
            artworkUrl = extractBestThumbnail(renderer["thumbnail"]),
            subtitle = subtitle,
            browseId = browseId,
        )
    }

    internal fun parseTrackItems(root: JsonElement): List<TrackEntity> {
        val found = LinkedHashMap<String, TrackEntity>()
        collectNodes(root) { obj ->
            obj["musicResponsiveListItemRenderer"]?.asObjectOrNull()?.let { renderer ->
                parseResponsiveListItem(renderer)?.let { track ->
                    found.putIfAbsent(track.id, track)
                }
            }
            obj["musicTwoRowItemRenderer"]?.asObjectOrNull()?.let { renderer ->
                parseTwoRowItem(renderer)?.let { track ->
                    found.putIfAbsent(track.id, track)
                }
            }
        }
        return found.values.toList()
    }

    internal fun parseRadioTracks(root: JsonElement): List<TrackEntity> {
        val found = LinkedHashMap<String, TrackEntity>()
        collectNodes(root) { obj ->
            obj["playlistPanelVideoRenderer"]?.asObjectOrNull()?.let { renderer ->
                parsePlaylistPanelItem(renderer)?.let { track ->
                    found.putIfAbsent(track.id, track)
                }
            }
        }
        return found.values.toList()
    }

    internal fun parsePlayerAudioStream(
        videoId: String,
        root: JsonElement,
        nowMs: Long = System.currentTimeMillis(),
    ): ResolvedAudioStream? {
        val streamingData = root.asObjectOrNull()?.get("streamingData")?.asObjectOrNull() ?: return null
        val formats = streamingData["adaptiveFormats"]?.asArrayOrNull() ?: return null

        val candidates = formats.mapNotNull { item ->
            val obj = item.asObjectOrNull() ?: return@mapNotNull null
            val mimeType = obj["mimeType"]?.asStringOrNull() ?: return@mapNotNull null
            if (!mimeType.startsWith("audio/")) return@mapNotNull null
            val url = obj["url"]?.asStringOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val bitrate = obj["bitrate"]?.asIntOrNull() ?: obj["averageBitrate"]?.asIntOrNull() ?: 0
            val contentLength = obj["contentLength"]?.asLongOrNull()
            val cleanMime = mimeType.substringBefore(';').trim()
            val ext = when {
                cleanMime.contains("mp4") -> "m4a"
                cleanMime.contains("webm") -> "webm"
                cleanMime.contains("ogg") -> "ogg"
                else -> "m4a"
            }
            ResolvedAudioStream(
                videoId = videoId,
                url = url,
                mimeType = cleanMime,
                fileExtension = ext,
                bitrateBps = bitrate,
                contentLengthBytes = contentLength,
                userAgent = ANDROID_VR_USER_AGENT,
                expiresAtMs = nowMs + ResolvedAudioStream.DEFAULT_TTL_MS,
            )
        }

        // Prefer M4A (universal Android tagging & playback) or Opus at highest bitrate
        return candidates.maxWithOrNull(
            compareBy<ResolvedAudioStream> { if (it.fileExtension == "m4a") 1 else 0 }
                .thenBy { it.bitrateBps }
        )
    }

    private fun parseResponsiveListItem(renderer: JsonObject): TrackEntity? {
        val videoId = extractVideoId(renderer) ?: return null
        val columns = renderer["flexColumns"]?.asArrayOrNull().orEmpty()
        val title = columns.getOrNull(0)
            ?.asObjectOrNull()
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.asObjectOrNull()
            ?.get("text")?.let(::extractRunsText)
            ?.takeIf { it.isNotBlank() } ?: return null

        val metaRuns = columns.getOrNull(1)
            ?.asObjectOrNull()
            ?.get("musicResponsiveListItemFlexColumnRenderer")?.asObjectOrNull()
            ?.get("text")?.asObjectOrNull()
            ?.get("runs")?.asArrayOrNull()
            ?.mapNotNull { it.asObjectOrNull()?.get("text")?.asStringOrNull()?.trim() }
            ?.filter { it.isNotEmpty() && it != "•" && it != "·" }
            .orEmpty()

        val durationRaw = metaRuns.lastOrNull { DURATION_REGEX.matches(it) }
            ?: renderer["fixedColumns"]?.asArrayOrNull()
                ?.firstOrNull()?.asObjectOrNull()
                ?.get("musicResponsiveListItemFixedColumnRenderer")?.asObjectOrNull()
                ?.get("text")?.let(::extractRunsText)
                ?.takeIf { DURATION_REGEX.matches(it) }

        val nonDurationMeta = metaRuns.filterNot { it == durationRaw || it.equals("Song", ignoreCase = true) || it.equals("Video", ignoreCase = true) }
        val artist = nonDurationMeta.firstOrNull()?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
        val album = nonDurationMeta.getOrNull(1)?.takeUnless { it.contains("plays", ignoreCase = true) || it.contains("views", ignoreCase = true) }

        return TrackEntity(
            id = "yt_$videoId",
            title = title,
            artist = artist,
            album = album,
            durationMs = durationRaw?.let(::parseDurationToMs) ?: 0L,
            artworkUrl = extractBestThumbnail(renderer["thumbnail"]),
            source = TrackSource.YOUTUBE_MUSIC,
            streamId = videoId,
        )
    }

    private fun parseTwoRowItem(renderer: JsonObject): TrackEntity? {
        val videoId = renderer["navigationEndpoint"]?.asObjectOrNull()
            ?.get("watchEndpoint")?.asObjectOrNull()
            ?.get("videoId")?.asStringOrNull()
            ?: extractVideoId(renderer)
            ?: return null

        val title = renderer["title"]?.let(::extractRunsText)?.takeIf { it.isNotBlank() } ?: return null
        val subtitleRuns = renderer["subtitle"]?.asObjectOrNull()
            ?.get("runs")?.asArrayOrNull()
            ?.mapNotNull { it.asObjectOrNull()?.get("text")?.asStringOrNull()?.trim() }
            ?.filter { it.isNotEmpty() && it != "•" && it != "·" && !it.equals("Song", ignoreCase = true) }
            .orEmpty()

        val artist = subtitleRuns.firstOrNull()?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
        val album = subtitleRuns.getOrNull(1)

        return TrackEntity(
            id = "yt_$videoId",
            title = title,
            artist = artist,
            album = album,
            durationMs = 0L,
            artworkUrl = extractBestThumbnail(renderer["thumbnailRenderer"]),
            source = TrackSource.YOUTUBE_MUSIC,
            streamId = videoId,
        )
    }

    private fun parsePlaylistPanelItem(renderer: JsonObject): TrackEntity? {
        val videoId = renderer["videoId"]?.asStringOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val title = renderer["title"]?.let(::extractRunsText)?.takeIf { it.isNotBlank() } ?: return null
        val artist = renderer["shortBylineText"]?.let(::extractRunsText)
            ?: renderer["longBylineText"]?.let(::extractRunsText)
            ?: "Unknown Artist"
        val durationMs = renderer["lengthText"]?.let(::extractRunsText)?.let(::parseDurationToMs) ?: 0L

        return TrackEntity(
            id = "yt_$videoId",
            title = title,
            artist = artist.substringBefore(" • ").trim().ifBlank { "Unknown Artist" },
            durationMs = durationMs,
            artworkUrl = extractBestThumbnail(renderer["thumbnail"]),
            source = TrackSource.YOUTUBE_MUSIC,
            streamId = videoId,
        )
    }

    private fun extractVideoId(renderer: JsonObject): String? {
        renderer["playlistItemData"]?.asObjectOrNull()?.get("videoId")?.asStringOrNull()?.let { return it }
        var found: String? = null
        collectNodes(renderer) { obj ->
            if (found != null) return@collectNodes
            val watchId = obj["watchEndpoint"]?.asObjectOrNull()?.get("videoId")?.asStringOrNull()
            if (!watchId.isNullOrBlank()) {
                found = watchId
            }
        }
        return found
    }

    private fun extractBestThumbnail(node: JsonElement?): String? {
        if (node == null) return null
        var bestUrl: String? = null
        var bestWidth = -1
        collectNodes(node) { obj ->
            obj["thumbnails"]?.asArrayOrNull()?.forEach { thumb ->
                val tObj = thumb.asObjectOrNull() ?: return@forEach
                val url = tObj["url"]?.asStringOrNull()?.takeIf { it.startsWith("http") } ?: return@forEach
                val width = tObj["width"]?.asIntOrNull() ?: 0
                if (width >= bestWidth) {
                    bestWidth = width
                    bestUrl = url
                }
            }
        }
        return bestUrl
    }

    private fun extractRunsText(node: JsonElement): String? {
        val obj = node.asObjectOrNull() ?: return null
        obj["simpleText"]?.asStringOrNull()?.let { return it.trim() }
        val runs = obj["runs"]?.asArrayOrNull() ?: return null
        return runs.mapNotNull { it.asObjectOrNull()?.get("text")?.asStringOrNull() }
            .joinToString("")
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    private fun collectNodes(element: JsonElement, onObject: (JsonObject) -> Unit) {
        when (element) {
            is JsonObject -> {
                onObject(element)
                element.values.forEach { collectNodes(it, onObject) }
            }
            is JsonArray -> element.forEach { collectNodes(it, onObject) }
            is JsonPrimitive -> Unit
        }
    }

    private fun JsonElement.asObjectOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement.asArrayOrNull(): JsonArray? = this as? JsonArray
    private fun JsonElement.asStringOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement.asIntOrNull(): Int? = (this as? JsonPrimitive)?.intOrNull
    private fun JsonElement.asLongOrNull(): Long? =
        (this as? JsonPrimitive)?.longOrNull ?: (this as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

    companion object {
        const val DEFAULT_MUSIC_BASE_URL = "https://music.youtube.com"
        private const val SONGS_FILTER_PARAMS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        private const val ARTISTS_FILTER_PARAMS = "EgWKAQIgAWoKEAkQBRAKEAMQBA%3D%3D"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val DURATION_REGEX = Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?$")

        private val WEB_REMIX_HEADERS = mapOf(
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            "Origin" to "https://music.youtube.com",
            "Referer" to "https://music.youtube.com/",
            "X-YouTube-Client-Name" to "67",
            "X-YouTube-Client-Version" to "1.20260101.01.00",
        )

        const val ANDROID_VR_USER_AGENT =
            "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"

        private val ANDROID_VR_HEADERS = mapOf(
            "User-Agent" to ANDROID_VR_USER_AGENT,
            "X-YouTube-Client-Name" to "28",
            "X-YouTube-Client-Version" to "1.61.48",
        )

        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun parseDurationToMs(raw: String): Long {
            val parts = raw.trim().split(":").mapNotNull { it.toLongOrNull() }
            return when (parts.size) {
                2 -> (parts[0] * 60L + parts[1]) * 1000L
                3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
                else -> 0L
            }
        }
    }
}
