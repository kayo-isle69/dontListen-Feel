package com.dontlistenufeel.app.data.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteProfileEngineTest {

    @Test
    fun `normalizeUsername validates lowercase handle constraints`() {
        assertEquals("kayo_vibe", TasteProfileEngine.normalizeUsername("@Kayo_Vibe"))
        assertEquals("feel99", TasteProfileEngine.normalizeUsername("  feel99 "))
        assertNull(TasteProfileEngine.normalizeUsername("ab"))
        assertNull(TasteProfileEngine.normalizeUsername("invalid handle!"))
    }

    @Test
    fun `applyLocalSignal ranks liked and repeated artists higher and penalizes skips`() {
        var profile = TasteProfile()
        profile = TasteProfileEngine.applyLocalSignal(
            profile,
            TasteEventPayload(eventType = "play", artist = "The Weeknd", genre = "R&B", durationMs = 180_000L),
        )
        profile = TasteProfileEngine.applyLocalSignal(
            profile,
            TasteEventPayload(eventType = "like", artist = "The Weeknd", genre = "R&B"),
        )
        profile = TasteProfileEngine.applyLocalSignal(
            profile,
            TasteEventPayload(eventType = "play", artist = "Skip Artist", durationMs = 10_000L),
        )
        profile = TasteProfileEngine.applyLocalSignal(
            profile,
            TasteEventPayload(eventType = "skip", artist = "Skip Artist", durationMs = 5_000L),
        )

        assertEquals("The Weeknd", profile.favoriteArtists.first().name)
        assertTrue(profile.favoriteArtists.first().score > 5.0)
        assertEquals(180_000L + 10_000L, profile.totalListeningMs)
        assertEquals(4, profile.signalCount)
    }

    @Test
    fun `buildHomeSeedArtists deduplicates case-insensitively and skips Unknown Artist`() {
        val profile = TasteProfile(
            favoriteArtists = listOf(
                WeightedArtist("Frank Ocean", 9.0),
                WeightedArtist("Unknown Artist", 5.0),
            )
        )
        val seeds = TasteProfileEngine.buildHomeSeedArtists(
            profile = profile,
            recentArtists = listOf("frank ocean", "SZA"),
            followedArtists = listOf("Tame Impala"),
        )
        assertEquals(listOf("Frank Ocean", "Tame Impala", "SZA"), seeds)
    }
}
