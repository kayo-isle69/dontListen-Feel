package com.dontlistenufeel.app.data.download

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadFilenameSanitizerTest {
    @Test
    fun `sanitizes illegal filesystem characters and trims cleanly`() {
        val name = DownloadFilenameSanitizer.buildFileName(
            artist = "AC/DC: Live*",
            title = "Back? In \"Black\" <Remaster>",
            extension = ".M4A",
        )
        assertEquals("AC DC Live - Back In Black Remaster.m4a", name)
    }

    @Test
    fun `handles blank artist, title, and extension safely`() {
        assertEquals(
            "Unknown Artist - Untitled.m4a",
            DownloadFilenameSanitizer.buildFileName("   ", "", ""),
        )
    }
}
