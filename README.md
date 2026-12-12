# Akitafy

Akitafy is a personal, offline-first music player for Android. It uses **YouTube as the catalog** — search, browse and stream audio through [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), with optional YouTube Data API v3 search as a fallback. Your library, playlists, downloads and settings live on the device. No account, no ads, no tracking.

<p align="center">
  <b>Burgundy / black · Material 3 · Jetpack Compose · Media3</b>
</p>

## Download

[Download the latest Akitafy APK](https://github.com/partogii/akitafy/releases/latest/download/akitafy.apk?download=1).
On Android, open the downloaded file and follow the installation prompts. Android may ask you
to allow your browser to install apps.

## Features

- **Search** — results appear as you type (no suggestion chips to tap through), recent searches, Songs / Videos / Playlists / Artists / Albums tabs and infinite scroll. Artist pages show tracks and albums; album pages list their songs.
- **Now Playing** — spinning vinyl that keeps its angle when paused, palette-blurred artwork background, full transport controls, queue and a collapsible mini player on every screen.
- **Lyrics** — LRCLIB first, with Genius (when configured) and AZLyrics fallbacks; synced highlighting when available, plain text otherwise, plus title/artist matching and offline Room caching.
- **Library** — liked songs, playlists with photo-picker covers, rename, delete and drag-free reordering, recent plays and search history.
- **Downloads** — pause / resume / cancel / retry, live progress, offline playback, custom covers and an offline-only mode.
- **Extras** — sleep timer, playback speed, equalizer presets, playlist import from a YouTube URL, share / open links, personalised home feed, JSON backup &amp; restore, dark / black / light themes.
- **Open in Brave** — every song has a fallback action that opens the video in Brave (or the default browser).

## Requirements

- Android 8.0 (API 26) or newer.
- Internet connection for search and streaming; downloads make songs available offline.
- An optional [YouTube Data API v3 key](https://console.cloud.google.com/apis/library/youtube.googleapis.com) if you want API search fallback (100 quota units per search — use sparingly).

## Build

```bash
# JDK 17 is required
export JAVA_HOME="/path/to/jdk-17"

./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Release builds need a signing config (not included). Add your keystore in `app/build.gradle.kts` or via `~/.gradle/gradle.properties`.

## Project layout

```
app/src/main/java/com/akita/app/
├── core/            # shared helpers (links, cover storage, errors, intents)
├── data/
│   ├── local/       # Room entities, DAOs, database, mappers
│   ├── remote/      # NewPipeExtractor + YouTube Data API + lyrics clients
│   ├── download/    # WorkManager download worker
│   └── repository/  # implementations of the domain interfaces
├── di/              # Hilt modules
├── domain/          # models, repository/source interfaces, pure utilities
├── playback/        # Media3 service, controller, stream resolution
└── ui/              # Compose screens, components and theme
```

The UI only depends on interfaces in `domain/`. `MusicSource` is the catalog abstraction: NewPipeExtractor is the primary implementation and the Data API is an optional second one, so a different backend can be added without touching screens.

## How playback works

1. Search results are `Song`s resolved from YouTube metadata.
2. Media3 asks for an `akita://stream/<videoId>` URI.
3. `ResolvingDataSource` swaps that for a downloaded file when one exists, otherwise for a fresh audio-only URL from NewPipeExtractor.
4. Stream URLs are cached for 30 minutes; failures fall back to a retry with a re-resolved URL.
5. Queue and position are mirrored into Room so playback survives process death.
6. Radio/autoplay combines similar tracks, tracks from similar artists and genre matches, then spreads consecutive queue entries across artists before repeating one.
7. Music-video matches require an exact cleaned song title and artist match; changing the matcher version invalidates older cached matches.

## Legal

Akitafy is a personal project and is **not affiliated with, endorsed by, or sponsored by YouTube or Google**.

- It does not host, store or redistribute any audio. Audio is streamed directly from YouTube's servers, or downloaded by you for your own personal offline listening.
- Downloading content may violate YouTube's Terms of Service in your country. **You are responsible for how you use this app.** Only download content you have the right to.
- Metadata, search results and streams come from third-party services and may change or break at any time.
- Lyrics are fetched from [LRCLIB](https://lrclib.net), with Genius (optional API key) and AZLyrics fallbacks. Lyrics remain the property of their respective rights holders.
- This app is provided "as is", without warranty of any kind.

If you are a rights holder and believe something here is inappropriate, please open an issue.

## Acknowledgements

- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) — YouTube extraction (GPL-3.0).
- [Media3 / ExoPlayer](https://github.com/androidx/media) — playback and media session.
- [LRCLIB](https://lrclib.net) — synced and plain lyrics.
- [Genius](https://genius.com) and [AZLyrics](https://www.azlyrics.com) — plain-lyrics fallbacks.
- [Coil](https://coil-kt.github.io/coil/), [Palette](https://developer.android.com/jetpack/androidx/releases/palette), [Hilt](https://dagger.dev/hilt/), [Room](https://developer.android.com/training/data-storage/room), [WorkManager](https://developer.android.com/topic/libraries/architecture/workmanager).

## License

Source code in this repository is provided for personal and educational use. Bundled dependencies keep their own licenses; NewPipeExtractor is GPL-3.0, which affects redistribution of any build that includes it.
