package com.dontlistenufeel.app.data.local

data class LocalAudioCandidate(
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    val folderPath: String,
)

object LocalAudioFilter {
    val DEFAULT_IGNORED_FOLDER_TOKENS = setOf(
        "dontlistenufeel",
        "whatsapp audio",
        "whatsapp voice notes",
        "notifications",
        "alarms",
        "ringtones",
        "call recordings",
        "call",
        "voice recorder",
    )

    fun shouldInclude(
        candidate: LocalAudioCandidate,
        excludeShortClips: Boolean,
        minDurationSec: Int,
        excludedFolders: Set<String>,
        existingDownloadedUris: Set<String>,
    ): Boolean {
        if (candidate.contentUri in existingDownloadedUris) return false

        if (excludeShortClips && candidate.durationMs < minDurationSec * 1000L) {
            return false
        }

        val normalizedFolder = candidate.folderPath.lowercase().replace('\\', '/')
        val segments = normalizedFolder.split('/').filter { it.isNotBlank() }

        if (segments.any { seg -> seg in DEFAULT_IGNORED_FOLDER_TOKENS }) {
            return false
        }

        val userExcludedLower = excludedFolders.map { it.trim().lowercase() }.toSet()
        if (userExcludedLower.isNotEmpty() && segments.any { it in userExcludedLower }) {
            return false
        }

        return true
    }

    fun extractFolderDisplayName(folderPath: String): String {
        val cleaned = folderPath.replace('\\', '/').trimEnd('/')
        return cleaned.substringAfterLast('/').ifBlank { "Internal Storage" }
    }
}
