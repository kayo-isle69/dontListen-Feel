package com.dontlistenufeel.app.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqBand(
    val index: Short,
    val centerFreqHz: Int,
    val levelMb: Short,
)

data class AudioEffectsState(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val minLevelMb: Short = -1500,
    val maxLevelMb: Short = 1500,
    val bands: List<EqBand> = emptyList(),
    val presets: List<String> = emptyList(),
    val selectedPreset: Int = -1,
    val bassBoostStrength: Int = 0, // 0..1000
)

class AudioEffectsController {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var boundSessionId: Int = 0

    private val _state = MutableStateFlow(AudioEffectsState())
    val state: StateFlow<AudioEffectsState> = _state.asStateFlow()

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == boundSessionId) return
        release()
        boundSessionId = audioSessionId
        runCatching {
            val eq = Equalizer(0, audioSessionId).apply { enabled = false }
            val bb = BassBoost(0, audioSessionId).apply { enabled = false }
            equalizer = eq
            bassBoost = bb
            publishState()
        }.onFailure {
            _state.value = AudioEffectsState(available = false)
        }
    }

    fun setEnabled(enabled: Boolean) {
        runCatching {
            equalizer?.enabled = enabled
            bassBoost?.enabled = enabled
            publishState()
        }
    }

    fun setBandLevel(bandIndex: Short, levelMb: Short) {
        runCatching {
            val eq = equalizer ?: return
            val range = eq.bandLevelRange
            val clamped = levelMb.coerceIn(range[0], range[1])
            eq.setBandLevel(bandIndex, clamped)
            publishState(selectedPreset = -1)
        }
    }

    fun applyPreset(presetIndex: Int) {
        runCatching {
            val eq = equalizer ?: return
            if (presetIndex in 0 until eq.numberOfPresets) {
                eq.usePreset(presetIndex.toShort())
                publishState(selectedPreset = presetIndex)
            }
        }
    }

    fun setBassBoost(strength: Int) {
        runCatching {
            val clamped = strength.coerceIn(0, 1000).toShort()
            bassBoost?.setStrength(clamped)
            publishState()
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        boundSessionId = 0
    }

    private fun publishState(selectedPreset: Int = _state.value.selectedPreset) {
        val eq = equalizer ?: return
        val range = eq.bandLevelRange
        val bands = (0 until eq.numberOfBands).map { i ->
            val band = i.toShort()
            EqBand(
                index = band,
                centerFreqHz = eq.getCenterFreq(band) / 1000,
                levelMb = eq.getBandLevel(band),
            )
        }
        val presets = (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) }
        _state.value = AudioEffectsState(
            available = true,
            enabled = eq.enabled,
            minLevelMb = range[0],
            maxLevelMb = range[1],
            bands = bands,
            presets = presets,
            selectedPreset = selectedPreset,
            bassBoostStrength = bassBoost?.roundedStrength?.toInt() ?: 0,
        )
    }
}
