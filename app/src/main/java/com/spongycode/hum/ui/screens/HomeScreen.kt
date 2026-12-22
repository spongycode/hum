package com.spongycode.hum.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spongycode.hum.playback.PlayerUiState
import com.spongycode.hum.ui.components.RoundWatchButton
import com.spongycode.hum.ui.components.TrackRow
import com.spongycode.hum.ui.theme.Accent
import com.spongycode.hum.ui.theme.CardBg
import com.spongycode.hum.ui.theme.SubtleText
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    state: PlayerUiState,
    voiceMessage: String?,
    onVoiceSearch: () -> Unit,
    onOpenTyping: () -> Unit,
    onOpenCurrent: () -> Unit,
    onPlaySuggestion: (Int) -> Unit,
    onPlayHistory: (Int) -> Unit,
) {
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .onRotaryScrollEvent { event ->
                scope.launch { listState.scrollBy(event.verticalScrollPixels) }
                true
            }
            .focusable(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top row: icon-only Voice & Keyboard buttons
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = if (state.currentTrack == null) 34.dp else 0.dp),
            ) {
                RoundWatchButton(
                    size = if (state.currentTrack == null) 56.dp else 44.dp,
                    background = Accent,
                    onClick = onVoiceSearch,
                ) {
                    Icon(
                        Icons.Rounded.Mic,
                        contentDescription = "Voice search",
                        tint = Color.White,
                        modifier = Modifier.size(if (state.currentTrack == null) 28.dp else 22.dp),
                    )
                }

                RoundWatchButton(
                    size = if (state.currentTrack == null) 56.dp else 44.dp,
                    background = CardBg,
                    onClick = onOpenTyping,
                ) {
                    Icon(
                        Icons.Rounded.Keyboard,
                        contentDescription = "Type search",
                        tint = Color.White,
                        modifier = Modifier.size(if (state.currentTrack == null) 26.dp else 20.dp),
                    )
                }
            }
        }

        if (state.currentTrack == null && voiceMessage == null) {
            item {
                Text(
                    text = "Search a song",
                    color = Color(0xFF8A8A96),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        if (voiceMessage != null) {
            item {
                Text(
                    text = voiceMessage,
                    color = SubtleText,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }

        val current = state.currentTrack
        if (current != null) {
            item {
                TrackRow(
                    track = current,
                    isCurrent = true,
                    onClick = onOpenCurrent,
                )
            }

            if (state.history.isNotEmpty()) {
                item {
                    Text(
                        text = "Played",
                        color = SubtleText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, top = 4.dp),
                    )
                }
                itemsIndexed(
                    state.history,
                    key = { idx, t -> "hist_${t.videoId}_$idx" },
                ) { index, track ->
                    TrackRow(
                        track = track,
                        isCurrent = false,
                        onClick = { onPlayHistory(index) },
                    )
                }
            }

            if (state.isLoadingSuggestions || state.suggestions.isNotEmpty()) {
                item {
                    Text(
                        text = "Up Next",
                        color = SubtleText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, top = 4.dp),
                    )
                }
            }

            if (state.isLoadingSuggestions && state.suggestions.isEmpty()) {
                item {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(20.dp),
                        strokeWidth = 2.dp,
                        color = Accent,
                    )
                }
            } else {
                itemsIndexed(
                    state.suggestions,
                    key = { idx, t -> "sug_${t.videoId}_$idx" },
                ) { index, track ->
                    TrackRow(
                        track = track,
                        isCurrent = false,
                        onClick = { onPlaySuggestion(index) },
                    )
                }
            }
        }
    }
}
