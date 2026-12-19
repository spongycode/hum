# Hum

A minimal, ad-free, standalone Wear OS music player built for round watches (tested on Galaxy Watch 8 / `SM-L325F`, API 37).

![Hum Demo Banner](docs/demo.gif)

<p align="center">
  <img src="docs/screen-home.png" width="180" alt="Hum Home screen" />
  &nbsp;&nbsp;
  <img src="docs/screen-player.png" width="180" alt="Hum Now Playing screen" />
  &nbsp;&nbsp;
  <img src="docs/screen-queue.png" width="180" alt="Hum Played & Up Next screen" />
  &nbsp;&nbsp;
  <img src="docs/screen-watchface.png" width="180" alt="Hum Watchface ongoing media icon" />
</p>

## Features
- **No ads, no accounts** — direct audio streaming with zero sign-in required
- **Voice & keyboard search** powered by [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) (YouTube Music Songs filter with regular YouTube fallback)
- **Inline voice listening screen** using Android `SpeechRecognizer` with pulsing ripple rings
- **Home feed** with icon-only Voice/Keyboard buttons, active song highlight, session **Played** history, and **Up Next** radio mix suggestions
- **Separate Search Results screen** with native vertical scroll and rotary bezel/crown support
- **Full-bleed Now Playing screen** with album art background fade, circular progress ring, animated wavy seekbar, and native One UI Watch volume overlay (`STREAM_MUSIC` + bezel/crown scroll)
- **Background playback & error recovery** via Media3 `ExoPlayer` + `MediaSessionService` with automatic retry backoff on source errors, watchface media controls, and a monochrome notification icon

## Project Structure
```
app/src/main/java/com/spongycode/hum/
├── MainActivity.kt                  # Navigation & Compose UI screens
├── data/
│   ├── OkHttpDownloader.kt          # OkHttp downloader for NewPipeExtractor
│   └── WatchMusicRepository.kt      # Search, stream resolution, radio suggestions, bounded LRU caches
├── playback/
│   ├── PlayerBridge.kt              # StateFlow bridge between UI and service
│   └── WatchPlaybackService.kt      # MediaSessionService owning ExoPlayer, retry recovery, queue & history
└── ui/
    └── VoiceSearchController.kt     # Inline SpeechRecognizer lifecycle wrapper
```

## Build & Install
Requires Android SDK (API 36) and JDK 17.

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.spongycode.hum/.MainActivity
```

## Disclaimer
Hum is an unofficial, non-commercial open-source project and is not affiliated with YouTube or Google. Audio is resolved on-device using NewPipeExtractor. Please respect the terms of the services you use and the rights of artists.

## License
[GPL-3.0](LICENSE). Hum depends on NewPipeExtractor (GPL-3.0).
