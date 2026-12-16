# MediaForge

A native, offline Android media encoder, lossless remuxer, and FFprobe inspector powered by FFmpeg 8.1.2.

[![Release](https://img.shields.io/badge/Release-v1.0.0-43505C?style=flat-square)](https://github.com/saj-01/MediaForge/releases/latest)
[![License](https://img.shields.io/badge/License-GPL--3.0-43505C?style=flat-square)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%208.0%2B%20%2F%20arm64--v8a-43505C?style=flat-square)](#building-from-source)
[![FFmpeg](https://img.shields.io/badge/FFmpeg-8.1.2-43505C?style=flat-square)](#tech-stack--privacy)

## Download

Grab the latest signed APK from the [Releases](https://github.com/saj-01/MediaForge/releases/latest) page:

- [`MediaForge-v1.0.0-arm64-v8a.apk`](https://github.com/saj-01/MediaForge/releases/latest)

## Features

- **Lossless Remuxing:** Instant container conversion (such as `.ts` or `.mp4` to `.mkv`) using `-c copy` with zero quality loss.
- **Modern Codec Presets:** Software encoding with `libx265` (HEVC), `libx264` (H.264), and `libsvtav1` (AV1) with configurable CRF and speed presets, hardware-accelerated `MediaCodec` (`hevc_mediacodec` / `h264_mediacodec`), and Audio Extraction (Opus, AAC, or stream copy).
- **Custom CLI Overrides:** Expandable FFmpeg flag preview with live manual editing.
- **Background Execution:** Dedicated Android `ForegroundService` with persistent notification progress, queue tracking, and one-tap cancellation.
- **Live Telemetry & Console:** Real-time FPS, speed multiplier, ETA, before/after file size comparison, and a throttled, auto-scrolling FFmpeg log drawer.
- **FFprobe Media Inspector:** Visual breakdown of container metadata, video bit depth/resolution/FPS, audio channel layouts, and subtitle tracks, with one-tap "Send to Encode".
- **Custom Templates:** Local DataStore persistence for reusable FFmpeg command presets.
- **Material You Design:** Native Material 3 UI with Dynamic Color support, Neutral Graphite, Warm Sand, and Pure Black (OLED) themes.

## Screenshots

| Encode | Inspect | Templates |
| :---: | :---: | :---: |
| <!-- <img src="docs/screenshots/encode.png" width="260" alt="Encode screen" /> --> | <!-- <img src="docs/screenshots/inspect.png" width="260" alt="Inspect screen" /> --> | <!-- <img src="docs/screenshots/templates.png" width="260" alt="Templates screen" /> --> |

## Tech Stack & Privacy

- **Language & UI:** Kotlin, Jetpack Compose, Material 3
- **Architecture:** MVVM with `StateFlow`, `ForegroundService` (`dataSync`), and Jetpack DataStore
- **Media Engine:** `ffmpeg-kit-full-gpl` (FFmpeg 8.1.2)
- **Storage Integration:** Storage Access Framework (SAF) for input selection and `MediaStore` for saving outputs to `Movies/MediaForge` and `Music/MediaForge`

All media probing, remuxing, and encoding runs 100% locally on-device. MediaForge declares no `INTERNET` permission and contains zero analytics, tracking, or telemetry.

## Building from Source

Prerequisites: **Android SDK 35** and **JDK 21** (or newer compatible JBR).

1. Clone the repository:

   ```bash
   git clone https://github.com/saj-01/MediaForge.git
   cd MediaForge
   ```

2. Create a `local.properties` file in the project root pointing to your Android SDK:

   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```

3. Build the debug APK (`arm64-v8a`):

   ```bash
   ./gradlew assembleDebug
   ```

   On Windows PowerShell:

   ```powershell
   .\gradlew.bat assembleDebug
   ```

## License

Licensed under the GNU General Public License v3.0 — see [LICENSE](LICENSE) for details.
