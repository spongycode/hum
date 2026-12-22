package com.spongycode.hum.playback

import com.spongycode.hum.data.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlayerUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val queueIndex: Int = -1,
    val history: List<Track> = emptyList(),
    val suggestions: List<Track> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null,
) {
    val hasPrev: Boolean get() = queueIndex > 0
    val hasNext: Boolean get() = queueIndex in 0 until queue.lastIndex || suggestions.isNotEmpty()
}

interface PlaybackActions {
    fun playQueue(tracks: List<Track>, startIndex: Int)
    fun togglePlayPause()
    fun skipNext()
    fun skipPrev()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
}

object PlayerBridge {
    const val SKIP_PREV_THRESHOLD_MS = 4_000L

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val lock = Any()

    @Volatile
    private var actions: PlaybackActions? = null
    private var pendingAction: ((PlaybackActions) -> Unit)? = null

    fun attach(playbackActions: PlaybackActions) {
        val toRun: ((PlaybackActions) -> Unit)?
        synchronized(lock) {
            actions = playbackActions
            toRun = pendingAction
            pendingAction = null
        }
        toRun?.invoke(playbackActions)
    }

    fun detach(playbackActions: PlaybackActions) {
        synchronized(lock) {
            if (actions === playbackActions) actions = null
        }
    }

    fun update(transform: (PlayerUiState) -> PlayerUiState) {
        _state.update(transform)
    }

    private fun dispatch(command: (PlaybackActions) -> Unit) {
        val target = synchronized(lock) {
            actions ?: run {
                pendingAction = command
                return
            }
        }
        command(target)
    }

    fun playQueue(tracks: List<Track>, startIndex: Int) {
        dispatch { it.playQueue(tracks, startIndex) }
    }

    fun togglePlayPause() {
        dispatch { it.togglePlayPause() }
    }

    fun skipNext() {
        dispatch { it.skipNext() }
    }

    fun skipPrev() {
        dispatch { it.skipPrev() }
    }

    fun seekTo(positionMs: Long) {
        dispatch { it.seekTo(positionMs) }
    }

    fun seekBy(deltaMs: Long) {
        dispatch { it.seekBy(deltaMs) }
    }
}
