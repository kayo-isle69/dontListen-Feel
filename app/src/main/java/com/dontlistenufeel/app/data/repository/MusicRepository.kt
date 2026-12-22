package com.dontlistenufeel.app.data.repository

import com.dontlistenufeel.app.data.local.FollowedArtistDao
import com.dontlistenufeel.app.data.local.FollowedArtistEntity
import com.dontlistenufeel.app.data.local.HistoryDao
import com.dontlistenufeel.app.data.local.LikedTrackDao
import com.dontlistenufeel.app.data.local.LikedTrackEntity
import com.dontlistenufeel.app.data.local.ListeningHistoryEntity
import com.dontlistenufeel.app.data.local.PlaylistDao
import com.dontlistenufeel.app.data.local.PlaylistEntity
import com.dontlistenufeel.app.data.local.PlaylistSummary
import com.dontlistenufeel.app.data.local.PlaylistTrackCrossRef
import com.dontlistenufeel.app.data.local.SearchHistoryDao
import com.dontlistenufeel.app.data.local.SearchHistoryEntity
import com.dontlistenufeel.app.data.local.TrackDao
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.local.TrackSource
import com.dontlistenufeel.app.data.remote.ArtistCard
import com.dontlistenufeel.app.data.remote.InnerTubeClient
import com.dontlistenufeel.app.data.remote.ResolvedAudioStream
import com.dontlistenufeel.app.data.remote.StreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import java.util.UUID

data class StructuredSearchResult(
    val topArtist: ArtistCard? = null,
    val primarySong: TrackEntity? = null,
    val artistPopularSongs: List<TrackEntity> = emptyList(),
    val similarRecommendations: List<TrackEntity> = emptyList(),
)

data class HomeDiscoveryFeed(
    val popularArtists: List<ArtistCard> = emptyList(),
    val recommendedSongs: List<TrackEntity> = emptyList(),
    val isPersonalized: Boolean = false,
)

class MusicRepository(
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val historyDao: HistoryDao,
    private val searchHistoryDao: SearchHistoryDao? = null,
    private val followedArtistDao: FollowedArtistDao? = null,
    private val likedTrackDao: LikedTrackDao? = null,
    private val innerTubeClient: InnerTubeClient,
    private val streamResolver: StreamResolver,
) {
    fun observeAllTracks(): Flow<List<TrackEntity>> = trackDao.observeAll()
    fun observeRecentlyPlayed(limit: Int = 20): Flow<List<TrackEntity>> = trackDao.observeRecentlyPlayed(limit)
    fun observePlaylistSummaries(): Flow<List<PlaylistSummary>> = playlistDao.observePlaylistSummaries()
    fun observePlaylistTracks(playlistId: String): Flow<List<TrackEntity>> = playlistDao.observeTracksForPlaylist(playlistId)
    fun observeFollowedArtists(): Flow<List<FollowedArtistEntity>>? = followedArtistDao?.observeAll()
    fun observeLikedTrackIds(): Flow<List<String>>? = likedTrackDao?.observeLikedTrackIds()
    fun observeRecentSearchedArtists(limit: Int = 6): Flow<List<SearchHistoryEntity>>? =
        searchHistoryDao?.observeRecentArtists(limit)
    fun observeRecentSearchedSongs(limit: Int = 15): Flow<List<SearchHistoryEntity>>? =
        searchHistoryDao?.observeRecentSongs(limit)

    suspend fun getPlaylistTracksSnapshot(playlistId: String): List<TrackEntity> =
        playlistDao.getTracksForPlaylistSnapshot(playlistId)

    suspend fun getTopArtistsFromPlaylists(limit: Int = 3): List<String> =
        playlistDao.getTopArtistsAcrossPlaylists(limit)

    suspend fun markPlaylistPlayed(playlistId: String) {
        playlistDao.markPlaylistPlayed(playlistId, System.currentTimeMillis())
    }

    suspend fun followArtistIfNeeded(name: String, artworkUrl: String? = null) {
        val dao = followedArtistDao ?: return
        val cleanName = name.trim()
        val key = normalizeArtistKey(cleanName)
        if (key.isEmpty() || dao.isFollowing(key)) return
        dao.upsert(
            FollowedArtistEntity(
                artistKey = key,
                name = cleanName,
                artworkUrl = artworkUrl,
                followedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun toggleFollowArtist(name: String, artworkUrl: String? = null): Boolean {
        val dao = followedArtistDao ?: return false
        val cleanName = name.trim()
        val key = normalizeArtistKey(cleanName)
        if (key.isEmpty()) return false
        return if (dao.isFollowing(key)) {
            dao.deleteByKey(key)
            false
        } else {
            dao.upsert(
                FollowedArtistEntity(
                    artistKey = key,
                    name = cleanName,
                    artworkUrl = artworkUrl,
                    followedAt = System.currentTimeMillis(),
                )
            )
            true
        }
    }

    suspend fun syncFollowedArtistsFromCloud(artists: List<FollowedArtistEntity>) {
        val dao = followedArtistDao ?: return
        if (artists.isNotEmpty()) {
            dao.upsertAll(artists)
        }
    }

    suspend fun toggleLikeTrack(track: TrackEntity): Boolean {
        val dao = likedTrackDao ?: return false
        if (trackDao.getById(track.id) == null) {
            trackDao.upsert(track.copy(addedAt = System.currentTimeMillis()))
        }
        return if (dao.isLiked(track.id)) {
            dao.delete(track.id)
            false
        } else {
            dao.upsert(LikedTrackEntity(trackId = track.id, likedAt = System.currentTimeMillis()))
            true
        }
    }

    suspend fun recordArtistSearch(name: String, artworkUrl: String? = null) {
        val dao = searchHistoryDao ?: return
        val clean = name.trim()
        if (clean.isEmpty() || clean.equals("Unknown Artist", ignoreCase = true)) return
        dao.upsert(
            SearchHistoryEntity(
                id = "artist_${normalizeArtistKey(clean)}",
                kind = "ARTIST",
                query = clean,
                title = clean,
                artist = clean,
                artworkUrl = artworkUrl,
                searchedAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun recordSongSearch(track: TrackEntity, rawQuery: String = track.title) {
        val dao = searchHistoryDao ?: return
        val now = System.currentTimeMillis()
        dao.upsert(
            SearchHistoryEntity(
                id = "song_${track.id}",
                kind = "SONG",
                query = rawQuery.trim().ifBlank { track.title },
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                trackId = track.id,
                streamId = track.streamId,
                durationMs = track.durationMs,
                searchedAt = now,
            )
        )
        if (track.artist.isNotBlank() && !track.artist.equals("Unknown Artist", ignoreCase = true)) {
            recordArtistSearch(track.artist, track.artworkUrl)
        }
    }

    suspend fun searchOnline(query: String): Result<List<TrackEntity>> = runCatchingSuspend {
        innerTubeClient.searchSongs(query)
    }

    /**
     * Structured song search:
     * 1. Top matching artist at the top (with avatar)
     * 2. Searched song
     * 3. Popular songs from that artist
     * 4. Similar recommendations from them or others
     */
    suspend fun searchStructured(query: String): Result<StructuredSearchResult> = runCatchingSuspend {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@runCatchingSuspend StructuredSearchResult()

        coroutineScope {
            val songsDeferred = async { innerTubeClient.searchSongs(trimmed) }
            val artistsDeferred = async { runCatching { innerTubeClient.searchArtists(trimmed) }.getOrDefault(emptyList()) }

            val songs = songsDeferred.await()
            val primarySong = songs.firstOrNull()
            val primaryArtistName = primarySong?.artist?.takeUnless { it.equals("Unknown Artist", ignoreCase = true) }

            val matchedArtists = artistsDeferred.await()
            val topArtist = matchedArtists.firstOrNull { a ->
                primaryArtistName != null && a.name.equals(primaryArtistName, ignoreCase = true)
            } ?: matchedArtists.firstOrNull()
                ?: primaryArtistName?.let { artistName ->
                    val artistLookup = runCatching { innerTubeClient.searchArtists(artistName) }.getOrDefault(emptyList())
                    artistLookup.firstOrNull() ?: ArtistCard(name = artistName, artworkUrl = primarySong.artworkUrl)
                }

            val resolvedArtistName = topArtist?.name ?: primaryArtistName
            val artistPopularDeferred = async {
                if (!resolvedArtistName.isNullOrBlank()) {
                    runCatching { innerTubeClient.searchSongs("$resolvedArtistName top songs") }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            val radioDeferred = async {
                val vid = primarySong?.streamId
                if (!vid.isNullOrBlank()) {
                    runCatching { innerTubeClient.fetchRadioUpNext(vid) }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }

            val primaryId = primarySong?.id
            val fromSameArtist = (songs.drop(1) + artistPopularDeferred.await())
                .filter { it.id != primaryId }
                .filter { resolvedArtistName == null || it.artist.contains(resolvedArtistName, ignoreCase = true) }
                .distinctBy { it.id }
                .take(6)

            val usedIds = buildSet {
                primaryId?.let { add(it) }
                fromSameArtist.forEach { add(it.id) }
            }

            val similar = (radioDeferred.await() + songs.drop(1))
                .filter { it.id !in usedIds }
                .distinctBy { it.id }
                .take(12)

            StructuredSearchResult(
                topArtist = topArtist,
                primarySong = primarySong,
                artistPopularSongs = fromSameArtist,
                similarRecommendations = similar,
            )
        }
    }

    suspend fun resolveArtistCards(artistNames: List<String>): List<ArtistCard> = coroutineScope {
        artistNames
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("Unknown Artist", ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(6)
            .map { name ->
                async {
                    runCatching {
                        innerTubeClient.searchArtists(name).firstOrNull()
                    }.getOrNull() ?: ArtistCard(name = name)
                }
            }
            .map { it.await() }
    }

    suspend fun fetchTrendingArtists(limit: Int = 6): Result<List<ArtistCard>> = runCatchingSuspend {
        val trending = innerTubeClient.fetchExploreTrending()
        val topNames = trending
            .map { it.artist.substringBefore(",").substringBefore("&").trim() }
            .filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(limit)

        val artworkFallback = trending.associateBy { it.artist.substringBefore(",").trim().lowercase() }
        resolveArtistCards(topNames).map { card ->
            if (!card.artworkUrl.isNullOrBlank()) card
            else card.copy(artworkUrl = artworkFallback[card.name.lowercase()]?.artworkUrl)
        }
    }

    suspend fun fetchHomeDiscovery(
        seedArtists: List<String>,
        seedGenres: List<String>,
        hasTasteSignals: Boolean,
    ): Result<HomeDiscoveryFeed> = runCatchingSuspend {
        coroutineScope {
            if (!hasTasteSignals || (seedArtists.isEmpty() && seedGenres.isEmpty())) {
                val quickDeferred = async { runCatching { innerTubeClient.fetchHomeQuickPicks() }.getOrDefault(emptyList()) }
                val chartsDeferred = async { runCatching { innerTubeClient.fetchExploreTrending() }.getOrDefault(emptyList()) }
                val combined = (chartsDeferred.await() + quickDeferred.await()).distinctBy { it.id }
                val artistNames = combined
                    .map { it.artist.substringBefore(",").substringBefore("&").trim() }
                    .filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
                    .distinctBy { it.lowercase() }
                    .take(8)
                val fallbackArt = combined.associateBy { it.artist.substringBefore(",").trim().lowercase() }
                val artists = resolveArtistCards(artistNames).map { card ->
                    if (!card.artworkUrl.isNullOrBlank()) card
                    else card.copy(artworkUrl = fallbackArt[card.name.lowercase()]?.artworkUrl)
                }
                val songs = if (combined.size >= 22) combined else (combined + runCatching { innerTubeClient.searchSongs("global top hits") }.getOrDefault(emptyList())).distinctBy { it.id }
                return@coroutineScope HomeDiscoveryFeed(
                    popularArtists = artists,
                    recommendedSongs = songs.take(28),
                    isPersonalized = false,
                )
            }

            // Personalized feed driven by taste profile artists + genres
            val queries = buildList {
                seedArtists.take(3).forEach { add("$it popular songs") }
                seedGenres.take(2).forEach { add("best $it hits") }
            }.ifEmpty { listOf("top hits") }

            val songBatches = queries.map { q ->
                async { runCatching { innerTubeClient.searchSongs(q) }.getOrDefault(emptyList()) }
            }
            val quickDeferred = async { runCatching { innerTubeClient.fetchHomeQuickPicks() }.getOrDefault(emptyList()) }

            val mixedSongs = mutableListOf<TrackEntity>()
            val resolvedBatches = songBatches.map { it.await() }
            // Interleave batches so the feed feels like a true mix
            val maxLen = resolvedBatches.maxOfOrNull { it.size } ?: 0
            for (i in 0 until maxLen) {
                for (batch in resolvedBatches) {
                    batch.getOrNull(i)?.let { mixedSongs.add(it) }
                }
            }
            mixedSongs.addAll(quickDeferred.await())
            val dedupedSongs = mixedSongs.distinctBy { it.id }

            val candidateArtistNames = (seedArtists + dedupedSongs.map { it.artist.substringBefore(",").trim() })
                .filter { it.isNotBlank() && !it.equals("Unknown Artist", ignoreCase = true) }
                .distinctBy { it.lowercase() }
                .take(8)
            val fallbackArt = dedupedSongs.associateBy { it.artist.substringBefore(",").trim().lowercase() }
            val artists = resolveArtistCards(candidateArtistNames).map { card ->
                if (!card.artworkUrl.isNullOrBlank()) card
                else card.copy(artworkUrl = fallbackArt[card.name.lowercase()]?.artworkUrl)
            }

            HomeDiscoveryFeed(
                popularArtists = artists,
                recommendedSongs = dedupedSongs.take(28),
                isPersonalized = true,
            )
        }
    }

    suspend fun searchLocal(query: String): List<TrackEntity> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        return trackDao.searchLocal(escapeLike(trimmed))
    }

    suspend fun fetchHomeQuickPicks(): Result<List<TrackEntity>> = runCatchingSuspend {
        innerTubeClient.fetchHomeQuickPicks()
    }

    suspend fun fetchRadioUpNext(videoId: String): Result<List<TrackEntity>> = runCatchingSuspend {
        innerTubeClient.fetchRadioUpNext(videoId)
    }

    private suspend inline fun <T> runCatchingSuspend(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        Result.failure(error)
    }

    suspend fun resolveStream(videoId: String, forceRefresh: Boolean = false): ResolvedAudioStream? =
        streamResolver.resolve(videoId, forceRefresh)

    suspend fun recordPlay(track: TrackEntity, playedDurationMs: Long = 0L): TrackEntity {
        val now = System.currentTimeMillis()
        val existing = trackDao.getById(track.id)
        val merged = if (existing != null) {
            existing.copy(
                title = track.title.ifBlank { existing.title },
                artist = track.artist.ifBlank { existing.artist },
                album = track.album ?: existing.album,
                durationMs = if (track.durationMs > 0L) track.durationMs else existing.durationMs,
                artworkUrl = track.artworkUrl ?: existing.artworkUrl,
                lastPlayedAt = now,
            )
        } else {
            track.copy(addedAt = now, lastPlayedAt = now)
        }
        trackDao.upsert(merged)
        historyDao.insert(
            ListeningHistoryEntity(
                trackId = merged.id,
                playedAt = now,
                playedDurationMs = playedDurationMs,
            )
        )
        return merged
    }

    suspend fun createPlaylist(name: String, description: String? = null, sourceTag: String? = null): PlaylistEntity {
        val now = System.currentTimeMillis()
        val playlist = PlaylistEntity(
            id = "pl_${UUID.randomUUID()}",
            name = name.trim().ifBlank { "Untitled Playlist" },
            description = description,
            sourceTag = sourceTag,
            createdAt = now,
            updatedAt = now,
            lastPlayedAt = now,
        )
        playlistDao.upsertPlaylist(playlist)
        return playlist
    }

    /**
     * 3rd option under Library's "+" button: 1-tap Quick Vibe Mix built from the user's
     * offline-ready / most-recently played tracks.
     */
    suspend fun createQuickVibeMix(allTracks: List<TrackEntity>): Pair<PlaylistEntity, Int>? {
        val candidates = allTracks
            .sortedByDescending { (if (it.isPlayableOffline) 1_000_000_000_000L else 0L) + (it.lastPlayedAt ?: it.addedAt) }
            .take(25)
        if (candidates.isEmpty()) return null
        val playlist = createPlaylist(
            name = "Quick Vibe Mix",
            description = "Auto-picked from your recent & offline-ready vibes",
            sourceTag = "Auto Mix",
        )
        candidates.forEachIndexed { idx, track ->
            playlistDao.upsertPlaylistTrack(
                PlaylistTrackCrossRef(
                    playlistId = playlist.id,
                    trackId = track.id,
                    position = idx,
                )
            )
        }
        return playlist to candidates.size
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: TrackEntity) {
        val existing = trackDao.getById(track.id)
        if (existing == null) {
            trackDao.upsert(track.copy(addedAt = System.currentTimeMillis()))
        }
        val position = playlistDao.nextPosition(playlistId)
        playlistDao.upsertPlaylistTrack(
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackId = track.id,
                position = position,
            )
        )
    }

    companion object {
        fun normalizeArtistKey(name: String): String =
            name.trim().lowercase().replace(Regex("\\s+"), " ")

        internal fun escapeLike(raw: String): String =
            raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")

        fun searchHistoryToTrack(entry: SearchHistoryEntity): TrackEntity = TrackEntity(
            id = entry.trackId ?: "yt_${entry.streamId ?: entry.id}",
            title = entry.title,
            artist = entry.artist,
            durationMs = entry.durationMs,
            artworkUrl = entry.artworkUrl,
            source = TrackSource.YOUTUBE_MUSIC,
            streamId = entry.streamId,
        )
    }
}
