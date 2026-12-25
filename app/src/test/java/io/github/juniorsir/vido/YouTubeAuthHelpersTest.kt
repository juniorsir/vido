package io.github.juniorsir.vido

import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.engine.CookieStore
import io.github.juniorsir.vido.engine.JavaScriptRuntimeManager
import io.github.juniorsir.vido.engine.YtDlpManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeAuthHelpersTest {

    @Test
    fun `detects youtube urls accurately`() {
        assertTrue(YtDlpManager.isYouTubeUrl("https://youtu.be/9xEhdxxGB1k"))
        assertTrue(YtDlpManager.isYouTubeUrl("https://www.youtube.com/watch?v=9xEhdxxGB1k"))
        assertTrue(YtDlpManager.isYouTubeUrl("https://m.youtube.com/shorts/abc123"))
        assertTrue(YtDlpManager.isYouTubeUrl("https://music.youtube.com/watch?v=abc123"))
        assertFalse(YtDlpManager.isYouTubeUrl("https://www.instagram.com/reel/abc123/"))
        assertFalse(YtDlpManager.isYouTubeUrl("https://notyoutube.com/watch?v=123"))
        assertFalse(YtDlpManager.isYouTubeUrl("invalid"))
    }

    @Test
    fun `detects youtube bot check error with curly or straight apostrophes`() {
        val curlyError =
            "ERROR: [youtube] 9xEhdxxGB1k: Sign in to confirm you\u2019re not a bot. Use --cookies-from-browser"
        val straightError =
            "ERROR: [youtube] abc: Sign in to confirm you're not a bot."
        assertTrue(YtDlpManager.isYouTubeBotCheckError(curlyError))
        assertTrue(YtDlpManager.isYouTubeBotCheckError(straightError))
        assertFalse(YtDlpManager.isYouTubeBotCheckError("HTTP Error 404: Not Found"))
        assertFalse(YtDlpManager.isYouTubeBotCheckError(null))
        assertEquals(
            "YouTube requires additional verification before we can retrieve this video's formats.",
            YtDlpManager.friendlyBotCheckMessage(hasCookies = false)
        )
        val downloadMsg = YtDlpManager.friendlyBotCheckMessage(hasCookies = false, isDownload = true)
        assertEquals(
            "YouTube requires additional verification before this video can be downloaded.",
            downloadMsg
        )
        assertTrue(YtDlpManager.isYouTubeBotCheckError(downloadMsg))
    }

    @Test
    fun `distinguishes transient network errors from verification and 404 errors`() {
        assertTrue(YtDlpManager.isTransientNetworkError("ERROR: read operation timed out"))
        assertTrue(YtDlpManager.isTransientNetworkError("HTTP Error 503: Service Unavailable"))
        assertTrue(YtDlpManager.isTransientNetworkError("Connection reset by peer"))
        assertFalse(YtDlpManager.isTransientNetworkError("Sign in to confirm you're not a bot"))
        assertFalse(YtDlpManager.isTransientNetworkError("HTTP Error 404: Not Found"))
    }

    @Test
    fun `extracts primary ERROR line from verbose stderr output`() {
        val stderr = """
            [debug] Command-line config: ['--verbose', '--dump-single-json']
            [debug] yt-dlp version stable@2025.11.12
            [debug] Python 3.12.10 (CPython aarch64)
            ERROR: [youtube] 9xEhdxxGB1k: Sign in to confirm you're not a bot.
        """.trimIndent()
        assertEquals(
            "ERROR: [youtube] 9xEhdxxGB1k: Sign in to confirm you're not a bot.",
            YtDlpManager.extractPrimaryErrorLine(stderr)
        )
    }

    @Test
    fun `parses yt-dlp-ejs version string`() {
        val versionPy = "__version__ = version = '0.3.1'"
        assertEquals("0.3.1", JavaScriptRuntimeManager.parseEjsVersion(versionPy))
        assertNull(JavaScriptRuntimeManager.parseEjsVersion("# no version"))
    }

    @Test
    fun `redacts cookies session tokens bearer headers and po_token in diagnostic logs`() {
        val line = "Set-Cookie: SAPISID=SUPERSECRET123; __Secure-3PSID=TOPSECRET456; Bearer MYTOKEN789 po_token=POSECRET000"
        val redacted = MediaUtils.redactLogLine(line)
        assertFalse(redacted.contains("SUPERSECRET123"))
        assertFalse(redacted.contains("TOPSECRET456"))
        assertFalse(redacted.contains("MYTOKEN789"))
        assertFalse(redacted.contains("POSECRET000"))
        assertTrue(redacted.contains("<redacted>"))
    }

    @Test
    fun `validates and normalizes netscape cookies text`() {
        val valid = "\uFEFF# Netscape HTTP Cookie File\r\n" +
            ".youtube.com\tTRUE\t/\tTRUE\t1999999999\tSAPISID\tabc123\r\n" +
            "#HttpOnly_.youtube.com\tTRUE\t/\tTRUE\t1999999999\tSID\txyz789\r\n"

        val result = CookieStore.normalizeAndValidateNetscapeCookies(valid)
        assertNotNull(result)
        assertEquals(2, result!!.second)
        assertTrue(result.first.startsWith("# Netscape HTTP Cookie File"))
        assertEquals(2, CookieStore.countCookieLines(result.first))

        assertNull(CookieStore.normalizeAndValidateNetscapeCookies("just random text"))
        assertNull(CookieStore.normalizeAndValidateNetscapeCookies("# only comments\n"))
    }
}
