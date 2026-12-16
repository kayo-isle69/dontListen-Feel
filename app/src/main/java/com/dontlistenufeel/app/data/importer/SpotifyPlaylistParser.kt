package com.dontlistenufeel.app.data.importer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

data class ImportedTrackStub(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long = 0L,
)

data class ParsedExternalPlaylist(
    val name: String,
    val tracks: List<ImportedTrackStub>,
    val sourceTag: String,
)

class SpotifyPlaylistParser(
    private val okHttpClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true; isLenient = true },
) {
    suspend fun fetchPublicSpotifyPlaylist(urlOrId: String): ParsedExternalPlaylist = withContext(Dispatchers.IO) {
        val playlistId = extractSpotifyPlaylistId(urlOrId)
            ?: throw IllegalArgumentException("Invalid Spotify playlist URL. Paste a public open.spotify.com/playlist/... link.")

        val embedUrl = "https://open.spotify.com/embed/playlist/$playlistId"
        val request = Request.Builder()
            .url(embedUrl)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        val html = okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Spotify embed HTTP ${response.code}. Make sure the playlist is public (or import via CSV).")
            }
            response.body?.string().orEmpty()
        }
        parseEmbedHtml(html)
    }

    internal fun parseEmbedHtml(html: String): ParsedExternalPlaylist {
        val match = NEXT_DATA_REGEX.find(html)
            ?: throw IOException("Could not find playlist data in Spotify page. Try exporting as CSV via Exportify.")
        val rawJson = match.groupValues[1]
        val root = json.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IOException("Unexpected Spotify embed format.")

        val entity = root["props"]?.asObj()
            ?.get("pageProps")?.asObj()
            ?.get("state")?.asObj()
            ?.get("data")?.asObj()
            ?.get("entity")?.asObj()
            ?: throw IOException("Spotify playlist appears private or unavailable. Export as CSV to import private playlists.")

        val name = entity["name"]?.asStr()?.ifBlank { "Spotify Playlist" } ?: "Spotify Playlist"
        val rawList = entity["trackList"] as? JsonArray ?: JsonArray(emptyList())
        val tracks = rawList.mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val title = obj["title"]?.asStr()?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val artist = obj["subtitle"]?.asStr()?.replace('\u00A0', ' ')?.trim()?.ifBlank { "Unknown Artist" }
                ?: "Unknown Artist"
            val durationMs = obj["duration"]?.asLong() ?: 0L
            ImportedTrackStub(title = title, artist = artist, durationMs = durationMs)
        }
        if (tracks.isEmpty()) {
            throw IOException("No tracks found in this Spotify playlist.")
        }
        return ParsedExternalPlaylist(
            name = name,
            tracks = tracks,
            sourceTag = "Spotify URL",
        )
    }

    fun parseCsv(csvContent: String, defaultName: String = "Imported Playlist"): ParsedExternalPlaylist {
        val rows = parseCsvRows(csvContent)
        if (rows.size < 2) {
            throw IllegalArgumentException("CSV file is empty or missing track rows.")
        }

        val headers = rows.first().map { it.trim().trimStart('\uFEFF').lowercase() }
        val titleIdx = headers.indexOfFirst { it in TITLE_HEADERS }
        val artistIdx = headers.indexOfFirst { it in ARTIST_HEADERS }
        val albumIdx = headers.indexOfFirst { it in ALBUM_HEADERS }
        val durationIdx = headers.indexOfFirst { it in DURATION_HEADERS }

        if (titleIdx < 0) {
            throw IllegalArgumentException("CSV must have a 'Track Name' or 'Title' column (Exportify format).")
        }

        val tracks = rows.drop(1).mapNotNull { cols ->
            val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            val artist = cols.getOrNull(artistIdx)?.trim()?.replace(';', ',')?.ifBlank { "Unknown Artist" }
                ?: "Unknown Artist"
            val album = if (albumIdx >= 0) cols.getOrNull(albumIdx)?.trim()?.takeIf { it.isNotEmpty() } else null
            val durationRaw = if (durationIdx >= 0) cols.getOrNull(durationIdx)?.trim().orEmpty() else ""
            val durationMs = parseCsvDurationMs(durationRaw)
            ImportedTrackStub(title = title, artist = artist, album = album, durationMs = durationMs)
        }

        if (tracks.isEmpty()) {
            throw IllegalArgumentException("No valid tracks found in CSV.")
        }

        return ParsedExternalPlaylist(
            name = defaultName.substringBeforeLast('.').ifBlank { "Imported Playlist" },
            tracks = tracks,
            sourceTag = "Spotify CSV",
        )
    }

    private fun parseCsvDurationMs(raw: String): Long {
        if (raw.isBlank()) return 0L
        raw.toLongOrNull()?.let { numeric ->
            return if (numeric > 10_000L) numeric else numeric * 1000L
        }
        val parts = raw.split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }

    private fun kotlinx.serialization.json.JsonElement.asObj(): JsonObject? = this as? JsonObject
    private fun kotlinx.serialization.json.JsonElement.asStr(): String? = (this as? JsonPrimitive)?.contentOrNull
    private fun kotlinx.serialization.json.JsonElement.asLong(): Long? =
        (this as? JsonPrimitive)?.longOrNull ?: (this as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

    companion object {
        private val SPOTIFY_URL_REGEX = Regex("(?:playlist/|spotify:playlist:)([A-Za-z0-9]{10,40})")
        private val NEXT_DATA_REGEX = Regex(
            "<script[^>]*id=\"__NEXT_DATA__\"[^>]*>(.*?)</script>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )

        private val TITLE_HEADERS = setOf("track name", "title", "song", "name", "track")
        private val ARTIST_HEADERS = setOf("artist name(s)", "artist name", "artist", "artists")
        private val ALBUM_HEADERS = setOf("album name", "album")
        private val DURATION_HEADERS = setOf("duration (ms)", "track duration (ms)", "duration_ms", "duration")

        fun extractSpotifyPlaylistId(input: String): String? =
            SPOTIFY_URL_REGEX.find(input.trim())?.groupValues?.getOrNull(1)

        /** RFC-4180 compliant CSV parser supporting quoted commas, newlines, and escaped double quotes. */
        internal fun parseCsvRows(input: String): List<List<String>> {
            val rows = mutableListOf<List<String>>()
            val currentRow = mutableListOf<String>()
            val field = StringBuilder()
            var inQuotes = false
            var i = 0

            while (i < input.length) {
                val c = input[i]
                when {
                    inQuotes -> {
                        if (c == '"') {
                            if (i + 1 < input.length && input[i + 1] == '"') {
                                field.append('"')
                                i++
                            } else {
                                inQuotes = false
                            }
                        } else {
                            field.append(c)
                        }
                    }
                    c == '"' -> inQuotes = true
                    c == ',' -> {
                        currentRow.add(field.toString())
                        field.clear()
                    }
                    c == '\r' -> {
                        if (i + 1 < input.length && input[i + 1] == '\n') i++
                        currentRow.add(field.toString())
                        field.clear()
                        if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    c == '\n' -> {
                        currentRow.add(field.toString())
                        field.clear()
                        if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> field.append(c)
                }
                i++
            }
            if (field.isNotEmpty() || currentRow.isNotEmpty()) {
                currentRow.add(field.toString())
                if (currentRow.any { it.isNotBlank() }) rows.add(currentRow.toList())
            }
            return rows
        }
    }
}
