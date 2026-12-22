package com.dontlistenufeel.app.data.cloud

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.dontlistenufeel.app.R
import com.dontlistenufeel.app.data.local.FollowedArtistEntity
import com.dontlistenufeel.app.data.prefs.UserPreferencesRepository
import com.dontlistenufeel.app.data.repository.MusicRepository
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CopyOnWriteArrayList

data class AccountUiState(
    val isSignedIn: Boolean = false,
    val isBusy: Boolean = false,
    val uid: String? = null,
    val email: String? = null,
    val displayName: String? = null,
    val photoUrl: String? = null,
    val username: String? = null,
    val needsUsername: Boolean = false,
    val needsOnboarding: Boolean = false,
    val tasteProfile: TasteProfile = TasteProfile(),
    val statusMessage: String? = null,
)

class AccountProfileManager(
    context: Context,
    private val cloudApiClient: CloudApiClient,
    private val preferencesRepository: UserPreferencesRepository,
    private val musicRepository: MusicRepository,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val auth: FirebaseAuth? = runCatching { FirebaseAuth.getInstance() }.getOrNull()

    private val _state = MutableStateFlow(AccountUiState())
    val state: StateFlow<AccountUiState> = _state.asStateFlow()

    private val pendingEvents = CopyOnWriteArrayList<TasteEventPayload>()
    private var flushJob: Job? = null

    init {
        val currentUser = auth?.currentUser
        if (currentUser != null) {
            _state.update {
                it.copy(
                    isSignedIn = true,
                    uid = currentUser.uid,
                    email = currentUser.email,
                    displayName = currentUser.displayName,
                    photoUrl = currentUser.photoUrl?.toString(),
                )
            }
            scope.launch { refreshFromCloud() }
        } else {
            // Recover browser OAuth sign-in if Android recreated the Activity while returning from Chrome
            auth?.pendingAuthResult?.addOnSuccessListener { result ->
                val user = result.user ?: return@addOnSuccessListener
                _state.update {
                    it.copy(
                        isSignedIn = true,
                        isBusy = false,
                        uid = user.uid,
                        email = user.email,
                        displayName = user.displayName,
                        photoUrl = user.photoUrl?.toString(),
                        statusMessage = null,
                    )
                }
                scope.launch { refreshFromCloud() }
            }
        }
    }

    /**
     * Explicit button-triggered Google Sign-In:
     * 1. Uses GetSignInWithGoogleOption (native account chooser, never throttled by One-Tap cooldown)
     *    with a strict 12s timeout so it can never spin indefinitely.
     * 2. If Credential Manager times out or is unavailable on the device, automatically falls back
     *    to Firebase's Chrome Custom Tab OAuthProvider ("google.com"), which works on all Android devices.
     */
    suspend fun signInWithGoogle(activity: Activity): Result<Unit> {
        val firebaseAuth = auth ?: return Result.failure(IllegalStateException("Firebase Auth unavailable"))
        _state.update { it.copy(isBusy = true, statusMessage = "Opening Google Sign-In...") }

        return try {
            val webClientId = activity.getString(R.string.default_web_client_id)
            val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val credentialResult = try {
                withTimeout(CREDENTIAL_MANAGER_TIMEOUT_MS) {
                    withContext(Dispatchers.Main) {
                        val credentialManager = CredentialManager.create(activity)
                        credentialManager.getCredential(context = activity, request = request)
                    }
                }
            } catch (cancelled: GetCredentialCancellationException) {
                throw cancelled
            } catch (err: Throwable) {
                if (err is CancellationException && err !is kotlinx.coroutines.TimeoutCancellationException) {
                    throw err
                }
                // Automatic seamless fallback to browser OAuth Custom Tab
                return signInWithGoogleBrowserInternal(activity, firebaseAuth)
            }

            val credential = credentialResult.credential
            if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                return signInWithGoogleBrowserInternal(activity, firebaseAuth)
            }

            val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val firebaseCred = GoogleAuthProvider.getCredential(googleIdToken, null)
            val authResult = withTimeout(FIREBASE_AUTH_TIMEOUT_MS) {
                firebaseAuth.signInWithCredential(firebaseCred).await()
            }
            val user = authResult.user ?: throw IllegalStateException("Firebase sign-in returned no user")

            onFirebaseSignedIn(user.uid, user.email, user.displayName, user.photoUrl?.toString())
            Result.success(Unit)
        } catch (cancelled: GetCredentialCancellationException) {
            _state.update { it.copy(statusMessage = "Sign-in canceled.") }
            Result.failure(cancelled)
        } catch (err: Throwable) {
            if (err is CancellationException) throw err
            _state.update {
                it.copy(statusMessage = err.localizedMessage ?: "Google Sign-In failed")
            }
            Result.failure(err)
        } finally {
            _state.update { it.copy(isBusy = false) }
        }
    }

    suspend fun signInWithGoogleBrowser(activity: Activity): Result<Unit> {
        val firebaseAuth = auth ?: return Result.failure(IllegalStateException("Firebase Auth unavailable"))
        _state.update { it.copy(isBusy = true, statusMessage = "Opening Google in browser...") }
        return try {
            signInWithGoogleBrowserInternal(activity, firebaseAuth)
        } finally {
            _state.update { it.copy(isBusy = false) }
        }
    }

    private suspend fun signInWithGoogleBrowserInternal(
        activity: Activity,
        firebaseAuth: FirebaseAuth,
    ): Result<Unit> {
        return try {
            _state.update { it.copy(statusMessage = "Opening Google in browser...") }
            val provider = OAuthProvider.newBuilder("google.com")
                .addCustomParameter("prompt", "select_account")
                .build()
            val authResult = withContext(Dispatchers.Main) {
                firebaseAuth.startActivityForSignInWithProvider(activity, provider).await()
            }
            val user = authResult.user ?: throw IllegalStateException("Google browser sign-in returned no user")
            onFirebaseSignedIn(user.uid, user.email, user.displayName, user.photoUrl?.toString())
            Result.success(Unit)
        } catch (err: Throwable) {
            if (err is CancellationException) throw err
            _state.update {
                it.copy(statusMessage = err.localizedMessage ?: "Google Sign-In canceled")
            }
            Result.failure(err)
        }
    }

    private suspend fun onFirebaseSignedIn(
        uid: String,
        email: String?,
        displayName: String?,
        photoUrl: String?,
    ) {
        _state.update {
            it.copy(
                isSignedIn = true,
                uid = uid,
                email = email,
                displayName = displayName,
                photoUrl = photoUrl,
                statusMessage = null,
            )
        }
        refreshFromCloud()
    }

    suspend fun signOut() {
        runCatching { auth?.signOut() }
        runCatching {
            CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
        }
        preferencesRepository.setCachedUsername(null)
        _state.value = AccountUiState()
    }

    suspend fun refreshFromCloud() {
        val token = getIdToken() ?: return
        cloudApiClient.fetchMe(token).onSuccess { me ->
            preferencesRepository.setCachedUsername(me.user.username)
            preferencesRepository.setOnboardingCompleted(me.user.onboardingCompleted)

            if (me.followedArtists.isNotEmpty()) {
                musicRepository.syncFollowedArtistsFromCloud(
                    me.followedArtists.map {
                        FollowedArtistEntity(
                            artistKey = it.artistKey,
                            name = it.name,
                            artworkUrl = it.artworkUrl,
                        )
                    }
                )
            }

            _state.update {
                it.copy(
                    isSignedIn = true,
                    uid = me.user.uid,
                    email = me.user.email ?: it.email,
                    displayName = me.user.displayName ?: it.displayName,
                    photoUrl = me.user.photoUrl ?: it.photoUrl,
                    username = me.user.username,
                    needsUsername = me.user.username.isNullOrBlank(),
                    needsOnboarding = !me.user.username.isNullOrBlank() && !me.user.onboardingCompleted,
                    tasteProfile = me.tasteProfile,
                    statusMessage = null,
                )
            }
        }
    }

    suspend fun checkUsernameAvailability(raw: String): Result<UsernameCheckResponse> {
        val normalized = TasteProfileEngine.normalizeUsername(raw)
            ?: return Result.success(
                UsernameCheckResponse(
                    available = false,
                    error = "Use 3-24 characters: letters, numbers, or underscores.",
                )
            )
        val token = getIdToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        return cloudApiClient.checkUsername(token, normalized)
    }

    suspend fun claimUsername(raw: String): Result<String> {
        val normalized = TasteProfileEngine.normalizeUsername(raw)
            ?: return Result.failure(IllegalArgumentException("Use 3-24 letters, numbers, or underscores."))
        val token = getIdToken() ?: return Result.failure(IllegalStateException("Not signed in"))
        _state.update { it.copy(isBusy = true, statusMessage = null) }
        return cloudApiClient.claimUsername(token, normalized).fold(
            onSuccess = { res ->
                val finalUsername = res.username ?: normalized
                preferencesRepository.setCachedUsername(finalUsername)
                _state.update {
                    it.copy(
                        isBusy = false,
                        username = finalUsername,
                        needsUsername = false,
                        needsOnboarding = !it.tasteProfile.hasSignals,
                    )
                }
                Result.success(finalUsername)
            },
            onFailure = { err ->
                val friendly = if (err.message?.contains("taken", ignoreCase = true) == true) {
                    "That username is already taken. Try another one."
                } else {
                    err.localizedMessage ?: "Could not save username"
                }
                _state.update { it.copy(isBusy = false, statusMessage = friendly) }
                Result.failure(IllegalStateException(friendly))
            }
        )
    }

    suspend fun completeOnboarding(genres: List<String>, artists: List<String>): Result<Unit> {
        val token = getIdToken()
        var localProfile = _state.value.tasteProfile
        genres.forEach { g ->
            localProfile = TasteProfileEngine.applyLocalSignal(
                localProfile,
                TasteEventPayload(eventType = "onboarding", genre = g),
            )
        }
        artists.forEach { a ->
            localProfile = TasteProfileEngine.applyLocalSignal(
                localProfile,
                TasteEventPayload(eventType = "onboarding", artist = a),
            )
        }
        _state.update { it.copy(tasteProfile = localProfile, needsOnboarding = false) }
        preferencesRepository.setOnboardingCompleted(true)

        if (token != null) {
            cloudApiClient.submitOnboarding(token, genres, artists).onSuccess { resp ->
                _state.update { it.copy(tasteProfile = resp.tasteProfile, needsOnboarding = false) }
            }
            artists.forEach { name ->
                musicRepository.followArtistIfNeeded(name, null)
            }
        }
        return Result.success(Unit)
    }

    fun dismissOnboarding() {
        _state.update { it.copy(needsOnboarding = false) }
        scope.launch {
            preferencesRepository.setOnboardingCompleted(true)
            val token = getIdToken() ?: return@launch
            cloudApiClient.submitOnboarding(token, emptyList(), emptyList())
        }
    }

    fun syncFollowChange(artistName: String, artworkUrl: String?, followed: Boolean) {
        if (followed) {
            recordTasteSignal(
                TasteEventPayload(
                    eventType = "follow",
                    artist = artistName,
                    artworkUrl = artworkUrl,
                ),
                immediateFlush = true,
            )
        }
        scope.launch {
            val token = getIdToken() ?: return@launch
            cloudApiClient.setFollowArtist(token, artistName, artworkUrl, followed)
        }
    }

    fun recordTasteSignal(event: TasteEventPayload, immediateFlush: Boolean = false) {
        _state.update { current ->
            current.copy(tasteProfile = TasteProfileEngine.applyLocalSignal(current.tasteProfile, event))
        }
        pendingEvents.add(event)
        if (immediateFlush || pendingEvents.size >= 4) {
            flushPendingSignals()
        } else if (flushJob?.isActive != true) {
            flushJob = scope.launch {
                delay(15_000L)
                flushPendingSignals()
            }
        }
    }

    private fun flushPendingSignals() {
        if (pendingEvents.isEmpty()) return
        scope.launch {
            val token = getIdToken() ?: return@launch
            val batch = pendingEvents.toList()
            pendingEvents.clear()
            cloudApiClient.syncTasteEvents(token, batch).onSuccess { resp ->
                _state.update { it.copy(tasteProfile = resp.tasteProfile) }
            }.onFailure {
                if (pendingEvents.size < 50) {
                    pendingEvents.addAll(0, batch.take(50 - pendingEvents.size))
                }
            }
        }
    }

    private suspend fun getIdToken(): String? {
        val user = auth?.currentUser ?: return null
        return runCatching { user.getIdToken(false).await().token }.getOrNull()
    }

    companion object {
        private const val CREDENTIAL_MANAGER_TIMEOUT_MS = 10_000L
        private const val FIREBASE_AUTH_TIMEOUT_MS = 20_000L
    }
}
