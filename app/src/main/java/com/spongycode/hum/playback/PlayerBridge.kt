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
    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    @Volatile
    private var actions: PlaybackActions? = null

    fun attach(playbackActions: PlaybackActions) {
        actions = playbackActions
    }

    fun detach(playbackActions: PlaybackActions) {
        if (actions === playbackActions) actions = null
    }

    fun update(transform: (PlayerUiState) -> PlayerUiState) {
        _state.update(transform)
    }

    fun playQueue(tracks: List<Track>, startIndex: Int) {
        actions?.playQueue(tracks, startIndex)
    }

    fun togglePlayPause() {
        actions?.togglePlayPause()
    }

    fun skipNext() {
        actions?.skipNext()
    }

    fun skipPrev() {
        actions?.skipPrev()
    }

    fun seekTo(positionMs: Long) {
        actions?.seekTo(positionMs)
    }

    fun seekBy(deltaMs: Long) {
        actions?.seekBy(deltaMs)
    }
}
