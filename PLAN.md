# Akitafy — build plan

Akitafy is a personal Android music player whose catalog is YouTube. Single Gradle module
(`:app`), package `com.akita.app`, Kotlin + Compose Material 3, minSdk 26, target/compile
SDK 35.

## Stack

| Concern        | Choice |
|----------------|--------|
| UI             | Jetpack Compose (BOM), Material 3, custom dark burgundy/black theme |
| Architecture   | MVVM + Clean layers (`domain` / `data` / `ui`), unidirectional flow |
| DI             | Hilt (KSP) |
| Async          | Coroutines + Flow |
| Playback       | Media3 ExoPlayer + `MediaSessionService` (foreground, notification, lock screen) |
| Catalog        | NewPipeExtractor behind the `MusicSource` interface (JitPack, no API key) |
| Catalog fallback | YouTube Data API v3 (user API key in DataStore, 100 quota units per search) |
| Persistence    | Room (likes, playlists, downloads, lyrics, history, queue snapshot) |
| Settings       | DataStore Preferences |
| Images         | Coil + Palette (dynamic blurred background) |
| Downloads      | WorkManager (foreground worker) + OkHttp, private app storage |
| Lyrics         | LRCLIB first, optional Genius + AZLyrics fallbacks, matched and cached in Room |
| Tests          | JUnit4, kotlinx-coroutines-test, fakes (no Android deps in domain tests) |

## Package layout

```
com.akita.app
├─ AkitaApplication          @HiltAndroidApp
├─ MainActivity              single activity, Compose host
├─ domain
│  ├─ model                  Song, Playlist, PlaylistWithSongs, Lyrics, DownloadTask, SearchPage…
│  ├─ source                 MusicSource (search / suggestions / details / related / stream)
│  └─ repository              repository interfaces + pure helpers (TitleCleaner, LrcParser)
├─ data
│  ├─ local                  Room database, entities, DAOs
│  ├─ remote                 NewPipeMusicSource, YouTubeApiMusicSource, LyricsApi, SourceRouter
│  ├─ repository              implementations
│  ├─ download               DownloadWorker, DownloadEngine
│  └─ settings               SettingsStore (DataStore)
├─ playback                  AkitaPlayer (ExoPlayer wrapper), PlaybackService, QueueState, effects
├─ di                        Hilt modules
└─ ui
   ├─ theme, navigation, components (MiniPlayer, SongRow, Vinyl, dialogs…)
   └─ screens                 home, search, library, liked, playlist, downloads, now playing, settings, about
```

`MusicSource` isolates NewPipeExtractor completely, so a broken YouTube change only
requires a new implementation (or a version bump in `gradle/libs.versions.toml`).

## Key design decisions

- **Stream resolution** is a suspending call that returns a fresh audio-only URL.
  `PlaybackService` keeps the resolved URL for the current track, prefetches up to 2 MiB
  of the next remote track into a 64 MiB LRU cache, and re-resolves once on HTTP/playback
  error before skipping.
- **Queue** lives in `QueueManager` (StateFlow): current index, shuffle order, repeat
  mode, "play next" vs "add to end". The queue + position is mirrored to Room on change
  so the service restores it after process death.
- **Service**: `PlaybackService : MediaSessionService`; `MainActivity` binds through
  `MediaController` (a `PlayerController` wrapper exposes state to Compose). Media
  buttons, audio focus, noisy-intent handling and Bluetooth are provided by Media3.
- **Lyrics** are matched via `/api/get` with cleaned title / artist / duration, then
  `/api/search` with fuzzy scoring; raw results are cached before optional translation,
  which runs with bounded concurrency. LRC parsing is pure Kotlin and unit-tested.
- **Downloads** store `audio.m4a`, `cover.jpg`, `lyrics.lrc` under
  `files/downloads/<songId>/`; WorkManager resolves stream URLs after enqueueing, Room
  tracks state/progress, and custom covers are stored as `cover_custom.jpg`.
- **Search** merges local songs immediately with the remote results; artist enrichment
  runs separately so it does not delay the main song results. Recent selected songs,
  artists, and albums retain their type, artwork, and destination; older text-only searches
  remain available.
- **Music videos** consume the buffered first search page before loading continuations,
  and selection tolerates featured-artist credits and missing duration metadata while
  requiring an exact cleaned title and a video marker.
- **Images**: gallery picks use the Photo Picker (`PickVisualMedia`) — no permissions.
- **Theme**: dark only by default, deep black surfaces + Akitafy burgundy (`#8B1E22`)
  and warm ivory logo details (`#F4EFE7`), typography with tightened tracking.

## Phases (each ends with a compiling build + tests + commit)

1. **Foundation** — Gradle project, versions catalog, theme, navigation shell, Room,
   DataStore, Hilt, domain models. Verify `assembleDebug`.
2. **Search** — NewPipe `Downloader` (OkHttp), `NewPipeMusicSource`, API-key fallback,
   search UI with suggestions/history/pagination/tabs, source abstraction.
3. **Playback** — PlaybackService, player wrapper, queue, notification, mini player,
   Now Playing (vinyl, palette blur, seek), intents/audio focus.
4. **Lyrics** — LRCLIB client, matcher, LRC parser, synced lyrics UI with offset + seek,
   Room cache.
5. **Library** — liked songs, playlists (CRUD, photo-picker cover, mosaic placeholder),
   reorder/remove, recently played, search history.
6. **Downloads** — WorkManager downloads with progress/pause/cancel/retry, offline mode,
   custom covers, storage screen.
7. **Polish** — home feed, sleep timer, speed, equalizer, playlist import, share/intent
   handling, backup/restore, settings, tests, README, About.

## Environment

Built with Temurin JDK 17 + Android SDK 35 (command-line tools) on Windows. Verification:
`gradlew assembleDebug`, `gradlew testDebugUnitTest`, `lint` where practical.
