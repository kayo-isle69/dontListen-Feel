package com.dontlistenufeel.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dontlistenufeel.app.data.cloud.AccountUiState
import com.dontlistenufeel.app.data.cloud.TasteProfileEngine
import com.dontlistenufeel.app.data.cloud.UsernameCheckResponse
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountProfileSheet(
    accountState: AccountUiState,
    onDismiss: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onSignInWithBrowser: () -> Unit = onSignInWithGoogle,
    onSignOut: () -> Unit,
    onOpenTastePicker: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LetsVibeLogoMark(sizeDp = 44)
                Column {
                    Text(
                        text = if (accountState.isSignedIn) {
                            accountState.username?.let { "@$it" } ?: accountState.displayName ?: "Let's Vibe Member"
                        } else {
                            "Your Let's Vibe Taste Profile"
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = if (accountState.isSignedIn) {
                            accountState.email ?: "Synced securely in the cloud"
                        } else {
                            "Sign in with Google to sync your evolving taste profile across devices."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!accountState.statusMessage.isNullOrBlank()) {
                Text(
                    text = accountState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (!accountState.isSignedIn) {
                Button(
                    onClick = onSignInWithGoogle,
                    enabled = !accountState.isBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (accountState.isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Continue with Google")
                    }
                }
                OutlinedButton(
                    onClick = onSignInWithBrowser,
                    enabled = !accountState.isBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Sign in with Google (Browser)")
                }
            } else {
                val profile = accountState.tasteProfile
                Text(
                    text = "Listening Personality: ${profile.listeningPersonality}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
                val minutes = profile.totalListeningMs / 60_000L
                Text(
                    text = "${profile.signalCount} taste signals · $minutes min tracked",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (profile.favoriteGenres.isNotEmpty()) {
                    Text("Favorite Genres", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        profile.favoriteGenres.take(6).forEach { g ->
                            FilterChip(selected = true, onClick = {}, label = { Text(g.name) })
                        }
                    }
                }

                if (profile.favoriteArtists.isNotEmpty()) {
                    Text("Top Artists", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        profile.favoriteArtists.take(6).forEach { a ->
                            FilterChip(selected = true, onClick = {}, label = { Text(a.name) })
                        }
                    }
                }

                val moodThemes = (profile.moods.map { it.name } + profile.themes.map { it.name }).distinct().take(6)
                if (moodThemes.isNotEmpty()) {
                    Text("Moods & Themes", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        moodThemes.forEach { m ->
                            FilterChip(selected = false, onClick = {}, label = { Text(m) })
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onOpenTastePicker,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Tune Taste")
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Sign Out")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun UsernameSetupDialog(
    isBusy: Boolean,
    errorText: String?,
    onCheckAvailability: suspend (String) -> Result<UsernameCheckResponse>,
    onClaimUsername: (String) -> Unit,
) {
    var rawInput by remember { mutableStateOf("") }
    var availabilityNote by remember { mutableStateOf<String?>(null) }
    var isAvailable by remember { mutableStateOf(false) }

    LaunchedEffect(rawInput) {
        val cleaned = rawInput.trim().removePrefix("@")
        if (cleaned.length < 3) {
            isAvailable = false
            availabilityNote = "Choose 3-24 characters (letters, numbers, underscore)"
            return@LaunchedEffect
        }
        delay(350)
        onCheckAvailability(cleaned).onSuccess { res ->
            isAvailable = res.available
            availabilityNote = when {
                !res.error.isNullOrBlank() -> res.error
                res.available -> "@${res.username ?: cleaned.lowercase()} is available!"
                else -> "Already taken — try another handle."
            }
        }.onFailure {
            availabilityNote = "Could not verify right now — tap Save to try."
            isAvailable = TasteProfileEngine.normalizeUsername(cleaned) != null
        }
    }

    AlertDialog(
        onDismissRequest = {},
        title = { Text("Pick Your Unique @username") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Your cloud taste profile and personalized recommendations will live under this handle.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = rawInput,
                    onValueChange = { rawInput = it },
                    singleLine = true,
                    prefix = { Text("@") },
                    placeholder = { Text("kayo_vibes") },
                )
                val note = errorText ?: availabilityNote
                if (!note.isNullOrBlank()) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isAvailable && errorText == null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onClaimUsername(rawInput) },
                enabled = !isBusy && isAvailable,
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Claim Username")
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TasteOnboardingSheet(
    onSave: (genres: List<String>, artists: List<String>) -> Unit,
    onSkip: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var selectedGenres by remember { mutableStateOf(setOf<String>()) }
    var selectedArtists by remember { mutableStateOf(setOf<String>()) }

    ModalBottomSheet(
        onDismissRequest = onSkip,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "What do you feel like?",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                text = "Optional: pick a few genres and artists to kick off your personalized Home & Let's vibe recommendations.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("Genres", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TasteProfileEngine.STARTER_GENRES.forEach { genre ->
                    val chosen = genre in selectedGenres
                    FilterChip(
                        selected = chosen,
                        onClick = {
                            selectedGenres = if (chosen) selectedGenres - genre else selectedGenres + genre
                        },
                        label = { Text(genre) },
                    )
                }
            }

            Text("Artists", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TasteProfileEngine.STARTER_ARTISTS.forEach { artist ->
                    val chosen = artist in selectedArtists
                    FilterChip(
                        selected = chosen,
                        onClick = {
                            selectedArtists = if (chosen) selectedArtists - artist else selectedArtists + artist
                        },
                        label = { Text(artist) },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = onSkip) {
                    Text("Skip for now")
                }
                Button(
                    onClick = {
                        scope.launch {
                            onSave(selectedGenres.toList(), selectedArtists.toList())
                        }
                    },
                ) {
                    Text("Start Vibing")
                }
            }
        }
    }
}
