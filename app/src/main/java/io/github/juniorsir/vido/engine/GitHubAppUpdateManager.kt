package io.github.juniorsir.vido.engine

import android.os.Build
import io.github.juniorsir.vido.BuildConfig
import io.github.juniorsir.vido.core.model.AppReleaseState
import io.github.juniorsir.vido.core.model.AppUpdateInstallState
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GitHubAppUpdateManager @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val diagnostics: EngineDiagnosticsManager
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchLatestRelease(
        repoInput: String,
        currentVersion: String = BuildConfig.VERSION_NAME,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList()
    ): AppReleaseState = withContext(Dispatchers.IO) {
        val trimmed = repoInput.trim()
        if (trimmed.isEmpty()) {
            return@withContext AppReleaseState.NotConfigured
        }
        val slug = normalizeRepoSlug(trimmed)
            ?: return@withContext AppReleaseState.Failed("Enter a valid GitHub repository (owner/repo).")

        return@withContext try {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$slug/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Vido-Android/${BuildConfig.VERSION_NAME}")
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val reason = when (resp.code) {
                        404 -> "No published GitHub release found for $slug."
                        403, 429 -> "GitHub API rate limit reached. Try again later."
                        else -> "GitHub Releases returned HTTP ${resp.code}."
                    }
                    return@withContext AppReleaseState.Failed(reason)
                }

                val body = resp.body?.string().orEmpty()
                parseReleaseJson(slug, body, supportedAbis).fold(
                    onSuccess = { release ->
                        val isNewer = isNewerAppVersion(release.tagName, currentVersion)
                        diagnostics.log(
                            "AppUpdater",
                            "INFO",
                            "Checked GitHub release for $slug: latest=${release.tagName}, current=$currentVersion, newer=$isNewer, hasSha256=${release.hasChecksumSource}"
                        )
                        if (isNewer) {
                            AppReleaseState.UpdateAvailable(currentVersion = currentVersion, release = release)
                        } else {
                            AppReleaseState.UpToDate(currentVersion = currentVersion, latestTag = release.tagName)
                        }
                    },
                    onFailure = { err ->
                        AppReleaseState.Failed(err.message ?: "Unable to parse GitHub release metadata.")
                    }
                )
            }
        } catch (e: Exception) {
            diagnostics.log("AppUpdater", "WARN", "Release check failed: ${e.message}")
            AppReleaseState.Failed(e.message ?: "Unable to reach GitHub Releases.")
        }
    }

    suspend fun downloadAndVerifyApk(
        release: GitHubAppRelease,
        targetDir: File,
        onState: (AppUpdateInstallState) -> Unit
    ): AppUpdateInstallState = withContext(Dispatchers.IO) {
        val apkUrl = release.apkDownloadUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: return@withContext AppUpdateInstallState.Failed("No direct APK asset found for this release.")
        if (!targetDir.exists()) targetDir.mkdirs()

        // Remove older cached APKs before downloading the new release
        targetDir.listFiles()?.forEach { old ->
            if (old.isFile) runCatching { old.delete() }
        }

        val safeName = (release.apkAssetName ?: "vido-${release.tagName}.apk")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
        val tempFile = File(targetDir, "$safeName.part")
        val finalFile = File(targetDir, safeName)

        try {
            // Resolve expected SHA-256 first so we can abort early if none is published
            var expectedHex = release.expectedSha256?.let { normalizeSha256Hex(it) }
            var sourceLabel = if (expectedHex != null) "release metadata" else ""

            if (expectedHex == null && !release.checksumAssetUrl.isNullOrBlank()) {
                val checksumText = fetchText(release.checksumAssetUrl)
                if (!checksumText.isNullOrBlank()) {
                    expectedHex = extractSha256FromChecksumText(checksumText, release.apkAssetName)
                    if (expectedHex != null) {
                        sourceLabel = release.checksumAssetName ?: "checksum file"
                    }
                }
            }

            if (expectedHex == null) {
                return@withContext AppUpdateInstallState.VerificationFailed(
                    reason = "No SHA-256 checksum was published for ${release.apkAssetName ?: "this APK"}. Open the GitHub release page to verify manually."
                )
            }

            onState(AppUpdateInstallState.Downloading(0, 0L, release.apkSizeBytes))

            val req = Request.Builder()
                .url(apkUrl)
                .header("User-Agent", "Vido-Android/${BuildConfig.VERSION_NAME}")
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext AppUpdateInstallState.Failed("APK download failed (HTTP ${resp.code}).")
                }
                val body = resp.body
                    ?: return@withContext AppUpdateInstallState.Failed("APK download returned an empty response.")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes

                body.byteStream().use { input ->
                    tempFile.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = 0L
                        var lastReportedPct = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val pct = if (totalBytes != null && totalBytes > 0L) {
                                ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onState(AppUpdateInstallState.Downloading(pct, downloaded, totalBytes))
                            }
                        }
                    }
                }
            }

            onState(AppUpdateInstallState.Verifying)
            val (matches, actualHex) = verifyFileSha256(tempFile, expectedHex)
            if (!matches) {
                runCatching { tempFile.delete() }
                diagnostics.log(
                    "AppUpdater",
                    "ERROR",
                    "SHA-256 mismatch for $safeName: expected=${expectedHex.take(12)}… actual=${actualHex.take(12)}…"
                )
                return@withContext AppUpdateInstallState.VerificationFailed(
                    reason = "Checksum mismatch! The downloaded APK was deleted for your safety.",
                    expectedSha256 = expectedHex,
                    actualSha256 = actualHex
                )
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            diagnostics.log(
                "AppUpdater",
                "INFO",
                "Verified APK $safeName (SHA-256 ${actualHex.take(12)}…) via $sourceLabel"
            )
            AppUpdateInstallState.Verified(
                apkFilePath = finalFile.absolutePath,
                sha256Hex = actualHex,
                verifiedSource = sourceLabel
            )
        } catch (e: Exception) {
            runCatching { if (tempFile.exists()) tempFile.delete() }
            diagnostics.log("AppUpdater", "WARN", "APK download/verify failed: ${e.message}")
            AppUpdateInstallState.Failed(e.message ?: "Failed to download and verify update APK.")
        }
    }

    private fun fetchText(url: String): String? {
        if (!url.startsWith("https://", ignoreCase = true)) return null
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Vido-Android/${BuildConfig.VERSION_NAME}")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()?.take(256 * 1024)
            }
        }.getOrNull()
    }

    internal fun parseReleaseJson(
        repoSlug: String,
        body: String,
        supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList()
    ): Result<GitHubAppRelease> = runCatching {
        val root = json.parseToJsonElement(body).jsonObject
        val isDraft = root["draft"]?.jsonPrimitive?.booleanOrNull == true
        if (isDraft) {
            error("Latest release on GitHub is still a draft.")
        }

        val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: error("Release metadata is missing tag_name.")
        val releaseTitle = root["name"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: tagName
        val releaseNotes = root["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.startsWith("https://github.com/", ignoreCase = true) }
            ?: "https://github.com/$repoSlug/releases/tag/$tagName"
        val publishedAt = root["published_at"]?.jsonPrimitive?.contentOrNull?.trim()

        val assets = (root["assets"] as? JsonArray)
            ?.mapNotNull { it as? JsonObject }
            .orEmpty()

        val apkAssets = assets.mapNotNull { asset ->
            val name = asset["name"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
            val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
            if (!name.endsWith(".apk", ignoreCase = true)) return@mapNotNull null
            if (!url.startsWith("https://", ignoreCase = true)) return@mapNotNull null
            val size = asset["size"]?.jsonPrimitive?.longOrNull
            val digestSha256 = parseAssetDigestSha256(asset["digest"]?.jsonPrimitive?.contentOrNull)
            ApkCandidate(name = name, downloadUrl = url, sizeBytes = size, digestSha256 = digestSha256)
        }

        val preferredApk = selectBestApkAsset(apkAssets, supportedAbis)
        val checksumAsset = selectChecksumAsset(assets, preferredApk?.name)
        val notesSha256 = if (preferredApk?.digestSha256 == null) {
            extractSha256FromChecksumText(releaseNotes, preferredApk?.name)
        } else {
            null
        }

        GitHubAppRelease(
            repoSlug = repoSlug,
            tagName = tagName,
            releaseTitle = releaseTitle,
            releaseNotes = releaseNotes,
            releasePageUrl = htmlUrl,
            apkAssetName = preferredApk?.name,
            apkDownloadUrl = preferredApk?.downloadUrl,
            apkSizeBytes = preferredApk?.sizeBytes,
            publishedAt = publishedAt,
            expectedSha256 = preferredApk?.digestSha256 ?: notesSha256,
            checksumAssetName = checksumAsset?.first,
            checksumAssetUrl = checksumAsset?.second
        )
    }

    private data class ApkCandidate(
        val name: String,
        val downloadUrl: String,
        val sizeBytes: Long?,
        val digestSha256: String?
    )

    private fun selectBestApkAsset(
        candidates: List<ApkCandidate>,
        supportedAbis: List<String>
    ): ApkCandidate? {
        if (candidates.isEmpty()) return null
        val normalizedAbis = supportedAbis.map { it.lowercase(Locale.ROOT) }
        val knownArchTokens = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

        for (abi in normalizedAbis) {
            val match = candidates.firstOrNull { it.name.lowercase(Locale.ROOT).contains(abi) }
            if (match != null) return match
        }

        val universal = candidates.firstOrNull { candidate ->
            val lower = candidate.name.lowercase(Locale.ROOT)
            lower.contains("universal") || knownArchTokens.none { lower.contains(it) }
        }
        return universal ?: candidates.first()
    }

    private fun selectChecksumAsset(
        assets: List<JsonObject>,
        apkAssetName: String?
    ): Pair<String, String>? {
        val candidates = assets.mapNotNull { asset ->
            val name = asset["name"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
            val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
            if (!url.startsWith("https://", ignoreCase = true)) return@mapNotNull null
            val lower = name.lowercase(Locale.ROOT)
            val isChecksum = lower.endsWith(".sha256") ||
                lower.endsWith(".sha256sum") ||
                lower.contains("checksum") ||
                lower.contains("sha256sums") ||
                lower.contains("sha256")
            if (!isChecksum) return@mapNotNull null
            name to url
        }
        if (candidates.isEmpty()) return null

        if (!apkAssetName.isNullOrBlank()) {
            val exactSidecar = candidates.firstOrNull { (name, _) ->
                name.equals("$apkAssetName.sha256", ignoreCase = true) ||
                    name.equals("$apkAssetName.sha256sum", ignoreCase = true)
            }
            if (exactSidecar != null) return exactSidecar
        }
        return candidates.firstOrNull { (name, _) ->
            name.contains("sha256", ignoreCase = true) || name.contains("checksum", ignoreCase = true)
        } ?: candidates.first()
    }

    companion object {
        private val slugSegmentRegex = Regex("^[A-Za-z0-9._-]+$")
        private val sha256HexRegex = Regex("^[a-fA-F0-9]{64}$")
        private val sha256TokenRegex = Regex("""\b([a-fA-F0-9]{64})\b""")

        fun normalizeSha256Hex(raw: String): String? {
            val cleaned = raw.trim().removePrefix("sha256:").removePrefix("SHA256:").trim()
            return cleaned.lowercase(Locale.ROOT).takeIf { sha256HexRegex.matches(it) }
        }

        fun parseAssetDigestSha256(digest: String?): String? {
            if (digest.isNullOrBlank()) return null
            val trimmed = digest.trim()
            if (!trimmed.startsWith("sha256:", ignoreCase = true)) return null
            return normalizeSha256Hex(trimmed)
        }

        fun extractSha256FromChecksumText(text: String, apkAssetName: String?): String? {
            if (text.isBlank()) return null
            val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            val targetName = apkAssetName?.trim()?.lowercase(Locale.ROOT)

            // 1. Exact filename match in sha256sum format: "<hash>  <filename>", "<hash> *<filename>", or "<hash>\t<filename>"
            if (!targetName.isNullOrEmpty()) {
                for (line in lines) {
                    val hashMatch = sha256TokenRegex.find(line) ?: continue
                    val hash = hashMatch.groupValues.getOrNull(1) ?: continue
                    val remainder = line.substring(hashMatch.range.last + 1)
                        .trim()
                        .removePrefix("*")
                        .trim()
                        .removePrefix("./")
                        .substringAfterLast('/')
                        .lowercase(Locale.ROOT)
                    if (remainder == targetName) {
                        return hash.lowercase(Locale.ROOT)
                    }
                }
            }

            // 2. Single bare hash line (e.g., sidecar file "vido.apk.sha256"), or single hash when no target filename is specified
            if (lines.size == 1) {
                val singleLine = lines.first()
                normalizeSha256Hex(singleLine)?.let { return it }
                if (targetName.isNullOrEmpty()) {
                    normalizeSha256Hex(singleLine.substringBefore(' ').substringBefore('\t'))?.let { return it }
                }
            }

            // 3. Explicit "SHA-256: <hash>" / "SHA256 <hash>" label in release notes (only when single match)
            val labeled = lines.mapNotNull { line ->
                if (line.contains("sha-256", ignoreCase = true) || line.contains("sha256", ignoreCase = true)) {
                    sha256TokenRegex.find(line)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)
                } else {
                    null
                }
            }.distinct()
            if (labeled.size == 1) return labeled.first()

            return null
        }

        fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            file.inputStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun verifyFileSha256(file: File, expectedHex: String): Pair<Boolean, String> {
            val normalizedExpected = normalizeSha256Hex(expectedHex)
                ?: return false to ""
            val actualHex = computeFileSha256(file)
            val matches = MessageDigest.isEqual(
                normalizedExpected.toByteArray(Charsets.US_ASCII),
                actualHex.toByteArray(Charsets.US_ASCII)
            )
            return matches to actualHex
        }

        fun normalizeRepoSlug(raw: String): String? {
            val trimmed = raw.trim().removeSuffix("/")
            if (trimmed.isEmpty()) return null

            val candidatePath = if (trimmed.contains("://") || trimmed.startsWith("github.com/", ignoreCase = true)) {
                val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
                val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
                val host = uri.host?.lowercase(Locale.ROOT) ?: return null
                if (host != "github.com" && host != "www.github.com") return null
                uri.path?.trim('/') ?: return null
            } else {
                trimmed.trim('/')
            }

            val parts = candidatePath.split('/').filter { it.isNotBlank() }
            if (parts.size < 2) return null
            val owner = parts[0]
            val repo = parts[1].removeSuffix(".git")
            if (owner.isEmpty() || repo.isEmpty()) return null
            if (!slugSegmentRegex.matches(owner) || !slugSegmentRegex.matches(repo)) return null
            return "$owner/$repo"
        }

        fun isNewerAppVersion(latestTag: String, currentVersion: String): Boolean {
            val latest = parseSemVer(latestTag) ?: return false
            val current = parseSemVer(currentVersion) ?: return false

            val maxLen = maxOf(latest.numbers.size, current.numbers.size)
            for (i in 0 until maxLen) {
                val l = latest.numbers.getOrElse(i) { 0L }
                val c = current.numbers.getOrElse(i) { 0L }
                if (l != c) return l > c
            }

            return when {
                latest.preRelease == null && current.preRelease != null -> true
                latest.preRelease != null && current.preRelease == null -> false
                latest.preRelease != null && current.preRelease != null ->
                    comparePreRelease(latest.preRelease, current.preRelease) > 0
                else -> false
            }
        }

        private fun comparePreRelease(a: String, b: String): Int {
            val aParts = a.split('.')
            val bParts = b.split('.')
            val minLen = minOf(aParts.size, bParts.size)
            for (i in 0 until minLen) {
                val ai = aParts[i]
                val bi = bParts[i]
                if (ai == bi) continue
                val aNum = ai.toLongOrNull()
                val bNum = bi.toLongOrNull()
                return when {
                    aNum != null && bNum != null -> aNum.compareTo(bNum)
                    aNum != null -> -1 // numeric identifiers have lower precedence than non-numeric
                    bNum != null -> 1
                    else -> ai.compareTo(bi)
                }
            }
            return aParts.size.compareTo(bParts.size)
        }

        private data class ParsedVersion(
            val numbers: List<Long>,
            val preRelease: String?
        )

        private fun parseSemVer(raw: String): ParsedVersion? {
            val cleaned = raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore("+")
                .trim()
            if (cleaned.isEmpty()) return null

            val dashIdx = cleaned.indexOf('-')
            val core = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
            val preRelease = if (dashIdx >= 0) cleaned.substring(dashIdx + 1).ifBlank { null } else null

            val segments = core.split('.').map { it.toLongOrNull() ?: return null }
            if (segments.isEmpty()) return null
            return ParsedVersion(numbers = segments, preRelease = preRelease)
        }
    }
}
