package com.dontlistenufeel.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowRightAlt
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dontlistenufeel.app.data.download.DownloadProgressState
import com.dontlistenufeel.app.player.AudioEffectsState
import com.dontlistenufeel.app.player.PlaybackUiState
import com.dontlistenufeel.app.player.TransportCycleMode

@Composable
fun DownloadProgressBanner(
    progress: DownloadProgressState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!progress.isDownloading) return
    val pct = (progress.overallProgress * 100f).toInt().coerceIn(0, 100)
    val headline = if (progress.batchTotal > 0) {
        val label = progress.batchLabel ?: "Playlist"
        "Downloading $label (${progress.batchCompleted}/${progress.batchTotal})"
    } else {
        "Downloading ${progress.currentTrackTitle ?: "song"}"
    }
    val subline = buildString {
        if (progress.batchTotal > 0 && !progress.currentTrackTitle.isNullOrBlank()) {
            append(progress.currentTrackTitle)
            append(" · ")
        }
        append(progress.formattedBytesLabel() ?: progress.statusMessage ?: "$pct%")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 3.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel downloads",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress.overallProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )
        }
    }
}

@Composable
fun OfflineStatusPill(
    isOffline: Boolean,
    isOfflineFlowActive: Boolean,
    onTapOfflineShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!isOffline && !isOfflineFlowActive) return
    Surface(
        onClick = onTapOfflineShuffle,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.OfflineBolt,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
                text = if (isOfflineFlowActive) {
                    "Offline · Playing cached vibe"
                } else {
                    "Offline · Tap to shuffle cached & saved songs"
                },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

@Composable
fun MiniPlayerBar(
    state: PlaybackUiState,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onExpand),
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 4.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackArtwork(
                    artworkUrl = track?.artworkUrl,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    cornerRadius = 14.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track?.title ?: "Nothing playing yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track?.artist ?: "We don't listen, we feel.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (state.isBuffering) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                } else {
                    IconButton(onClick = onTogglePlay) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                        )
                    }
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next track")
                }
            }
            if (track != null) {
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    state: PlaybackUiState,
    effectsState: AudioEffectsState,
    onDismiss: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onCycleTransportMode: () -> Unit,
    isCurrentTrackLiked: Boolean = false,
    onToggleLike: () -> Unit = {},
    onPlaybackSpeedChange: (Float) -> Unit,
    onSleepTimerMinutes: (Int?) -> Unit,
    onSleepEndOfTrack: (Boolean) -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onEqToggle: (Boolean) -> Unit,
    onEqBandChange: (Short, Short) -> Unit,
    onEqPresetSelect: (Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    downloadProgress: DownloadProgressState = DownloadProgressState(),
    isCurrentTrackDownloaded: Boolean = false,
    onDownloadClick: () -> Unit = {},
    onLyricsClick: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showQueueDialog by remember { mutableStateOf(false) }
    var showEqDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }

    val track = state.currentTrack

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AssistChip(
                onClick = {},
                label = { Text(state.statusBadge) },
                leadingIcon = {
                    Icon(
                        imageVector = if (state.isOfflineFlowActive) Icons.Rounded.OfflineBolt else Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
            if (!state.errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
            Spacer(Modifier.height(12.dp))

            // Edge-to-edge full-width square cover art (ContentScale.Crop prevents any stretching)
            TrackArtwork(
                artworkUrl = track?.artworkUrl,
                contentDescription = "Album artwork",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .aspectRatio(1f),
                cornerRadius = 20.dp,
                fallbackIconSize = 92.dp,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(18.dp))
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = track?.title ?: "Nothing playing yet",
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = track?.artist ?: "Pick a song to feel the vibe",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Slider(
                    value = state.progress,
                    onValueChange = onSeek,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(state.elapsedLabel, style = MaterialTheme.typography.labelLarge)
                    Text(state.durationLabel, style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val (modeIcon, modeLabel, modeActive) = when (state.transportCycleMode) {
                        TransportCycleMode.NORMAL -> Triple(Icons.AutoMirrored.Rounded.ArrowRightAlt, "Normal order", false)
                        TransportCycleMode.SHUFFLE -> Triple(Icons.Rounded.Shuffle, "Shuffle on", true)
                        TransportCycleMode.REPEAT_ONE -> Triple(Icons.Rounded.RepeatOne, "Repeat song", true)
                    }
                    IconButton(onClick = onCycleTransportMode) {
                        Icon(
                            imageVector = modeIcon,
                            contentDescription = modeLabel,
                            tint = if (modeActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onPrevious) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(34.dp))
                    }
                    FilledIconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    IconButton(onClick = onNext) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(34.dp))
                    }
                    IconButton(onClick = onToggleLike, enabled = track != null) {
                        Icon(
                            imageVector = if (isCurrentTrackLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isCurrentTrackLiked) "Unlike song" else "Like song",
                            tint = if (isCurrentTrackLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                val isCurrentDownloading = track != null && track.id in downloadProgress.activeTrackIds
                val currentDownloadFraction = track?.let { downloadProgress.progressForTrack(it.id) } ?: 0f
                val saved = isCurrentTrackDownloaded || track?.isDownloaded == true

                if (isCurrentDownloading) {
                    val pct = (currentDownloadFraction * 100f).toInt().coerceIn(0, 100)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = downloadProgress.formattedBytesLabel() ?: "Downloading...",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { currentDownloadFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    IconButton(onClick = onDownloadClick, enabled = track != null && !isCurrentDownloading) {
                        if (isCurrentDownloading) {
                            CircularProgressIndicator(
                                progress = { currentDownloadFraction },
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                            )
                        } else {
                            Icon(
                                imageVector = if (saved) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                contentDescription = if (saved) "Saved" else "Download",
                                tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(onClick = onLyricsClick, enabled = track != null) {
                        Icon(Icons.Rounded.Lyrics, contentDescription = "Live Lyrics")
                    }
                    IconButton(onClick = { showSpeedDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = "Playback speed",
                            tint = if (state.playbackSpeed != 1.0f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showSleepDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = "Sleep timer",
                            tint = if (state.sleepTimerRemainingSec != null || state.sleepAtEndOfTrack) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    IconButton(onClick = { showEqDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Equalizer,
                            contentDescription = "Equalizer",
                            tint = if (effectsState.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showQueueDialog = true }) {
                        Icon(Icons.Rounded.QueueMusic, contentDescription = "Queue")
                    }
                }
            }
        }
    }

    if (showQueueDialog) {
        AlertDialog(
            onDismissRequest = { showQueueDialog = false },
            title = { Text("Up Next (${state.queue.size})") },
            text = {
                if (state.queue.isEmpty()) {
                    Text("Queue is empty.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        itemsIndexed(state.queue, key = { idx, item -> "${item.id}_$idx" }) { index, item ->
                            ListItem(
                                modifier = Modifier.clickable { onSelectQueueIndex(index) },
                                headlineContent = {
                                    Text(
                                        text = item.title,
                                        color = if (index == state.currentIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = {
                                    Text(item.artist, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                                trailingContent = {
                                    Row {
                                        if (index > 0) {
                                            IconButton(onClick = { onMoveQueueItem(index, index - 1) }) {
                                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up")
                                            }
                                        }
                                        if (index < state.queue.lastIndex) {
                                            IconButton(onClick = { onMoveQueueItem(index, index + 1) }) {
                                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down")
                                            }
                                        }
                                        IconButton(onClick = { onRemoveQueueItem(index) }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove")
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQueueDialog = false }) { Text("Done") }
            },
        )
    }

    if (showSpeedDialog) {
        val speeds = listOf(0.75f, 0.9f, 1.0f, 1.15f, 1.25f, 1.5f, 2.0f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Playback Speed (${state.playbackSpeed}x)") },
            text = {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(speeds) { _, speed ->
                        FilterChip(
                            selected = state.playbackSpeed == speed,
                            onClick = {
                                onPlaybackSpeedChange(speed)
                                showSpeedDialog = false
                            },
                            label = { Text("${speed}x") },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text("Close") }
            },
        )
    }

    if (showSleepDialog) {
        val presets = listOf(15, 30, 45, 60)
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Sleep Timer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.sleepTimerRemainingSec?.let { secs ->
                        Text("Pausing in ${secs / 60}m ${secs % 60}s", color = MaterialTheme.colorScheme.primary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        presets.forEach { mins ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    onSleepTimerMinutes(mins)
                                    showSleepDialog = false
                                },
                                label = { Text("${mins}m") },
                            )
                        }
                    }
                    FilterChip(
                        selected = state.sleepAtEndOfTrack,
                        onClick = {
                            onSleepEndOfTrack(!state.sleepAtEndOfTrack)
                            showSleepDialog = false
                        },
                        label = { Text("End of current track") },
                    )
                    if (state.sleepTimerRemainingSec != null || state.sleepAtEndOfTrack) {
                        TextButton(onClick = {
                            onSleepTimerMinutes(null)
                            showSleepDialog = false
                        }) {
                            Text("Turn off timer")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("Close") }
            },
        )
    }

    if (showEqDialog) {
        AlertDialog(
            onDismissRequest = { showEqDialog = false },
            title = { Text("Equalizer & Bass Boost") },
            text = {
                if (!effectsState.available) {
                    Text("Start playing audio first to bind the Android Equalizer & Bass Boost.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Enable Audio Effects")
                            Switch(checked = effectsState.enabled, onCheckedChange = onEqToggle)
                        }
                        if (effectsState.presets.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                itemsIndexed(effectsState.presets) { idx, name ->
                                    FilterChip(
                                        selected = effectsState.selectedPreset == idx,
                                        onClick = { onEqPresetSelect(idx) },
                                        label = { Text(name) },
                                    )
                                }
                            }
                        }
                        Text("Bass Boost: ${(effectsState.bassBoostStrength / 10)}%")
                        Slider(
                            value = effectsState.bassBoostStrength.toFloat(),
                            onValueChange = { onBassBoostChange(it.toInt()) },
                            valueRange = 0f..1000f,
                            enabled = effectsState.enabled,
                        )
                        effectsState.bands.forEach { band ->
                            val freqLabel = if (band.centerFreqHz >= 1000) {
                                "${band.centerFreqHz / 1000} kHz"
                            } else {
                                "${band.centerFreqHz} Hz"
                            }
                            Text("$freqLabel (${band.levelMb / 100} dB)", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = band.levelMb.toFloat(),
                                onValueChange = { onEqBandChange(band.index, it.toInt().toShort()) },
                                valueRange = effectsState.minLevelMb.toFloat()..effectsState.maxLevelMb.toFloat(),
                                enabled = effectsState.enabled,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEqDialog = false }) { Text("Done") }
            },
        )
    }
}
