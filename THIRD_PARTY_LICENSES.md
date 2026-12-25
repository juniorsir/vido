# Third-Party Licenses

Vido embeds and integrates the following open-source libraries and runtimes.

| Component | Upstream / Coordinates | License | Notes |
| --- | --- | --- | --- |
| **yt-dlp** | https://github.com/yt-dlp/yt-dlp | Unlicense | Official platform-independent Python package |
| **youtubedl-android** | `io.github.junkfood02.youtubedl-android:{library,ffmpeg,aria2c}:0.18.1` | GPL-3.0 | Android wrapper around Python, yt-dlp, QuickJS, FFmpeg, aria2c |
| **CPython 3.11** | https://www.python.org/ (bundled in `youtubedl-android`) | PSF-2.0 | Embedded Android Bionic CPython runtime |
| **QuickJS** | https://bellard.org/quickjs/ (bundled in `youtubedl-android 0.18.1`) | MIT | Native JS engine for `yt-dlp-ejs` challenges |
| **FFmpeg & FFprobe** | https://github.com/FFmpeg/FFmpeg (bundled in `youtubedl-android:ffmpeg`) | LGPL-2.1+ / GPL-2.0+ depending on build flags | Review exact build flags before commercial redistribution |
| **aria2c** | https://github.com/aria2/aria2 (bundled in `youtubedl-android:aria2c`) | GPL-2.0+ | Optional multi-connection downloader |
| **Jetpack Compose / Material 3 / Navigation / Room / DataStore** | AndroidX / Google Maven | Apache-2.0 | Core Android UI & local persistence |
| **Dagger Hilt** | `com.google.dagger:hilt-android:2.60.1` | Apache-2.0 | Dependency injection |
| **Coil** | `io.coil-kt:coil-compose:2.7.0` | Apache-2.0 | Image loading |
| **OkHttp** | `com.squareup.okhttp3:okhttp:4.10.0` | Apache-2.0 | Official GitHub Releases update check & SHA-256 verification |
| **kotlinx.serialization** | `org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1` | Apache-2.0 | Structured JSON metadata & type-safe navigation |
| **Space Grotesk / Inter / JetBrains Mono** | Google Fonts (bundled in `res/font/`) | SIL OFL 1.1 | Local bundled display, body, and monospace typography |

Because `youtubedl-android` and FFmpeg include GPL-licensed components, ensure source availability and license compliance when distributing binaries publicly.
