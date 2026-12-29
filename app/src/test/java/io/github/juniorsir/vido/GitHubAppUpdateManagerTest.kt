package io.github.juniorsir.vido

import io.github.juniorsir.vido.engine.EngineDiagnosticsManager
import io.github.juniorsir.vido.engine.GitHubAppUpdateManager
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubAppUpdateManagerTest {

    @Test
    fun `normalizeRepoSlug accepts owner-repo and GitHub URLs and rejects invalid inputs`() {
        assertEquals("octocat/vido", GitHubAppUpdateManager.normalizeRepoSlug("octocat/vido"))
        assertEquals("octocat/vido", GitHubAppUpdateManager.normalizeRepoSlug("https://github.com/octocat/vido"))
        assertEquals("octocat/vido", GitHubAppUpdateManager.normalizeRepoSlug("https://github.com/octocat/vido/releases/latest"))
        assertEquals("octocat/vido", GitHubAppUpdateManager.normalizeRepoSlug("github.com/octocat/vido.git"))

        assertNull(GitHubAppUpdateManager.normalizeRepoSlug(""))
        assertNull(GitHubAppUpdateManager.normalizeRepoSlug("octocat"))
        assertNull(GitHubAppUpdateManager.normalizeRepoSlug("https://example.com/octocat/vido"))
    }

    @Test
    fun `isNewerAppVersion accurately compares semantic versions`() {
        assertTrue(GitHubAppUpdateManager.isNewerAppVersion("v1.0.1", "1.0.0"))
        assertTrue(GitHubAppUpdateManager.isNewerAppVersion("1.2.0", "1.0.0"))
        assertTrue(GitHubAppUpdateManager.isNewerAppVersion("2.0.0", "1.9.9"))
        assertTrue(GitHubAppUpdateManager.isNewerAppVersion("v1.1.0", "1.1.0-beta.1"))

        assertFalse(GitHubAppUpdateManager.isNewerAppVersion("v1.0.0", "1.0.0"))
        assertFalse(GitHubAppUpdateManager.isNewerAppVersion("0.9.9", "1.0.0"))
        assertFalse(GitHubAppUpdateManager.isNewerAppVersion("1.1.0-rc.1", "1.1.0"))
        assertFalse(GitHubAppUpdateManager.isNewerAppVersion("invalid", "1.0.0"))
    }

    @Test
    fun `parseReleaseJson picks matching ABI apk asset cleanly`() {
        val manager = GitHubAppUpdateManager(
            okHttpClient = OkHttpClient(),
            diagnostics = EngineDiagnosticsManager()
        )
        val payload = """
            {
              "tag_name": "v1.2.0",
              "name": "Vido 1.2.0",
              "draft": false,
              "html_url": "https://github.com/octocat/vido/releases/tag/v1.2.0",
              "published_at": "2026-12-25T10:00:00Z",
              "body": "Faster link extraction and UI polish.",
              "assets": [
                {
                  "name": "vido-1.2.0-x86_64.apk",
                  "size": 52428800,
                  "browser_download_url": "https://github.com/octocat/vido/releases/download/v1.2.0/vido-1.2.0-x86_64.apk"
                },
                {
                  "name": "vido-1.2.0-arm64-v8a.apk",
                  "size": 48123456,
                  "browser_download_url": "https://github.com/octocat/vido/releases/download/v1.2.0/vido-1.2.0-arm64-v8a.apk"
                },
                {
                  "name": "checksums.txt",
                  "size": 512,
                  "browser_download_url": "https://github.com/octocat/vido/releases/download/v1.2.0/checksums.txt"
                }
              ]
            }
        """.trimIndent()

        val parsed = manager.parseReleaseJson(
            repoSlug = "octocat/vido",
            body = payload,
            supportedAbis = listOf("arm64-v8a", "x86_64")
        ).getOrThrow()

        assertEquals("v1.2.0", parsed.tagName)
        assertEquals("Vido 1.2.0", parsed.releaseTitle)
        assertEquals("Faster link extraction and UI polish.", parsed.releaseNotes)
        assertEquals("vido-1.2.0-arm64-v8a.apk", parsed.apkAssetName)
        assertEquals(48123456L, parsed.apkSizeBytes)
        assertEquals(
            "https://github.com/octocat/vido/releases/download/v1.2.0/vido-1.2.0-arm64-v8a.apk",
            parsed.installActionUrl
        )
    }

    @Test
    fun `extractSha256FromChecksumText matches exact filename and avoids prefix collisions`() {
        val wrongHash = "1111111111111111111111111111111111111111111111111111111111111111"
        val rightHash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        val ytdlpSums = """
            $wrongHash  yt-dlp_linux
            $wrongHash  yt-dlp.exe
            $rightHash *./yt-dlp
        """.trimIndent()
        assertEquals(rightHash, GitHubAppUpdateManager.extractSha256FromChecksumText(ytdlpSums, "yt-dlp"))

        val apkSums = """
            $wrongHash  vido.apk.idsig
            $rightHash	vido.apk
        """.trimIndent()
        assertEquals(rightHash, GitHubAppUpdateManager.extractSha256FromChecksumText(apkSums, "vido.apk"))

        val onlyWrong = "$wrongHash  yt-dlp_linux"
        assertNull(GitHubAppUpdateManager.extractSha256FromChecksumText(onlyWrong, "yt-dlp"))

        assertEquals(rightHash, GitHubAppUpdateManager.extractSha256FromChecksumText(rightHash, "vido.apk"))
        assertEquals(rightHash, GitHubAppUpdateManager.extractSha256FromChecksumText("sha256:$rightHash", "vido.apk"))
        assertEquals(rightHash, GitHubAppUpdateManager.extractSha256FromChecksumText(onlyWrong.replace(wrongHash, rightHash), null))
    }
}
