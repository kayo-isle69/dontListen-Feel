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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dontlistenufeel.app.data.download.DownloadProgressState
import com.dontlistenufeel.app.data.local.LocalScanSummary
import com.dontlistenufeel.app.data.local.PlaylistSummary
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.local.TrackSource
import com.dontlistenufeel.app.ui.components.TrackArtwork

private enum class LibraryFilter(val label: String) {
    ALL("All"),
    DOWNLOADED("Downloaded"),
    ON_DEVICE("On Device"),
    TEMP_CACHE("Temp Cache"),
    PLAYLISTS("Playlists"),
}

@Composable
fun LibraryScreen(
    tracks: List<TrackEntity>,
    playlists: List<PlaylistSummary>,
    downloadProgress: DownloadProgressState,
    localScanSummary: LocalScanSummary,
    onTrackClick: (TrackEntity) -> Unit,
    onDownloadTrack: (TrackEntity) -> Unit,
    onScanLocalMusic: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenSpotifyImport: () -> Unit = {},
    onOpenPlaylist: (PlaylistSummary) -> Unit = {},
    onDownloadPlaylist: (PlaylistSummary) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedFilter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var showCreatePlaylistDialog by rememberSaveable { mutableStateOf(false) }
    var newPlaylistName by rememberSaveable { mutableStateOf("") }

    val filteredTracks = when (selectedFilter) {
        LibraryFilter.ALL -> tracks
        LibraryFilter.DOWNLOADED -> tracks.filter { it.isDownloaded }
        LibraryFilter.ON_DEVICE -> tracks.filter { it.source == TrackSource.LOCAL_DEVICE }
        LibraryFilter.TEMP_CACHE -> tracks.filter { it.isTempCached && !it.isDownloaded }
        LibraryFilter.PLAYLISTS -> emptyList()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
                    FilledTonalIconButton(onClick = { showCreatePlaylistDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "New playlist")
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LibraryFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) },
                    )
                }
            }
        }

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
                        .padding(16.dp),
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
                            text = "Paste a public Spotify playlist URL or import CSV/Exportify & batch-download",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }

        if (selectedFilter == LibraryFilter.PLAYLISTS) {
            if (playlists.isEmpty()) {
                item {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text("No playlists yet", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Tap + to create a playlist or import one from Spotify above.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(playlists, key = { it.id }) { playlist ->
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
            }
        } else if (filteredTracks.isEmpty()) {
            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "No ${selectedFilter.label.lowercase()} tracks yet",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (selectedFilter == LibraryFilter.ON_DEVICE) {
                                "Scan your phone's local audio (MP3, FLAC, M4A, OGG) — short clips & voice notes are filtered out automatically."
                            } else {
                                "Stream any song to auto-cache it in temp, tap Download for instant zero-network save to Music/DontListenUFeel/, or scan local phone music."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (selectedFilter == LibraryFilter.ON_DEVICE || selectedFilter == LibraryFilter.ALL) {
                            Spacer(Modifier.height(12.dp))
                            FilledTonalButton(onClick = onScanLocalMusic) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Scan Phone Music")
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredTracks, key = { it.id }) { track ->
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
                                    modifier = Modifier.size(48.dp),
                                    cornerRadius = 12.dp,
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
                                                contentDescription = if (track.canPromoteFromTemp) "Instant Save from Temp" else "Download",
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
