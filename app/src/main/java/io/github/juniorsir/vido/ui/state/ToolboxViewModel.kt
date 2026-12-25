package io.github.juniorsir.vido.ui.state

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.juniorsir.vido.core.model.EngineState
import io.github.juniorsir.vido.core.model.MediaProbeInfo
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.data.local.PreferencesDataStore
import io.github.juniorsir.vido.data.storage.MediaStoragePublisher
import io.github.juniorsir.vido.engine.FFmpegManager
import io.github.juniorsir.vido.engine.FFprobeManager
import io.github.juniorsir.vido.engine.EngineManager
import io.github.juniorsir.vido.service.DownloadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class ToolboxUiState(
    val selectedFile: File? = null,
    val selectedDisplayName: String? = null,
    val isProbing: Boolean = false,
    val probeInfo: MediaProbeInfo? = null,
    val isProcessing: Boolean = false,
    val progressPercent: Float = 0f,
    val statusMessage: String? = null,
    val lastOutputPath: String? = null,
    val lastOutputUri: String? = null,
    val lastOutputExt: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class ToolboxViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engineManager: EngineManager,
    private val ffmpegManager: FFmpegManager,
    private val ffprobeManager: FFprobeManager,
    private val storagePublisher: MediaStoragePublisher,
    private val preferencesDataStore: PreferencesDataStore,
    private val downloadManager: DownloadManager
) : ViewModel() {

    val engineState: StateFlow<EngineState> = engineManager.state

    private val _uiState = MutableStateFlow(ToolboxUiState())
    val uiState: StateFlow<ToolboxUiState> = _uiState.asStateFlow()
    private val processingGuard = java.util.concurrent.atomic.AtomicBoolean(false)

    fun importMediaUri(uri: Uri) {
        viewModelScope.launch {
            // Delete previous working copy so large video imports never accumulate
            _uiState.value.selectedFile?.let { prev ->
                runCatching { if (prev.exists()) prev.delete() }
            }
            val displayName = resolveDisplayName(uri) ?: "selected_media"
            _uiState.update {
                it.copy(
                    isProbing = true,
                    selectedDisplayName = displayName,
                    errorMessage = null,
                    statusMessage = "Importing into app workspace...",
                    lastOutputPath = null,
                    lastOutputUri = null,
                    lastOutputExt = null
                )
            }

            storagePublisher.copyUriToWorkspace(uri, displayName).fold(
                onSuccess = { copied ->
                    _uiState.update { it.copy(selectedFile = copied, statusMessage = "Probing streams with FFprobe...") }
                    val probeResult = ffprobeManager.probeFile(copied)
                    probeResult.fold(
                        onSuccess = { info ->
                            _uiState.update {
                                it.copy(
                                    isProbing = false,
                                    probeInfo = info,
                                    statusMessage = "Ready · ${info.streams.size} stream(s) detected"
                                )
                            }
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    isProbing = false,
                                    probeInfo = null,
                                    statusMessage = "Imported locally (FFprobe unavailable: ${err.message})"
                                )
                            }
                        }
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isProbing = false,
                            errorMessage = err.message ?: "Failed to read selected media"
                        )
                    }
                }
            )
        }
    }

    fun extractAudio(targetFormat: String) {
        val input = _uiState.value.selectedFile ?: return
        val base = (_uiState.value.selectedDisplayName ?: input.name).substringBeforeLast(".")
        val ext = targetFormat.lowercase()
        val codecArgs = when (ext) {
            "mp3" -> listOf("-c:a", "libmp3lame", "-q:a", "2")
            "m4a", "aac" -> listOf("-c:a", "aac", "-b:a", "192k")
            "opus" -> listOf("-c:a", "libopus", "-b:a", "128k")
            "flac" -> listOf("-c:a", "flac")
            "wav" -> listOf("-c:a", "pcm_s16le")
            else -> listOf("-c:a", "copy")
        }
        val outFile = File(storagePublisher.getToolboxWorkspace(), "${MediaUtils.sanitizeFilename(base)}_audio.$ext")
        runOperation(
            label = "Extracting $ext audio...",
            args = listOf("-i", input.absolutePath, "-vn") + codecArgs + listOf(outFile.absolutePath),
            outputFile = outFile,
            outputExt = ext,
            desiredName = "${base}_audio"
        )
    }

    fun remuxStreamCopy(targetContainer: String) {
        val input = _uiState.value.selectedFile ?: return
        val base = (_uiState.value.selectedDisplayName ?: input.name).substringBeforeLast(".")
        val ext = targetContainer.lowercase()
        val outFile = File(storagePublisher.getToolboxWorkspace(), "${MediaUtils.sanitizeFilename(base)}_remux.$ext")
        val extraArgs = if (ext == "mp4") listOf("-movflags", "+faststart") else emptyList()
        runOperation(
            label = "Remuxing to $ext (stream copy)...",
            args = listOf("-i", input.absolutePath, "-c", "copy") + extraArgs + listOf(outFile.absolutePath),
            outputFile = outFile,
            outputExt = ext,
            desiredName = "${base}_remux"
        )
    }

    fun stripMetadata() {
        val input = _uiState.value.selectedFile ?: return
        val display = _uiState.value.selectedDisplayName ?: input.name
        val base = display.substringBeforeLast(".")
        val ext = input.extension.ifBlank { "mp4" }
        val outFile = File(storagePublisher.getToolboxWorkspace(), "${MediaUtils.sanitizeFilename(base)}_clean.$ext")
        runOperation(
            label = "Stripping metadata (stream copy)...",
            args = listOf("-i", input.absolutePath, "-map_metadata", "-1", "-c", "copy", outFile.absolutePath),
            outputFile = outFile,
            outputExt = ext,
            desiredName = "${base}_clean"
        )
    }

    private fun runOperation(
        label: String,
        args: List<String>,
        outputFile: File,
        outputExt: String,
        desiredName: String
    ) {
        if (!processingGuard.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(
                        isProcessing = true,
                        progressPercent = 0f,
                        statusMessage = label,
                        errorMessage = null,
                        lastOutputPath = null,
                        lastOutputUri = null,
                        lastOutputExt = null
                    )
                }
                val duration = _uiState.value.probeInfo?.durationSeconds
                val result = ffmpegManager.runFfmpegTask(args, duration) { pct, _ ->
                    _uiState.update { it.copy(progressPercent = pct) }
                }

                val prefs = preferencesDataStore.preferencesFlow.first()

                if (result.exitCode != 0 || !outputFile.exists()) {
                    cleanupPartialOutput(outputFile)
                    val freedNote = maybeAutoFreeFfmpeg(prefs.autoFreeFfmpeg)
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            statusMessage = freedNote ?: it.statusMessage,
                            errorMessage = "FFmpeg failed (exit=${result.exitCode}): ${result.stderr.take(220)}"
                        )
                    }
                    return@launch
                }

                _uiState.update { it.copy(progressPercent = 100f, statusMessage = "Publishing to storage...") }
                val publishResult = storagePublisher.publishFile(outputFile, desiredName, outputExt, prefs)
                val freedNote = maybeAutoFreeFfmpeg(prefs.autoFreeFfmpeg)
                publishResult.fold(
                    onSuccess = { published ->
                        cleanupPartialOutput(outputFile)
                        val statusSuffix = if (freedNote != null) " · $freedNote" else ""
                        _uiState.update {
                            it.copy(
                                isProcessing = false,
                                statusMessage = "Saved to ${published.displayPath}$statusSuffix",
                                lastOutputPath = published.displayPath,
                                lastOutputUri = published.uri,
                                lastOutputExt = outputExt
                            )
                        }
                    },
                    onFailure = { err ->
                        cleanupPartialOutput(outputFile)
                        _uiState.update {
                            it.copy(
                                isProcessing = false,
                                errorMessage = "Publish failed: ${err.message}"
                            )
                        }
                    }
                )
            } finally {
                processingGuard.set(false)
            }
        }
    }

    private suspend fun maybeAutoFreeFfmpeg(autoFreeEnabled: Boolean): String? {
        if (!autoFreeEnabled) return null
        val summary = downloadManager.notificationSummary.value
        if (summary.activeCount > 0 || summary.queuedCount > 0) return null
        return withContext(Dispatchers.IO) {
            if (storagePublisher.getFfmpegRuntimeCacheBytes() <= 0L) return@withContext null
            val freed = storagePublisher.clearFfmpegRuntimeCache()
            engineManager.resetFfmpegToStandby()
            if (freed > 0L) "Auto-freed FFmpeg (${MediaUtils.formatBytes(freed)})" else null
        }
    }

    companion object {
        internal fun cleanupPartialOutput(file: File): Boolean {
            return runCatching { file.exists() && file.delete() }.getOrDefault(false)
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
