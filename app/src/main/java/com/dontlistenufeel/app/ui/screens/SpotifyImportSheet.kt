package com.dontlistenufeel.app.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dontlistenufeel.app.data.download.DownloadProgressState
import com.dontlistenufeel.app.data.importer.ImportPreviewState
import com.dontlistenufeel.app.data.importer.SpotifyPlaylistImporter
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.local.TrackSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyImportSheet(
    importer: SpotifyPlaylistImporter,
    onDismiss: () -> Unit,
    onPlaylistSaved: (playlistName: String, tracks: List<TrackEntity>, downloadAll: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var urlInput by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf(ImportPreviewState()) }
    var editableName by remember { mutableStateOf("") }
    var rematchRowIndex by remember { mutableIntStateOf(-1) }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val (fileName, content) = withContext(Dispatchers.IO) {
                    val displayName = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
                    } ?: "Spotify CSV"
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        .orEmpty()
                    displayName to text
                }
                val finalState = importer.parseAndMatchCsv(content, fileName) { state ->
                    preview = state
                    if (editableName.isBlank()) editableName = state.playlistName
                }
                preview = finalState
                editableName = finalState.playlistName
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                preview = preview.copy(isMatching = false, errorMessage = error.localizedMessage ?: "CSV import failed")
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Import Spotify Playlist", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Paste a public Spotify playlist link (no login needed) or import an Exportify CSV for private playlists & Liked Songs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("https://open.spotify.com/playlist/...") },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            preview = ImportPreviewState(isMatching = true)
                            try {
                                val result = importer.fetchAndMatchUrl(urlInput) { state ->
                                    preview = state
                                    if (editableName.isBlank()) editableName = state.playlistName
                                }
                                preview = result
                                editableName = result.playlistName
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Throwable) {
                                preview = preview.copy(
                                    isMatching = false,
                                    errorMessage = error.localizedMessage ?: "Import failed",
                                )
                            }
                        }
                    },
                    enabled = urlInput.isNotBlank() && !preview.isMatching,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Fetch URL")
                }

                FilledTonalButton(
                    onClick = { csvLauncher.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel")) },
                    enabled = !preview.isMatching,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Import CSV")
                }
            }

            if (!preview.errorMessage.isNullOrBlank()) {
                Text(
                    text = preview.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (preview.isMatching || preview.totalCount > 0) {
                val progress = if (preview.totalCount > 0) {
                    preview.processedCount.toFloat() / preview.totalCount.toFloat()
                } else {
                    0f
                }
                if (preview.isMatching) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    text = "Matched ${preview.matchedCount} / ${preview.totalCount} tracks on YouTube Music",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (preview.rows.isNotEmpty()) {
                OutlinedTextField(
                    value = editableName,
                    onValueChange = { editableName = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Playlist Name") },
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                ) {
                    itemsIndexed(preview.rows) { index, row ->
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = row.selectedMatch?.title ?: "${row.stub.title} (Unmatched)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            supportingContent = {
                                val sub = row.selectedMatch?.let {
                                    "${it.artist} · ${it.formattedDuration()}"
                                } ?: "Source: ${row.stub.artist}"
                                Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            trailingContent = {
                                if (row.alternatives.size > 1) {
                                    IconButton(onClick = { rematchRowIndex = index }) {
                                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Pick another match")
                                    }
                                } else if (row.selectedMatch != null) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Matched",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            },
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val (playlist, tracks) = importer.saveMatchedPlaylist(
                                    playlistName = editableName,
                                    sourceTag = preview.sourceTag,
                                    rows = preview.rows,
                                )
                                onPlaylistSaved(playlist.name, tracks, false)
                            }
                        },
                        enabled = !preview.isMatching && preview.matchedCount > 0,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Save Playlist")
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val (playlist, tracks) = importer.saveMatchedPlaylist(
                                    playlistName = editableName,
                                    sourceTag = preview.sourceTag,
                                    rows = preview.rows,
                                )
                                onPlaylistSaved(playlist.name, tracks, true)
                            }
                        },
                        enabled = !preview.isMatching && preview.matchedCount > 0,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Save & Download")
                    }
                }
            } else {
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (rematchRowIndex in preview.rows.indices) {
        val targetRow = preview.rows[rematchRowIndex]
        AlertDialog(
            onDismissRequest = { rematchRowIndex = -1 },
            title = { Text("Choose Match for \"${targetRow.stub.title}\"") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    itemsIndexed(targetRow.alternatives) { _, candidate ->
                        ListItem(
                            modifier = Modifier.clickable {
                                val updated = preview.rows.toMutableList()
                                updated[rematchRowIndex] = targetRow.copy(selectedMatch = candidate)
                                preview = preview.copy(
                                    rows = updated,
                                    matchedCount = updated.count { it.selectedMatch != null },
                                )
                                rematchRowIndex = -1
                            },
                            headlineContent = {
                                Text(candidate.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                Text("${candidate.artist} · ${candidate.formattedDuration()}")
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { rematchRowIndex = -1 }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailSheet(
    playlistName: String,
    tracks: List<TrackEntity>,
    downloadProgress: DownloadProgressState = DownloadProgressState(),
    onDismiss: () -> Unit,
    onPlayAll: () -> Unit,
    onDownloadAll: () -> Unit,
    onCancelDownloads: () -> Unit = {},
    onDownloadTrack: (TrackEntity) -> Unit = {},
    onTrackClick: (TrackEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val eligibleCount = tracks.count { !it.isDownloaded && it.source != TrackSource.LOCAL_DEVICE }
    val allSaved = tracks.isNotEmpty() && eligibleCount == 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(playlistName, style = MaterialTheme.typography.headlineSmall)
            Text(
                text = if (allSaved) {
                    "${tracks.size} tracks · All saved offline"
                } else {
                    "${tracks.size} tracks · ${tracks.size - eligibleCount} saved"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPlayAll, enabled = tracks.isNotEmpty()) {
                    Text("Play All")
                }
                FilledTonalButton(
                    onClick = onDownloadAll,
                    enabled = tracks.isNotEmpty() && !allSaved && !downloadProgress.isDownloading,
                ) {
                    if (downloadProgress.isDownloading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Downloading...")
                    } else if (allSaved) {
                        Icon(Icons.Rounded.DownloadDone, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("All Saved")
                    } else {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Download All ($eligibleCount)")
                    }
                }
            }

            if (downloadProgress.isDownloading) {
                val pct = (downloadProgress.overallProgress * 100f).toInt().coerceIn(0, 100)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val header = if (downloadProgress.batchTotal > 0) {
                                    "Downloading ${downloadProgress.batchCompleted}/${downloadProgress.batchTotal} · $pct%"
                                } else {
                                    "Downloading · $pct%"
                                }
                                Text(
                                    text = header,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                val detail = buildString {
                                    downloadProgress.currentTrackTitle?.let {
                                        append(it)
                                        append(" · ")
                                    }
                                    append(downloadProgress.formattedBytesLabel() ?: downloadProgress.statusMessage.orEmpty())
                                }.trimEnd(' ', '·')
                                if (detail.isNotEmpty()) {
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            IconButton(onClick = onCancelDownloads) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cancel downloads",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { downloadProgress.overallProgress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .padding(bottom = 24.dp),
            ) {
                itemsIndexed(tracks, key = { idx, t -> "${t.id}_$idx" }) { _, track ->
                    val isTrackDownloading = track.id in downloadProgress.activeTrackIds
                    val trackFraction = downloadProgress.progressForTrack(track.id) ?: 0f
                    ListItem(
                        modifier = Modifier.clickable { onTrackClick(track) },
                        headlineContent = { Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            val sub = if (isTrackDownloading) {
                                val pct = (trackFraction * 100f).toInt().coerceIn(0, 100)
                                "${track.artist} · Downloading $pct%"
                            } else {
                                "${track.artist} · ${track.formattedDuration()}"
                            }
                            Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        trailingContent = {
                            when {
                                track.source == TrackSource.LOCAL_DEVICE -> Unit
                                isTrackDownloading -> {
                                    CircularProgressIndicator(
                                        progress = { trackFraction },
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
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
                                        Icon(Icons.Rounded.Download, contentDescription = "Download")
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
