package io.github.juniorsir.vido.engine

import android.content.Context
import io.github.juniorsir.vido.core.model.EngineComponentStatus
import io.github.juniorsir.vido.core.model.MediaProbeInfo
import io.github.juniorsir.vido.core.model.RuntimeHealth
import io.github.juniorsir.vido.core.model.StreamProbeInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FFprobeManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ffmpegManager: FFmpegManager,
    private val diagnostics: EngineDiagnosticsManager
) {
    private val nativeDir: File?
        get() = context.applicationInfo.nativeLibraryDir?.takeIf { it.isNotBlank() }?.let { File(it) }
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun resolveFFprobeBinary(): File? {
        val candidates = buildList {
            nativeDir?.let { add(File(it, "libffprobe.so")) }
            add(File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/bin/ffprobe"))
        }
        return candidates.firstOrNull { it.exists() }
    }

    fun standbyStatus(): EngineComponentStatus {
        val bin = resolveFFprobeBinary()
        val libReady = ffmpegManager.isModuleUnpacked()
        val archive = nativeDir?.let { File(it, "libffmpeg.zip.so") }
        val available = bin != null && (libReady || archive?.exists() == true)
        return EngineComponentStatus(
            name = "FFprobe",
            version = if (available) "bundled" else null,
            resolvedPath = bin?.absolutePath ?: nativeDir?.absolutePath,
            health = if (available) RuntimeHealth.READY else RuntimeHealth.FAILED,
            detail = when {
                !available -> "FFprobe binary not found in nativeLibraryDir."
                libReady -> "Stream probing libraries unpacked and ready."
                else -> "On-demand · unpacks only when inspecting local media streams."
            }
        )
    }

    suspend fun verify(): EngineComponentStatus = withContext(Dispatchers.IO) {
        ffmpegManager.initModule()
        val bin = resolveFFprobeBinary()
        if (bin == null) {
            diagnostics.log("FFprobe", "WARN", "libffprobe.so not found in ${nativeDir?.absolutePath ?: "null"}")
            return@withContext EngineComponentStatus(
                name = "FFprobe",
                version = null,
                resolvedPath = nativeDir?.absolutePath,
                health = RuntimeHealth.FAILED,
                detail = "FFprobe binary not found in nativeLibraryDir."
            )
        }

        val res = execRaw(bin, listOf("-version"))
        val versionLine = (res.stdout + "\n" + res.stderr).lineSequence()
            .firstOrNull { it.startsWith("ffprobe version") }
            ?.trim()

        if (res.exitCode == 0 && versionLine != null) {
            val shortVer = versionLine.removePrefix("ffprobe version ").substringBefore(" ")
            diagnostics.log("FFprobe", "INFO", "Verified ffprobe $shortVer at ${bin.absolutePath}")
            return@withContext EngineComponentStatus(
                name = "FFprobe",
                version = shortVer,
                resolvedPath = bin.absolutePath,
                health = RuntimeHealth.READY,
                detail = "JSON stream probing ready for media inspection and verification.",
                exitCode = 0
            )
        }

        return@withContext EngineComponentStatus(
            name = "FFprobe",
            version = null,
            resolvedPath = bin.absolutePath,
            health = RuntimeHealth.FAILED,
            detail = "ffprobe -version failed (exit=${res.exitCode}): ${res.stderr.take(200)}",
            exitCode = res.exitCode
        )
    }

    suspend fun probeFile(file: File): Result<MediaProbeInfo> = withContext(Dispatchers.IO) {
        ffmpegManager.initModule()
        val bin = resolveFFprobeBinary()
            ?: return@withContext Result.failure(IllegalStateException("FFprobe binary unavailable"))

        val res = execRaw(
            bin,
            listOf("-v", "quiet", "-print_format", "json", "-show_format", "-show_streams", file.absolutePath)
        )
        if (res.exitCode != 0 || res.stdout.isBlank()) {
            return@withContext Result.failure(IllegalStateException("FFprobe failed (exit=${res.exitCode}): ${res.stderr.ifBlank { "empty output" }}"))
        }

        return@withContext runCatching { parseProbeJson(res.stdout, file.name) }
    }

    private fun execRaw(bin: File, args: List<String>): NativeCommandResult {
        return try {
            val pb = ProcessBuilder(listOf(bin.absolutePath) + args)
            val packagesDir = File(context.noBackupFilesDir, "youtubedl-android/packages")
            pb.environment()["LD_LIBRARY_PATH"] = buildList {
                nativeDir?.let { add(it.absolutePath) }
                add(File(packagesDir, "ffmpeg/usr/lib").absolutePath)
                add(File(packagesDir, "python/usr/lib").absolutePath)
            }.distinct().joinToString(":")
            ProcessExecutor.exec(pb, timeoutMs = 20_000L)
        } catch (e: Exception) {
            NativeCommandResult(-1, "", e.message ?: "ffprobe execution failed")
        }
    }

    fun parseProbeJson(raw: String, fileName: String): MediaProbeInfo {
        val root = json.parseToJsonElement(raw).jsonObject
        val format = root["format"] as? JsonObject
        val streamsArr = root["streams"] as? JsonArray ?: JsonArray(emptyList())

        val streams = streamsArr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val tags = (obj["tags"] as? JsonObject)
            StreamProbeInfo(
                index = obj["index"]?.jsonPrimitive?.intOrNull ?: 0,
                codecType = obj["codec_type"]?.jsonPrimitive?.contentOrNull ?: "unknown",
                codecName = obj["codec_name"]?.jsonPrimitive?.contentOrNull ?: "unknown",
                width = obj["width"]?.jsonPrimitive?.intOrNull,
                height = obj["height"]?.jsonPrimitive?.intOrNull,
                sampleRate = obj["sample_rate"]?.jsonPrimitive?.contentOrNull,
                channels = obj["channels"]?.jsonPrimitive?.intOrNull,
                bitRate = obj["bit_rate"]?.jsonPrimitive?.longOrNull,
                language = tags?.get("language")?.jsonPrimitive?.contentOrNull
            )
        }

        val formatTags = (format?.get("tags") as? JsonObject)?.entries?.associate {
            it.key to (it.value.jsonPrimitive.contentOrNull ?: "")
        }.orEmpty()

        return MediaProbeInfo(
            fileName = fileName,
            formatName = format?.get("format_name")?.jsonPrimitive?.contentOrNull ?: "unknown",
            durationSeconds = format?.get("duration")?.jsonPrimitive?.doubleOrNull,
            sizeBytes = format?.get("size")?.jsonPrimitive?.longOrNull,
            bitRate = format?.get("bit_rate")?.jsonPrimitive?.longOrNull,
            streams = streams,
            tags = formatTags
        )
    }
}
