# Test Report — Vido

## Test Environment

- **Build Environment**: Cloud Android Gradle build container (no Android Emulator, no physical device, no ADB access).
- **Automated Verification Available**: Gradle compilation (`compile_applet`) and local JVM / Robolectric unit tests (`./gradlew :app:testDebugUnitTest`).
- **Honesty Policy**: Every runtime item requiring an Android device or emulator is explicitly marked **`NOT TESTED`**.

## Mandatory Verification Checklist

| # | Test Item | Status | Notes |
| --- | --- | --- | --- |
| 1 | APK builds successfully | PASS | `compile_applet` succeeded; Universal `app-debug.apk` built (234 MB) |
| 2 | APK installs successfully | NOT TESTED | No Android device or emulator available in environment |
| 3 | Application launches without crashing | NOT TESTED | No Android device or emulator available in environment |
| 4 | Embedded Python initializes | NOT TESTED | Requires on-device Bionic execution |
| 5 | yt-dlp reports its real version | NOT TESTED | Requires on-device Python/yt-dlp execution |
| 6 | FFmpeg reports its real version | NOT TESTED | Requires on-device native binary execution |
| 7 | FFprobe reports its real version | NOT TESTED | Requires on-device native binary execution |
| 8 | JavaScript runtime initializes when required | NOT TESTED | Requires on-device `libqjs.so` execution |
| 9 | Metadata extraction works | NOT TESTED | Parser unit-tested on JVM; live extraction requires device |
| 10 | Available formats are displayed correctly | NOT TESTED | Format parsing & sorting verified on JVM; UI not run on device |
| 11 | Video downloads successfully | NOT TESTED | Requires live network + on-device runtime |
| 12 | Audio downloads successfully | NOT TESTED | Requires live network + on-device runtime |
| 13 | Separate video and audio streams merge | NOT TESTED | Requires on-device FFmpeg execution |
| 14 | Downloaded media plays correctly | NOT TESTED | Requires Android media player |
| 15 | Audio conversion works | NOT TESTED | Requires on-device FFmpeg execution |
| 16 | Download cancellation works | NOT TESTED | Requires active process on Android runtime |
| 17 | Resume works where supported | NOT TESTED | Requires active HTTP transfer on Android runtime |
| 18 | Background downloads work | NOT TESTED | Requires Android Foreground Service execution |
| 19 | Output appears in Android storage | NOT TESTED | Requires real MediaStore / SAF provider on device |
| 20 | ARM64 execution works | NOT TESTED | Requires ARM64 hardware/emulator |
| 21 | Native dependencies resolve correctly | NOT TESTED | Inspect APK using `./scripts/inspect_native_alignment.sh` |
| 22 | 16 KB page compatibility is verified | NOT TESTED | See `ENGINE_COMPATIBILITY.md` caveats and run alignment script |

## Automated JVM & Robolectric Tests

Run locally with:
```bash
./gradlew :app:testDebugUnitTest
```
Latest result: **PASS** (12 tests passed across `MediaUtilsTest` and `ExampleRobolectricTest`).

Covered logic in `app/src/test/java/io/github/juniorsir/vido/`:
- `MediaUtilsTest`: HTTP/HTTPS URL validation, shared-text URL extraction, log/URL token redaction, filename sanitization & templating, byte/speed/duration/ETA formatting, MIME detection, structured `VIDO_PROG|` & FFmpeg progress parsing, `yt-dlp` JSON single-video & playlist metadata parsing, FFmpeg capability matrix parsing.
- `ExampleRobolectricTest`: App label verification (`Vido`), Room database DAO CRUD (`enqueue`, `observeActiveQueue`, `observeHistory`, `pauseInterruptedTasks`, `existsByUrl`).
