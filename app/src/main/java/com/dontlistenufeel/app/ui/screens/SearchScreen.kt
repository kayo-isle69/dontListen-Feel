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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dontlistenufeel.app.data.download.DownloadProgressState
import com.dontlistenufeel.app.data.local.TrackEntity
import com.dontlistenufeel.app.data.repository.MusicRepository
import com.dontlistenufeel.app.ui.components.TrackArtwork
import kotlinx.coroutines.delay

private enum class SearchScope(val label: String) {
    ONLINE("YouTube Music"),
    LIBRARY("Local & Saved"),
}

@Composable
fun SearchScreen(
    repository: MusicRepository,
    downloadProgress: DownloadProgressState = DownloadProgressState(),
    downloadedTrackIds: Set<String> = emptySet(),
    onTrackClick: (TrackEntity) -> Unit,
    onDownloadTrack: (TrackEntity) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var scope by rememberSaveable { mutableStateOf(SearchScope.ONLINE) }
    var results by remember { mutableStateOf<List<TrackEntity>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var searchNonce by remember { mutableIntStateOf(0) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(query, scope, searchNonce) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            results = emptyList()
            isLoading = false
            errorMessage = null
            return@LaunchedEffect
        }
        delay(350)
        isLoading = true
        errorMessage = null
        when (scope) {
            SearchScope.ONLINE -> {
                repository.searchOnline(trimmed)
                    .onSuccess { tracks ->
                        results = tracks
                        isLoading = false
                    }
                    .onFailure {
                        results = emptyList()
                        errorMessage = "Could not reach YouTube Music. Switch to \"Local & Saved\" while offline or retry."
                        isLoading = false
                    }
            }
            SearchScope.LIBRARY -> {
                results = repository.searchLocal(trimmed)
                isLoading = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineLarge,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            singleLine = true,
            placeholder = { Text("Songs, artists, albums, or local files") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                    searchNonce++
                }
            ),
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchScope.entries.forEach { item ->
                FilterChip(
                    selected = scope == item,
                    onClick = { scope = item },
                    label = { Text(item.label) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        when {
            query.isBlank() -> {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("Find your next feel", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Searches YouTube Music directly on-device with zero login, or filters your local & saved tracks instantly.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(errorMessage.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(onClick = { searchNonce++ }) {
                            Text("Retry")
                        }
                    }
                }
            }
            results.isEmpty() -> {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "No matches for \"${query.trim()}\"",
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(results, key = { it.id }) { track ->
                        val isDownloading = track.id in downloadProgress.activeTrackIds
                        val trackFraction = downloadProgress.progressForTrack(track.id) ?: 0f
                        val isSaved = track.isDownloaded || track.id in downloadedTrackIds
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
                                                IconButton(onClick = { onDownloadTrack(track) }) {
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
                }
            }
        }
    }
}
