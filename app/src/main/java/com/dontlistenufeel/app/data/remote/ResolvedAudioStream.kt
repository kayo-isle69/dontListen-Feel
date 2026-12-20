package com.dontlistenufeel.app.data.remote

data class ResolvedAudioStream(
    val videoId: String,
    val url: String,
    val mimeType: String,
    val fileExtension: String,
    val bitrateBps: Int,
    val contentLengthBytes: Long? = null,
    val userAgent: String? = null,
    val expiresAtMs: Long = System.currentTimeMillis() + DEFAULT_TTL_MS,
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs >= expiresAtMs

    companion object {
        const val DEFAULT_TTL_MS: Long = 30L * 60L * 1000L
    }
}

fun interface AudioStreamSource {
    suspend fun resolve(videoId: String): ResolvedAudioStream?
}
