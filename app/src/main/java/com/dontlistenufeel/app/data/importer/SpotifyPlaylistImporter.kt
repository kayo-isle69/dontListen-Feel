package com.dontlistenufeel.app.data.importer

import com.dontlistenufeel.app.data.local.PlaylistEntity
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.repository.MusicRepository

data class MatchedImportRow(
    val stub: ImportedTrackStub,
    val selectedMatch: TrackEntity?,
    val alternatives: List<TrackEntity>,
)

data class ImportPreviewState(
    val playlistName: String = "",
    val sourceTag: String = "Spotify Import",
    val rows: List<MatchedImportRow> = emptyList(),
    val matchedCount: Int = 0,
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val isMatching: Boolean = false,
    val errorMessage: String? = null,
)

class SpotifyPlaylistImporter(
    private val parser: SpotifyPlaylistParser,
    private val repository: MusicRepository,
) {
    suspend fun fetchAndMatchUrl(
        urlOrId: String,
        onProgress: (ImportPreviewState) -> Unit,
    ): ImportPreviewState {
        val parsed = parser.fetchPublicSpotifyPlaylist(urlOrId)
        return matchParsedPlaylist(parsed, onProgress)
    }

    suspend fun parseAndMatchCsv(
        csvContent: String,
        fileName: String,
        onProgress: (ImportPreviewState) -> Unit,
    ): ImportPreviewState {
        val parsed = parser.parseCsv(csvContent, defaultName = fileName)
        return matchParsedPlaylist(parsed, onProgress)
    }

    private suspend fun matchParsedPlaylist(
        parsed: ParsedExternalPlaylist,
        onProgress: (ImportPreviewState) -> Unit,
    ): ImportPreviewState {
        val rows = mutableListOf<MatchedImportRow>()
        var matched = 0
        val total = parsed.tracks.size

        onProgress(
            ImportPreviewState(
                playlistName = parsed.name,
                sourceTag = parsed.sourceTag,
                totalCount = total,
                isMatching = true,
            )
        )

        parsed.tracks.forEachIndexed { index, stub ->
            val query = "${stub.title} ${stub.artist}".trim()
            val candidates = repository.searchOnline(query).getOrDefault(emptyList())
            val ranked = TrackMatcher.rankCandidates(stub, candidates).take(5)
            val best = ranked.firstOrNull()
            if (best != null) matched++

            rows.add(
                MatchedImportRow(
                    stub = stub,
                    selectedMatch = best,
                    alternatives = ranked,
                )
            )
            onProgress(
                ImportPreviewState(
                    playlistName = parsed.name,
                    sourceTag = parsed.sourceTag,
                    rows = rows.toList(),
                    matchedCount = matched,
                    processedCount = index + 1,
                    totalCount = total,
                    isMatching = index + 1 < total,
                )
            )
        }

        return ImportPreviewState(
            playlistName = parsed.name,
            sourceTag = parsed.sourceTag,
            rows = rows.toList(),
            matchedCount = matched,
            processedCount = total,
            totalCount = total,
            isMatching = false,
        )
    }

    suspend fun saveMatchedPlaylist(
        playlistName: String,
        sourceTag: String,
        rows: List<MatchedImportRow>,
    ): Pair<PlaylistEntity, List<TrackEntity>> {
        val tracks = rows.mapNotNull { it.selectedMatch }
        val playlist = repository.createPlaylist(
            name = playlistName.ifBlank { "Spotify Import" },
            description = "Imported ${tracks.size} tracks via $sourceTag",
            sourceTag = sourceTag,
        )
        for (track in tracks) {
            repository.addTrackToPlaylist(playlist.id, track)
        }
        return playlist to tracks
    }
}
