package io.github.juniorsir.vido.engine

import android.content.Context
import io.github.juniorsir.vido.BuildConfig
import io.github.juniorsir.vido.core.model.AppPreferences
import io.github.juniorsir.vido.core.model.EngineComponentStatus
import io.github.juniorsir.vido.core.model.MediaMetadata
import io.github.juniorsir.vido.core.model.RuntimeHealth
import io.github.juniorsir.vido.core.model.SponsorBlockCategory
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.core.util.ProgressParser
import io.github.juniorsir.vido.core.util.StructuredProgressUpdate
import io.github.juniorsir.vido.core.util.YtDlpMetadataParser
import com.yausername.youtubedl_android.R as YtdlpRawR
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

class YouTubeBotCheckException(message: String) : IllegalStateException(message)

@Singleton
class YtDlpManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ffmpegManager: FFmpegManager,
    private val jsRuntimeManager: JavaScriptRuntimeManager,
    private val cookieStore: CookieStore,
    private val diagnostics: EngineDiagnosticsManager,
    private val okHttpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val initLock = Any()
    @Volatile private var ytDlpInitialized = false
    @Volatile private var lastInitError: String? = null

    private val nativeDir: File?
        get() = context.applicationInfo.nativeLibraryDir?.takeIf { it.isNotBlank() }?.let { File(it) }
    private val pythonPackageDir: File
        get() = File(context.noBackupFilesDir, "youtubedl-android/packages/python")
    private val ytDlpArchiveFile: File
        get() = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")

    private data class CachedMetadata(val metadata: MediaMetadata, val cachedAtMillis: Long)
    private data class CachedDiskVersion(val length: Long, val lastModified: Long, val version: String?)
    private val inFlightMetadata = ConcurrentHashMap<String, CompletableDeferred<Result<MediaMetadata>>>()
    private val metadataCacheLock = Any()
    private val metadataCache = LinkedHashMap<String, CachedMetadata>(MAX_METADATA_CACHE_ENTRIES + 1, 0.75f, true)
    @Volatile private var cachedDiskVersion: CachedDiskVersion? = null

    internal fun getCachedMetadata(key: String, nowMs: Long = System.currentTimeMillis()): MediaMetadata? {
        synchronized(metadataCacheLock) {
            pruneExpiredMetadataLocked(nowMs)
            val entry = metadataCache[key] ?: return null
            if (nowMs - entry.cachedAtMillis > METADATA_CACHE_TTL_MS) {
                metadataCache.remove(key)
                return null
            }
            return entry.metadata
        }
    }

    internal fun putCachedMetadata(key: String, metadata: MediaMetadata, nowMs: Long = System.currentTimeMillis()) {
        synchronized(metadataCacheLock) {
            pruneExpiredMetadataLocked(nowMs)
            metadataCache[key] = CachedMetadata(metadata, nowMs)
            while (metadataCache.size > MAX_METADATA_CACHE_ENTRIES) {
                val eldestKey = metadataCache.entries.firstOrNull()?.key ?: break
                metadataCache.remove(eldestKey)
            }
        }
    }

    private fun clearMetadataCache() {
        synchronized(metadataCacheLock) {
            metadataCache.clear()
        }
    }

    private fun pruneExpiredMetadataLocked(nowMs: Long) {
        val it = metadataCache.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (nowMs - entry.value.cachedAtMillis > METADATA_CACHE_TTL_MS) {
                it.remove()
            }
        }
    }

    internal fun metadataCacheSizeForTest(): Int = synchronized(metadataCacheLock) { metadataCache.size }

    fun isUnpacked(): Boolean {
        return ytDlpArchiveFile.exists() && File(pythonPackageDir, "usr/lib/libandroid-support.so").exists()
    }

    fun resetInitializationFlag() {
        synchronized(initLock) {
            ytDlpInitialized = false
            cachedDiskVersion = null
            clearMetadataCache()
            runCatching {
                val field = YoutubeDL::class.java.getDeclaredField("initialized")
                field.isAccessible = true
                field.setBoolean(null, false)
            }
        }
    }

    fun resolveInstalledOrBundledVersion(): String? {
        val diskZip = ytDlpArchiveFile
        if (diskZip.isFile) {
            val len = diskZip.length()
            val mtime = diskZip.lastModified()
            cachedDiskVersion?.let { cached ->
                if (cached.length == len && cached.lastModified == mtime && cached.version != null) {
                    return cached.version
                }
            }
            val parsed = readVersionFromArchive(diskZip)
            cachedDiskVersion = CachedDiskVersion(len, mtime, parsed)
            if (parsed != null) return parsed
        } else {
            cachedDiskVersion = null
        }

        val prefVer = context.getSharedPreferences(YOUTUBEDL_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DLP_VERSION_NAME, null)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (prefVer != null) return prefVer

        return runCatching {
            context.resources.openRawResource(YtdlpRawR.raw.ytdlp).use { raw ->
                ZipInputStream(raw.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (entry.name == "yt_dlp/version.py") {
                            val text = zis.bufferedReader().readText()
                            return@runCatching parseYtDlpVersion(text)
                        }
                        entry = zis.nextEntry
                    }
                    null
                }
            }
        }.getOrNull()
    }

    fun standbyStatus(): EngineComponentStatus {
        val unpacked = isUnpacked()
        val version = resolveInstalledOrBundledVersion()
        val libPythonZip = nativeDir?.let { File(it, "libpython.zip.so") }
        val available = unpacked || (libPythonZip?.exists() == true)
        return EngineComponentStatus(
            name = "yt-dlp Engine",
            version = version,
            resolvedPath = if (unpacked) ytDlpArchiveFile.absolutePath else nativeDir?.absolutePath,
            health = if (available) RuntimeHealth.READY else RuntimeHealth.FAILED,
            detail = when {
                !available -> "Bundled Python/yt-dlp runtime archive missing."
                unpacked -> "yt-dlp zipimport package unpacked and ready."
                else -> "On-demand · unpacks cleanly on first link inspect or download."
            }
        )
    }

    fun initYoutubeDl(): Boolean {
        synchronized(initLock) {
            if (ytDlpInitialized && isUnpacked()) return true
            return try {
                val hadBefore = isUnpacked()
                if (!hadBefore) {
                    runCatching {
                        val field = YoutubeDL::class.java.getDeclaredField("initialized")
                        field.isAccessible = true
                        field.setBoolean(null, false)
                    }
                }
                YoutubeDL.getInstance().init(context)
                ytDlpInitialized = true
                lastInitError = null
                val pruned = pruneUnusedPythonFiles()
                if (!hadBefore || pruned > 0L) {
                    val note = if (pruned > 0L) " (pruned ${pruned / 1024} KB static/test files)" else ""
                    diagnostics.log("yt-dlp", "INFO", "yt-dlp/Python runtime hydrated$note")
                }
                true
            } catch (e: Throwable) {
                ytDlpInitialized = false
                val detail = "${e::class.java.simpleName}: ${e.message ?: "unknown error"}"
                lastInitError = detail
                diagnostics.log("yt-dlp", "ERROR", "YoutubeDL init failed: $detail")
                false
            }
        }
    }

    private fun pruneUnusedPythonFiles(): Long {
        var reclaimed = 0L
        val targets = mutableListOf(
            File(pythonPackageDir, "usr/lib/quickjs/libquickjs.a"),
            File(pythonPackageDir, "usr/lib/python3.12/doctest.py"),
            File(pythonPackageDir, "usr/lib/python3.12/lib2to3"),
            File(pythonPackageDir, "usr/lib/python3.12/ensurepip"),
            File(pythonPackageDir, "usr/lib/python3.12/pydoc_data"),
            File(pythonPackageDir, "usr/lib/python3.12/idlelib"),
            File(pythonPackageDir, "usr/lib/python3.12/tkinter"),
            File(pythonPackageDir, "usr/lib/python3.12/turtledemo"),
            File(pythonPackageDir, "usr/lib/python3.12/unittest"),
            File(pythonPackageDir, "usr/lib/python3.12/test")
        )
        val dynLoad = File(pythonPackageDir, "usr/lib/python3.12/lib-dynload")
        if (dynLoad.isDirectory) {
            dynLoad.listFiles()?.forEach { f ->
                if (f.name.startsWith("_test") || f.name.startsWith("_ctypes_test")) {
                    targets.add(f)
                }
            }
        }
        targets.forEach { target ->
            if (target.exists()) {
                val size = if (target.isFile) target.length() else target.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                if (runCatching { target.deleteRecursively() }.getOrDefault(false)) {
                    reclaimed += size
                }
            }
        }
        return reclaimed
    }

    suspend fun verify(): EngineComponentStatus = withContext(Dispatchers.IO) {
        val ok = initYoutubeDl()
        if (!ok) {
            return@withContext EngineComponentStatus(
                name = "yt-dlp Engine",
                version = null,
                resolvedPath = null,
                health = RuntimeHealth.FAILED,
                detail = "Failed to initialize embedded yt-dlp engine."
            )
        }

        val version = try {
            val req = YoutubeDLRequest(emptyList()).apply { addOption("--version") }
            val resp = YoutubeDL.getInstance().execute(req)
            resp.out.trim().ifBlank { YoutubeDL.getInstance().version(context) ?: "unknown" }
        } catch (_: Throwable) {
            runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
        }

        val ytdlpPath = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp").absolutePath
        if (!version.isNullOrBlank()) {
            val ejs = jsRuntimeManager.inspectBundledEjs()
            diagnostics.log(
                "yt-dlp",
                "INFO",
                "Verified yt-dlp version $version (yt-dlp-ejs=${ejs.version ?: if (ejs.isComplete) "bundled" else "missing"})"
            )
            EngineComponentStatus(
                name = "yt-dlp Engine",
                version = version,
                resolvedPath = ytdlpPath,
                health = RuntimeHealth.READY,
                detail = "Official zipimport package ready (yt-dlp-ejs: ${ejs.version ?: if (ejs.isComplete) "bundled" else "missing"}).",
                exitCode = 0
            )
        } else {
            EngineComponentStatus(
                name = "yt-dlp Engine",
                version = null,
                resolvedPath = ytdlpPath,
                health = RuntimeHealth.WARNING,
                detail = "Initialized, but --version returned empty output."
            )
        }
    }

    private fun resolveActiveCookieFile(useCookies: Boolean): File? {
        return if (useCookies) cookieStore.getValidCookieFile() else null
    }

    private fun applyCommonOptions(
        request: YoutubeDLRequest,
        cookieFile: File?,
        includeFfmpeg: Boolean
    ) {
        if (includeFfmpeg) {
            ffmpegManager.resolveFFmpegBinary()?.let {
                request.addOption("--ffmpeg-location", it.absolutePath)
            }
        }
        jsRuntimeManager.resolveQuickJsBinary()?.let {
            request.addOption("--js-runtimes", "quickjs:${it.absolutePath}")
        }
        if (cookieFile != null) {
            request.addOption("--cookies", cookieFile.absolutePath)
        }
    }

    private fun buildMetadataCacheKey(url: String, cookieFile: File?): String {
        val cookieStamp = cookieFile?.let { "${it.length()}:${it.lastModified()}" } ?: "none"
        return "${url.trim()}|auth=$cookieStamp"
    }

    private fun logSanitizedVerboseStderr(tag: String, stderr: String) {
        if (stderr.isBlank()) return
        val relevant = stderr.lineSequence()
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() && (
                    line.startsWith("ERROR:", ignoreCase = true) ||
                        line.startsWith("WARNING:", ignoreCase = true) ||
                        line.contains("yt-dlp version", ignoreCase = true) ||
                        line.contains("Python ", ignoreCase = true) ||
                        line.contains("JS ", ignoreCase = true) ||
                        line.contains("quickjs", ignoreCase = true) ||
                        line.contains("ejs", ignoreCase = true) ||
                        line.contains("player", ignoreCase = true) ||
                        line.contains("cookie", ignoreCase = true) ||
                        line.contains("challenge", ignoreCase = true)
                    )
            }
            .take(18)
            .toList()
        relevant.forEach { line ->
            val level = when {
                line.startsWith("ERROR:", ignoreCase = true) -> "ERROR"
                line.startsWith("WARNING:", ignoreCase = true) -> "WARN"
                else -> "DEBUG"
            }
            diagnostics.log(tag, level, MediaUtils.redactLogLine(line))
        }
    }

    fun invalidateMetadataCache() {
        clearMetadataCache()
    }

    suspend fun fetchMetadata(
        url: String,
        useCookies: Boolean = true,
        forceRefresh: Boolean = false
    ): Result<MediaMetadata> = withContext(Dispatchers.IO) {
        val normalizedUrl = url.trim()
        if (!MediaUtils.isValidHttpUrl(normalizedUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid HTTP or HTTPS media URL."))
        }
        if (!initYoutubeDl()) {
            return@withContext Result.failure(IllegalStateException("yt-dlp engine is not initialized."))
        }

        val activeCookieFile = resolveActiveCookieFile(useCookies)
        val cacheKey = buildMetadataCacheKey(normalizedUrl, activeCookieFile)

        if (!forceRefresh) {
            val cached = getCachedMetadata(cacheKey)
            if (cached != null) {
                diagnostics.log(
                    "yt-dlp",
                    "INFO",
                    "Using cached metadata for ${MediaUtils.redactUrlForLogs(normalizedUrl)} (deduplicated)"
                )
                return@withContext Result.success(cached)
            }
        }

        // Deduplicate concurrent requests for the exact same URL and authentication state
        val existingDeferred = inFlightMetadata[cacheKey]
        if (existingDeferred != null) {
            diagnostics.log(
                "yt-dlp",
                "INFO",
                "Joining in-flight metadata request for ${MediaUtils.redactUrlForLogs(normalizedUrl)}"
            )
            return@withContext existingDeferred.await()
        }

        val deferred = CompletableDeferred<Result<MediaMetadata>>()
        val raceWinner = inFlightMetadata.putIfAbsent(cacheKey, deferred)
        if (raceWinner != null) {
            return@withContext raceWinner.await()
        }

        try {
            diagnostics.log(
                "yt-dlp",
                "INFO",
                "Fetching metadata for ${MediaUtils.redactUrlForLogs(normalizedUrl)} (cookies=${activeCookieFile != null})"
            )

            fun runMetadataAttempt(verbose: Boolean): MediaMetadata {
                val request = YoutubeDLRequest(normalizedUrl).apply {
                    addOption("--dump-single-json")
                    if (verbose) addOption("--verbose")
                    addOption("--skip-download")
                    addOption("--flat-playlist")
                    applyCommonOptions(this, activeCookieFile, includeFfmpeg = false)
                }
                val response = YoutubeDL.getInstance().execute(request)
                if (verbose || response.exitCode != 0) {
                    logSanitizedVerboseStderr("yt-dlp", response.err)
                }
                val rawOut = response.out.trim()
                if (rawOut.isEmpty()) {
                    val primaryErr = extractPrimaryErrorLine(response.err)
                        ?: "No metadata returned by yt-dlp."
                    throw IllegalStateException(MediaUtils.redactLogLine(primaryErr))
                }
                return YtDlpMetadataParser.parse(rawOut, normalizedUrl)
            }

            // Keep normal inspections fast & quiet; enable --verbose only when retrying after a transient failure
            var result = runCatching { runMetadataAttempt(verbose = false) }

            // Retry at most once with bounded backoff strictly for transient network errors.
            // Never bypass or hammer verification/bot-check responses.
            val firstError = result.exceptionOrNull()
            if (firstError != null &&
                !isYouTubeBotCheckError(firstError.message) &&
                isTransientNetworkError(firstError.message)
            ) {
                diagnostics.log(
                    "yt-dlp",
                    "INFO",
                    "Transient network error; retrying metadata once with verbose diagnostics after ${TRANSIENT_RETRY_DELAY_MS}ms backoff"
                )
                delay(TRANSIENT_RETRY_DELAY_MS)
                result = runCatching { runMetadataAttempt(verbose = true) }
            }

            val finalResult = result.recoverCatching { err ->
                logSanitizedVerboseStderr("yt-dlp", err.message.orEmpty())
                if (isYouTubeUrl(normalizedUrl) && isYouTubeBotCheckError(err.message)) {
                    throw YouTubeBotCheckException(
                        friendlyBotCheckMessage(hasCookies = activeCookieFile != null, isDownload = false)
                    )
                }
                throw err
            }.onSuccess { metadata ->
                putCachedMetadata(cacheKey, metadata)
            }.onFailure { err ->
                diagnostics.log("yt-dlp", "ERROR", "Metadata error: ${MediaUtils.redactLogLine(err.message.orEmpty())}")
            }

            deferred.complete(finalResult)
            finalResult
        } catch (t: Throwable) {
            val failure = Result.failure<MediaMetadata>(t)
            deferred.complete(failure)
            failure
        } finally {
            inFlightMetadata.remove(cacheKey, deferred)
        }
    }

    suspend fun executeDownload(
        processId: String,
        url: String,
        outputDir: File,
        outputBaseName: String,
        formatSelector: String,
        outputContainer: String,
        isAudioOnly: Boolean,
        downloadSubtitles: Boolean,
        subtitleLang: String?,
        embedMetadata: Boolean,
        embedThumbnail: Boolean,
        preferStreamCopy: Boolean,
        sponsorBlockCategories: String = "",
        preferences: AppPreferences,
        onProgress: (StructuredProgressUpdate, String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!initYoutubeDl()) {
            return@withContext Result.failure(IllegalStateException("yt-dlp engine failed to initialize."))
        }
        if (!outputDir.exists()) outputDir.mkdirs()

        val sbOption = buildSponsorBlockOption(sponsorBlockCategories)
        val requiresFfmpeg = isAudioOnly ||
            formatSelector.contains("+") ||
            downloadSubtitles ||
            embedMetadata ||
            embedThumbnail ||
            (!isAudioOnly && preferStreamCopy) ||
            sbOption != null
        if (requiresFfmpeg) {
            if (!ffmpegManager.initModule()) {
                return@withContext Result.failure(IllegalStateException("FFmpeg runtime failed to initialize."))
            }
        }

        val activeCookieFile = resolveActiveCookieFile(preferences.cookiesEnabled)
        val outputTemplate = File(outputDir, "$outputBaseName.%(ext)s").absolutePath

        val request = YoutubeDLRequest(url).apply {
            addOption("--verbose")
            addOption("--newline")
            addOption("--no-mtime")
            addOption("--continue")
            addOption("--no-overwrites")
            addOption("--retries", preferences.maxRetries.toString())
            addOption("--fragment-retries", preferences.maxRetries.toString())
            addOption("--progress-template", ProgressParser.TEMPLATE)
            addOption("-o", outputTemplate)
            addOption("-f", formatSelector)
            applyCommonOptions(
                this,
                activeCookieFile,
                includeFfmpeg = requiresFfmpeg || ffmpegManager.isModuleUnpacked()
            )

            if (preferences.speedLimitKbps > 0) {
                addOption("--limit-rate", "${preferences.speedLimitKbps}K")
            }

            if (isAudioOnly) {
                addOption("-x")
                addOption("--audio-format", outputContainer)
                addOption("--audio-quality", "0")
            } else {
                if (preferStreamCopy) {
                    addOption("--remux-video", outputContainer)
                } else {
                    addOption("--merge-output-format", outputContainer)
                }
            }

            if (downloadSubtitles) {
                addOption("--write-subs")
                addOption("--write-auto-subs")
                addOption("--sub-langs", subtitleLang?.ifBlank { "en" } ?: "en")
                addOption("--convert-subs", "srt")
            }

            if (embedMetadata) {
                addOption("--embed-metadata")
            }
            if (embedThumbnail && !outputContainer.equals("wav", ignoreCase = true)) {
                addOption("--embed-thumbnail")
            }
            if (sbOption != null) {
                addOption("--sponsorblock-remove", sbOption)
            }
        }

        diagnostics.log(
            "yt-dlp",
            "INFO",
            "Starting job=$processId url=${MediaUtils.redactUrlForLogs(url)} fmt=$formatSelector cookies=${activeCookieFile != null}" +
                (if (sbOption != null) " sponsorblock=$sbOption" else "")
        )

        return@withContext runCatching {
            val response = YoutubeDL.getInstance().execute(request, processId) { _, _, line ->
                val parsed = ProgressParser.parseLine(line)
                if (parsed != null) {
                    onProgress(parsed, MediaUtils.redactLogLine(line))
                }
            }
            if (response.exitCode != 0) {
                logSanitizedVerboseStderr("yt-dlp", response.err)
                val primaryErr = extractPrimaryErrorLine(response.err)
                    ?: "yt-dlp exited with code ${response.exitCode}"
                throw IllegalStateException(MediaUtils.redactLogLine(primaryErr))
            }

            val sidecarExts = setOf("part", "ytdl", "jpg", "jpeg", "png", "webp", "srt", "vtt", "ass", "lrc", "json", "description", "temp")
            val produced = outputDir.listFiles()
                ?.filter {
                    it.isFile &&
                        it.name.startsWith(outputBaseName) &&
                        it.extension.lowercase() !in sidecarExts &&
                        !it.name.contains(".temp.")
                }
                ?.maxWithOrNull(compareBy<File> { it.lastModified() }.thenBy { it.length() })
                ?: outputDir.listFiles()
                    ?.filter { it.isFile && it.name.startsWith(outputBaseName) && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                    ?.maxByOrNull { it.lastModified() }
                ?: throw IllegalStateException("Download completed but output file was not found in workspace.")

            diagnostics.log("yt-dlp", "INFO", "Completed job=$processId output=${produced.name} (${produced.length()} bytes)")
            produced
        }.recoverCatching { err ->
            logSanitizedVerboseStderr("yt-dlp", err.message.orEmpty())
            if (isYouTubeUrl(url) && isYouTubeBotCheckError(err.message)) {
                throw YouTubeBotCheckException(
                    friendlyBotCheckMessage(hasCookies = activeCookieFile != null, isDownload = true)
                )
            }
            throw err
        }.onFailure { err ->
            diagnostics.log("yt-dlp", "ERROR", "Job $processId failed: ${MediaUtils.redactLogLine(err.message.orEmpty())}")
        }
    }

    fun cancelProcess(processId: String): Boolean {
        return try {
            YoutubeDL.getInstance().destroyProcessById(processId)
        } catch (e: Throwable) {
            diagnostics.log("yt-dlp", "WARN", "Cancel process $processId: ${e.message}")
            false
        }
    }

    internal fun evaluateRemoteUpdate(
        remote: io.github.juniorsir.vido.core.model.RemoteYtDlpConfig,
        knownBinaryVersion: String? = null
    ): UpdateCheckResult {
        val liveVersion = knownBinaryVersion?.trim()?.takeIf { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }
        val ytdlpPrefs = context.getSharedPreferences(YOUTUBEDL_PREFS_NAME, Context.MODE_PRIVATE)
        val updaterPrefs = context.getSharedPreferences(UPDATER_PREFS_NAME, Context.MODE_PRIVATE)
        val storedDlpVersion = ytdlpPrefs.getString(KEY_DLP_VERSION, null)?.trim()?.takeIf { it.isNotEmpty() }
        val lastInstalledTag = updaterPrefs.getString(KEY_LAST_INSTALLED_TAG, null)?.trim()?.takeIf { it.isNotEmpty() }
        val lastInstalledBinVer = updaterPrefs.getString(KEY_LAST_INSTALLED_BIN_VERSION, null)?.trim()?.takeIf { it.isNotEmpty() }
        val lastInstalledFileSize = updaterPrefs.getLong(KEY_LAST_INSTALLED_FILE_SIZE, -1L)
        val installedArchiveMatches = lastInstalledFileSize > 0L &&
            ytDlpArchiveFile.isFile &&
            ytDlpArchiveFile.length() == lastInstalledFileSize
        val currentVersion = liveVersion ?: storedDlpVersion ?: "unknown"
        return RemoteConfigManager.evaluateYtDlpUpdate(
            remote = remote,
            currentVersion = currentVersion,
            lastInstalledTag = lastInstalledTag,
            lastInstalledBinVersion = lastInstalledBinVer,
            installedArchiveMatches = installedArchiveMatches
        )
    }

    suspend fun checkForUpdates(knownBinaryVersion: String? = null): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!BuildConfig.ALLOW_RUNTIME_YTDLP_UPDATE) {
            return@withContext UpdateCheckResult.RestrictedByChannel(
                "Runtime engine updates are disabled in this store distribution build. Updates arrive via signed app releases."
            )
        }

        val liveVersion = knownBinaryVersion?.trim()?.takeIf { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }
            ?: runCatching {
                val req = YoutubeDLRequest(emptyList()).apply { addOption("--version") }
                val resp = YoutubeDL.getInstance().execute(req)
                resp.out.trim().takeIf { resp.exitCode == 0 && it.isNotEmpty() }
            }.getOrNull()

        val ytdlpPrefs = context.getSharedPreferences(YOUTUBEDL_PREFS_NAME, Context.MODE_PRIVATE)
        val updaterPrefs = context.getSharedPreferences(UPDATER_PREFS_NAME, Context.MODE_PRIVATE)
        val storedDlpVersion = ytdlpPrefs.getString(KEY_DLP_VERSION, null)?.trim()?.takeIf { it.isNotEmpty() }
        val lastInstalledTag = updaterPrefs.getString(KEY_LAST_INSTALLED_TAG, null)?.trim()?.takeIf { it.isNotEmpty() }
        val lastInstalledBinVer = updaterPrefs.getString(KEY_LAST_INSTALLED_BIN_VERSION, null)?.trim()?.takeIf { it.isNotEmpty() }
        val lastInstalledFileSize = updaterPrefs.getLong(KEY_LAST_INSTALLED_FILE_SIZE, -1L)
        val installedArchiveMatches = lastInstalledFileSize > 0L &&
            ytDlpArchiveFile.isFile &&
            ytDlpArchiveFile.length() == lastInstalledFileSize

        val currentVersion = liveVersion ?: storedDlpVersion ?: "unknown"
        if (liveVersion != null && storedDlpVersion != liveVersion &&
            (lastInstalledBinVer == null || !versionsEqual(lastInstalledBinVer, liveVersion))
        ) {
            ytdlpPrefs.edit()
                .putString(KEY_DLP_VERSION, liveVersion)
                .putString(KEY_DLP_VERSION_NAME, liveVersion)
                .commit()
        }

        return@withContext try {
            val req = Request.Builder()
                .url("https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Vido-Android/${BuildConfig.VERSION_NAME}")
                .build()

            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckResult.Failed("GitHub Releases returned HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                val root = json.parseToJsonElement(body).jsonObject
                val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: return@withContext UpdateCheckResult.Failed("Missing tag_name in release metadata")
                val releaseUrl = root["html_url"]?.jsonPrimitive?.contentOrNull
                    ?: "https://github.com/yt-dlp/yt-dlp/releases"
                val assets = root["assets"] as? JsonArray ?: JsonArray(emptyList())

                val zipImportAsset = assets.mapNotNull { it as? JsonObject }
                    .firstOrNull { it["name"]?.jsonPrimitive?.contentOrNull == "yt-dlp" }
                val shaAsset = assets.mapNotNull { it as? JsonObject }
                    .firstOrNull { it["name"]?.jsonPrimitive?.contentOrNull == "SHA2-256SUMS" }

                val tagMatches = lastInstalledTag != null && versionsEqual(lastInstalledTag, tag)
                val binMatches = liveVersion == null || lastInstalledBinVer == null ||
                    versionsEqual(lastInstalledBinVer, liveVersion)
                val alreadyInstalledExactRelease = tagMatches && (installedArchiveMatches || binMatches)

                val needsUpdate = !alreadyInstalledExactRelease && isVersionNewer(tag, currentVersion)

                val assetDownloadUrl = zipImportAsset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull?.trim()
                val shaDownloadUrl = shaAsset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull?.trim()
                    ?.takeIf { it.startsWith("https://", ignoreCase = true) }

                if (!needsUpdate) {
                    UpdateCheckResult.UpToDate(currentVersion)
                } else if (zipImportAsset == null || assetDownloadUrl.isNullOrBlank() || !assetDownloadUrl.startsWith("https://", ignoreCase = true)) {
                    UpdateCheckResult.Failed("Official zipimport 'yt-dlp' asset not found in release $tag")
                } else {
                    UpdateCheckResult.UpdateAvailable(
                        currentVersion = currentVersion,
                        latestVersion = tag,
                        downloadUrl = assetDownloadUrl,
                        sha256Url = shaDownloadUrl,
                        releaseNotesUrl = releaseUrl
                    )
                }
            }
        } catch (e: Exception) {
            diagnostics.log("Updater", "ERROR", "Update check failed: ${e.message}")
            UpdateCheckResult.Failed(e.message ?: "Unable to reach upstream yt-dlp releases")
        }
    }

    suspend fun installVerifiedUpdate(
        candidate: UpdateCheckResult.UpdateAvailable,
        onStage: (String) -> Unit
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!BuildConfig.ALLOW_RUNTIME_YTDLP_UPDATE) {
            return@withContext UpdateCheckResult.RestrictedByChannel("Blocked by distribution channel policy.")
        }

        if (!initYoutubeDl()) {
            val detail = lastInitError?.let { " ($it)" }.orEmpty()
            return@withContext UpdateCheckResult.Failed("Failed to initialize yt-dlp engine before updating.$detail")
        }

        val targetDir = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp")
        val liveFile = File(targetDir, "yt-dlp")
        val stagedFile = File(targetDir, "yt-dlp.staged")
        val backupFile = File(targetDir, "yt-dlp.bak")

        return@withContext try {
            if (!targetDir.exists()) targetDir.mkdirs()

            if (!candidate.downloadUrl.startsWith("https://", ignoreCase = true)) {
                return@withContext UpdateCheckResult.Failed("Refusing insecure engine update URL.")
            }

            onStage("Fetching official SHA2-256SUMS")
            val expectedSha = candidate.sha256Url
                ?.takeIf { it.startsWith("https://", ignoreCase = true) }
                ?.let { url ->
                    okHttpClient.newCall(
                        Request.Builder()
                            .url(url)
                            .header("User-Agent", "Vido-Android/${BuildConfig.VERSION_NAME}")
                            .build()
                    ).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            null
                        } else {
                            GitHubAppUpdateManager.extractSha256FromChecksumText(
                                text = resp.body?.string().orEmpty(),
                                apkAssetName = "yt-dlp"
                            )
                        }
                    }
                }

            if (expectedSha.isNullOrBlank()) {
                return@withContext UpdateCheckResult.Failed("Refusing unverified update: SHA-256 checksum unavailable.")
            }

            onStage("Downloading engine update")
            okHttpClient.newCall(
                Request.Builder()
                    .url(candidate.downloadUrl)
                    .header("User-Agent", "Vido-Android/${BuildConfig.VERSION_NAME}")
                    .build()
            ).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckResult.Failed("Download failed (HTTP ${resp.code})")
                }
                val body = resp.body ?: return@withContext UpdateCheckResult.Failed("Empty response body")
                stagedFile.outputStream().use { out -> body.byteStream().copyTo(out) }
            }

            onStage("Verifying SHA-256 digest")
            val actualSha = computeSha256(stagedFile)
            if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                stagedFile.delete()
                diagnostics.log("Updater", "ERROR", "SHA-256 mismatch: expected $expectedSha got $actualSha")
                return@withContext UpdateCheckResult.Failed("SHA-256 verification failed. Update discarded.")
            }

            onStage("Performing atomic swap")
            if (liveFile.exists()) {
                if (backupFile.exists()) backupFile.delete()
                liveFile.copyTo(backupFile, overwrite = true)
            }
            if (!stagedFile.renameTo(liveFile)) {
                stagedFile.copyTo(liveFile, overwrite = true)
                stagedFile.delete()
            }
            liveFile.setReadable(true, false)

            onStage("Running compatibility check")
            val check = YoutubeDL.getInstance().execute(YoutubeDLRequest(emptyList()).apply { addOption("--version") })
            val cliVer = extractCliVersion(check.out)
            if (check.exitCode != 0 || cliVer.isNullOrBlank()) {
                // Roll back atomically
                if (backupFile.exists()) {
                    backupFile.copyTo(liveFile, overwrite = true)
                }
                cachedDiskVersion = null
                return@withContext UpdateCheckResult.Failed("New yt-dlp failed compatibility check. Rolled back to previous version.")
            }

            backupFile.delete()
            cachedDiskVersion = null
            clearMetadataCache()

            // Prefer the exact version inside the installed zipimport archive so disk inspection
            // and persisted updater metadata always agree across restarts.
            val newVer = readVersionFromArchive(liveFile) ?: cliVer

            // Synchronously commit version metadata before the app restarts via exit(0)
            // so youtubedl-android and Vido agree on the installed version immediately.
            persistInstalledVersion(
                installedTag = candidate.latestVersion.trim(),
                binaryVersion = newVer,
                installedFileSize = liveFile.length()
            )

            diagnostics.log("Updater", "INFO", "Updated yt-dlp to $newVer (tag=${candidate.latestVersion}, SHA-256 verified)")
            UpdateCheckResult.Updated(newVer)
        } catch (e: Exception) {
            if (backupFile.exists()) {
                runCatching { backupFile.copyTo(liveFile, overwrite = true) }
            }
            stagedFile.delete()
            cachedDiskVersion = null
            diagnostics.log("Updater", "ERROR", "Update rolled back: ${e.message}")
            UpdateCheckResult.Failed(e.message ?: "Update failed; previous version restored.")
        }
    }

    internal fun persistInstalledVersion(
        installedTag: String,
        binaryVersion: String,
        installedFileSize: Long = ytDlpArchiveFile.takeIf { it.isFile }?.length() ?: -1L
    ) {
        val cleanTag = installedTag.trim()
        val cleanBinVer = binaryVersion.trim()
        val ytdlpCommitted = context.getSharedPreferences(YOUTUBEDL_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DLP_VERSION, cleanTag)
            .putString(KEY_DLP_VERSION_NAME, cleanBinVer)
            .commit()

        val updaterCommitted = context.getSharedPreferences(UPDATER_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_INSTALLED_TAG, cleanTag)
            .putString(KEY_LAST_INSTALLED_BIN_VERSION, cleanBinVer)
            .putLong(KEY_LAST_INSTALLED_FILE_SIZE, installedFileSize)
            .putLong(KEY_LAST_UPDATED_AT, System.currentTimeMillis())
            .commit()

        if (!ytdlpCommitted || !updaterCommitted) {
            diagnostics.log("Updater", "WARN", "Failed to synchronously commit yt-dlp version metadata")
        }
    }

    private fun readVersionFromArchive(file: File): String? {
        return runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("yt_dlp/version.py") ?: return@use null
                val text = zip.getInputStream(entry).bufferedReader().use { it.readText() }
                parseYtDlpVersion(text)
            }
        }.getOrNull()
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var read = input.read(buffer)
            while (read >= 0) {
                if (read > 0) digest.update(buffer, 0, read)
                read = input.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val YOUTUBEDL_PREFS_NAME = "youtubedl-android"
        const val KEY_DLP_VERSION = "dlpVersion"
        const val KEY_DLP_VERSION_NAME = "dlpVersionName"

        const val UPDATER_PREFS_NAME = "vido_updater_prefs"
        const val KEY_LAST_INSTALLED_TAG = "lastInstalledTag"
        const val KEY_LAST_INSTALLED_BIN_VERSION = "lastInstalledBinaryVersion"
        const val KEY_LAST_INSTALLED_FILE_SIZE = "lastInstalledFileSize"
        const val KEY_LAST_UPDATED_AT = "lastUpdatedAtMillis"

        internal const val METADATA_CACHE_TTL_MS = 60_000L
        internal const val MAX_METADATA_CACHE_ENTRIES = 25
        private const val TRANSIENT_RETRY_DELAY_MS = 1_200L

        internal fun buildSponsorBlockOption(rawCategories: String?): String? {
            val parsed = SponsorBlockCategory.parse(rawCategories)
            return SponsorBlockCategory.serialize(parsed).ifEmpty { null }
        }

        internal fun isYouTubeUrl(url: String): Boolean {
            val host = runCatching { java.net.URI(url.trim()).host?.lowercase(java.util.Locale.ROOT) }
                .getOrNull()
                ?: return false
            return host == "youtu.be" ||
                host == "youtube.com" ||
                host.endsWith(".youtube.com") ||
                host == "youtube-nocookie.com" ||
                host.endsWith(".youtube-nocookie.com")
        }

        internal fun isYouTubeBotCheckError(message: String?): Boolean {
            if (message.isNullOrBlank()) return false
            val normalized = message
                .replace('\u2019', '\'')
                .lowercase(java.util.Locale.ROOT)
            return normalized.contains("confirm you're not a bot") ||
                normalized.contains("confirm you are not a bot") ||
                normalized.contains("sign in to confirm") ||
                normalized.contains("--cookies-from-browser") ||
                normalized.contains("use --cookies for the authentication") ||
                normalized.contains("requires additional verification")
        }

        internal fun isTransientNetworkError(message: String?): Boolean {
            if (message.isNullOrBlank()) return false
            val lower = message.lowercase(java.util.Locale.ROOT)
            return lower.contains("timed out") ||
                lower.contains("timeout") ||
                lower.contains("connection reset") ||
                lower.contains("temporary failure in name resolution") ||
                lower.contains("http error 502") ||
                lower.contains("http error 503") ||
                lower.contains("http error 504") ||
                lower.contains("incompleteread")
        }

        internal fun extractPrimaryErrorLine(stderr: String?): String? {
            if (stderr.isNullOrBlank()) return null
            val lines = stderr.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            return lines.lastOrNull { it.startsWith("ERROR:", ignoreCase = true) }
                ?: lines.lastOrNull { !it.startsWith("[debug]", ignoreCase = true) }
                ?: lines.lastOrNull()
        }

        internal fun friendlyBotCheckMessage(hasCookies: Boolean, isDownload: Boolean = false): String {
            val base = if (isDownload) {
                "YouTube requires additional verification before this video can be downloaded."
            } else {
                "YouTube requires additional verification before we can retrieve this video's formats."
            }
            return if (hasCookies) {
                "$base Your saved cookies may be expired."
            } else {
                base
            }
        }

        internal fun normalizeVersion(raw: String): String {
            return raw.trim()
                .removePrefix("yt-dlp ")
                .removePrefix("stable@")
                .removePrefix("nightly@")
                .removePrefix("master@")
                .removePrefix("v")
                .removePrefix("V")
                .trim()
        }

        internal fun extractCliVersion(rawOutput: String?): String? {
            if (rawOutput.isNullOrBlank()) return null
            val lines = rawOutput.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()
            if (lines.isEmpty()) return null
            return lines.lastOrNull { line ->
                val norm = normalizeVersion(line)
                parseNumericVersionParts(norm) != null
            }?.let { normalizeVersion(it) }
                ?: lines.lastOrNull { line ->
                    !line.startsWith("WARNING:", ignoreCase = true) &&
                        !line.startsWith("ERROR:", ignoreCase = true) &&
                        !line.startsWith("[debug]", ignoreCase = true)
                }?.let { normalizeVersion(it) }
                ?: lines.lastOrNull()?.let { normalizeVersion(it) }
        }

        internal fun versionsEqual(aRaw: String, bRaw: String): Boolean {
            val a = normalizeVersion(aRaw)
            val b = normalizeVersion(bRaw)
            if (a.isEmpty() || b.isEmpty()) return false
            if (a.equals(b, ignoreCase = true)) return true
            val aParts = parseNumericVersionParts(a)
            val bParts = parseNumericVersionParts(b)
            if (aParts != null && bParts != null) {
                val maxLen = maxOf(aParts.size, bParts.size)
                for (i in 0 until maxLen) {
                    if (aParts.getOrElse(i) { 0L } != bParts.getOrElse(i) { 0L }) return false
                }
                return true
            }
            return false
        }

        internal fun parseYtDlpVersion(versionPy: String): String? {
            val regex = Regex("""__version__\s*=\s*['"]([^'"]+)['"]""")
            return regex.find(versionPy)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        }

        internal fun isVersionNewer(latestRaw: String, currentRaw: String): Boolean {
            val latest = normalizeVersion(latestRaw)
            val current = normalizeVersion(currentRaw)
            if (latest.isEmpty()) return false
            if (current.isEmpty() || current.equals("unknown", ignoreCase = true)) return true
            if (versionsEqual(latest, current)) return false

            val latestParts = parseNumericVersionParts(latest)
            val currentParts = parseNumericVersionParts(current)
            if (latestParts != null && currentParts != null) {
                val maxLen = maxOf(latestParts.size, currentParts.size)
                for (i in 0 until maxLen) {
                    val l = latestParts.getOrElse(i) { 0L }
                    val c = currentParts.getOrElse(i) { 0L }
                    if (l != c) return l > c
                }
                return false
            }

            return latest != current
        }

        private fun parseNumericVersionParts(version: String): List<Long>? {
            val segments = version.split(".")
            if (segments.isEmpty()) return null
            return segments.map { seg -> seg.toLongOrNull() ?: return null }
        }
    }
}
