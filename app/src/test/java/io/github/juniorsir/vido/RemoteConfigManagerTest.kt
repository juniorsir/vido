package io.github.juniorsir.vido

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.juniorsir.vido.core.model.AppReleaseState
import io.github.juniorsir.vido.core.model.RemoteAppAsset
import io.github.juniorsir.vido.core.model.RemoteConfigFetchResult
import io.github.juniorsir.vido.core.model.RemoteUrlValidator
import io.github.juniorsir.vido.core.model.RemoteYtDlpConfig
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import io.github.juniorsir.vido.data.local.PreferencesDataStore
import io.github.juniorsir.vido.engine.EngineDiagnosticsManager
import io.github.juniorsir.vido.engine.RemoteConfigManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RemoteConfigManagerTest {

    private val sampleSha = "a".repeat(64)

    private val sampleJson = """
        {
          "schema_version": 1,
          "updated_at": "2026-12-25T16:00:00Z",
          "app": {
            "latest_version": "v1.3.0",
            "version_name": "1.3.0",
            "min_supported_version": "1.2.0",
            "force_update": false,
            "release_title": "Vido v1.3.0",
            "release_notes": "Faster parsing and bug fixes.",
            "release_page_url": "https://github.com/juniorsir/vido/releases/tag/v1.3.0",
            "checksum_url": "https://github.com/juniorsir/vido/releases/download/v1.3.0/SHA256SUMS.txt",
            "published_at": "2026-12-25T15:00:00Z",
            "assets": [
              {
                "name": "vido-v1.3.0.apk",
                "download_url": "https://github.com/juniorsir/vido/releases/download/v1.3.0/vido-v1.3.0.apk",
                "size_bytes": 111600000,
                "sha256": "$sampleSha"
              },
              {
                "name": "vido-v1.3.0-arm64-v8a.apk",
                "download_url": "https://github.com/juniorsir/vido/releases/download/v1.3.0/vido-v1.3.0-arm64-v8a.apk",
                "size_bytes": 90000000,
                "sha256": "$sampleSha"
              }
            ]
          },
          "ytdlp": {
            "latest_version": "2026.12.12",
            "release_page_url": "https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.12",
            "download_url": "https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.12/yt-dlp",
            "sha256_url": "https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.12/SHA2-256SUMS",
            "force_update": false,
            "synced_at": "2026-12-25T15:00:00Z"
          },
          "announcement": {
            "enabled": true,
            "id": "welcome-1",
            "title": "Welcome to Vido",
            "message": "Remote config is live.",
            "severity": "info",
            "cta_label": "Docs",
            "cta_url": "https://github.com/juniorsir/vido",
            "dismissible": true
          },
          "sponsors": [
            {
              "id": 1,
              "name": "Acme Tools",
              "tagline": "Open-source partner",
              "logo_url": "https://example.com/logo.png",
              "banner_url": "",
              "cta_label": "Learn more",
              "cta_url": "https://example.com",
              "tier": "partner",
              "sort_order": 0
            }
          ],
          "socials": [
            {
              "id": 1,
              "platform": "github",
              "label": "GitHub",
              "url": "https://github.com/juniorsir/vido",
              "handle": "@juniorsir",
              "sort_order": 0
            }
          ],
          "flags": {
            "maintenance_mode": false,
            "maintenance_message": "",
            "sponsor_section_enabled": true,
            "socials_section_enabled": true,
            "recommended_poll_interval_minutes": 360
          },
          "extra": {
            "future_flag": true
          }
        }
    """.trimIndent()

    @Test
    fun `fetchConfig caches ETag on 200 and returns cached payload on 304 Not Modified`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsStore = PreferencesDataStore(context)
        prefsStore.updateRemoteConfigCache("", null, 0L)

        var callCount = 0
        val seenIfNoneMatch = mutableListOf<String?>()

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                callCount++
                seenIfNoneMatch += req.header("If-None-Match")
                if (callCount == 1) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("ETag", "\"etag-v1\"")
                        .body(sampleJson.toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(304)
                        .message("Not Modified")
                        .header("ETag", "\"etag-v1\"")
                        .body(ByteArray(0).toResponseBody(null))
                        .build()
                }
            })
            .build()

        val manager = RemoteConfigManager(client, prefsStore, EngineDiagnosticsManager())

        val first = manager.fetchConfig(endpointUrl = "https://vido-api.onrender.com/api/v1/config", nowMs = 1_000L)
        assertTrue(first is RemoteConfigFetchResult.Success)
        first as RemoteConfigFetchResult.Success
        assertFalse(first.notModified)
        assertEquals("\"etag-v1\"", first.etag)
        assertEquals("v1.3.0", first.config.app.latestVersion)
        assertEquals("2026.12.12", first.config.ytdlp.latestVersion)
        assertEquals("welcome-1", first.config.announcement.id)
        assertEquals(1, first.config.sponsors.size)
        assertEquals(1, first.config.socials.size)
        assertEquals(360, first.config.flags.recommendedPollIntervalMinutes)

        val second = manager.fetchConfig(endpointUrl = "https://vido-api.onrender.com/api/v1/config", nowMs = 2_000L)
        assertTrue(second is RemoteConfigFetchResult.Success)
        second as RemoteConfigFetchResult.Success
        assertTrue(second.notModified)
        assertEquals("v1.3.0", second.config.app.latestVersion)
        assertEquals(null, seenIfNoneMatch[0])
        assertEquals("\"etag-v1\"", seenIfNoneMatch[1])
        assertEquals(2_000L, prefsStore.preferencesFlow.first().lastRemoteConfigCheckMs)
    }

    @Test
    fun `fetchConfig preserves cached payload when server returns 503`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsStore = PreferencesDataStore(context)
        prefsStore.updateRemoteConfigCache(sampleJson, "\"etag-v1\"", 1_000L)

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Service Unavailable")
                    .body("down".toResponseBody("text/plain".toMediaType()))
                    .build()
            })
            .build()

        val manager = RemoteConfigManager(client, prefsStore, EngineDiagnosticsManager())
        val result = manager.fetchConfig(endpointUrl = "https://vido-api.onrender.com/api/v1/config", nowMs = 5_000L)

        assertTrue(result is RemoteConfigFetchResult.Failed)
        result as RemoteConfigFetchResult.Failed
        assertNotNull(result.cachedConfig)
        assertEquals("v1.3.0", result.cachedConfig?.app?.latestVersion)
    }

    @Test
    fun `evaluateAppUpdate selects arm64 asset and checks min_supported_version`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = RemoteConfigManager(OkHttpClient(), PreferencesDataStore(context), EngineDiagnosticsManager())
        val config = requireNotNull(manager.parseConfig(sampleJson))

        val state = RemoteConfigManager.evaluateAppUpdate(
            config = config,
            currentVersion = "1.1.1",
            repoSlug = "juniorsir/vido",
            supportedAbis = listOf("arm64-v8a", "x86_64")
        )
        assertTrue(state is AppReleaseState.UpdateAvailable)
        state as AppReleaseState.UpdateAvailable
        assertEquals("vido-v1.3.0-arm64-v8a.apk", state.release.apkAssetName)
        assertEquals(sampleSha, state.release.expectedSha256)
        assertTrue(RemoteConfigManager.isAppUpdateRequired(config, "1.1.1"))
        assertFalse(RemoteConfigManager.isAppUpdateRequired(config, "1.2.5"))

        val upToDate = RemoteConfigManager.evaluateAppUpdate(
            config = config,
            currentVersion = "1.3.0",
            repoSlug = "juniorsir/vido",
            supportedAbis = listOf("arm64-v8a")
        )
        assertTrue(upToDate is AppReleaseState.UpToDate)
    }

    @Test
    fun `evaluateYtDlpUpdate respects installed tag and rejects non-https URL`() {
        val remote = RemoteYtDlpConfig(
            latestVersion = "2026.12.12",
            releasePageUrl = "https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.12",
            downloadUrl = "https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.12/yt-dlp",
            sha256Url = "https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.12/SHA2-256SUMS"
        )

        val available = RemoteConfigManager.evaluateYtDlpUpdate(remote, currentVersion = "2026.10.01")
        assertTrue(available is UpdateCheckResult.UpdateAvailable)

        val alreadyInstalled = RemoteConfigManager.evaluateYtDlpUpdate(
            remote = remote,
            currentVersion = "2026.10.01",
            lastInstalledTag = "2026.12.12"
        )
        assertTrue(alreadyInstalled is UpdateCheckResult.UpToDate)

        val insecure = RemoteConfigManager.evaluateYtDlpUpdate(
            remote = remote.copy(downloadUrl = "http://evil.example/yt-dlp"),
            currentVersion = "2026.10.01"
        )
        assertTrue(insecure is UpdateCheckResult.Failed)
    }

    @Test
    fun `evaluateYtDlpUpdate stays UpToDate after restart across leading zeros and mismatched stdout`() {
        val remote = RemoteYtDlpConfig(
            latestVersion = "2026.03.17",
            releasePageUrl = "https://github.com/yt-dlp/yt-dlp/releases/tag/2026.03.17",
            downloadUrl = "https://github.com/yt-dlp/yt-dlp/releases/download/2026.03.17/yt-dlp",
            sha256Url = "https://github.com/yt-dlp/yt-dlp/releases/download/2026.03.17/SHA2-256SUMS"
        )

        val leadingZeroMatch = RemoteConfigManager.evaluateYtDlpUpdate(
            remote = remote,
            currentVersion = "stable@2026.3.17",
            lastInstalledTag = "2026.3.17",
            lastInstalledBinVersion = "2026.03.17"
        )
        assertTrue(leadingZeroMatch is UpdateCheckResult.UpToDate)

        // Even if the archive's internal version.py differs from the release tag, matching archive size prevents loop.
        val archiveFingerprintMatch = RemoteConfigManager.evaluateYtDlpUpdate(
            remote = remote,
            currentVersion = "2026.03.01",
            lastInstalledTag = "2026.03.17",
            lastInstalledBinVersion = "2026.03.17",
            installedArchiveMatches = true
        )
        assertTrue(archiveFingerprintMatch is UpdateCheckResult.UpToDate)

        // A cleared/missing archive re-enables the update prompt.
        val archiveMissing = RemoteConfigManager.evaluateYtDlpUpdate(
            remote = remote,
            currentVersion = "2026.03.01",
            lastInstalledTag = "2026.03.17",
            lastInstalledBinVersion = "2026.03.17",
            installedArchiveMatches = false
        )
        assertTrue(archiveMissing is UpdateCheckResult.UpdateAvailable)

        // A genuinely newer release always prompts even when previous archive fingerprint matches.
        val newerRelease = RemoteConfigManager.evaluateYtDlpUpdate(
            remote = remote.copy(latestVersion = "2026.04.01"),
            currentVersion = "2026.03.17",
            lastInstalledTag = "2026.03.17",
            lastInstalledBinVersion = "2026.03.17",
            installedArchiveMatches = true
        )
        assertTrue(newerRelease is UpdateCheckResult.UpdateAvailable)
    }

    @Test
    fun `extractCliVersion ignores warnings and returns clean version string`() {
        val noisy = """
            WARNING: Deprecated feature invoked
            [debug] Loading zipimport archive
            2026.03.17
        """.trimIndent()
        assertEquals(
            "2026.03.17",
            io.github.juniorsir.vido.engine.YtDlpManager.extractCliVersion(noisy)
        )
        assertEquals(
            "2026.03.17",
            io.github.juniorsir.vido.engine.YtDlpManager.extractCliVersion("stable@2026.03.17\n")
        )
        assertNull(io.github.juniorsir.vido.engine.YtDlpManager.extractCliVersion("   \n  "))
    }

    @Test
    fun `evaluateRemoteUpdate honors persisted installed tag and archive file size after restart`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val archive = java.io.File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(128) { 42 })
        }
        try {
            val diagnostics = EngineDiagnosticsManager()
            val ffmpeg = io.github.juniorsir.vido.engine.FFmpegManager(context, diagnostics)
            val js = io.github.juniorsir.vido.engine.JavaScriptRuntimeManager(context, diagnostics)
            val cookies = io.github.juniorsir.vido.engine.CookieStore(context)
            val manager = io.github.juniorsir.vido.engine.YtDlpManager(
                context = context,
                ffmpegManager = ffmpeg,
                jsRuntimeManager = js,
                cookieStore = cookies,
                diagnostics = diagnostics,
                okHttpClient = OkHttpClient()
            )

            manager.persistInstalledVersion(
                installedTag = "2026.12.12",
                binaryVersion = "2026.12.12",
                installedFileSize = archive.length()
            )

            val remote = RemoteYtDlpConfig(
                latestVersion = "2026.12.12",
                releasePageUrl = "https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.12",
                downloadUrl = "https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.12/yt-dlp",
                sha256Url = "https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.12/SHA2-256SUMS"
            )
            // Simulate cold restart where standby reports an older/mismatched version string.
            val result = manager.evaluateRemoteUpdate(remote = remote, knownBinaryVersion = "2025.11.12")
            assertTrue(result is UpdateCheckResult.UpToDate)

            // Deleting the archive simulates Clear Engine Cache — update should be offered again.
            archive.delete()
            val afterClear = manager.evaluateRemoteUpdate(remote = remote, knownBinaryVersion = "2025.11.12")
            assertTrue(afterClear is UpdateCheckResult.UpdateAvailable)
        } finally {
            archive.delete()
            context.getSharedPreferences(io.github.juniorsir.vido.engine.YtDlpManager.UPDATER_PREFS_NAME, Context.MODE_PRIVATE)
                .edit().clear().commit()
            context.getSharedPreferences(io.github.juniorsir.vido.engine.YtDlpManager.YOUTUBEDL_PREFS_NAME, Context.MODE_PRIVATE)
                .edit().clear().commit()
        }
    }

    @Test
    fun `poll interval clamping and URL validator enforce safe bounds`() {
        assertEquals(360L * 60_000L, RemoteConfigManager.resolvePollCooldownMs(null))
        assertNull(RemoteUrlValidator.safeHttpsUrl("http://example.com/file.apk"))
        assertNull(RemoteUrlValidator.safeExternalUrl("javascript:alert(1)"))
        assertEquals("https://github.com/juniorsir/vido", RemoteUrlValidator.safeExternalUrl("https://github.com/juniorsir/vido"))
        assertEquals(
            "universal.apk",
            RemoteConfigManager.selectBestApkAsset(
                listOf(
                    RemoteAppAsset("vido-x86_64.apk", "https://example.com/x86.apk"),
                    RemoteAppAsset("universal.apk", "https://example.com/uni.apk")
                ),
                listOf("arm64-v8a")
            )?.name
        )
    }

    @Test
    fun `sponsor resolvedKind handles explicit types, automatic inference, and insecure video fallback`() {
        val video = io.github.juniorsir.vido.core.model.RemoteSponsor(
            id = 1,
            name = "Vid",
            videoUrl = "https://example.com/ad.mp4"
        )
        assertEquals(
            io.github.juniorsir.vido.core.model.SponsorCardKind.VIDEO,
            video.resolvedKind()
        )

        val videoFallbackToBanner = io.github.juniorsir.vido.core.model.RemoteSponsor(
            id = 2,
            name = "VidBad",
            type = "video",
            videoUrl = "http://insecure.example/ad.mp4",
            bannerUrl = "https://example.com/poster.jpg"
        )
        assertEquals(
            io.github.juniorsir.vido.core.model.SponsorCardKind.BANNER,
            videoFallbackToBanner.resolvedKind()
        )

        val profileInferred = io.github.juniorsir.vido.core.model.RemoteSponsor(
            id = 3,
            name = "Creator",
            handle = "@creator"
        )
        assertEquals(
            io.github.juniorsir.vido.core.model.SponsorCardKind.PROFILE,
            profileInferred.resolvedKind()
        )

        val compact = io.github.juniorsir.vido.core.model.RemoteSponsor(
            id = 4,
            name = "Partner"
        )
        assertEquals(
            io.github.juniorsir.vido.core.model.SponsorCardKind.COMPACT,
            compact.resolvedKind()
        )
    }

    @Test
    fun `isAppUpdateRequired does not lock out users already on latestVersion when forceUpdate is true`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = RemoteConfigManager(OkHttpClient(), PreferencesDataStore(context), EngineDiagnosticsManager())
        val base = requireNotNull(manager.parseConfig(sampleJson))
        val forced = base.copy(app = base.app.copy(forceUpdate = true, latestVersion = "v1.3.0", minSupportedVersion = ""))

        assertTrue(RemoteConfigManager.isAppUpdateRequired(forced, "1.2.0"))
        assertFalse(RemoteConfigManager.isAppUpdateRequired(forced, "1.3.0"))
        assertFalse(RemoteConfigManager.isAppUpdateRequired(forced, "1.4.0"))
    }

    @Test
    fun `fetchConfig retries once cleanly when server returns 304 with missing cache`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferencesDataStore(context)
        prefs.updateRemoteConfigCache(rawJson = "", etag = "\"stale-etag\"", checkedAtMs = 1L)

        var callCount = 0
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                callCount++
                val req = chain.request()
                if (callCount == 1) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(304)
                        .message("Not Modified")
                        .body("".toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("ETag", "\"fresh-etag\"")
                        .body(sampleJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
            })
            .build()

        val manager = RemoteConfigManager(client, prefs, EngineDiagnosticsManager())
        val result = manager.fetchConfig(endpointUrl = "https://example.com/config", forceRefresh = false, nowMs = 200L)

        assertTrue(result is RemoteConfigFetchResult.Success)
        assertEquals(2, callCount)
        assertEquals("\"fresh-etag\"", prefs.preferencesFlow.first().remoteConfigEtag)
    }
}
