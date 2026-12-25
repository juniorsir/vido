# Engine Compatibility Matrix — Vido

## Primary Integration

- **Wrapper Artifact**: `io.github.junkfood02.youtubedl-android`
- **Verified Version**: `0.18.1` (Maven Central)
- **Modules Integrated**:
  - `io.github.junkfood02.youtubedl-android:library:0.18.1`
  - `io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1`
  - *(Optional `aria2c:0.18.1` omitted to reduce APK size and unpacked storage by ~20–40 MB)*
- **Upstream References**:
  - `yt-dlp`: https://github.com/yt-dlp/yt-dlp
  - `youtubedl-android` (original): https://github.com/yausername/youtubedl-android
  - `youtubedl-android` (Maven Central fork): https://github.com/junkfood02/youtubedl-android
  - `FFmpeg`: https://github.com/FFmpeg/FFmpeg

## Runtime Specifications

| Component | Details | Source / Packaging | Verified in APK (`arm64-v8a` / `x86_64`) |
| --- | --- | --- | --- |
| **CPython Runtime** | Python 3.11.x (Android Bionic) | `libpython.so` + `libpython.zip.so` (`library:0.18.1`) | Yes (`arm64-v8a`: 4.3 KB + 14.3 MB) |
| **yt-dlp** | Official pure-Python zipimport asset (`yt-dlp`) | Bundled in `library:0.18.1`; updatable via official `SHA2-256SUMS` in direct builds | Verified dynamically via `SHA2-256SUMS` on update |
| **JavaScript Engine** | QuickJS | `libqjs.so` (`library:0.18.1`, PR #338) | Yes (`arm64-v8a`: 916 KB) |
| **FFmpeg / FFprobe** | FFmpeg 7.x Android-native build | `libffmpeg.so` + `libffmpeg.zip.so` + `libffprobe.so` (`ffmpeg:0.18.1`) | Yes (`arm64-v8a`: 317 KB + 35.6 MB + 234 KB) |
| **libc++_shared** | LLVM C++ runtime for `librubberband.so` | Extracted byte-for-byte from `libpython.zip.so` into `jniLibs/<abi>/` | Yes (`arm64-v8a`, `x86_64`) |

> **Important**: Desktop Linux/Windows/macOS binaries (`yt-dlp_linux`, `yt-dlp_linux_aarch64`, `yt-dlp.exe`, glibc/musl executables) are **strictly excluded**.

## Supported Architectures & Packaging

- **Packaging Mode**: Universal 64-bit APK (legacy 32-bit `armeabi-v7a` and `x86` dropped to slash APK size)
- **ABIs**: `arm64-v8a`, `x86_64`
- **Native Packaging Config**: `android:extractNativeLibs="true"`, `packaging.jniLibs.useLegacyPackaging = true`, `androidResources.noCompress += "zlib"`
- **Release Optimization**: `isMinifyEnabled = true`, `isShrinkResources = true` (R8 + resource shrinking enabled)
- **Runtime Cache Cap**: Coil disk cache capped at 32 MB (15% RAM); toolbox imports auto-cleaned; one-tap temporary cache cleanup in Settings.
- **Android API Requirements**: `minSdk = 26`, `compileSdk = 37`, `targetSdk = 37`

## 16 KB ELF Page-Size Compatibility Notes

Upstream `youtubedl-android` `0.18.0`/`0.18.1` introduced 16 KB page-size alignment work for primary native binaries; however, community issue reports note occasional edge-case sub-assets (such as nested libraries inside `libffmpeg.zip.so` or `libc++_shared.so` dependencies) that require validation on a real 16 KB kernel device/emulator.

Use `./scripts/inspect_native_alignment.sh app/build/outputs/apk/debug/app-debug.apk` on any built artifact before releasing to Android 15/16+ 16 KB devices. If an edge-case sub-library fails alignment, rebuild FFmpeg/FFprobe from source with `./scripts/build_ffmpeg_android.sh` (`-Wl,-z,max-page-size=16384`).

## Supported Codecs & Containers (Probed at Runtime)

Vido never hardcodes unverified codec support. At runtime, `FFmpegManager` runs:
- `ffmpeg -version`
- `ffmpeg -hide_banner -encoders`
- `ffmpeg -hide_banner -decoders`
- `ffmpeg -hide_banner -formats`

UI conversion and remux buttons (MP4, MKV, WebM, M4A, AAC, MP3, Opus, FLAC, WAV) are dynamically enabled strictly based on the probed capability matrix.

## Runtime Test Status

This cloud build environment has **no attached Android device, emulator, or ADB**. On-device execution tests are honestly recorded as `NOT TESTED` in `TEST_REPORT.md`.
