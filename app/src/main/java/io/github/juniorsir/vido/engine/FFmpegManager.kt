package io.github.juniorsir.vido.engine

import android.content.Context
import io.github.juniorsir.vido.core.model.EngineComponentStatus
import io.github.juniorsir.vido.core.model.FfmpegCapabilities
import io.github.juniorsir.vido.core.model.RuntimeHealth
import io.github.juniorsir.vido.core.util.ProgressParser
import com.yausername.ffmpeg.FFmpeg
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FFmpegManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val diagnostics: EngineDiagnosticsManager
) {
    private val nativeDir: File?
        get() = context.applicationInfo.nativeLibraryDir?.takeIf { it.isNotBlank() }?.let { File(it) }
    private val ffmpegPackageDir: File
        get() = File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg")
    private val initLock = Any()
    @Volatile private var initialized = false
    @Volatile var capabilities: FfmpegCapabilities = FfmpegCapabilities()
        private set

    fun resolveFFmpegBinary(): File? {
        val candidates = buildList {
            nativeDir?.let { add(File(it, "libffmpeg.so")) }
            add(File(ffmpegPackageDir, "usr/bin/ffmpeg"))
        }
        return candidates.firstOrNull { it.exists() }
    }

    fun isModuleUnpacked(): Boolean {
        val libDir = File(ffmpegPackageDir, "usr/lib")
        return libDir.isDirectory && (libDir.list()?.isNotEmpty() == true)
    }

    fun resetInitializationFlag() {
        synchronized(initLock) {
            initialized = false
            capabilities = FfmpegCapabilities()
            runCatching {
                val field = FFmpeg::class.java.getDeclaredField("initialized")
                field.isAccessible = true
                field.setBoolean(null, false)
            }
        }
    }

    fun standbyStatus(): EngineComponentStatus {
        val bin = resolveFFmpegBinary()
        val archive = nativeDir?.let { File(it, "libffmpeg.zip.so") }
        val unpacked = isModuleUnpacked()
        val available = bin != null && (unpacked || archive?.exists() == true)
        return EngineComponentStatus(
            name = "FFmpeg",
            version = capabilities.versionLine.removePrefix("ffmpeg version ").substringBefore(" ").takeIf { it.isNotBlank() }
                ?: if (available) "bundled" else null,
            resolvedPath = bin?.absolutePath ?: nativeDir?.absolutePath,
            health = if (available) RuntimeHealth.READY else RuntimeHealth.FAILED,
            detail = when {
                !available -> "libffmpeg.so not found in nativeLibraryDir."
                unpacked -> "Native FFmpeg libraries unpacked and ready."
                else -> "On-demand · unpacks only when merging, converting, or probing media."
            }
        )
    }

    fun initModule(): Boolean {
        synchronized(initLock) {
            if (initialized && isModuleUnpacked()) return true
            return try {
                val hadBefore = isModuleUnpacked()
                if (!hadBefore) {
                    runCatching {
                        val field = FFmpeg::class.java.getDeclaredField("initialized")
                        field.isAccessible = true
                        field.setBoolean(null, false)
                    }
                }
                FFmpeg.getInstance().init(context)
                initialized = true
                val pruned = pruneUnusedFfmpegFiles()
                if (!hadBefore || pruned > 0L) {
                    val note = if (pruned > 0L) " (pruned ${pruned / 1024} KB non-runtime files)" else ""
                    diagnostics.log("FFmpeg", "INFO", "FFmpeg runtime hydrated$note")
                }
                true
            } catch (e: Throwable) {
                initialized = false
                diagnostics.log("FFmpeg", "ERROR", "FFmpeg module init failed: ${e.message}")
                false
            }
        }
    }

    private fun pruneUnusedFfmpegFiles(): Long {
        var reclaimed = 0L
        val targets = listOf(
            File(ffmpegPackageDir, "usr/lib/libOpenCL.a"),
            File(ffmpegPackageDir, "usr/lib/girepository-1.0"),
            File(ffmpegPackageDir, "usr/lib/pkgconfig"),
            File(ffmpegPackageDir, "usr/include"),
            File(ffmpegPackageDir, "usr/share/doc"),
            File(ffmpegPackageDir, "usr/share/man")
        )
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

    suspend fun verifyAndProbeCapabilities(): Pair<EngineComponentStatus, FfmpegCapabilities> = withContext(Dispatchers.IO) {
        val moduleOk = initModule()
        val bin = resolveFFmpegBinary()
        if (bin == null) {
            val status = EngineComponentStatus(
                name = "FFmpeg",
                version = null,
                resolvedPath = nativeDir?.absolutePath,
                health = if (moduleOk) RuntimeHealth.WARNING else RuntimeHealth.FAILED,
                detail = "libffmpeg.so not found in nativeLibraryDir. Check youtubedl-android:ffmpeg dependency."
            )
            return@withContext status to FfmpegCapabilities()
        }

        val versionRes = execRaw(bin, listOf("-version"))
        val versionLine = versionRes.stdout.lineSequence().firstOrNull { it.startsWith("ffmpeg version") }
            ?.trim()
            ?: versionRes.stderr.lineSequence().firstOrNull { it.startsWith("ffmpeg version") }?.trim()

        if (versionRes.exitCode != 0 && versionLine == null) {
            val status = EngineComponentStatus(
                name = "FFmpeg",
                version = null,
                resolvedPath = bin.absolutePath,
                health = RuntimeHealth.FAILED,
                detail = "ffmpeg -version failed (exit=${versionRes.exitCode}): ${versionRes.stderr.take(200)}",
                exitCode = versionRes.exitCode
            )
            diagnostics.log("FFmpeg", "ERROR", status.detail)
            return@withContext status to FfmpegCapabilities()
        }

        // Probe encoders, decoders, and formats concurrently to cut startup capability warm-up time
        val (encodersRes, decodersRes, formatsRes) = coroutineScope {
            val enc = async { execRaw(bin, listOf("-hide_banner", "-encoders")) }
            val dec = async { execRaw(bin, listOf("-hide_banner", "-decoders")) }
            val fmt = async { execRaw(bin, listOf("-hide_banner", "-formats")) }
            Triple(enc.await(), dec.await(), fmt.await())
        }

        val caps = parseCapabilities(
            versionLine = versionLine ?: "ffmpeg (bundled)",
            encodersOutput = encodersRes.stdout,
            decodersOutput = decodersRes.stdout,
            formatsOutput = formatsRes.stdout
        )
        capabilities = caps

        val detail = "Encoders: ${caps.encoders.size} · Decoders: ${caps.decoders.size} · Muxers: ${caps.muxers.size} · Demuxers: ${caps.demuxers.size}"
        diagnostics.log("FFmpeg", "INFO", "${caps.versionLine} | $detail")

        val status = EngineComponentStatus(
            name = "FFmpeg",
            version = caps.versionLine.removePrefix("ffmpeg version ").substringBefore(" "),
            resolvedPath = bin.absolutePath,
            health = RuntimeHealth.READY,
            detail = detail,
            exitCode = versionRes.exitCode
        )
        status to caps
    }

    suspend fun runFfmpegTask(
        args: List<String>,
        totalDurationSeconds: Double? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): NativeCommandResult = withContext(Dispatchers.IO) {
        initModule()
        val bin = resolveFFmpegBinary()
            ?: return@withContext NativeCommandResult(-1, "", "FFmpeg binary not available in nativeLibraryDir")

        val cmd = listOf(bin.absolutePath, "-y") + args
        diagnostics.log("FFmpeg", "INFO", "Running: ffmpeg ${args.joinToString(" ")}")

        var process: Process? = null
        try {
            val pb = ProcessBuilder(cmd).redirectErrorStream(true)
            pb.environment()["LD_LIBRARY_PATH"] = buildLibPath()
            process = pb.start()
            val outputBuffer = BoundedOutputBuffer(BoundedOutputBuffer.DEFAULT_MAX_CHARS)
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val l = line ?: continue
                    outputBuffer.appendLine(l)
                    val pct = ProgressParser.parseFfmpegProgressPercent(l, totalDurationSeconds)
                    if (pct != null) {
                        onProgress(pct, l)
                    }
                }
            }
            val finished = process.waitFor(FFMPEG_TASK_WAIT_AFTER_EOF_MS, TimeUnit.MILLISECONDS)
            val code = if (finished) {
                process.exitValue()
            } else {
                process.destroyForcibly()
                ProcessExecutor.EXIT_CODE_TIMEOUT
            }
            val boundedOutput = outputBuffer.toString()
            if (code != 0) {
                diagnostics.log("FFmpeg", "ERROR", "Exited with $code: ${boundedOutput.takeLast(300)}")
            }
            NativeCommandResult(code, boundedOutput, if (code == 0) "" else boundedOutput.takeLast(500))
        } catch (e: Exception) {
            process?.destroyForcibly()
            diagnostics.log("FFmpeg", "ERROR", "Execution exception: ${e.message}")
            NativeCommandResult(-1, "", e.message ?: "FFmpeg execution failed")
        }
    }

    private fun execRaw(bin: File, args: List<String>): NativeCommandResult {
        return try {
            val pb = ProcessBuilder(listOf(bin.absolutePath) + args)
            pb.environment()["LD_LIBRARY_PATH"] = buildLibPath()
            ProcessExecutor.exec(pb, timeoutMs = PROBE_TIMEOUT_MS)
        } catch (e: Exception) {
            NativeCommandResult(-1, "", e.message ?: "Failed to execute ffmpeg")
        }
    }

    private fun buildLibPath(): String {
        val packagesDir = File(context.noBackupFilesDir, "youtubedl-android/packages")
        val candidates = buildList {
            nativeDir?.let { add(it) }
            add(File(packagesDir, "ffmpeg/usr/lib"))
            add(File(packagesDir, "python/usr/lib"))
        }
        return candidates.map { it.absolutePath }.distinct().joinToString(":")
    }

    companion object {
        private const val PROBE_TIMEOUT_MS = 25_000L
        private const val FFMPEG_TASK_WAIT_AFTER_EOF_MS = 10_000L

        fun parseCapabilities(
            versionLine: String,
            encodersOutput: String,
            decodersOutput: String,
            formatsOutput: String
        ): FfmpegCapabilities {
            val codecLine = Regex("""^\s*[VASD\.]{6}\s+([a-zA-Z0-9_\-]+)\s+""")
            val formatLine = Regex("""^\s*([DE\s]{2})\s+([a-zA-Z0-9_,.\-]+)\s+""")

            val encoders = encodersOutput.lineSequence()
                .mapNotNull { codecLine.find(it)?.groupValues?.get(1) }
                .toSet()
            val decoders = decodersOutput.lineSequence()
                .mapNotNull { codecLine.find(it)?.groupValues?.get(1) }
                .toSet()

            val muxers = mutableSetOf<String>()
            val demuxers = mutableSetOf<String>()
            formatsOutput.lineSequence().forEach { line ->
                val match = formatLine.find(line) ?: return@forEach
                val flags = match.groupValues[1]
                val names = match.groupValues[2].split(",")
                if (flags.contains('E')) muxers.addAll(names)
                if (flags.contains('D')) demuxers.addAll(names)
            }

            return FfmpegCapabilities(
                versionLine = versionLine,
                encoders = encoders,
                decoders = decoders,
                muxers = muxers,
                demuxers = demuxers
            )
        }
    }
}
