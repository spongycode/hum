package com.spongycode.hum.ui.screens

import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.spongycode.hum.playback.PlayerBridge
import com.spongycode.hum.playback.PlayerUiState
import com.spongycode.hum.ui.components.RoundWatchButton
import com.spongycode.hum.ui.components.SlimSeekBar
import com.spongycode.hum.ui.components.formatTime
import com.spongycode.hum.ui.theme.Accent

@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    onBack: () -> Unit,
) {
    val track = state.currentTrack ?: return
    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val durationMs = state.durationMs.coerceAtLeast(1L)
    val liveFraction = (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val displayFraction = if (isScrubbing) scrubFraction else liveFraction
    val displayPosMs = if (isScrubbing) (scrubFraction * durationMs).toLong() else state.positionMs

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .onRotaryScrollEvent { event ->
                val direction = if (event.verticalScrollPixels > 0f) {
                    AudioManager.ADJUST_RAISE
                } else {
                    AudioManager.ADJUST_LOWER
                }
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    direction,
                    AudioManager.FLAG_SHOW_UI,
                )
                true
            }
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        // Full-bleed album art background with dark fade overlay
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.55f),
                        0.45f to Color.Black.copy(alpha = 0.68f),
                        0.78f to Color.Black.copy(alpha = 0.86f),
                        1.0f to Color.Black.copy(alpha = 0.96f),
                    )
                )
        )

        CircularProgressIndicator(
            progress = { displayFraction },
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            color = Accent,
            trackColor = Color.White.copy(alpha = 0.14f),
            strokeWidth = 2.5.dp,
        )

        val translucentBtn = Color.Black.copy(alpha = 0.45f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: Back & native Volume centered in top safe chord
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundWatchButton(
                    size = 34.dp,
                    background = translucentBtn,
                    onClick = onBack,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to search",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }

                RoundWatchButton(
                    size = 34.dp,
                    background = translucentBtn,
                    onClick = {
                        // Opens Samsung One UI Watch native circular volume screen
                        audioManager.adjustStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            AudioManager.ADJUST_SAME,
                            AudioManager.FLAG_SHOW_UI,
                        )
                    },
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Volume",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Song title & artist
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Text(
                    text = track.title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = state.error ?: track.artist,
                    color = if (state.error != null) Color(0xFFFF8A80) else Color(0xFFD0D0D8),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            // Primary playback row in the widest center chord of the round watch
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val canPrev = state.hasPrev || state.positionMs > PlayerBridge.SKIP_PREV_THRESHOLD_MS
                RoundWatchButton(
                    size = 36.dp,
                    background = translucentBtn,
                    enabled = canPrev,
                    onClick = { PlayerBridge.skipPrev() },
                ) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = if (canPrev) Color.White else Color.Gray,
                        modifier = Modifier.size(22.dp),
                    )
                }

                RoundWatchButton(
                    size = 50.dp,
                    background = Accent,
                    onClick = { PlayerBridge.togglePlayPause() },
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                        )
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                RoundWatchButton(
                    size = 36.dp,
                    background = translucentBtn,
                    enabled = state.hasNext,
                    onClick = { PlayerBridge.skipNext() },
                ) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = if (state.hasNext) Color.White else Color.Gray,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // Slim seekbar + centered timestamps cleanly inside the bottom curve
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SlimSeekBar(
                    fraction = displayFraction,
                    isAnimating = state.isPlaying && !isScrubbing,
                    onScrubStartOrChange = { frac ->
                        isScrubbing = true
                        scrubFraction = frac
                    },
                    onScrubEnd = { frac ->
                        PlayerBridge.seekTo((frac * durationMs).toLong())
                        isScrubbing = false
                    },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${formatTime(displayPosMs)}  /  ${formatTime(state.durationMs)}",
                    color = Color(0xFFDADAE0),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
