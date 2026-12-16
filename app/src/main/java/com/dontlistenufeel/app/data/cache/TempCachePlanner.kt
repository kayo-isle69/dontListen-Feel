package com.dontlistenufeel.app.data.cache

data class CachedEntry(
    val trackId: String,
    val path: String,
    val bytes: Long,
    val lastUsedAt: Long,
)

object TempCachePlanner {
    /**
     * Returns least-recently-used entries to evict so total bytes stays <= capBytes,
     * never evicting [protectedTrackId].
     */
    fun selectEvictions(
        entries: List<CachedEntry>,
        capBytes: Long,
        protectedTrackId: String? = null,
    ): List<CachedEntry> {
        if (capBytes <= 0L) {
            return entries.filter { it.trackId != protectedTrackId }
        }
        var totalBytes = entries.sumOf { it.bytes.coerceAtLeast(0L) }
        if (totalBytes <= capBytes) return emptyList()

        val sortedOldestFirst = entries
            .filter { it.trackId != protectedTrackId }
            .sortedBy { it.lastUsedAt }

        val toEvict = mutableListOf<CachedEntry>()
        for (entry in sortedOldestFirst) {
            if (totalBytes <= capBytes) break
            toEvict.add(entry)
            totalBytes -= entry.bytes.coerceAtLeast(0L)
        }
        return toEvict
    }
}
