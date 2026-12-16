package com.dontlistenufeel.app.data.download

object DownloadFilenameSanitizer {
    private val INVALID_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+")
    private val MULTI_SPACE = Regex("\\s+")

    fun buildFileName(artist: String, title: String, extension: String): String {
        val cleanArtist = sanitizeSegment(artist).ifBlank { "Unknown Artist" }
        val cleanTitle = sanitizeSegment(title).ifBlank { "Untitled" }
        val cleanExt = extension.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "m4a" }
        val base = "$cleanArtist - $cleanTitle".take(120).trimEnd('.', ' ')
        return "$base.$cleanExt"
    }

    private fun sanitizeSegment(raw: String): String =
        raw.replace(INVALID_CHARS, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
}
