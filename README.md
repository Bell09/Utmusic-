# Utmusic (Android)

Native Android music player built with **Kotlin** and **Jetpack Compose**, rewritten from the original React/Capacitor `Bell09/Utmusic` web app. Music streaming and discovery are powered by the public YouTube Music endpoints (InnerTube), with LRCLIB and optional community services layered on top.

## Features

- **Home**: Speed Dial 3×3 grid (8 pinned/top tracks + Shuffle Mix tile), Your Playlists shelf, snapping 4-row Quick Picks grid, and Trending covers built from live YouTube Music home/explore feeds.
- **Explore**: Mood & genre tiles, New Releases shelf, ranked Top Charts, and Artists to Discover.
- **Library**: Songs, Playlists, Artists, Albums, Liked, and Local tabs with smart playlists (Liked Songs, Most Played, Recently Played, Recently Imported), inline playlist creation, playlist import from M3U/M3U8 or plain-text track lists, and zero-permission local audio import (MP3, FLAC, WAV, etc.) with embedded metadata/cover extraction.
- **Search**: YouTube Music search (songs, artists, albums, playlists), recent search history, playlist matching, and incoming YouTube / YouTube Music / Spotify / Apple Music link and share-sheet handling.
- **Now Playing**: Full-screen sheet with animated ambient backdrop, blurred album art, inline word-synced lyrics strip (via **LRCLIB**), full lyrics view with timing offset (`-0.5s`/`+0.5s`), optional Google Translate lyrics translation and romanization, adjustable lyric text size, auto-scroll, keep-screen-on, reorderable/clearable queue, Return YouTube Dislike counts, SponsorBlock skipping, and multiple progress bar styles (`Glow`, `Plain`, `Squiggle`).
- **Playback**: Audio quality selector (Auto / High / Low), spread shuffle, pause-on-mute, content filters (hide explicit and short tracks), and regional audio-quality-aware stream resolution.
- **Real-Time Visual Equalizer & Audio Effects**: Zero-permission Media3 `AudioProcessor` driving a live 21-band spectrum analyzer with peak-hold indicators, smooth cubic Bézier EQ curve overlay, 12 presets, custom bipolar 7-band vertical faders (with double-tap reset), Dynamic 2D tone pad, real-time L/R stereo balance, speed & pitch shift, reverb, muffle filter, and virtualizer spatial widening.
- **Customization, Stats & Persistence**: Slim `34dp` vertical left navigation rail, Dark / Light / Vibrant theme modes, dynamic artwork-extracted background and text colors (AndroidX Palette), flat borderless Settings list, local listening statistics, update checker, DataStore persistence, lyrics cache management, and JSON backup/restore (`utmusic_backup.json`).

## Build

Open the project in Android Studio or build from the command line:

```bash
./gradlew assembleDebug
```

Requires JDK 21 and Android SDK 36.

### GitHub Actions APK Build

A ready-to-use workflow is included at `.github/workflows/build-apk.yml`. Push to `main`/`master`, open a pull request, or trigger **Build Android APK** manually from the **Actions** tab to choose `debug`, `release`, or `both`, run unit tests, and download the built APKs from the run artifacts. If you want `BuildConfig.GOOGLE_CLIENT_ID` populated in CI, add an optional `VITE_GOOGLE_CLIENT_ID` repository secret.

## Notes & Known Limitations

- **YouTube Music playback**: Streaming uses YouTube Music InnerTube endpoints and does not require an account for guest browsing and playback. Optional account sign-in uses a Custom Tab flow; library sync requires a valid session cookie. Guest mode still provides live home/explore feeds, search, lyrics, and local audio playback.
- **Attribution**: Several features are adapted from [Metrolist](https://github.com/MetrolistGroup/Metrolist) under GPL-3.0; see [NOTICE.md](NOTICE.md).
- **Background Playback**: Playback is handled by a Media3 session service with a foreground notification, while UI state is coordinated through `UsicViewModel`.
