package com.dontlistenufeel.app.data.importer

import com.dontlistenufeel.app.data.local.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackMatcherTest {
    @Test
    fun `ranks official duration-matched track above slowed reverb remix`() {
        val stub = ImportedTrackStub(
            title = "Midnight City",
            artist = "M83",
            durationMs = 243_000L,
        )

        val remix = TrackEntity(
            id = "yt_remix",
            title = "Midnight City (Slowed + Reverb)",
            artist = "M83",
            durationMs = 310_000L,
        )
        val official = TrackEntity(
            id = "yt_official",
            title = "Midnight City",
            artist = "M83",
            durationMs = 244_000L,
        )
        val loop = TrackEntity(
            id = "yt_loop",
            title = "Midnight City 1 Hour Loop",
            artist = "M83",
            durationMs = 3_600_000L,
        )

        val ranked = TrackMatcher.rankCandidates(stub, listOf(remix, loop, official))
        assertEquals("yt_official", ranked.first().id)
    }
}
