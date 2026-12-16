package com.dontlistenufeel.app.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Test

class UserPreferencesTest {
    @Test
    fun `temp cache cap clamps within allowed bounds and converts to bytes`() {
        assertEquals(UserPreferences.MIN_TEMP_CACHE_MB, UserPreferences.clampTempCacheMb(10))
        assertEquals(UserPreferences.MAX_TEMP_CACHE_MB, UserPreferences.clampTempCacheMb(9999))
        assertEquals(1024, UserPreferences.clampTempCacheMb(1024))

        val prefs = UserPreferences(tempCacheCapMb = 500)
        assertEquals(500L * 1024L * 1024L, prefs.tempCacheCapBytes)
    }

    @Test
    fun `theme mode falls back safely to SYSTEM on unknown values`() {
        assertEquals(ThemeMode.DARK, ThemeMode.fromStored("DARK"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromStored("LIGHT"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored("UNKNOWN"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStored(null))
    }

    @Test
    fun `local duration filter clamps within bounds`() {
        assertEquals(UserPreferences.MIN_LOCAL_DURATION_SEC, UserPreferences.clampMinLocalDurationSec(0))
        assertEquals(UserPreferences.MAX_LOCAL_DURATION_SEC, UserPreferences.clampMinLocalDurationSec(500))
        assertEquals(30, UserPreferences.clampMinLocalDurationSec(30))
    }
}
