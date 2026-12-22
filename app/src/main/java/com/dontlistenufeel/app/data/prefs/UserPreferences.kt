package com.dontlistenufeel.app.data.prefs

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK;

    companion object {
        fun fromStored(value: String?): ThemeMode =
            entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoledBlack: Boolean = false,
    val tempCacheCapMb: Int = DEFAULT_TEMP_CACHE_MB,
    val clearTempOnExit: Boolean = false,
    val includeLocalInOfflineShuffle: Boolean = true,
    val excludeShortLocalClips: Boolean = true,
    val minLocalDurationSec: Int = DEFAULT_MIN_LOCAL_DURATION_SEC,
    val excludedLocalFolders: Set<String> = emptySet(),
    val headphoneControlsEnabled: Boolean = true,
    val cachedUsername: String? = null,
    val onboardingCompleted: Boolean = false,
) {
    val tempCacheCapBytes: Long
        get() = clampTempCacheMb(tempCacheCapMb).toLong() * 1024L * 1024L

    companion object {
        const val MIN_TEMP_CACHE_MB = 100
        const val MAX_TEMP_CACHE_MB = 2048
        const val DEFAULT_TEMP_CACHE_MB = 500
        const val MIN_LOCAL_DURATION_SEC = 5
        const val MAX_LOCAL_DURATION_SEC = 180
        const val DEFAULT_MIN_LOCAL_DURATION_SEC = 30

        fun clampTempCacheMb(valueMb: Int): Int =
            valueMb.coerceIn(MIN_TEMP_CACHE_MB, MAX_TEMP_CACHE_MB)

        fun clampMinLocalDurationSec(seconds: Int): Int =
            seconds.coerceIn(MIN_LOCAL_DURATION_SEC, MAX_LOCAL_DURATION_SEC)
    }
}
