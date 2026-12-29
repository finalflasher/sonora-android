# Sonora Android

1:1 Android port of [Sonora iOS](https://github.com/finalflasher/sonora-ios) — built with **Kotlin**, **Jetpack Compose**, **Media3 ExoPlayer**, **OkHttp**, and **Coil**.

## Features
- **Apple Music + Liquid Glass UI:** Floating 3-tab glass pill bar (`Home`, `Library`, `Search`), swipeable mini player, smooth spring animations, and pure `#000000` **OLED Black Mode**.
- **Dynamic Artwork Theme:** Pure-Kotlin 24-bin RGB→HSV dual-contrast palette extracted from the currently playing track's artwork (memoized with `LruCache`).
- **Live Spectrum Visualizer:** Overlaid 24–60 bar gradient FFT spectrum visualizer (uses Android `Visualizer` when audio permission is granted, with a smooth rhythmic fallback).
- **Ad-Free Streaming:** Primary 320 kbps AAC resolver with YouTube Music InnerTube audio-only fallback, plus `Media3` `MediaSessionService` for background & lock-screen playback.
- **Synced Lyrics & SponsorBlock:** Tap-to-seek LRCLIB synced lyrics and automatic SponsorBlock segment skipping.
- **10-Band EQ & DSP:** `Flat`, `Dolby Dynamic`, `Dolby Cinema`, `Deep Bass`, `Vocal Clarity`, `Studio Ref`, `Car Audio`, `Late Night`, and `Custom` presets, plus Bass Boost, Output Limiter, and Playback Speed.
- **Offline Library:** Local `.m4a` downloads, Favorites, Songs, Custom Playlists, and debounced background JSON persistence.

## Build
```bash
gradle assembleRelease --no-daemon
```
Output: `app/build/outputs/apk/release/app-release.apk` (`minSdk 26`, `targetSdk 35`, R8 minified & resource shrunk).

## Download
Grab the latest APK from [GitHub Releases](https://github.com/finalflasher/sonora-android/releases/latest).

> **Note:** Sonora is an independent personal project and is not affiliated with, endorsed by, or sponsored by Apple, Google, YouTube, or JioSaavn. Release APKs built locally in v3.2.0 use a debug signing key; for seamless over-the-top CI updates, configure your own release keystore via GitHub Actions Secrets.
