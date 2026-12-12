# PROMPT FOR OPENCODE: Build "Akitafy" (Android music streaming app)

You are a senior Android engineer. Build a complete, working Android app called **Akitafy**: a personal music player whose catalog is YouTube. Work in phases, make sure the project compiles and runs after every phase, and commit after each one. Before starting, write a short `PLAN.md` with the architecture and phases, then begin Phase 1 without waiting for approval.

## 1. Platform and stack
- Android only. Kotlin, Jetpack Compose (Material 3), min SDK 26, target SDK 35.
- Architecture: MVVM + Clean Architecture (data / domain / ui), Hilt for DI, Kotlin Coroutines + Flow.
- Playback: AndroidX **Media3** (ExoPlayer + `MediaSessionService`) running as a foreground service.
- Local DB: Room. Settings: DataStore. Images: Coil. Background downloads: WorkManager.
- Package name: `com.akita.app`. App name: "Akitafy". Dark theme by default, with deep-black surfaces and a burgundy accent (`#8B1E22`); use the original skip-forward mark and warm ivory (`#F4EFE7`), not another brand's assets.

## 2. Search: covering all YouTube music
- Primary: use **NewPipeExtractor** (https://github.com/TeamNewPipe/NewPipeExtractor) for search, metadata, and audio stream URLs. It needs no API key and can find essentially everything on YouTube.
- Optional secondary: support the **YouTube Data API v3** with a user-supplied API key stored in DataStore (Settings screen). Note in the code that `search.list` costs 100 quota units out of 10,000 per day, so it is only a fallback.
- Search UI: search bar with live suggestions, search history, result tabs (Songs, Videos, Playlists). Show title, channel/artist, duration, and thumbnail. Use pagination (infinite scroll).
- Provide a clean `MusicSource` interface so the source can be swapped later.

## 3. Playback
- Default mode: extract the best audio-only stream via NewPipeExtractor and play it in ExoPlayer. This is ad-free and works reliably in the background.
- Playback must continue when the screen is off or the app is in the background. Use a foreground service with a media notification (play/pause/next/previous/seek) and lock screen controls through `MediaSession`. Handle audio focus, headset unplug, and Bluetooth controls. Resume correctly after a process death.
- Add an optional **"Open in Brave"** action on each song (an Intent targeting package `com.brave.browser`, falling back to the default browser). Make it clear in the UI that this mode is a fallback and does not give in-app controls or lyrics sync.
- Queue management: play next, add to queue, reorder, shuffle, repeat (off / all / one). Gapless-ish transitions and prefetching of the next track's stream URL.
- Handle stream URL expiry (re-extract when a URL fails or expires).

## 4. Now Playing screen (Spotify-like)
- Large rotating **vinyl** with the album art in the center, spinning while playing and stopping smoothly when paused (animation must not restart from zero on pause/resume).
- Blurred, color-extracted background from the cover (Palette API).
- Seek bar, play/pause, next/previous, shuffle, repeat, love button, add-to-playlist, queue button, download button.
- Collapsible **mini player** at the bottom of every screen; tapping it expands to the full screen with a shared-element-style transition.

## 5. Synced lyrics ("subtitle")
- Fetch time-synced lyrics (LRC format) from **LRCLIB** (https://lrclib.net/docs, free, no key). Match using title, artist, and duration; clean up YouTube title noise like "(Official Video)", "[Lyrics]", "ft.", etc.
- If synced lyrics are not found, fall back to plain lyrics, then to "Lyrics not available".
- Lyrics view: the current line is highlighted and auto-scrolls in sync with playback position, tapping a line seeks to it, and a manual +/- offset adjustment is available per song.
- Cache lyrics in Room so they work **offline** for downloaded songs.

## 6. Library
- **Liked Songs** (heart button), stored in Room, with its own screen.
- **Playlists**: create a playlist with a name and an optional cover image picked from the gallery (use the Android Photo Picker, no storage permission needed). The cover may be left empty (show a generated placeholder mosaic). Support rename, edit cover, delete, reorder, remove songs, add songs from search/now playing.
- **Recently played** and **search history**.
- Library screen with tabs: Playlists, Liked, Downloads.

## 7. Downloads and offline mode
- Download a song's audio (plus thumbnail and lyrics) with WorkManager, show progress and handle pause/retry/cancel and failures. Store files in the app's private storage.
- Downloaded songs play fully offline, with synced lyrics still working.
- **Custom cover**: the user can replace the cover of any downloaded song with an image from the gallery, and can reset to the original. Persist this in Room.
- Offline mode toggle in Settings, and a Downloads screen with total storage used and delete options.

## 8. Extra features to include (recommended)
- Sleep timer, playback speed, and a simple equalizer (Android `Equalizer` / Media3 audio effects).
- Import a YouTube playlist by URL into an Akitafy playlist.
- Share song link, and handle incoming YouTube links via intent filter to play in Akitafy.
- Home screen with "Recently played", "Made for you" (based on liked songs and history, using related-video lookups from the extractor), and trending music.
- Backup and restore the library (playlists, likes) to a JSON file.
- Settings: audio quality (low/normal/high), download quality, API key, theme.

## 9. Quality requirements
- Everything must be real and working, with no placeholder or mocked data in the final result.
- Handle errors gracefully (no network, extraction failure, region-blocked or age-restricted videos, empty results) with clear messages and retry actions.
- Keep NewPipeExtractor updated and isolated behind an interface, since YouTube changes often.
- Add unit tests for lyrics parsing/matching and title cleaning, and for the repository layer.
- Provide a `README.md` with build/run instructions and a short section on the architecture.

## 10. Legal notice (include in README and an in-app About screen)
Akitafy is a personal, non-commercial project. Streaming and downloading from YouTube outside its official apps may violate YouTube's Terms of Service, and the app is not intended for Play Store distribution. Distribute only as a sideloaded APK for personal use.

## Phases (finish each fully before the next)
1. Project setup, theme, navigation, Room, DI.
2. Search with NewPipeExtractor.
3. Playback service, notification, queue, mini player, Now Playing with vinyl.
4. Synced lyrics via LRCLIB.
5. Liked songs and playlists (with gallery cover).
6. Downloads, offline playback, custom cover.
7. Extra features, polish, tests, README.

Start now with Phase 1.
