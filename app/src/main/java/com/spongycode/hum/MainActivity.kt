package com.spongycode.hum

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.spongycode.hum.data.Track
import com.spongycode.hum.data.WatchMusicRepository
import com.spongycode.hum.playback.PlayerBridge
import com.spongycode.hum.playback.WatchPlaybackService
import com.spongycode.hum.ui.VoiceSearchController
import com.spongycode.hum.ui.screens.HomeScreen
import com.spongycode.hum.ui.screens.NowPlayingScreen
import com.spongycode.hum.ui.screens.SearchResultsScreen
import com.spongycode.hum.ui.screens.TypingSearchScreen
import com.spongycode.hum.ui.screens.VoiceListeningScreen
import com.spongycode.hum.ui.theme.HumTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    // Keeps the MediaSessionService bound while the UI is visible.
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

        startService(Intent(this, WatchPlaybackService::class.java))

        setContent {
            HumTheme {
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
    var searchJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    fun runSearch(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.length < 2) return
        searchJob?.cancel()
        lastSearchQuery = trimmed
        screen = WatchScreen.Results
        searchJob = scope.launch {
            isSearching = true
            searchError = null
            voiceMessage = null
            try {
                val list = WatchMusicRepository.searchSongs(trimmed)
                results = list
                if (list.isEmpty()) searchError = "No songs found"
            } catch (e: CancellationException) {
                throw e
            } catch (err: Exception) {
                searchError = err.message ?: "Search failed"
            } finally {
                isSearching = false
            }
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
            query = ""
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
                query = ""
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
