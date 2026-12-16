package com.dontlistenufeel.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.repository.MusicRepository
import com.dontlistenufeel.app.ui.components.TrackArtwork

@Composable
fun HomeScreen(
    repository: MusicRepository,
    recentTracks: List<TrackEntity>,
    offlineReadyCount: Int,
    onStartOfflineShuffle: () -> Unit,
    onTrackClick: (TrackEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var quickPicks by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
    var isLoadingPicks by remember { mutableStateOf(true) }
    var picksError by remember { mutableStateOf<String?>(null) }
    var refreshNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshNonce) {
        isLoadingPicks = true
        picksError = null
        repository.fetchHomeQuickPicks()
            .onSuccess { tracks ->
                quickPicks = tracks
                isLoadingPicks = false
            }
            .onFailure {
                picksError = "Offline or unable to reach YouTube Music right now."
                isLoadingPicks = false
            }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text(
                    text = "don't listen u Feel",
                    style = MaterialTheme.typography.headlineLarge,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Stream freely. Cached as you listen. Ready offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OfflineBolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "Offline Vibe",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (offlineReadyCount > 0) {
                            "$offlineReadyCount cached, downloaded, or local songs ready for zero-signal shuffle."
                        } else {
                            "Every track you stream auto-caches in the background so disconnects never kill the mood."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                    Spacer(Modifier.height(14.dp))
                    FilledTonalButton(
                        onClick = onStartOfflineShuffle,
                        enabled = offlineReadyCount > 0,
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Shuffle Offline Flow")
                    }
                }
            }
        }

        if (recentTracks.isNotEmpty()) {
            item {
                Text(
                    text = "Recently Played",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            items(recentTracks.take(8), key = { "recent_${it.id}" }) { track ->
                TrackListCard(track = track, onClick = { onTrackClick(track) })
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Quick Picks",
                    style = MaterialTheme.typography.titleLarge,
                )
                IconButton(onClick = { refreshNonce++ }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Quick Picks")
                }
            }
        }

        when {
            isLoadingPicks -> {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            picksError != null && quickPicks.isEmpty() -> {
                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(picksError.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Tap Offline Vibe above or open Library to play cached & device audio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            quickPicks.isEmpty() -> {
                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Text(
                                text = "Use Search to discover any song directly from YouTube Music.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            else -> {
                items(quickPicks, key = { "pick_${it.id}" }) { track ->
                    TrackListCard(track = track, onClick = { onTrackClick(track) })
                }
            }
        }
    }
}

@Composable
private fun TrackListCard(
    track: TrackEntity,
    onClick: () -> Unit,
) {
    ElevatedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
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
                val dur = if (track.durationMs > 0L) " · ${track.formattedDuration()}" else ""
                Text("${track.artist}$dur", maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            trailingContent = {
                val badge = when {
                    track.isDownloaded -> "Saved"
                    track.isTempCached -> "Cached"
                    track.isPlayableOffline -> "Device"
                    else -> ""
                }
                if (badge.isNotEmpty()) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )
    }
}
