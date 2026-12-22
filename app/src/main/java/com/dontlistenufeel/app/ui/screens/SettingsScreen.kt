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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dontlistenufeel.app.BuildConfig
import com.dontlistenufeel.app.data.cloud.AccountUiState
import com.dontlistenufeel.app.data.prefs.ThemeMode
import com.dontlistenufeel.app.data.prefs.UserPreferences
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    accountState: AccountUiState = AccountUiState(),
    tempCacheUsedBytes: Long = 0L,
    discoveredLocalFolders: List<String> = emptyList(),
    onOpenAccount: () -> Unit = {},
    onSignInWithGoogle: () -> Unit = {},
    onSignInWithBrowser: () -> Unit = onSignInWithGoogle,
    onSignOut: () -> Unit = {},
    onClearTempCache: () -> Unit = {},
    onScanLocalMusic: () -> Unit = {},
    onToggleExcludedFolder: (String) -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit,
    onAmoledBlackChange: (Boolean) -> Unit,
    onTempCacheCapMbChange: (Int) -> Unit,
    onClearTempOnExitChange: (Boolean) -> Unit,
    onIncludeLocalOfflineChange: (Boolean) -> Unit,
    onExcludeShortClipsChange: (Boolean) -> Unit,
    onHeadphoneControlsChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
            )
        }

        // Cloud Account & Taste Profile
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Account & Cloud Taste Profile", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    if (accountState.isSignedIn) {
                        Text(
                            text = accountState.username?.let { "@$it" } ?: accountState.displayName ?: "Signed in",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "${accountState.tasteProfile.listeningPersonality} · ${accountState.email.orEmpty()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilledTonalButton(onClick = onOpenAccount) { Text("View Taste Profile") }
                            OutlinedButton(onClick = onSignOut) { Text("Sign Out") }
                        }
                    } else {
                        Text(
                            text = "Sign in with Google to save your evolving taste profile, favorite artists, and moods securely in the cloud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onSignInWithGoogle, enabled = !accountState.isBusy) {
                                Text("Sign in with Google")
                            }
                            OutlinedButton(onClick = onSignInWithBrowser, enabled = !accountState.isBusy) {
                                Text("Browser")
                            }
                        }
                    }
                }
            }
        }

        // Playback & Headphone / AirPods Controls
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Playback & Headphone Controls", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    SettingSwitchRow(
                        title = "AirPods & Headset Controls",
                        subtitle = "Allow play, pause, next, and previous from AirPods, Bluetooth earbuds, or wired headsets when your phone is locked or in your pocket",
                        checked = prefs.headphoneControlsEnabled,
                        onCheckedChange = onHeadphoneControlsChange,
                    )
                }
            }
        }

        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Appearance (Material You)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = prefs.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ThemeMode.entries.size,
                                ),
                                label = {
                                    Text(
                                        when (mode) {
                                            ThemeMode.SYSTEM -> "System"
                                            ThemeMode.LIGHT -> "Light"
                                            ThemeMode.DARK -> "Dark"
                                        }
                                    )
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    SettingSwitchRow(
                        title = "Pure Black (OLED Dark)",
                        subtitle = "Use true #000000 surfaces when Dark mode is active",
                        checked = prefs.amoledBlack,
                        onCheckedChange = onAmoledBlackChange,
                    )
                }
            }
        }

        item {
            var sliderMb by remember(prefs.tempCacheCapMb) {
                mutableFloatStateOf(prefs.tempCacheCapMb.toFloat())
            }
            val snappedMb = UserPreferences.clampTempCacheMb((sliderMb / 50f).roundToInt() * 50)
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Temp Cache & Offline Flow", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("LRU Temp Cache Cap", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "$snappedMb MB",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = sliderMb,
                        onValueChange = { sliderMb = it },
                        onValueChangeFinished = { onTempCacheCapMbChange(snappedMb) },
                        valueRange = UserPreferences.MIN_TEMP_CACHE_MB.toFloat()..UserPreferences.MAX_TEMP_CACHE_MB.toFloat(),
                    )
                    SettingSwitchRow(
                        title = "Clear temp cache on exit",
                        subtitle = "Wipe temporary songs when closing the app instead of keeping them across restarts",
                        checked = prefs.clearTempOnExit,
                        onCheckedChange = onClearTempOnExitChange,
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingSwitchRow(
                        title = "Include local phone music in Offline Shuffle",
                        subtitle = "Mix your device audio with temp-cached & downloaded tracks when signal drops",
                        checked = prefs.includeLocalInOfflineShuffle,
                        onCheckedChange = onIncludeLocalOfflineChange,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val usedMb = tempCacheUsedBytes / (1024L * 1024L)
                        Text(
                            text = "Currently cached: $usedMb MB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FilledTonalButton(
                            onClick = onClearTempCache,
                            enabled = tempCacheUsedBytes > 0L,
                        ) {
                            Text("Clear Temp")
                        }
                    }
                }
            }
        }

        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Local Phone Music", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    SettingSwitchRow(
                        title = "Filter out short clips (<${prefs.minLocalDurationSec}s)",
                        subtitle = "Hides notification sounds and short voice notes from your unified library",
                        checked = prefs.excludeShortLocalClips,
                        onCheckedChange = onExcludeShortClipsChange,
                    )
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(onClick = onScanLocalMusic) {
                        Text("Rescan Phone Audio")
                    }
                    if (discoveredLocalFolders.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Tap a folder to exclude/include it in Library:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(discoveredLocalFolders) { folder ->
                                val isExcluded = folder in prefs.excludedLocalFolders
                                FilterChip(
                                    selected = !isExcluded,
                                    onClick = { onToggleExcludedFolder(folder) },
                                    label = { Text(if (isExcluded) "$folder (Hidden)" else folder) },
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Backup & Restore (JSON)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Export or restore your playlists, listening history, and settings locally.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(onClick = onExportBackup) { Text("Export JSON") }
                        FilledTonalButton(onClick = onImportBackup) { Text("Restore JSON") }
                    }
                }
            }
        }

        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("About", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Let's Vibe v${BuildConfig.VERSION_NAME} · GPL-3.0 Open Source\nWe don't listen, we feel.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
