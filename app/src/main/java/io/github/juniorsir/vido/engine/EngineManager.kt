package io.github.juniorsir.vido.engine

import android.os.Build
import io.github.juniorsir.vido.core.model.EngineState
import io.github.juniorsir.vido.core.model.RuntimeHealth
import io.github.juniorsir.vido.data.local.DiagnosticDao
import io.github.juniorsir.vido.data.local.DiagnosticSnapshotEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EngineManager @Inject constructor(
    private val pythonRuntimeManager: PythonRuntimeManager,
    private val jsRuntimeManager: JavaScriptRuntimeManager,
    private val ffmpegManager: FFmpegManager,
    private val ffprobeManager: FFprobeManager,
    private val ytDlpManager: YtDlpManager,
    private val diagnosticsManager: EngineDiagnosticsManager,
    private val diagnosticDao: DiagnosticDao
) {
    private val initMutex = Mutex()
    private val _state = MutableStateFlow(EngineState(supportedAbis = Build.SUPPORTED_ABIS.toList()))
    val state: StateFlow<EngineState> = _state.asStateFlow()

    /**
     * Fast startup verification that checks native binaries & bundled version without
     * unpacking ~137 MB of Python/FFmpeg archives to disk until the user actually uses them.
     */
    suspend fun verifyStandbyOrInstalled(): EngineState = withContext(Dispatchers.IO) {
        initMutex.withLock {
            _state.update {
                it.copy(
                    isInitializing = true,
                    lastError = null,
                    supportedAbis = Build.SUPPORTED_ABIS.toList()
                )
            }

            val pythonStatus = pythonRuntimeManager.standbyStatus()
            val jsStatus = jsRuntimeManager.standbyStatus()
            val ffmpegStatus = ffmpegManager.standbyStatus()
            val ffprobeStatus = ffprobeManager.standbyStatus()
            val ytDlpStatus = ytDlpManager.standbyStatus()

            val ready = ytDlpStatus.health == RuntimeHealth.READY &&
                (pythonStatus.health == RuntimeHealth.READY || pythonStatus.health == RuntimeHealth.WARNING) &&
                ffmpegStatus.health == RuntimeHealth.READY

            val lastError = when {
                ready -> null
                ytDlpStatus.health == RuntimeHealth.FAILED -> ytDlpStatus.detail
                ffmpegStatus.health == RuntimeHealth.FAILED -> ffmpegStatus.detail
                else -> pythonStatus.detail
            }

            val standbyState = EngineState(
                isInitializing = false,
                isReady = ready,
                python = pythonStatus,
                ytDlp = ytDlpStatus,
                quickJs = jsStatus,
                ffmpeg = ffmpegStatus,
                ffprobe = ffprobeStatus,
                supportedAbis = Build.SUPPORTED_ABIS.toList(),
                capabilities = ffmpegManager.capabilities,
                lastError = lastError
            )
            _state.value = standbyState
            diagnosticsManager.log(
                "Engine",
                if (ready) "INFO" else "WARN",
                "Standby verification complete: isReady=$ready (pythonUnpacked=${ytDlpManager.isUnpacked()}, ffmpegUnpacked=${ffmpegManager.isModuleUnpacked()})"
            )
            standbyState
        }
    }

    fun refreshFromDisk() {
        val pythonStatus = pythonRuntimeManager.standbyStatus()
        val jsStatus = jsRuntimeManager.standbyStatus()
        val ffmpegStatus = ffmpegManager.standbyStatus()
        val ffprobeStatus = ffprobeManager.standbyStatus()
        val ytDlpStatus = ytDlpManager.standbyStatus()
        _state.value = EngineState(
            isInitializing = false,
            isReady = ytDlpStatus.health == RuntimeHealth.READY &&
                (pythonStatus.health == RuntimeHealth.READY || pythonStatus.health == RuntimeHealth.WARNING) &&
                ffmpegStatus.health == RuntimeHealth.READY,
            python = pythonStatus,
            ytDlp = ytDlpStatus,
            quickJs = jsStatus,
            ffmpeg = ffmpegStatus,
            ffprobe = ffprobeStatus,
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            capabilities = ffmpegManager.capabilities,
            lastError = null
        )
    }

    fun resetToStandby() {
        ffmpegManager.resetInitializationFlag()
        ytDlpManager.resetInitializationFlag()
        refreshFromDisk()
    }

    fun resetFfmpegToStandby() {
        ffmpegManager.resetInitializationFlag()
        refreshFromDisk()
    }

    suspend fun initializeAndVerify(force: Boolean = false): EngineState = withContext(Dispatchers.IO) {
        initMutex.withLock {
            if (!force && _state.value.isReady) return@withLock _state.value

            _state.update { it.copy(isInitializing = true, lastError = null, supportedAbis = Build.SUPPORTED_ABIS.toList()) }
            diagnosticsManager.log("Engine", "INFO", "Starting sequential runtime bootstrap (ABIs: ${Build.SUPPORTED_ABIS.joinToString()})")

            // 1. Unpack core python/yt-dlp runtime directories FIRST so shared libs (e.g., libandroid-support.so) exist before any direct binary probes.
            ytDlpManager.initYoutubeDl()

            // 2. Embedded CPython runtime
            _state.update { it.copy(python = it.python.copy(health = RuntimeHealth.CHECKING, detail = "Probing CPython runtime...")) }
            val pythonStatus = pythonRuntimeManager.verify()
            _state.update { it.copy(python = pythonStatus) }

            // 3. QuickJS JavaScript runtime
            _state.update { it.copy(quickJs = it.quickJs.copy(health = RuntimeHealth.CHECKING, detail = "Probing QuickJS runtime...")) }
            val jsStatus = jsRuntimeManager.verify()
            _state.update { it.copy(quickJs = jsStatus) }

            // 4. Native FFmpeg + capability matrix
            _state.update { it.copy(ffmpeg = it.ffmpeg.copy(health = RuntimeHealth.CHECKING, detail = "Checking FFmpeg encoders/decoders/formats...")) }
            val (ffmpegStatus, caps) = ffmpegManager.verifyAndProbeCapabilities()
            _state.update { it.copy(ffmpeg = ffmpegStatus, capabilities = caps) }

            // 5. Native FFprobe
            _state.update { it.copy(ffprobe = it.ffprobe.copy(health = RuntimeHealth.CHECKING, detail = "Probing FFprobe binary...")) }
            val ffprobeStatus = ffprobeManager.verify()
            _state.update { it.copy(ffprobe = ffprobeStatus) }

            // 6. Official yt-dlp engine
            _state.update { it.copy(ytDlp = it.ytDlp.copy(health = RuntimeHealth.CHECKING, detail = "Initializing yt-dlp...")) }
            val ytDlpStatus = ytDlpManager.verify()
            _state.update { it.copy(ytDlp = ytDlpStatus) }

            val ready = ytDlpStatus.health == RuntimeHealth.READY &&
                (pythonStatus.health == RuntimeHealth.READY || pythonStatus.health == RuntimeHealth.WARNING) &&
                ffmpegStatus.health == RuntimeHealth.READY

            val lastError = when {
                ready -> null
                ytDlpStatus.health == RuntimeHealth.FAILED -> ytDlpStatus.detail
                ffmpegStatus.health == RuntimeHealth.FAILED -> ffmpegStatus.detail
                else -> pythonStatus.detail
            }

            val finalState = EngineState(
                isInitializing = false,
                isReady = ready,
                python = pythonStatus,
                ytDlp = ytDlpStatus,
                quickJs = jsStatus,
                ffmpeg = ffmpegStatus,
                ffprobe = ffprobeStatus,
                supportedAbis = Build.SUPPORTED_ABIS.toList(),
                capabilities = caps,
                lastError = lastError
            )
            _state.value = finalState

            // Persist diagnostic snapshot in Room
            runCatching {
                diagnosticDao.upsertAll(
                    finalState.allComponents.map { c ->
                        DiagnosticSnapshotEntity(
                            componentName = c.name,
                            version = c.version,
                            resolvedPath = c.resolvedPath,
                            health = c.health.name,
                            detail = c.detail,
                            exitCode = c.exitCode,
                            checkedAtMillis = c.checkedAtMillis
                        )
                    }
                )
            }

            diagnosticsManager.log(
                "Engine",
                if (ready) "INFO" else "WARN",
                "Bootstrap finished: isReady=$ready"
            )
            finalState
        }
    }
}
