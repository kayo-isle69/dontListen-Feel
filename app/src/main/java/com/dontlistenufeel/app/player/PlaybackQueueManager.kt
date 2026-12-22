package com.dontlistenufeel.app.player

import com.dontlistenufeel.app.data.local.TrackEntity
import kotlin.random.Random

enum class RepeatMode {
    OFF,
    ALL,
    ONE;

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }
}

enum class TransportCycleMode {
    NORMAL,
    SHUFFLE,
    REPEAT_ONE;

    fun next(): TransportCycleMode = when (this) {
        NORMAL -> SHUFFLE
        SHUFFLE -> REPEAT_ONE
        REPEAT_ONE -> NORMAL
    }
}

data class QueueState(
    val items: List<TrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
) {
    val currentTrack: TrackEntity?
        get() = items.getOrNull(currentIndex)

    val transportCycleMode: TransportCycleMode
        get() = when {
            repeatMode == RepeatMode.ONE -> TransportCycleMode.REPEAT_ONE
            shuffleEnabled -> TransportCycleMode.SHUFFLE
            else -> TransportCycleMode.NORMAL
        }
}

class PlaybackQueueManager(
    private val random: Random = Random.Default,
) {
    var state: QueueState = QueueState()
        private set

    fun setQueue(tracks: List<TrackEntity>, startIndex: Int = 0): QueueState {
        val clamped = if (tracks.isEmpty()) -1 else startIndex.coerceIn(0, tracks.lastIndex)
        state = state.copy(items = tracks, currentIndex = clamped)
        return state
    }

    fun playNext(track: TrackEntity): QueueState {
        val list = state.items.toMutableList()
        if (list.isEmpty() || state.currentIndex !in list.indices) {
            state = state.copy(items = listOf(track), currentIndex = 0)
            return state
        }
        val insertAt = (state.currentIndex + 1).coerceAtMost(list.size)
        list.add(insertAt, track)
        state = state.copy(items = list)
        return state
    }

    fun addToQueue(track: TrackEntity): QueueState {
        val list = state.items + track
        val idx = if (state.currentIndex < 0) 0 else state.currentIndex
        state = state.copy(items = list, currentIndex = idx)
        return state
    }

    fun appendUnique(tracks: List<TrackEntity>): QueueState {
        if (tracks.isEmpty()) return state
        val existingIds = state.items.map { it.id }.toHashSet()
        val fresh = tracks.filter { it.id !in existingIds }
        if (fresh.isEmpty()) return state
        val list = state.items + fresh
        val idx = if (state.currentIndex < 0) 0 else state.currentIndex
        state = state.copy(items = list, currentIndex = idx)
        return state
    }

    fun moveItem(fromIndex: Int, toIndex: Int): QueueState {
        val list = state.items.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return state
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)

        val newCurrent = when {
            state.currentIndex == fromIndex -> toIndex
            fromIndex < state.currentIndex && toIndex >= state.currentIndex -> state.currentIndex - 1
            fromIndex > state.currentIndex && toIndex <= state.currentIndex -> state.currentIndex + 1
            else -> state.currentIndex
        }
        state = state.copy(items = list, currentIndex = newCurrent)
        return state
    }

    fun removeItem(index: Int): QueueState {
        val list = state.items.toMutableList()
        if (index !in list.indices) return state
        list.removeAt(index)
        val newCurrent = when {
            list.isEmpty() -> -1
            index < state.currentIndex -> state.currentIndex - 1
            index == state.currentIndex -> state.currentIndex.coerceAtMost(list.lastIndex)
            else -> state.currentIndex
        }
        state = state.copy(items = list, currentIndex = newCurrent)
        return state
    }

    fun selectIndex(index: Int): QueueState {
        if (index in state.items.indices) {
            state = state.copy(currentIndex = index)
        }
        return state
    }

    fun toggleShuffle(): QueueState {
        state = state.copy(shuffleEnabled = !state.shuffleEnabled)
        return state
    }

    fun cycleRepeatMode(): QueueState {
        state = state.copy(repeatMode = state.repeatMode.next())
        return state
    }

    /** Cycles Normal -> Shuffle -> Repeat Song -> Normal for the Now Playing left button. */
    fun cycleTransportMode(): QueueState {
        state = when (state.transportCycleMode.next()) {
            TransportCycleMode.NORMAL -> state.copy(shuffleEnabled = false, repeatMode = RepeatMode.OFF)
            TransportCycleMode.SHUFFLE -> state.copy(shuffleEnabled = true, repeatMode = RepeatMode.OFF)
            TransportCycleMode.REPEAT_ONE -> state.copy(shuffleEnabled = false, repeatMode = RepeatMode.ONE)
        }
        return state
    }

    fun computeNextIndex(userInitiated: Boolean = false): Int? {
        if (state.items.isEmpty()) return null
        if (!userInitiated && state.repeatMode == RepeatMode.ONE && state.currentIndex in state.items.indices) {
            return state.currentIndex
        }
        if (state.shuffleEnabled && state.items.size > 1) {
            val candidates = state.items.indices.filter { it != state.currentIndex }
            return candidates[random.nextInt(candidates.size)]
        }
        val next = state.currentIndex + 1
        return when {
            next in state.items.indices -> next
            state.repeatMode == RepeatMode.ALL -> 0
            else -> null
        }
    }

    fun computePreviousIndex(): Int? {
        if (state.items.isEmpty()) return null
        val prev = state.currentIndex - 1
        return when {
            prev in state.items.indices -> prev
            state.repeatMode == RepeatMode.ALL -> state.items.lastIndex
            else -> 0
        }
    }
}
