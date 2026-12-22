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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dontlistenufeel.app.data.download.DownloadProgressState
import com.dontlistenufeel.app.data.local.FollowedArtistEntity
import com.dontlistenufeel.app.data.local.LocalScanSummary
import com.dontlistenufeel.app.data.local.PlaylistSummary
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.local.TrackSource
import com.dontlistenufeel.app.ui.components.TrackArtwork

@Composable
fun LibraryScreen(
    tracks: List<TrackEntity>,
    playlists: List<PlaylistSummary>,
    followedArtists: List<FollowedArtistEntity>,
    downloadProgress: DownloadProgressState,
    localScanSummary: LocalScanSummary,
    onTrackClick: (TrackEntity) -> Unit,
    onDownloadTrack: (TrackEntity) -> Unit,
    onScanLocalMusic: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onCreateQuickVibeMix: () -> Unit,
    onOpenSpotifyImport: () -> Unit = {},
    onOpenPlaylist: (PlaylistSummary) -> Unit = {},
    onDownloadPlaylist: (PlaylistSummary) -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    onUnfollowArtist: (FollowedArtistEntity) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showPlusMenu by rememberSaveable { mutableStateOf(false) }
    var showCreatePlaylistDialog by rememberSaveable { mutableStateOf(false) }
    var newPlaylistName by rememberSaveable { mutableStateOf("") }
    var playlistsExpanded by rememberSaveable { mutableStateOf(false) }
    var showAllLibrarySongs by rememberSaveable { mutableStateOf(false) }

    val visiblePlaylists = if (playlistsExpanded) playlists else playlists.take(3)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header with Local Scan button and 3-option "+" menu (no top filter chips!)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.headlineLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(
                        onClick = onScanLocalMusic,
                        enabled = !localScanSummary.isScanning,
                    ) {
                        if (localScanSummary.isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = "Scan phone music")
                        }
                    }
                    Box {
                        FilledTonalIconButton(onClick = { showPlusMenu = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Library actions")
                        }
                        DropdownMenu(
                            expanded = showPlusMenu,
                            onDismissRequest = { showPlusMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("New playlist") },
                                leadingIcon = { Icon(Icons.Rounded.QueueMusic, contentDescription = null) },
                                onClick = {
                                    showPlusMenu = false
                                    showCreatePlaylistDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Import playlist") },
                                leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, contentDescription = null) },
                                onClick = {
                                    showPlusMenu = false
                                    onOpenSpotifyImport()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Quick Vibe Mix")
                                        Text(
                                            text = "Instant playlist from your top & offline songs",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                                onClick = {
                                    showPlusMenu = false
                                    onCreateQuickVibeMix()
                                },
                            )
                        }
                    }
                }
            }
        }

        // Local scan result summary (previous / newly found / new total)
        if (localScanSummary.hasCompletedScan) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = "Local scan · ${localScanSummary.formattedReport()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        // Keep "Import Spotify Playlist" card
        item {
            ElevatedCard(
                onClick = onOpenSpotifyImport,
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlaylistAdd,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Import Spotify Playlist",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = "Paste a public Spotify playlist URL or CSV/Exportify & batch-download",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }

        // Playlist Showroom: 3 playlists ordered by last played + expand/collapse arrow
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Your Playlists (${playlists.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                if (playlists.size > 3) {
                    IconButton(onClick = { playlistsExpanded = !playlistsExpanded }) {
                        Icon(
                            imageVector = if (playlistsExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (playlistsExpanded) "Show fewer playlists" else "Show all playlists",
                        )
                    }
                }
            }
        }

        if (playlists.isEmpty()) {
            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("No playlists yet", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Tap + to create a playlist, import from Spotify, or build a 1-tap Quick Vibe Mix.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(visiblePlaylists, key = { "pl_${it.id}" }) { playlist ->
                val isThisPlaylistDownloading =
                    downloadProgress.isBatchRunning && downloadProgress.batchPlaylistId == playlist.id
                ElevatedCard(
                    onClick = { onOpenPlaylist(playlist) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        ListItem(
                            leadingContent = {
                                Icon(Icons.Rounded.QueueMusic, contentDescription = null)
                            },
                            headlineContent = {
                                Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                val tag = playlist.sourceTag?.let { " · $it" }.orEmpty()
                                val status = if (isThisPlaylistDownloading) {
                                    " · Downloading ${downloadProgress.batchCompleted}/${downloadProgress.batchTotal}"
                                } else {
                                    ""
                                }
                                Text("${playlist.trackCount} tracks$tag$status")
                            },
                            trailingContent = {
                                if (isThisPlaylistDownloading) {
                                    CircularProgressIndicator(
                                        progress = { downloadProgress.overallProgress },
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp,
                                    )
                                } else if (playlist.trackCount > 0) {
                                    IconButton(onClick = { onDownloadPlaylist(playlist) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = "Download playlist",
                                        )
                                    }
                                }
                            },
                        )
                        if (isThisPlaylistDownloading) {
                            LinearProgressIndicator(
                                progress = { downloadProgress.overallProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp),
                            )
                        }
                    }
                }
            }

            if (playlists.size > 3) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { playlistsExpanded = !playlistsExpanded }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (playlistsExpanded) "Show top 3 playlists" else "Show all ${playlists.size} playlists",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (playlistsExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        // Followed Artists section (updates live whenever Follow is pressed anywhere!)
        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Artists You Follow (${followedArtists.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        }

        if (followedArtists.isEmpty()) {
            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Tap Follow on any artist in Home or Let's vibe to see them here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(followedArtists, key = { "followed_${it.artistKey}" }) { artist ->
                ElevatedCard(
                    onClick = { onArtistClick(artist.name) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = artist.name,
                                modifier = Modifier.size(24.dp),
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
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = { onUnfollowArtist(artist) }) {
                            Text("Following")
                        }
                    }
                }
            }
        }

        // Unified saved & device songs section (collapsible so Library stays clean)
        if (tracks.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAllLibrarySongs = !showAllLibrarySongs }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Saved, Cached & Phone Songs (${tracks.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        imageVector = if (showAllLibrarySongs) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val visibleSongs = if (showAllLibrarySongs) tracks else tracks.take(8)
            items(visibleSongs, key = { "lib_track_${it.id}" }) { track ->
                val isDownloading = track.id in downloadProgress.activeTrackIds
                val trackFraction = downloadProgress.progressForTrack(track.id) ?: 0f
                ElevatedCard(
                    onClick = { onTrackClick(track) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        ListItem(
                            leadingContent = {
                                TrackArtwork(
                                    artworkUrl = track.artworkUrl,
                                    contentDescription = null,
                                    modifier = Modifier.size(44.dp),
                                    cornerRadius = 10.dp,
                                )
                            },
                            headlineContent = {
                                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                val tag = when {
                                    isDownloading -> "Downloading ${(trackFraction * 100f).toInt().coerceIn(0, 100)}%"
                                    track.isDownloaded -> "Saved"
                                    track.canPromoteFromTemp -> "In Temp · Instant Save"
                                    track.source == TrackSource.LOCAL_DEVICE -> "On Device"
                                    else -> "Online"
                                }
                                Text(
                                    "${track.artist} · ${track.formattedDuration()} · $tag",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingContent = {
                                when {
                                    track.source == TrackSource.LOCAL_DEVICE -> Unit
                                    isDownloading -> {
                                        CircularProgressIndicator(
                                            progress = { trackFraction },
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.5.dp,
                                        )
                                    }
                                    track.isDownloaded -> {
                                        Icon(
                                            imageVector = Icons.Rounded.DownloadDone,
                                            contentDescription = "Saved",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    else -> {
                                        IconButton(onClick = { onDownloadTrack(track) }) {
                                            Icon(
                                                imageVector = if (track.canPromoteFromTemp) Icons.Rounded.Bolt else Icons.Rounded.Download,
                                                contentDescription = if (track.canPromoteFromTemp) "Instant Save" else "Download",
                                                tint = if (track.canPromoteFromTemp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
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
        }
    }

    if (showCreatePlaylistDialog) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    singleLine = true,
                    placeholder = { Text("Late Night Drives") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            onCreatePlaylist(newPlaylistName.trim())
                            newPlaylistName = ""
                            showCreatePlaylistDialog = false
                        }
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
