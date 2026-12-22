package com.spongycode.hum.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.spongycode.hum.MainActivity
import com.spongycode.hum.R
import com.spongycode.hum.data.OkHttpDownloader
import com.spongycode.hum.data.Track
import com.spongycode.hum.data.WatchMusicRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class WatchPlaybackService : MediaSessionService(), PlaybackActions {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var player: ExoPlayer
    private var mediaSession: MediaSession? = null
    private var resolveJob: Job? = null
    private var suggestionsJob: Job? = null
    private var errorRetryJob: Job? = null
    private var progressJob: Job? = null

    private var queue: List<Track> = emptyList()
    private var queueIndex: Int = -1
    private val history = ArrayList<Track>()
    private var errorRetryCount: Int = 0

    override fun onCreate() {
        super.onCreate()

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 2_000, 2_500)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val dataSourceFactory = OkHttpDataSource.Factory(OkHttpDownloader.sharedHttpClient)

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .apply { addListener(listener) }

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelName(R.string.app_name)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_stat_hum)
            }
        setMediaNotificationProvider(notificationProvider)

        val sessionPlayer = object : ForwardingPlayer(player) {
            override fun hasNextMediaItem(): Boolean =
                queueIndex + 1 in queue.indices || PlayerBridge.state.value.suggestions.isNotEmpty()

            override fun hasPreviousMediaItem(): Boolean =
                queueIndex > 0 || player.currentPosition > PlayerBridge.SKIP_PREV_THRESHOLD_MS

            override fun getAvailableCommands(): Player.Commands =
                super.getAvailableCommands()
                    .buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .build()

            override fun seekToNext() {
                skipNext()
            }

            override fun seekToNextMediaItem() {
                skipNext()
            }

            override fun seekToPrevious() {
                skipPrev()
            }

            override fun seekToPreviousMediaItem() {
                skipPrev()
            }
        }

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(sessionActivity)
            .build()

        PlayerBridge.attach(this)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady) stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        PlayerBridge.detach(this)
        resolveJob?.cancel()
        suggestionsJob?.cancel()
        errorRetryJob?.cancel()
        progressJob?.cancel()
        scope.cancel()
        mediaSession?.release()
        mediaSession = null
        player.release()
        super.onDestroy()
    }

    override fun playQueue(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty() || startIndex !in tracks.indices) return
        val selected = tracks[startIndex]
        val current = queue.getOrNull(queueIndex)
        queue = tracks
        queueIndex = startIndex
        val needsErrorRecovery = player.playerError != null ||
            (player.playbackState == Player.STATE_IDLE &&
                resolveJob?.isActive != true &&
                errorRetryJob?.isActive != true)
        if (current != null && current.videoId == selected.videoId && !needsErrorRecovery) {
            // Keep the active track playing seamlessly without restarting
            PlayerBridge.update { it.copy(queue = queue, queueIndex = queueIndex) }
            return
        }
        loadCurrentTrack(resetRetries = true)
    }

    override fun togglePlayPause() {
        if (queueIndex !in queue.indices) return
        if (player.isPlaying || player.playWhenReady) {
            player.pause()
        } else if (player.playerError != null ||
            (player.playbackState == Player.STATE_IDLE &&
                resolveJob?.isActive != true &&
                errorRetryJob?.isActive != true)
        ) {
            loadCurrentTrack(resetRetries = true)
        } else {
            player.play()
        }
    }

    override fun skipNext() {
        if (queueIndex + 1 in queue.indices) {
            queueIndex += 1
            loadCurrentTrack(resetRetries = true)
        } else {
            val suggestions = PlayerBridge.state.value.suggestions
            if (suggestions.isNotEmpty()) {
                playQueue(suggestions, 0)
            }
        }
    }

    override fun skipPrev() {
        if (player.currentPosition > PlayerBridge.SKIP_PREV_THRESHOLD_MS) {
            player.seekTo(0L)
        } else if (queueIndex - 1 in queue.indices) {
            queueIndex -= 1
            loadCurrentTrack(resetRetries = true)
        }
    }

    override fun seekTo(positionMs: Long) {
        if (queueIndex !in queue.indices) return
        val maxDuration = player.duration.takeIf { it > 0L } ?: queue[queueIndex].durationMs
        val target = positionMs.coerceIn(0L, maxDuration.coerceAtLeast(0L))
        player.seekTo(target)
        PlayerBridge.update { it.copy(positionMs = target) }
    }

    override fun seekBy(deltaMs: Long) {
        seekTo(player.currentPosition + deltaMs)
    }

    private fun loadCurrentTrack(resetRetries: Boolean = true) {
        val track = queue.getOrNull(queueIndex) ?: return
        resolveJob?.cancel()
        errorRetryJob?.cancel()
        if (resetRetries) errorRetryCount = 0
        player.stop()

        history.removeAll { it.videoId == track.videoId }
        history.add(0, track)
        if (history.size > 20) history.removeAt(history.lastIndex)
        val pastTracks = history.drop(1)

        PlayerBridge.update {
            it.copy(
                currentTrack = track,
                queue = queue,
                queueIndex = queueIndex,
                history = pastTracks,
                isLoading = true,
                isPlaying = false,
                positionMs = 0L,
                durationMs = track.durationMs,
                error = null,
            )
        }

        resolveJob = scope.launch {
            try {
                val streamUrl = WatchMusicRepository.resolveAudioStream(track.videoId)
                if (queue.getOrNull(queueIndex)?.videoId != track.videoId) return@launch

                val mediaItem = MediaItem.Builder()
                    .setMediaId(track.videoId)
                    .setUri(streamUrl)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.title)
                            .setArtist(track.artist)
                            .setArtworkUri(Uri.parse(track.thumbnailUrl))
                            .build()
                    )
                    .build()

                player.setMediaItem(mediaItem)
                player.prepare()
                player.play()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                PlayerBridge.update {
                    it.copy(isLoading = false, error = e.message ?: "Failed to load audio")
                }
            }
        }

        loadSuggestionsFor(track.videoId)
    }

    private fun loadSuggestionsFor(seedVideoId: String) {
        suggestionsJob?.cancel()
        PlayerBridge.update { it.copy(isLoadingSuggestions = true) }
        suggestionsJob = scope.launch {
            val excludeIds = history.map { it.videoId }.toSet()
            val fetched = runCatching {
                WatchMusicRepository.fetchSuggestions(seedVideoId, excludeIds)
            }.getOrDefault(emptyList())
            if (queue.getOrNull(queueIndex)?.videoId == seedVideoId) {
                PlayerBridge.update {
                    it.copy(
                        suggestions = fetched,
                        isLoadingSuggestions = false,
                    )
                }
            }
        }
    }

    private fun syncProgressNow() {
        if (queueIndex !in queue.indices) return
        val duration = player.duration.takeIf { it > 0L }
            ?: queue[queueIndex].durationMs
        PlayerBridge.update {
            it.copy(
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                isPlaying = player.isPlaying,
                isLoading = resolveJob?.isActive == true ||
                    errorRetryJob?.isActive == true ||
                    player.playbackState == Player.STATE_BUFFERING,
            )
        }
    }

    private fun startProgressLoop() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                syncProgressNow()
                if (!player.isPlaying && player.playbackState != Player.STATE_BUFFERING) {
                    break
                }
                delay(500L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
        syncProgressNow()
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> startProgressLoop()
                Player.STATE_READY -> {
                    errorRetryCount = 0
                    PlayerBridge.update { it.copy(isLoading = false, error = null) }
                    if (player.isPlaying) startProgressLoop() else stopProgressLoop()
                }
                Player.STATE_ENDED -> {
                    stopProgressLoop()
                    if (PlayerBridge.state.value.hasNext) {
                        skipNext()
                    } else {
                        PlayerBridge.update { it.copy(isPlaying = false, positionMs = 0L) }
                    }
                }
                Player.STATE_IDLE -> stopProgressLoop()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            PlayerBridge.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) startProgressLoop() else stopProgressLoop()
        }

        override fun onPlayerError(error: PlaybackException) {
            stopProgressLoop()
            val current = queue.getOrNull(queueIndex)
            if (current != null) {
                WatchMusicRepository.invalidate(current.videoId)
            }
            if (current != null && errorRetryCount < MAX_ERROR_RETRIES) {
                errorRetryCount += 1
                val attempt = errorRetryCount
                errorRetryJob?.cancel()
                PlayerBridge.update { it.copy(isLoading = true, isPlaying = false, error = null) }
                errorRetryJob = scope.launch {
                    delay(RETRY_BACKOFF_MS * attempt)
                    val latest = queue.getOrNull(queueIndex)
                    if (latest?.videoId == current.videoId) {
                        loadCurrentTrack(resetRetries = false)
                    }
                }
                return
            }
            PlayerBridge.update {
                it.copy(isLoading = false, isPlaying = false, error = error.message ?: "Playback error")
            }
        }
    }

    private companion object {
        const val MAX_ERROR_RETRIES = 2
        const val RETRY_BACKOFF_MS = 600L
    }
}
