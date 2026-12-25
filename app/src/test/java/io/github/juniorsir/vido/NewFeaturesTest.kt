package io.github.juniorsir.vido

import io.github.juniorsir.vido.core.model.AppUpdateInstallState
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.model.SitePreset
import io.github.juniorsir.vido.core.util.HistoryStatsCalculator
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.engine.EngineDiagnosticsManager
import io.github.juniorsir.vido.engine.GitHubAppUpdateManager
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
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

class NewFeaturesTest {

    // --- 1. SHA-256 Checksum Verification ---

    @Test
    fun `parseAssetDigestSha256 and extractSha256FromChecksumText handle standard formats`() {
        val hashA = "a".repeat(64)
        val hashB = "b".repeat(64)

        assertEquals(hashA, GitHubAppUpdateManager.parseAssetDigestSha256("sha256:${hashA.uppercase()}"))
        assertNull(GitHubAppUpdateManager.parseAssetDigestSha256("md5:${hashA.take(32)}"))
        assertNull(GitHubAppUpdateManager.parseAssetDigestSha256("sha256:tooshort"))

        val checksumFile = """
            $hashB  vido-1.2.0-x86_64.apk
            $hashA *vido-1.2.0-arm64-v8a.apk
        """.trimIndent()
        assertEquals(
            hashA,
            GitHubAppUpdateManager.extractSha256FromChecksumText(checksumFile, "vido-1.2.0-arm64-v8a.apk")
        )
        assertEquals(
            hashB,
            GitHubAppUpdateManager.extractSha256FromChecksumText(hashB, "anything.apk")
        )
        assertEquals(
            hashA,
            GitHubAppUpdateManager.extractSha256FromChecksumText("Release notes\nSHA-256: $hashA", null)
        )
    }

    @Test
    fun `parseReleaseJson reads asset digest and checksum asset URL`() {
        val manager = GitHubAppUpdateManager(OkHttpClient(), EngineDiagnosticsManager())
        val expected = "1234567890abcdef".repeat(4)
        val payload = """
            {
              "tag_name": "v2.0.0",
              "name": "Vido 2.0",
              "draft": false,
              "html_url": "https://github.com/octocat/vido/releases/tag/v2.0.0",
              "assets": [
                {
                  "name": "vido-2.0.0-arm64-v8a.apk",
                  "size": 1024,
                  "digest": "sha256:$expected",
                  "browser_download_url": "https://github.com/octocat/vido/releases/download/v2.0.0/vido-2.0.0-arm64-v8a.apk"
                },
                {
                  "name": "SHA256SUMS.txt",
                  "size": 128,
                  "browser_download_url": "https://github.com/octocat/vido/releases/download/v2.0.0/SHA256SUMS.txt"
                }
              ]
            }
        """.trimIndent()

        val release = manager.parseReleaseJson("octocat/vido", payload, listOf("arm64-v8a")).getOrThrow()
        assertEquals(expected, release.expectedSha256)
        assertEquals("SHA256SUMS.txt", release.checksumAssetName)
        assertTrue(release.hasChecksumSource)
    }

    @Test
    fun `downloadAndVerifyApk accepts matching hash and deletes tampered apk`() = runTest {
        val apkBytes = "fake-apk-payload-bytes".toByteArray()
        val tempDir = Files.createTempDirectory("vido-upd-test").toFile()
        val helperFile = File(tempDir, "expected.bin").apply { writeBytes(apkBytes) }
        val validSha = GitHubAppUpdateManager.computeFileSha256(helperFile)
        helperFile.delete()

        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                val bodyBytes = when {
                    url.endsWith(".apk") -> apkBytes
                    url.endsWith("SHA256SUMS.txt") -> "$validSha  vido-2.0.0.apk\n".toByteArray()
                    else -> ByteArray(0)
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bodyBytes.toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }
            .build()

        val manager = GitHubAppUpdateManager(fakeClient, EngineDiagnosticsManager())

        // Valid verification via checksum file
        val validRelease = GitHubAppRelease(
            repoSlug = "octocat/vido",
            tagName = "v2.0.0",
            releaseTitle = "Vido 2.0",
            releaseNotes = "",
            releasePageUrl = "https://github.com/octocat/vido/releases/tag/v2.0.0",
            apkAssetName = "vido-2.0.0.apk",
            apkDownloadUrl = "https://github.com/octocat/vido/releases/download/v2.0.0/vido-2.0.0.apk",
            apkSizeBytes = apkBytes.size.toLong(),
            publishedAt = null,
            checksumAssetName = "SHA256SUMS.txt",
            checksumAssetUrl = "https://github.com/octocat/vido/releases/download/v2.0.0/SHA256SUMS.txt"
        )
        val okResult = manager.downloadAndVerifyApk(validRelease, tempDir) {}
        assertTrue(okResult is AppUpdateInstallState.Verified)
        val verified = okResult as AppUpdateInstallState.Verified
        assertEquals(validSha, verified.sha256Hex)
        assertTrue(File(verified.apkFilePath).exists())

        // Tampered hash must fail and delete the staged file
        val badRelease = validRelease.copy(expectedSha256 = "f".repeat(64))
        val badResult = manager.downloadAndVerifyApk(badRelease, tempDir) {}
        assertTrue(badResult is AppUpdateInstallState.VerificationFailed)
        assertTrue(tempDir.listFiles().orEmpty().isEmpty())

        tempDir.deleteRecursively()
    }

    // --- 2. Per-Site Download Presets ---

    @Test
    fun `site preset normalizes domains matches subdomains by specificity and round trips json`() {
        assertEquals("youtube.com", SitePreset.normalizeDomain("https://www.youtube.com/watch?v=123"))
        assertEquals("soundcloud.com", SitePreset.normalizeDomain("SOUNDCLOUD.COM/artist/track"))
        assertNull(SitePreset.normalizeDomain("not a domain"))
        assertNull(SitePreset.normalizeDomain(""))

        val presets = listOf(
            SitePreset(domain = "youtube.com", audioOnly = false, maxHeight = 1080, container = "mp4"),
            SitePreset(domain = "music.youtube.com", audioOnly = true, maxHeight = null, container = "m4a"),
            SitePreset(domain = "soundcloud.com", audioOnly = true, maxHeight = null, container = "mp3")
        )

        val ytMatch = SitePreset.matchForUrl(presets, "https://m.youtube.com/watch?v=abc")
        assertNotNull(ytMatch)
        assertEquals("youtube.com", ytMatch?.domain)
        assertEquals("Video · 1080p · MP4", ytMatch?.summaryLabel())

        val ytMusicMatch = SitePreset.matchForUrl(presets, "https://music.youtube.com/watch?v=xyz")
        assertEquals("music.youtube.com", ytMusicMatch?.domain)
        assertEquals("Audio · M4A", ytMusicMatch?.summaryLabel())

        assertNull(SitePreset.matchForUrl(presets, "https://vimeo.com/123456"))

        val serialized = SitePreset.serializeList(presets)
        val parsed = SitePreset.parseList(serialized)
        assertEquals(3, parsed.size)
        assertEquals(listOf("music.youtube.com", "soundcloud.com", "youtube.com"), parsed.map { it.domain })
    }

    // --- 3. Download Speed & History Stats ---

    @Test
    fun `history stats calculator aggregates counts storage live speed and top formats`() {
        val history = listOf(
            task("1", "mp4", MediaKind.VIDEO_ONLY, finalBytes = 500L),
            task("2", "mp4", MediaKind.VIDEO_ONLY, finalBytes = 1500L),
            task("3", "m4a", MediaKind.AUDIO_ONLY, finalBytes = 300L),
            task("4", "mkv", MediaKind.VIDEO_ONLY, finalBytes = null, totalBytes = 700L)
        )
        val queue = listOf(
            task("a", "mp4", MediaKind.VIDEO_ONLY, status = DownloadStatus.DOWNLOADING, speed = 2_000_000L),
            task("b", "m4a", MediaKind.AUDIO_ONLY, status = DownloadStatus.DOWNLOADING, speed = 500_000L),
            task("c", "mp4", MediaKind.VIDEO_ONLY, status = DownloadStatus.PAUSED, speed = 9_000_000L)
        )

        val stats = HistoryStatsCalculator.compute(history, queue, runtimeCacheBytes = 4096L)
        assertEquals(4, stats.totalSavedFiles)
        assertEquals(3000L, stats.totalStorageBytes)
        assertEquals(750L, stats.averageFileBytes)
        assertEquals(3, stats.videoCount)
        assertEquals(1, stats.audioCount)
        assertEquals(2_500_000L, stats.liveSpeedBytesPerSec)
        assertEquals(2_000_000L, stats.peakActiveSpeedBytesPerSec)
        assertEquals(2, stats.activeDownloadingCount)
        assertEquals(4096L, stats.runtimeCacheBytes)
        assertEquals("MP4", stats.topFormats.first().label)
        assertEquals(2, stats.topFormats.first().count)
    }

    private fun task(
        id: String,
        ext: String,
        kind: MediaKind,
        status: DownloadStatus = DownloadStatus.COMPLETED,
        finalBytes: Long? = null,
        totalBytes: Long? = null,
        speed: Long = 0L
    ) = DownloadTaskEntity(
        id = id,
        sourceUrl = "https://example.org/$id",
        title = "Item $id",
        uploader = null,
        thumbnailUrl = null,
        durationSeconds = 60L,
        mediaKind = kind,
        videoFormatId = "137",
        audioFormatId = "251",
        formatSelector = "best",
        outputContainer = ext,
        outputFileName = "$id.$ext",
        qualityLabel = "1080p",
        codecSummary = "avc1",
        downloadSubtitles = false,
        subtitleLang = null,
        embedMetadata = true,
        embedThumbnail = false,
        preferStreamCopy = true,
        status = status,
        finalSizeBytes = finalBytes,
        totalBytes = totalBytes,
        speedBytesPerSec = speed
    )
}
