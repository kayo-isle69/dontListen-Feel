package com.dontlistenufeel.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dontlistenufeel.app.data.download.DownloadProgressState
import com.dontlistenufeel.app.data.local.FollowedArtistEntity
import com.dontlistenufeel.app.data.local.SearchHistoryEntity
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.remote.ArtistCard
import com.dontlistenufeel.app.data.repository.MusicRepository
import com.dontlistenufeel.app.data.repository.StructuredSearchResult
import com.dontlistenufeel.app.ui.components.TrackArtwork
import kotlinx.coroutines.delay

private enum class SearchScope(val label: String) {
    ONLINE("Listen online"),
    LIBRARY("Local & Saved"),
}

@Composable
fun SearchScreen(
    repository: MusicRepository,
    recentSearchedArtists: List<SearchHistoryEntity>,
    recentSearchedSongs: List<SearchHistoryEntity>,
    followedArtists: List<FollowedArtistEntity>,
    downloadProgress: DownloadProgressState = DownloadProgressState(),
    downloadedTrackIds: Set<String> = emptySet(),
    pendingQuery: String? = null,
    onPendingQueryConsumed: () -> Unit = {},
    onTrackClick: (TrackEntity, List<TrackEntity>) -> Unit,
    onDownloadTrack: (TrackEntity) -> Unit = {},
    onToggleFollowArtist: (ArtistCard) -> Unit = {},
    onRecordSearchEvent: (query: String, artist: String?, title: String?) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var scope by rememberSaveable { mutableStateOf(SearchScope.ONLINE) }
    var structuredResult by remember { mutableStateOf(StructuredSearchResult()) }
    var localResults by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
    var suggestedArtists by remember { mutableStateOf<List<ArtistCard>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var searchNonce by remember { mutableIntStateOf(0) }
    val focusManager = LocalFocusManager.current

    val followedKeys = remember(followedArtists) {
        followedArtists.mapTo(HashSet()) { it.artistKey }
    }

    LaunchedEffect(pendingQuery) {
        if (!pendingQuery.isNullOrBlank()) {
            query = pendingQuery
            scope = SearchScope.ONLINE
            searchNonce++
            onPendingQueryConsumed()
        }
    }

    // Build never-empty vertical artist suggestions (>=3):
    // 1. User's searched artists -> 2. Top 3 artists from imported playlists -> 3. Most popular on YouTube Music
    LaunchedEffect(recentSearchedArtists) {
        val collected = LinkedHashMap<String, ArtistCard>()
        recentSearchedArtists.forEach { entry ->
            val key = entry.artist.trim().lowercase()
            if (key.isNotEmpty() && key !in collected) {
                collected[key] = ArtistCard(name = entry.artist, artworkUrl = entry.artworkUrl)
            }
        }
        if (collected.size < 3) {
            val playlistArtists = runCatching { repository.getTopArtistsFromPlaylists(5) }.getOrDefault(emptyList())
            val resolved = repository.resolveArtistCards(playlistArtists)
            resolved.forEach { card ->
                val key = card.name.trim().lowercase()
                if (key.isNotEmpty() && key !in collected) {
                    collected[key] = card
                }
            }
        }
        if (collected.size < 3) {
            repository.fetchTrendingArtists(6).onSuccess { trending ->
                trending.forEach { card ->
                    val key = card.name.trim().lowercase()
                    if (key.isNotEmpty() && key !in collected) {
                        collected[key] = card
                    }
                }
            }
        }
        if (collected.size < 3) {
            listOf("The Weeknd", "Billie Eilish", "Kendrick Lamar").forEach { fallback ->
                val key = fallback.lowercase()
                if (key !in collected) collected[key] = ArtistCard(name = fallback)
            }
        }
        suggestedArtists = collected.values.take(5).toList()
    }

    LaunchedEffect(query, scope, searchNonce) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            structuredResult = StructuredSearchResult()
            localResults = emptyList()
            isLoading = false
            errorMessage = null
            return@LaunchedEffect
        }
        delay(320)
        isLoading = true
        errorMessage = null
        when (scope) {
            SearchScope.ONLINE -> {
                repository.searchStructured(trimmed)
                    .onSuccess { res ->
                        structuredResult = res
                        isLoading = false
                        res.topArtist?.let { artist ->
                            repository.recordArtistSearch(artist.name, artist.artworkUrl)
                        }
                        onRecordSearchEvent(trimmed, res.topArtist?.name ?: res.primarySong?.artist, res.primarySong?.title)
                    }
                    .onFailure {
                        structuredResult = StructuredSearchResult()
                        errorMessage = "Could not connect online. Switch to \"Local & Saved\" while offline or retry."
                        isLoading = false
                    }
            }
            SearchScope.LIBRARY -> {
                localResults = repository.searchLocal(trimmed)
                isLoading = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = "Let's vibe",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.height(8.dp))

        // Compact pill search bar (smaller & sleeker)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Songs, artists, genres, or local files",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                searchNonce++
                            }
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "Clear search",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchScope.entries.forEach { item ->
                FilterChip(
                    selected = scope == item,
                    onClick = { scope = item },
                    label = { Text(item.label) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        when {
            query.isBlank() -> {
                // Never-empty Search screen: "Find your next feel" -> >=3 vertical artists (round avatar + name) -> recent searched songs
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Text(
                            text = "Find your next feel",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }

                    // At least 3 artists listed vertically with ONLY a round profile picture and name under it
                    items(suggestedArtists.take(maxOf(3, suggestedArtists.size)), key = { "sug_artist_${it.name.lowercase()}" }) { artist ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    query = artist.name
                                    scope = SearchScope.ONLINE
                                    searchNonce++
                                }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = artist.name,
                                    modifier = Modifier.size(34.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                if (!artist.artworkUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = artist.artworkUrl,
                                        contentDescription = artist.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (recentSearchedSongs.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Recently Searched Songs",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val recentTracks = recentSearchedSongs.map { MusicRepository.searchHistoryToTrack(it) }
                        items(recentTracks, key = { "recent_search_${it.id}" }) { track ->
                            SearchTrackCard(
                                track = track,
                                downloadProgress = downloadProgress,
                                isSaved = track.isDownloaded || track.id in downloadedTrackIds,
                                onClick = { onTrackClick(track, recentTracks) },
                                onDownload = { onDownloadTrack(track) },
                            )
                        }
                    }
                }
            }
            isLoading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            errorMessage != null -> {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(errorMessage.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(10.dp))
                        FilledTonalButton(onClick = { searchNonce++ }) {
                            Text("Retry")
                        }
                    }
                }
            }
            scope == SearchScope.LIBRARY -> {
                if (localResults.isEmpty()) {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text("No local or saved matches for \"${query.trim()}\"", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(localResults, key = { it.id }) { track ->
                            SearchTrackCard(
                                track = track,
                                downloadProgress = downloadProgress,
                                isSaved = track.isDownloaded || track.id in downloadedTrackIds,
                                onClick = { onTrackClick(track, localResults) },
                                onDownload = { onDownloadTrack(track) },
                            )
                        }
                    }
                }
            }
            structuredResult.primarySong == null && structuredResult.topArtist == null -> {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("No matches for \"${query.trim()}\"", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            else -> {
                val allFoundQueue = buildList {
                    structuredResult.primarySong?.let { add(it) }
                    addAll(structuredResult.artistPopularSongs)
                    addAll(structuredResult.similarRecommendations)
                }.distinctBy { it.id }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 1. Artist at the top with round profile picture + Follow button
                    structuredResult.topArtist?.let { artist ->
                        item(key = "top_artist_${artist.name.lowercase()}") {
                            val isFollowing = MusicRepository.normalizeArtistKey(artist.name) in followedKeys
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.secondaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Person,
                                            contentDescription = artist.name,
                                            modifier = Modifier.size(28.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                        if (!artist.artworkUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = artist.artworkUrl,
                                                contentDescription = artist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = artist.subtitle ?: "Artist",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (isFollowing) {
                                        OutlinedButton(
                                            onClick = { onToggleFollowArtist(artist) },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        ) {
                                            Text("Following")
                                        }
                                    } else {
                                        FilledTonalButton(
                                            onClick = { onToggleFollowArtist(artist) },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        ) {
                                            Text("Follow")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. The searched song
                    structuredResult.primarySong?.let { topSong ->
                        item {
                            Text(
                                text = "Top Match",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        item(key = "primary_${topSong.id}") {
                            SearchTrackCard(
                                track = topSong,
                                downloadProgress = downloadProgress,
                                isSaved = topSong.isDownloaded || topSong.id in downloadedTrackIds,
                                onClick = {
                                    onTrackClick(topSong, allFoundQueue)
                                },
                                onDownload = { onDownloadTrack(topSong) },
                            )
                        }
                    }

                    // 3. Popular songs from that artist
                    if (structuredResult.artistPopularSongs.isNotEmpty()) {
                        item {
                            Text(
                                text = "Popular from ${structuredResult.topArtist?.name ?: structuredResult.primarySong?.artist ?: "Artist"}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        items(structuredResult.artistPopularSongs, key = { "art_pop_${it.id}" }) { track ->
                            SearchTrackCard(
                                track = track,
                                downloadProgress = downloadProgress,
                                isSaved = track.isDownloaded || track.id in downloadedTrackIds,
                                onClick = { onTrackClick(track, allFoundQueue) },
                                onDownload = { onDownloadTrack(track) },
                            )
                        }
                    }

                    // 4. Similar recommendations
                    if (structuredResult.similarRecommendations.isNotEmpty()) {
                        item {
                            Text(
                                text = "Similar Vibes & Recommendations",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        items(structuredResult.similarRecommendations, key = { "sim_${it.id}" }) { track ->
                            SearchTrackCard(
                                track = track,
                                downloadProgress = downloadProgress,
                                isSaved = track.isDownloaded || track.id in downloadedTrackIds,
                                onClick = { onTrackClick(track, allFoundQueue) },
                                onDownload = { onDownloadTrack(track) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchTrackCard(
    track: TrackEntity,
    downloadProgress: DownloadProgressState,
    isSaved: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
) {
    val isDownloading = track.id in downloadProgress.activeTrackIds
    val trackFraction = downloadProgress.progressForTrack(track.id) ?: 0f

    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            ListItem(
                leadingContent = {
                    TrackArtwork(
                        artworkUrl = track.artworkUrl,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        cornerRadius = 12.dp,
                    )
                },
                headlineContent = {
                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                supportingContent = {
                    val meta = buildString {
                        append(track.artist)
                        if (!track.album.isNullOrBlank()) append(" · ${track.album}")
                        if (track.durationMs > 0L) append(" · ${track.formattedDuration()}")
                        if (isDownloading) {
                            val pct = (trackFraction * 100f).toInt().coerceIn(0, 100)
                            append(" · Downloading $pct%")
                        }
                    }
                    Text(meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                trailingContent = {
                    when {
                        isDownloading -> {
                            CircularProgressIndicator(
                                progress = { trackFraction },
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp,
                            )
                        }
                        isSaved -> {
                            Icon(
                                imageVector = Icons.Rounded.DownloadDone,
                                contentDescription = "Saved",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        else -> {
                            IconButton(onClick = onDownload) {
                                Icon(Icons.Rounded.Download, contentDescription = "Download")
                            }
                        }
                    }
                },
            )
            if (isDownloading) {
                LinearProgressIndicator(
                    progress = { trackFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }
        }
    }
}
