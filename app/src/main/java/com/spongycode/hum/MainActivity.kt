package com.spongycode.hum

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil.compose.AsyncImage
import com.google.common.util.concurrent.ListenableFuture
import com.spongycode.hum.data.Track
import com.spongycode.hum.data.WatchMusicRepository
import com.spongycode.hum.playback.PlayerBridge
import com.spongycode.hum.playback.PlayerUiState
import com.spongycode.hum.playback.WatchPlaybackService
import com.spongycode.hum.ui.VoiceSearchController
import kotlinx.coroutines.launch

private val Accent = Color(0xFFFF3B5C)
private val CardBg = Color(0xFF1A1A1E)
private val SubtleText = Color(0xFFAAAAAA)

class MainActivity : ComponentActivity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Best effort: needed so Wear OS shows ongoing media on watchface */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val serviceIntent = Intent(this, WatchPlaybackService::class.java)
        startService(serviceIntent)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent,
                    background = Color.Black,
                    surface = CardBg,
                    onBackground = Color.White,
                    onSurface = Color.White,
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black,
                ) {
                    HumApp()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, WatchPlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync()
    }

    override fun onStop() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onStop()
    }
}

private enum class WatchScreen {
    Home,
    Typing,
    Results,
    NowPlaying,
}

@Composable
private fun HumApp() {
    val context = LocalContext.current
    val playerState by PlayerBridge.state.collectAsState()
    var screen by remember { mutableStateOf(WatchScreen.Home) }
    var query by remember { mutableStateOf("") }
    var lastSearchQuery by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var isListening by remember { mutableStateOf(false) }
    var voiceMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun runSearch(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.length < 2) return
        lastSearchQuery = trimmed
        screen = WatchScreen.Results
        scope.launch {
            isSearching = true
            searchError = null
            voiceMessage = null
            runCatching { WatchMusicRepository.searchSongs(trimmed) }
                .onSuccess { list ->
                    results = list
                    if (list.isEmpty()) searchError = "No songs found"
                }
                .onFailure { err ->
                    searchError = err.message ?: "Search failed"
                }
            isSearching = false
        }
    }

    val voiceController = remember(context) {
        VoiceSearchController(
            context = context,
            onPartial = { partial -> query = partial },
            onResult = { finalText ->
                query = finalText
                runSearch(finalText)
            },
            onListeningChanged = { listening -> isListening = listening },
            onErrorMessage = { msg -> voiceMessage = msg },
        )
    }

    DisposableEffect(voiceController) {
        onDispose { voiceController.release() }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceController.startListening()
        } else {
            voiceMessage = "Mic permission needed"
        }
    }

    val toggleVoice = {
        if (isListening) {
            voiceController.stopListening()
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                voiceController.startListening()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    BackHandler(enabled = isListening) {
        voiceController.stopListening()
    }

    BackHandler(enabled = !isListening && screen != WatchScreen.Home) {
        screen = WatchScreen.Home
    }

    when {
        isListening -> VoiceListeningScreen(
            partialText = query,
            onCancel = { voiceController.stopListening() },
        )
        screen == WatchScreen.Typing -> TypingSearchScreen(
            query = query,
            onQueryChange = {
                query = it
                voiceMessage = null
            },
            onSubmit = {
                voiceController.stopListening()
                runSearch(query)
            },
            onCancel = { screen = WatchScreen.Home },
        )
        screen == WatchScreen.Results -> SearchResultsScreen(
            query = lastSearchQuery,
            results = results,
            isSearching = isSearching,
            error = searchError,
            currentTrack = playerState.currentTrack,
            onBack = { screen = WatchScreen.Home },
            onSelectTrack = { index ->
                val selected = results.getOrNull(index)
                if (selected != null && selected.videoId != playerState.currentTrack?.videoId) {
                    // Seed playback with only the chosen song so Next/auto-advance plays Up Next radio suggestions
                    PlayerBridge.playQueue(listOf(selected), 0)
                }
                screen = WatchScreen.NowPlaying
            },
        )
        screen == WatchScreen.NowPlaying && playerState.currentTrack != null -> NowPlayingScreen(
            state = playerState,
            onBack = { screen = WatchScreen.Home },
        )
        else -> HomeScreen(
            state = playerState,
            voiceMessage = voiceMessage,
            onVoiceSearch = toggleVoice,
            onOpenTyping = { screen = WatchScreen.Typing },
            onOpenCurrent = { screen = WatchScreen.NowPlaying },
            onPlaySuggestion = { index ->
                val list = playerState.suggestions
                val selected = list.getOrNull(index)
                if (selected != null && selected.videoId != playerState.currentTrack?.videoId) {
                    PlayerBridge.playQueue(list, index)
                }
                screen = WatchScreen.NowPlaying
            },
            onPlayHistory = { index ->
                val list = playerState.history
                val selected = list.getOrNull(index)
                if (selected != null && selected.videoId != playerState.currentTrack?.videoId) {
                    PlayerBridge.playQueue(listOf(selected), 0)
                }
                screen = WatchScreen.NowPlaying
            },
        )
    }
}

@Composable
private fun TypingSearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    fun submit() {
        keyboardController?.hide()
        focusManager.clearFocus()
        onSubmit()
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(horizontal = 24.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(CardBg)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = query,
                onValueChange = { updated ->
                    if (updated.contains('\n')) {
                        onQueryChange(updated.replace("\n", ""))
                        submit()
                    } else {
                        onQueryChange(updated)
                    }
                },
                singleLine = true,
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                cursorBrush = SolidColor(Accent),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Song name…",
                                color = Color.Gray,
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                style = TextStyle(
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                            )
                        }
                        innerTextField()
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { submit() },
                    onDone = { submit() },
                    onGo = { submit() },
                    onSend = { submit() },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyUp &&
                            (event.key == Key.Enter || event.key == Key.NumPadEnter)
                        ) {
                            submit()
                            true
                        } else {
                            false
                        }
                    },
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundWatchButton(
                size = 38.dp,
                background = CardBg,
                onClick = {
                    keyboardController?.hide()
                    onCancel()
                },
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Cancel",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            RoundWatchButton(
                size = 38.dp,
                background = Accent,
                enabled = query.trim().length >= 2,
                onClick = { submit() },
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun VoiceListeningScreen(
    partialText: String,
    onCancel: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "voiceAnim")
    val ring1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ring1",
    )
    val ring2 by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ring2",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Accent.copy(alpha = 0.22f), Color.Black),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        val r2 = ring2 % 1f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Listening",
                color = Color(0xFFFF7A90),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
            )

            Spacer(Modifier.weight(1f))

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .graphicsLayer {
                            val s = 1f + ring1 * 0.72f
                            scaleX = s
                            scaleY = s
                            alpha = (1f - ring1) * 0.45f
                        }
                        .clip(CircleShape)
                        .background(Accent),
                )
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .graphicsLayer {
                            val s = 1f + r2 * 0.72f
                            scaleX = s
                            scaleY = s
                            alpha = (1f - r2) * 0.35f
                        }
                        .clip(CircleShape)
                        .background(Color(0xFFFF7A90)),
                )
                RoundWatchButton(
                    size = 58.dp,
                    background = Accent,
                    onClick = onCancel,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Listening",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            if (partialText.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = partialText,
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF232329))
                    .clickable { onCancel() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Cancel",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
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

@Composable
private fun SearchResultsScreen(
    query: String,
    results: List<Track>,
    isSearching: Boolean,
    error: String?,
    currentTrack: Track?,
    onBack: () -> Unit,
    onSelectTrack: (Int) -> Unit,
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
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                RoundWatchButton(
                    size = 28.dp,
                    background = CardBg,
                    onClick = onBack,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = query,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (isSearching) {
            item {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(top = 18.dp)
                        .size(26.dp),
                    strokeWidth = 2.5.dp,
                    color = Accent,
                )
            }
        } else if (error != null) {
            item {
                Text(
                    text = error,
                    color = Color(0xFFFF8A80),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        } else {
            itemsIndexed(results, key = { idx, t -> "${t.videoId}_$idx" }) { index, track ->
                TrackRow(
                    track = track,
                    isCurrent = track.videoId == currentTrack?.videoId,
                    onClick = { onSelectTrack(index) },
                )
            }
        }
    }
}

@Composable
private fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (isCurrent) Color(0xFF2B1B20) else Color(0xFF1A1A20))
            .clickable { onClick() }
            .padding(start = 5.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Color(0xFF2B2B30)),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) Color(0xFFFF5C77) else Color.White,
                fontSize = 12.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                color = Color(0xFF9A9AA6),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NowPlayingScreen(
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
                val canPrev = state.hasPrev || state.positionMs > 4_000L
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

            // Slim seekbar + centered timestamps cleanly inside the bottom curve (no -10/+10 clutter)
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

@Composable
private fun RoundWatchButton(
    size: androidx.compose.ui.unit.Dp,
    background: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun SlimSeekBar(
    fraction: Float,
    isAnimating: Boolean,
    onScrubStartOrChange: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var lastFrac by remember { mutableFloatStateOf(fraction) }

    val waveAmplitude by animateDpAsState(
        targetValue = if (isAnimating) 2.5.dp else 0.dp,
        animationSpec = tween(durationMillis = 280),
        label = "waveAmp",
    )
    val waveTransition = rememberInfiniteTransition(label = "wavePhase")
    val wavePhase by waveTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .onSizeChanged { size -> widthPx = size.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                    lastFrac = frac
                    onScrubStartOrChange(frac)
                    onScrubEnd(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                        lastFrac = frac
                        onScrubStartOrChange(frac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / widthPx).coerceIn(0f, 1f)
                        lastFrac = frac
                        onScrubStartOrChange(frac)
                    },
                    onDragEnd = { onScrubEnd(lastFrac) },
                    onDragCancel = { onScrubEnd(lastFrac) },
                )
            },
    ) {
        val trackHeight = 3.dp.toPx()
        val thumbRadius = 5.5.dp.toPx()
        val centerY = size.height / 2f
        val trackStart = thumbRadius
        val trackWidth = (size.width - thumbRadius * 2f).coerceAtLeast(1f)
        val clamped = fraction.coerceIn(0f, 1f)
        val fillWidth = (trackWidth * clamped).coerceAtLeast(0f)
        val thumbX = trackStart + fillWidth

        drawRoundRect(
            color = Color(0xFF303038),
            topLeft = Offset(trackStart, centerY - trackHeight / 2f),
            size = Size(trackWidth, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
        )

        if (fillWidth > 0f) {
            val ampPx = waveAmplitude.toPx()
            val brush = Brush.horizontalGradient(listOf(Accent, Color(0xFFFF7A90)))
            if (ampPx > 0.25f) {
                val wavelengthPx = 18.dp.toPx().coerceAtLeast(1f)
                val stepPx = 2.5.dp.toPx().coerceAtLeast(1.5f)
                val path = Path()
                var x = 0f
                while (x < fillWidth) {
                    val angle = (x / wavelengthPx) * (2f * Math.PI).toFloat() - wavePhase
                    val wy = centerY + kotlin.math.sin(angle) * ampPx
                    if (x == 0f) path.moveTo(trackStart + x, wy) else path.lineTo(trackStart + x, wy)
                    x += stepPx
                }
                val endAngle = (fillWidth / wavelengthPx) * (2f * Math.PI).toFloat() - wavePhase
                path.lineTo(trackStart + fillWidth, centerY + kotlin.math.sin(endAngle) * ampPx)
                drawPath(
                    path = path,
                    brush = brush,
                    style = Stroke(width = trackHeight, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            } else {
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(trackStart, centerY - trackHeight / 2f),
                    size = Size(fillWidth, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
                )
            }
        }

        drawCircle(
            color = Color.White,
            radius = thumbRadius,
            center = Offset(thumbX, centerY),
        )
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
