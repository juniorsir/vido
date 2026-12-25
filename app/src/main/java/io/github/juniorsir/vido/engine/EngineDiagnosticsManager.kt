package io.github.juniorsir.vido.engine

import android.os.Build
import io.github.juniorsir.vido.BuildConfig
import io.github.juniorsir.vido.core.model.DiagnosticLogEntry
import io.github.juniorsir.vido.core.model.EngineState
import io.github.juniorsir.vido.core.util.MediaUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EngineDiagnosticsManager @Inject constructor() {

    private val idGen = AtomicLong(1L)
    private val maxEntries = 250
    private val bufferLock = Any()
    private val ringBuffer = ArrayDeque<DiagnosticLogEntry>(maxEntries)
    private val _logs = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val logs: StateFlow<List<DiagnosticLogEntry>> = _logs.asStateFlow()

    fun log(component: String, level: String, message: String) {
        val sanitized = MediaUtils.redactLogLine(message)
        val entry = DiagnosticLogEntry(
            id = idGen.getAndIncrement(),
            timestampMillis = System.currentTimeMillis(),
            component = component,
            level = level,
            message = sanitized
        )
        val snapshot = synchronized(bufferLock) {
            ringBuffer.addFirst(entry)
            while (ringBuffer.size > maxEntries) {
                ringBuffer.removeLast()
            }
            ArrayList(ringBuffer)
        }
        _logs.value = snapshot
    }

    fun clearLogs() {
        synchronized(bufferLock) {
            ringBuffer.clear()
        }
        _logs.value = emptyList()
    }

    fun buildExportReport(engineState: EngineState): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)
        return buildString {
            appendLine("=== Vido Engine Diagnostics Report ===")
            appendLine("Generated: ${fmt.format(Date())}")
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android API: ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
            appendLine("Device ABIs: ${Build.SUPPORTED_ABIS.joinToString(", ")}")
            appendLine("youtubedl-android Wrapper: ${BuildConfig.YOUTUBEDL_ANDROID_VERSION}")
            appendLine("Runtime yt-dlp Updates Allowed: ${BuildConfig.ALLOW_RUNTIME_YTDLP_UPDATE}")
            appendLine()
            appendLine("--- Component Status ---")
            engineState.allComponents.forEach { c ->
                appendLine("[${c.health.name}] ${c.name}: version=${c.version ?: "n/a"} exit=${c.exitCode ?: "n/a"}")
                appendLine("  path=${c.resolvedPath ?: "n/a"}")
                appendLine("  detail=${MediaUtils.redactLogLine(c.detail)}")
            }
            appendLine()
            appendLine("--- FFmpeg Capabilities ---")
            val caps = engineState.capabilities
            appendLine("MP3=${caps.supportsMp3} AAC=${caps.supportsAac} Opus=${caps.supportsOpus} FLAC=${caps.supportsFlac} WAV=${caps.supportsWav}")
            appendLine("MP4=${caps.supportsMp4} MKV=${caps.supportsMkv} WebM=${caps.supportsWebm} M4A=${caps.supportsM4a}")
            appendLine("Counts: encoders=${caps.encoders.size} decoders=${caps.decoders.size} muxers=${caps.muxers.size} demuxers=${caps.demuxers.size}")
            appendLine()
            appendLine("--- Redacted Diagnostic Log (latest ${_logs.value.size}) ---")
            _logs.value.asReversed().forEach { entry ->
                appendLine("${fmt.format(Date(entry.timestampMillis))} [${entry.level}] [${entry.component}] ${entry.message}")
            }
        }
    }
}
