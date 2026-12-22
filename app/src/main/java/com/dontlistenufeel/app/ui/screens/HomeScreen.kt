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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dontlistenufeel.app.data.cloud.AccountUiState
import com.dontlistenufeel.app.data.cloud.TasteProfileEngine
import com.dontlistenufeel.app.data.local.FollowedArtistEntity
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.remote.ArtistCard
import com.dontlistenufeel.app.data.repository.HomeDiscoveryFeed
import com.dontlistenufeel.app.data.repository.MusicRepository
import com.dontlistenufeel.app.ui.components.LetsVibeLogoMark
import com.dontlistenufeel.app.ui.components.TrackArtwork

@Composable
fun HomeScreen(
    repository: MusicRepository,
    recentTracks: List<TrackEntity>,
    followedArtists: List<FollowedArtistEntity>,
    accountState: AccountUiState,
    offlineReadyCount: Int,
    onStartOfflineShuffle: () -> Unit,
    onTrackClick: (TrackEntity, List<TrackEntity>) -> Unit,
    onArtistClick: (String) -> Unit,
    onToggleFollowArtist: (ArtistCard) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var feed by remember { mutableStateOf(HomeDiscoveryFeed()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableIntStateOf(0) }

    val followedKeys = remember(followedArtists) {
        followedArtists.mapTo(HashSet()) { it.artistKey }
    }

    val seedArtists = remember(accountState.tasteProfile, recentTracks, followedArtists) {
        TasteProfileEngine.buildHomeSeedArtists(
            profile = accountState.tasteProfile,
            recentArtists = recentTracks.take(6).map { it.artist },
            followedArtists = followedArtists.map { it.name },
        )
    }
    val seedGenres = remember(accountState.tasteProfile) {
        TasteProfileEngine.buildHomeSeedGenres(accountState.tasteProfile)
    }
    val hasTasteSignals = accountState.tasteProfile.hasSignals || recentTracks.isNotEmpty() || followedArtists.isNotEmpty()

    LaunchedEffect(refreshNonce, seedArtists.take(3), seedGenres.take(2), hasTasteSignals) {
        isLoading = true
        loadError = null
        repository.fetchHomeDiscovery(
            seedArtists = seedArtists,
            seedGenres = seedGenres,
            hasTasteSignals = hasTasteSignals,
        ).onSuccess { result ->
            feed = result
            isLoading = false
        }.onFailure {
            loadError = "Offline or unable to reach online hits right now."
            isLoading = false
        }
    }

    val latestThree = remember(recentTracks) { recentTracks.take(3) }
    val moodsToShow = remember(accountState.tasteProfile) {
        (accountState.tasteProfile.moods.map { it.name } + accountState.tasteProfile.themes.map { it.name })
            .distinct()
            .take(4)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Alive header with Let's Vibe branding + Account badge
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    LetsVibeLogoMark(sizeDp = 38)
                    Column {
                        Text(
                            text = if (!accountState.username.isNullOrBlank()) {
                                "Let's Vibe, @${accountState.username}"
                            } else {
                                "Let's Vibe"
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (accountState.tasteProfile.hasSignals) {
                                "${accountState.tasteProfile.listeningPersonality} · We don't listen, we feel."
                            } else {
                                "We don't listen, we feel."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Surface(
                    onClick = onOpenAccount,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = "Account",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = if (accountState.isSignedIn) "Profile" else "Sign in",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }

        // Subtle mood / theme pills when taste profile has signals
        if (moodsToShow.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(moodsToShow) { mood ->
                        AssistChip(
                            onClick = { onArtistClick(mood) },
                            label = { Text(mood) },
                        )
                    }
                }
            }
        }

        // Compact Offline Vibe strip (much smaller than before!)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OfflineBolt,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Column {
                            Text(
                                text = "Offline Vibe",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = if (offlineReadyCount > 0) {
                                    "$offlineReadyCount songs ready offline"
                                } else {
                                    "Auto-caches as you listen"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = onStartOfflineShuffle,
                        enabled = offlineReadyCount > 0,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Exactly 3 latest played songs, vertical & compact
        if (latestThree.isNotEmpty()) {
            item {
                Text(
                    text = "Jump Back In",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
            }
            items(latestThree, key = { "recent_${it.id}" }) { track ->
                CompactHomeTrackRow(
                    track = track,
                    onClick = { onTrackClick(track, latestThree) },
                )
            }
        }

        // Popular Artists tailored to genres/themes (or worldwide for new users)
        if (feed.popularArtists.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (feed.isPersonalized) "Artists For Your Vibe" else "Popular Artists Worldwide",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    )
                    IconButton(onClick = { refreshNonce++ }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh feed", modifier = Modifier.size(18.dp))
                    }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(feed.popularArtists, key = { "artist_${it.name.lowercase()}" }) { artist ->
                        val isFollowing = MusicRepository.normalizeArtistKey(artist.name) in followedKeys
                        HomeArtistBubble(
                            artist = artist,
                            isFollowing = isFollowing,
                            onClick = { onArtistClick(artist.name) },
                            onToggleFollow = { onToggleFollowArtist(artist) },
                        )
                    }
                }
            }
        }

        // Mix of popular songs from user's artists & genres (or worldwide hits)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (feed.isPersonalized) "Made For Your Feel" else "Worldwide Hits",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                if (feed.popularArtists.isEmpty()) {
                    IconButton(onClick = { refreshNonce++ }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh mix", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        when {
            isLoading -> {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            loadError != null && feed.recommendedSongs.isEmpty() -> {
                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(loadError.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Tap Offline Vibe above or open Library to play cached & local songs.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            else -> {
                val displaySongs = feed.recommendedSongs
                itemsIndexed(displaySongs, key = { idx, t -> "mix_${t.id}_$idx" }) { index, track ->
                    CompactHomeTrackRow(
                        track = track,
                        onClick = { onTrackClick(track, displaySongs) },
                    )
                    // After scrolling past ~20 songs, offer a direct Search CTA
                    if (index == 19 || (displaySongs.size < 20 && index == displaySongs.lastIndex)) {
                        Spacer(Modifier.height(12.dp))
                        SearchPromptCard(onOpenSearch = onOpenSearch)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactHomeTrackRow(
    track: TrackEntity,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TrackArtwork(
                artworkUrl = track.artworkUrl,
                contentDescription = null,
                modifier = Modifier.size(44.dp),
                cornerRadius = 10.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val dur = if (track.durationMs > 0L) " · ${track.formattedDuration()}" else ""
                Text(
                    text = "${track.artist}$dur",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val badge = when {
                track.isDownloaded -> "Saved"
                track.isTempCached -> "Cached"
                track.isPlayableOffline -> "Device"
                else -> ""
            }
            if (badge.isNotEmpty()) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun HomeArtistBubble(
    artist: ArtistCard,
    isFollowing: Boolean,
    onClick: () -> Unit,
    onToggleFollow: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = artist.name,
                modifier = Modifier.size(32.dp),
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
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        TextButton(
            onClick = onToggleFollow,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier = Modifier.height(26.dp),
        ) {
            Text(
                text = if (isFollowing) "Following" else "Follow",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun SearchPromptCard(onOpenSearch: () -> Unit) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "If you didn't find what you like, try searching for a song, artist or genre",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(onClick = onOpenSearch) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Let's vibe")
            }
        }
    }
}
