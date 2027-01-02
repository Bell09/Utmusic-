# Utmusic Rust Core (`rust_core`)

This crate provides the native **Kotlin + Rust (UniFFI)** engine for Utmusic:

- **`dsp.rs`**: Real-time stereo 16-bit PCM processor with:
  - 7-band peaking biquad EQ (60Hz, 170Hz, 400Hz, 1kHz, 2.4kHz, 6kHz, 14kHz)
  - Smooth low-pass muffle filter
  - Schroeder-style stereo feedback reverb
  - 8D sinusoidal spatial panning
  - L/R stereo balance attenuation
  - 21-band Hann-windowed FFT spectrum analysis via `rustfft`
  - Crossfade gain curve calculations (`equal_power`, `smooth`, `linear`)
- **`lyrics.rs`**: Fast LRC timestamp parsing (`[mm:ss.xx]` / `[mm:ss.xxx]`), multi-timestamp expansion, metadata extraction, and overlap normalization.
- **`search.rs`**: Fast tokenized fuzzy scorer for instant offline track search.

## Local Setup (Android Studio / CI)

1. Install Rust & Android cross-compilation targets:
   ```bash
   rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
   cargo install cargo-ndk
   ```
2. Set `ANDROID_NDK_HOME` to your NDK installation (e.g. `~/Android/Sdk/ndk/27.x.y`).
3. Build `.so` libraries and generate UniFFI Kotlin bindings:
   ```bash
   chmod +x rust_core/build-android.sh
   ./rust_core/build-android.sh
   ```
   Or simply run a Gradle build—the `buildRustCore` task in `app/build.gradle.kts` auto-detects `cargo`, `cargo-ndk`, and `ANDROID_NDK_HOME`, builds automatically when present, and skips safely in Kotlin-only environments (such as the AI Studio cloud builder).

## 16 KB Page-Size Compliance

`.cargo/config.toml` and `build-android.sh` pass `-C link-arg=-Wl,-z,max-page-size=16384`, and `app/build.gradle.kts` sets `jniLibs.useLegacyPackaging = false` for Android 15+ and Google Play compliance.
