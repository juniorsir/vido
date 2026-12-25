package io.github.juniorsir.vido.engine

import android.content.Context
import android.webkit.CookieManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class CookieStoreStatus(
    val hasCookies: Boolean = false,
    val cookieCount: Int = 0
)

@Singleton
class CookieStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val cookieDir: File
        get() = File(context.noBackupFilesDir, "cookies")

    private val cookieFile: File
        get() = File(cookieDir, "cookies.txt")

    private data class CachedCookieStatus(
        val length: Long,
        val lastModified: Long,
        val status: CookieStoreStatus
    )

    @Volatile private var cachedStatus: CachedCookieStatus? = null

    fun getStatus(): CookieStoreStatus {
        val file = cookieFile
        if (!file.exists() || !file.isFile) {
            cachedStatus = null
            return CookieStoreStatus()
        }
        val len = file.length()
        val mtime = file.lastModified()
        cachedStatus?.let { cached ->
            if (cached.length == len && cached.lastModified == mtime) {
                return cached.status
            }
        }
        val count = runCatching { countCookieLines(file.readText()) }.getOrDefault(0)
        val status = CookieStoreStatus(hasCookies = count > 0, cookieCount = count)
        cachedStatus = CachedCookieStatus(len, mtime, status)
        return status
    }

    fun getValidCookieFile(): File? {
        val file = cookieFile
        if (!file.exists() || !file.isFile || file.length() == 0L) {
            cachedStatus = null
            return null
        }
        return file.takeIf { getStatus().hasCookies }
    }

    suspend fun importNetscapeText(raw: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = normalizeAndValidateNetscapeCookies(raw)
                ?: throw IllegalArgumentException(
                    "Invalid cookies.txt format. Export cookies in Netscape format from YouTube."
                )
            writeCookieFile(normalized.first)
            normalized.second
        }
    }

    suspend fun saveFromWebView(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.flush()

            val lines = LinkedHashMap<String, String>()
            val expiry = (System.currentTimeMillis() / 1000L) + 60L * 60L * 24L * 365L

            WEBVIEW_COOKIE_URLS.forEach { targetUrl ->
                val rawHeader = cm.getCookie(targetUrl).orEmpty()
                if (rawHeader.isBlank()) return@forEach
                val host = runCatching { URI(targetUrl).host.orEmpty() }.getOrDefault("")
                if (host.isBlank()) return@forEach
                val domain = host.toCookieDomain()
                val includeSubdomains = domain.startsWith(".")

                rawHeader.split(";").forEach { pair ->
                    val idx = pair.indexOf('=')
                    if (idx <= 0) return@forEach
                    val name = pair.substring(0, idx).trim()
                    val value = pair.substring(idx + 1).trim()
                    if (name.isEmpty()) return@forEach
                    val key = "$domain|$name"
                    lines[key] = listOf(
                        domain,
                        if (includeSubdomains) "TRUE" else "FALSE",
                        "/",
                        "TRUE",
                        expiry.toString(),
                        name,
                        value
                    ).joinToString("\t")
                }
            }

            if (lines.isEmpty()) {
                throw IllegalStateException("No YouTube cookies found yet. Finish signing in, then tap Save & Done.")
            }

            val hasSessionAuth = lines.keys.any { key ->
                val name = key.substringAfter('|')
                name in SESSION_COOKIE_NAMES
            }
            if (!hasSessionAuth) {
                throw IllegalStateException(
                    "YouTube sign-in is incomplete. Sign into your account first, then tap Save & Done."
                )
            }

            val content = buildString {
                appendLine("# Netscape HTTP Cookie File")
                appendLine("# Generated locally by Vido")
                lines.values.forEach { appendLine(it) }
            }
            writeCookieFile(content)
            lines.size
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        cachedStatus = null
        runCatching {
            if (cookieFile.exists()) cookieFile.delete()
        }
        runCatching {
            val staleTmp = File(cookieDir, "cookies.txt.tmp")
            if (staleTmp.exists()) staleTmp.delete()
        }
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
    }

    private fun writeCookieFile(content: String) {
        if (!cookieDir.exists()) cookieDir.mkdirs()
        val staged = File(cookieDir, "cookies.txt.tmp")
        try {
            staged.writeText(content, Charsets.UTF_8)
            staged.setReadable(true, true)
            staged.setWritable(true, true)
            if (!staged.renameTo(cookieFile)) {
                staged.copyTo(cookieFile, overwrite = true)
                staged.delete()
            }
            cookieFile.setReadable(true, true)
            cookieFile.setWritable(true, true)
            cachedStatus = null
        } catch (e: Exception) {
            runCatching { if (staged.exists()) staged.delete() }
            throw e
        }
    }

    companion object {
        private val WEBVIEW_COOKIE_URLS = listOf(
            "https://www.youtube.com/",
            "https://m.youtube.com/",
            "https://music.youtube.com/",
            "https://youtube.com/",
            "https://accounts.google.com/",
            "https://google.com/"
        )

        private val SESSION_COOKIE_NAMES = setOf(
            "SAPISID",
            "__Secure-1PAPISID",
            "__Secure-3PAPISID",
            "SID",
            "__Secure-1PSID",
            "__Secure-3PSID",
            "LOGIN_INFO"
        )

        private fun String.toCookieDomain(): String {
            val lower = lowercase(Locale.ROOT)
            return when {
                lower.endsWith("youtube.com") -> ".youtube.com"
                lower.endsWith("google.com") -> ".google.com"
                else -> lower
            }
        }

        internal fun countCookieLines(raw: String): Int {
            return raw.lineSequence()
                .map { it.trim() }
                .count { line ->
                    line.isNotEmpty() &&
                        (!line.startsWith("#") || line.startsWith("#HttpOnly_")) &&
                        line.split('\t').size >= 7
                }
        }

        internal fun normalizeAndValidateNetscapeCookies(raw: String): Pair<String, Int>? {
            val cleaned = raw.removePrefix("\uFEFF")
                .replace("\r\n", "\n")
                .replace("\r", "\n")
            val validLines = cleaned.lineSequence()
                .map { it.trimEnd() }
                .filter { line ->
                    val trimmed = line.trim()
                    if (trimmed.isEmpty()) return@filter false
                    val parseLine = trimmed.removePrefix("#HttpOnly_")
                    if (parseLine.startsWith("#")) return@filter false
                    val cols = parseLine.split('\t')
                    cols.size >= 7 && cols[0].isNotBlank() && cols[5].isNotBlank()
                }
                .toList()

            if (validLines.isEmpty()) return null

            val normalized = buildString {
                appendLine("# Netscape HTTP Cookie File")
                validLines.forEach { appendLine(it) }
            }
            return normalized to validLines.size
        }
    }
}
