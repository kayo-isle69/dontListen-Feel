package com.dontlistenufeel.app.data.cloud

import kotlinx.serialization.Serializable

@Serializable
data class WeightedItem(
    val name: String,
    val score: Double = 0.0,
)

@Serializable
data class WeightedArtist(
    val name: String,
    val score: Double = 0.0,
    val artworkUrl: String? = null,
)

@Serializable
data class TasteProfile(
    val favoriteGenres: List<WeightedItem> = emptyList(),
    val favoriteArtists: List<WeightedArtist> = emptyList(),
    val themes: List<WeightedItem> = emptyList(),
    val moods: List<WeightedItem> = emptyList(),
    val listeningPersonality: String = "Sound Explorer",
    val totalListeningMs: Long = 0L,
    val signalCount: Int = 0,
) {
    val hasSignals: Boolean
        get() = signalCount > 0 || favoriteArtists.isNotEmpty() || favoriteGenres.isNotEmpty()
}

@Serializable
data class CloudUser(
    val uid: String,
    val username: String? = null,
    val displayName: String? = null,
    val email: String? = null,
    val photoUrl: String? = null,
    val onboardingCompleted: Boolean = false,
)

@Serializable
data class CloudFollowedArtist(
    val artistKey: String,
    val name: String,
    val artworkUrl: String? = null,
)

@Serializable
data class MeResponse(
    val user: CloudUser,
    val tasteProfile: TasteProfile = TasteProfile(),
    val followedArtists: List<CloudFollowedArtist> = emptyList(),
)

@Serializable
data class UsernameCheckResponse(
    val username: String? = null,
    val available: Boolean = false,
    val error: String? = null,
)

@Serializable
data class UsernameClaimResponse(
    val ok: Boolean = false,
    val username: String? = null,
    val error: String? = null,
)

@Serializable
data class TasteEventPayload(
    val eventType: String,
    val artist: String? = null,
    val title: String? = null,
    val genre: String? = null,
    val mood: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
)

@Serializable
data class SyncRequest(
    val events: List<TasteEventPayload>,
)

@Serializable
data class SyncResponse(
    val ok: Boolean = false,
    val tasteProfile: TasteProfile = TasteProfile(),
)

@Serializable
data class OnboardingRequest(
    val genres: List<String>,
    val artists: List<String>,
)

@Serializable
data class FollowArtistRequest(
    val artistName: String,
    val artworkUrl: String? = null,
    val follow: Boolean = true,
)

object TasteProfileEngine {
    private val USERNAME_REGEX = Regex("^[a-z0-9_]{3,24}$")

    val STARTER_GENRES = listOf(
        "Hip-Hop", "R&B", "Pop", "Indie", "Lo-Fi", "Afrobeats",
        "Electronic", "Rock", "Arabic", "Raï", "Latin", "Jazz",
        "K-Pop", "Soul", "Chill", "Classical",
    )

    val STARTER_ARTISTS = listOf(
        "The Weeknd", "Frank Ocean", "Kendrick Lamar", "SZA",
        "Drake", "Billie Eilish", "Tame Impala", "Travis Scott",
        "Burna Boy", "Bad Bunny", "Daft Punk", "Arctic Monkeys",
        "Lana Del Rey", "Tyler, The Creator", "Fred again..", "Amr Diab",
    )

    private val EVENT_WEIGHTS = mapOf(
        "play" to 2.0,
        "repeat" to 3.5,
        "like" to 4.5,
        "follow" to 5.0,
        "search" to 1.8,
        "import" to 2.5,
        "onboarding" to 6.0,
        "skip" to -1.5,
    )

    fun normalizeUsername(raw: String): String? {
        val cleaned = raw.trim().removePrefix("@").lowercase()
        return if (USERNAME_REGEX.matches(cleaned)) cleaned else null
    }

    fun applyLocalSignal(current: TasteProfile, event: TasteEventPayload): TasteProfile {
        val weight = EVENT_WEIGHTS[event.eventType.lowercase()] ?: 1.0
        val timeBoost = when {
            event.durationMs >= 120_000L -> 1.35
            event.durationMs >= 45_000L -> 1.1
            else -> 1.0
        }
        val delta = if (weight > 0) weight * timeBoost else weight

        val updatedArtists = updateArtists(current.favoriteArtists, event.artist, delta, event.artworkUrl)
        val updatedGenres = updateItems(current.favoriteGenres, event.genre, delta)
        val updatedMoods = updateItems(current.moods, event.mood, delta * 0.85)
        val addedMs = if (event.eventType == "play" || event.eventType == "repeat") {
            event.durationMs.coerceIn(0L, 1_800_000L)
        } else {
            0L
        }

        return current.copy(
            favoriteArtists = updatedArtists,
            favoriteGenres = updatedGenres,
            moods = updatedMoods,
            totalListeningMs = current.totalListeningMs + addedMs,
            signalCount = current.signalCount + 1,
        )
    }

    fun buildHomeSeedArtists(profile: TasteProfile, recentArtists: List<String>, followedArtists: List<String>): List<String> {
        return (profile.favoriteArtists.map { it.name } + followedArtists + recentArtists)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("Unknown Artist", ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(6)
    }

    fun buildHomeSeedGenres(profile: TasteProfile): List<String> {
        return profile.favoriteGenres
            .map { it.name.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .take(4)
    }

    private fun updateArtists(
        existing: List<WeightedArtist>,
        rawName: String?,
        delta: Double,
        artworkUrl: String?,
    ): List<WeightedArtist> {
        val name = rawName?.trim().orEmpty()
        if (name.isEmpty() || name.equals("Unknown Artist", ignoreCase = true)) return existing
        val map = existing.associateBy { it.name.lowercase() }.toMutableMap()
        val key = name.lowercase()
        val prev = map[key]
        val nextScore = ((prev?.score ?: 0.0) + delta).coerceAtLeast(0.0)
        if (nextScore <= 0.05) {
            map.remove(key)
        } else {
            map[key] = WeightedArtist(
                name = prev?.name ?: name,
                score = nextScore,
                artworkUrl = artworkUrl ?: prev?.artworkUrl,
            )
        }
        return map.values.sortedByDescending { it.score }.take(20)
    }

    private fun updateItems(
        existing: List<WeightedItem>,
        rawName: String?,
        delta: Double,
    ): List<WeightedItem> {
        val name = rawName?.trim().orEmpty()
        if (name.isEmpty()) return existing
        val map = existing.associateBy { it.name.lowercase() }.toMutableMap()
        val key = name.lowercase()
        val prev = map[key]
        val nextScore = ((prev?.score ?: 0.0) + delta).coerceAtLeast(0.0)
        if (nextScore <= 0.05) {
            map.remove(key)
        } else {
            map[key] = WeightedItem(name = prev?.name ?: name, score = nextScore)
        }
        return map.values.sortedByDescending { it.score }.take(12)
    }
}
