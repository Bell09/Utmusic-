# Utmusic (Android)

Native Android music player built with **Kotlin** and **Jetpack Compose**, rewritten from the original React/Capacitor `Bell09/Utmusic` web app.

## Features

- **Home**: Speed Dial 3×3 grid (8 pinned/top tracks + Shuffle Mix tile), Your Playlists shelf, snapping 4-row Quick Picks grid, and Trending covers.
- **Explore**: Mood & genre filter tiles (`Workout`, `Energize`, `Feel good`, `Relax`), New Releases shelf, ranked Top Charts, and Artists to Discover.
- **Library**: Songs, Playlists, Artists, Albums, Liked, and Local tabs with inline playlist creation, playlist management, and zero-permission local audio import (MP3, FLAC, WAV, etc.) via the system file picker.
- **Search**: Live full-length streams from **Audius** and 30-second catalog previews from **iTunes**, plus recent search history and playlist matching.
- **Now Playing**: Full-screen sheet with animated ambient backdrop, blurred album art, inline word-synced lyrics strip (via **LRCLIB**), full lyrics view with timing offset (`-0.5s`/`+0.5s`) and re-sync, reorderable/clearable queue, and multiple progress bar styles (`Glow`, `Plain`, `Squiggle`).
- **Real-Time Visual Equalizer & Audio Effects**: Zero-permission Media3 `AudioProcessor` driving a live 21-band spectrum analyzer with peak-hold indicators, smooth cubic Bézier EQ curve overlay, 12 presets, custom bipolar 7-band vertical faders (with double-tap reset), Dynamic 2D tone pad, real-time L/R stereo balance, speed & pitch shift, reverb, muffle filter, and virtualizer spatial widening.
- **Customization & Persistence**: Slim `34dp` vertical left navigation rail, Dark / Light / Vibrant theme modes, dynamic artwork-extracted background and text colors (AndroidX Palette), flat borderless Settings list, DataStore persistence, lyrics cache management, and JSON backup/restore (`utmusic_backup.json`).

## Build

Open the project in Android Studio or build from the command line:

```bash
./gradlew assembleDebug
```

Requires JDK 21 and Android SDK 36.

### GitHub Actions APK Build

A ready-to-use workflow is included at `.github/workflows/build-apk.yml`. Push to `main`/`master`, open a pull request, or trigger **Build Android APK** manually from the **Actions** tab to choose `debug`, `release`, or `both`, run unit tests, and download the built APKs from the run artifacts. If you want `BuildConfig.GOOGLE_CLIENT_ID` populated in CI, add an optional `VITE_GOOGLE_CLIENT_ID` repository secret.

## Notes & Known Limitations

- **YouTube Music OAuth**: The original web app used Google Identity Services pop-ups for `youtube.readonly` library sync. Because Android requires a configured Google OAuth client bound to the app's package name and SHA-1 fingerprint, this native build starts directly in **Guest Mode** (live iTunes charts, Audius full streams, LRCLIB synced lyrics, local audio playback) and provides a Custom Tab link to `music.youtube.com`.
- **Background Playback**: Playback runs inside the activity-scoped `UsicViewModel` with Media3 `ExoPlayer` (no foreground `MediaSessionService` notification yet).
