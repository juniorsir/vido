# Build Guide — Vido

## Toolchain Requirements

- **Package ID / Namespace**: `io.github.juniorsir.vido`
- **Version**: `1.1.0` (`versionCode = 2`)
- **JDK**: 21+ (required by Robolectric API 36 tests)
- **Gradle**: Wrapper pinned in `gradle/wrapper/gradle-wrapper.properties`
- **AGP**: `9.1.1` (built-in Kotlin support)
- **Kotlin**: `2.4.21`
- **KSP**: `2.3.14`
- **Android SDK**: `minSdk = 26`, `compileSdk = 37`, `targetSdk = 37`

## Building Locally

### Run unit & Robolectric tests
```bash
./gradlew :app:testDebugUnitTest
```

### Build APK
By default, `app/build.gradle.kts` packages `arm64-v8a` and `x86_64` ABIs with `extractNativeLibs="true"` and `useLegacyPackaging = true`.

```bash
./gradlew :app:assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

### Build Release APK / App Bundle
Configure signing environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) and run:
```bash
./gradlew :app:assembleRelease
# or for smaller per-device delivery on Google Play:
./gradlew :app:bundleRelease
```
When signing environment variables are omitted, `assembleRelease` falls back to the Android debug keystore so CI builds stay directly installable. For permanent production signing on GitHub Actions, set repository secrets `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`.

> **Note on Distribution Channels**:
> `ALLOW_RUNTIME_YTDLP_UPDATE` in `app/build.gradle.kts` is set to `true` for direct/sideload builds to allow SHA-256 verified updates of the pure-Python `yt-dlp` zipimport package. Set it to `false` when producing strict store builds so all engine updates ship inside signed app releases.

## Optional: Rebuilding Native FFmpeg/FFprobe

For custom FFmpeg configurations or enforcing `-Wl,-z,max-page-size=16384` directly from upstream FFmpeg source:

```bash
ANDROID_NDK_ROOT=/path/to/ndk \
FFMPEG_SRC=/path/to/FFmpeg \
./scripts/build_ffmpeg_android.sh
```

## Inspecting 16 KB ELF Page Alignment

After building an APK:
```bash
./scripts/inspect_native_alignment.sh app/build/outputs/apk/debug/app-debug.apk
```
