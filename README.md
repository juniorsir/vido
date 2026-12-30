# Vido

**Vido** (`io.github.juniorsir.vido`) is a self-contained Android video and audio downloader for **authorized media**, built with Kotlin, Jetpack Compose, Material 3, Hilt, Room, DataStore, and verified Android-native media runtimes.

No root access, Termux, external Python/FFmpeg installations, or remote download servers are required.

## Download & Automatic Updates

- **Latest Release:** [GitHub Releases](https://github.com/juniorsir/vido/releases/latest)
- **PhonePe Indus Appstore:** Vido v1.4.1 submitted and in review (auto-publish on) — store link will be added here once it goes live.
- **Package ID:** `io.github.juniorsir.vido`
- **Current Version:** `v1.4.1` (`versionCode = 7`)
- **Supported ABIs:** `arm64-v8a`, `x86_64`

Vido uses **Vido Control** (`https://vido-api.onrender.com/api/v1/config`, ETag-cached) for cached release metadata, announcements, sponsors, and community social links, while keeping all media URLs, downloads, and cookies 100% on-device. When a new release is available, the app downloads the APK, verifies its SHA-256 checksum and compatibility (`ApkInstallValidator`), and opens the Android installer cleanly.

## Core Features

- **Native On-Device Engine**: Integrates `io.github.junkfood02.youtubedl-android:0.18.1` (`library`, `ffmpeg`), bundling Bionic-compatible **CPython**, official **yt-dlp**, **QuickJS (`libqjs.so`)** for JS/EJS challenges, and **FFmpeg/FFprobe**.
- **Real Metadata & Format Selection**: Paste URLs, detect clipboard links, or share from other apps (`ACTION_SEND`). Shows real formats returned by `yt-dlp`, FPS/HDR/codec tags, video-only + paired audio merging, audio-only extraction, subtitles, playlists, per-site presets, SponsorBlock support, and duplicate detection.
- **In-App Streaming Preview**: Media3/ExoPlayer preview directly before downloading.
- **Background Foreground Queue**: Persistent Room queue executed by `DownloadForegroundService` (`foregroundServiceType="dataSync"`) with configurable concurrency (`1`–`4`), speed limits, automatic retries, Pause/Resume/Cancel notification actions, boot recovery, and real-time structured progress.
- **Scoped Storage Compliant**: Publishes finished videos to **MediaStore `Movies/Vido`** and audio to **`Music/Vido`**, with an optional **Storage Access Framework (SAF)** custom folder picker. No `MANAGE_EXTERNAL_STORAGE` or broad `READ_MEDIA_*` permissions requested.
- **Local Media Toolbox**: Zero-permission system file picker feeds real `FFprobe` JSON stream inspection and capability-gated `FFmpeg` tools (Audio Extract, lossless Stream-Copy Remux, and Strip Metadata).
- **Controlled Updates & On-Device Proof**: SHA-256 verified updates for both `yt-dlp` and Vido app releases from GitHub Releases, plus an On-Device & Zero-Server Proof sheet with selective FFmpeg storage reclamation.
- **Adaptive Material 3 UI**: Defaults to **System Light/Dark with Material You Dynamic Colors** (Android 12+), plus selectable **Dark Obsidian**, **AMOLED Pure Black**, and **Light** modes. Supports phones (`NavigationBar`) and tablets/foldables (`NavigationRail`).

## Screens

1. **Home** — URL input, clipboard suggestion, Share Intent landing, Hero banner, runtime matrix strip.
2. **Format Selection** — Real stream picker, audio track pairing, playlist multi-select, subtitles, filename template.
3. **Active Queue** — Live progress, bytes, speed, ETA, stage badges, Pause/Resume/Retry/Cancel.
4. **History** — Searchable saved library with Video/Audio filters, Play/Share/Delete actions.
5. **Media Toolbox** — Local FFprobe inspector and FFmpeg extract/remux/metadata tools.
6. **Settings** — Storage, concurrency, per-site presets, SponsorBlock, cookies, GitHub Releases updater, About & Legal.

## Authorized Use Only

Vido is intended solely for downloading media you own or have explicit permission to save. DRM and access-restricted content are not supported.

See [BUILD.md](BUILD.md), [ENGINE_COMPATIBILITY.md](ENGINE_COMPATIBILITY.md), [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md), and [TEST_REPORT.md](TEST_REPORT.md) for build and verification details.
