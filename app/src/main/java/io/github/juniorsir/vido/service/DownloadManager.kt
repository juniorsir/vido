package io.github.juniorsir.vido.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.core.util.StreamProgressAccumulator
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.data.local.PreferencesDataStore
import io.github.juniorsir.vido.data.repository.DownloadRepository
import io.github.juniorsir.vido.data.storage.MediaStoragePublisher
import io.github.juniorsir.vido.engine.EngineDiagnosticsManager
import io.github.juniorsir.vido.engine.EngineManager
import io.github.juniorsir.vido.engine.YouTubeBotCheckException
import io.github.juniorsir.vido.engine.YtDlpManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class QueueNotificationSummary(
    val activeCount: Int = 0,
    val title: String = "",
    val stageLabel: String = "",
    val progressPercent: Int = 0,
    val primaryTaskId: String? = null,
    val queuedCount: Int = 0,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long? = null
)

@Singleton
class DownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: DownloadRepository,
    private val preferencesDataStore: PreferencesDataStore,
    private val ytDlpManager: YtDlpManager,
    private val storagePublisher: MediaStoragePublisher,
    private val diagnostics: EngineDiagnosticsManager,
    private val engineManager: EngineManager,
    private val resultNotificationHelper: DownloadResultNotificationHelper
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scheduleMutex = Mutex()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pauseRequested = ConcurrentHashMap.newKeySet<String>()
    private val cancelRequested = ConcurrentHashMap.newKeySet<String>()

    private val _summary = MutableStateFlow(QueueNotificationSummary())
    val notificationSummary: StateFlow<QueueNotificationSummary> = _summary.asStateFlow()

    init {
        scope.launch {
            repository.pauseInterruptedTasks()
            val activeIds = repository.activeQueue.first().map { it.id }.toSet()
            storagePublisher.cleanupStaleWorkspaces(activeIds)
        }
    }

    suspend fun enqueueAndStart(task: DownloadTaskEntity) {
        repository.enqueue(task)
        updateSummaryForTask(task.title, "Queued", task.progressPercent.toInt(), task.id, queuedCount = 1)
        triggerForegroundService()
        dispatchPending()
    }

    suspend fun enqueueBatchAndStart(tasks: List<DownloadTaskEntity>) {
        if (tasks.isEmpty()) return
        repository.enqueueAll(tasks)
        _summary.value = QueueNotificationSummary(
            activeCount = tasks.size,
            title = tasks.first().title,
            stageLabel = "Queued",
            progressPercent = 0,
            primaryTaskId = tasks.first().id,
            queuedCount = tasks.size
        )
        triggerForegroundService()
        dispatchPending()
    }

    fun pause(taskId: String) {
        pauseRequested.add(taskId)
        ytDlpManager.cancelProcess(taskId)
        val runningJob = activeJobs[taskId]
        runningJob?.cancel()
        scope.launch {
            scheduleMutex.withLock {
                repository.updateStatus(taskId, DownloadStatus.PAUSED, null)
                val queuedCount = repository.getQueuedTasks().count { !activeJobs.containsKey(it.id) }
                refreshSummaryLocked(queuedCount)
            }
            dispatchPending()
        }
    }

    fun cancel(taskId: String) {
        cancelRequested.add(taskId)
        pauseRequested.remove(taskId)
        ytDlpManager.cancelProcess(taskId)
        val runningJob = activeJobs[taskId]
        runningJob?.cancel()
        scope.launch {
            scheduleMutex.withLock {
                storagePublisher.cleanupTaskWorkspace(taskId)
                repository.updateStatus(taskId, DownloadStatus.CANCELLED, null)
                val queuedCount = repository.getQueuedTasks().count { !activeJobs.containsKey(it.id) }
                refreshSummaryLocked(queuedCount)
            }
            dispatchPending()
        }
    }

    fun resumeOrRetry(taskId: String) {
        pauseRequested.remove(taskId)
        cancelRequested.remove(taskId)
        scope.launch {
            resultNotificationHelper.cancelTaskNotification(taskId)
            val existing = repository.getById(taskId)
            repository.updateStatus(taskId, DownloadStatus.QUEUED, null)
            if (existing != null) {
                updateSummaryForTask(existing.title, "Resuming", existing.progressPercent.toInt(), existing.id, queuedCount = 1)
            }
            triggerForegroundService()
            dispatchPending()
        }
    }

    fun cancelAllActive() {
        val ids = activeJobs.keys.toList()
        ids.forEach { cancel(it) }
    }

    fun dispatchPending() {
        scope.launch {
            scheduleMutex.withLock {
                val prefs = preferencesDataStore.preferencesFlow.first()
                val maxConcurrent = prefs.maxConcurrentDownloads.coerceIn(1, 4)
                val allQueued = repository.getQueuedTasks()
                    .filter { !activeJobs.containsKey(it.id) && !pauseRequested.contains(it.id) && !cancelRequested.contains(it.id) }

                val availableSlots = (maxConcurrent - activeJobs.size).coerceAtLeast(0)
                val toStart = allQueued.take(availableSlots)
                val remainingQueuedCount = (allQueued.size - toStart.size).coerceAtLeast(0)

                toStart.forEach { task ->
                    pauseRequested.remove(task.id)
                    cancelRequested.remove(task.id)
                    val job = scope.launch(start = CoroutineStart.LAZY) {
                        runSingleTask(task)
                    }
                    activeJobs[task.id] = job
                    job.invokeOnCompletion {
                        activeJobs.remove(task.id)
                        dispatchPending()
                    }
                    job.start()
                }
                refreshSummaryLocked(remainingQueuedCount)
                if (shouldAutoFreeFfmpeg(activeJobs.size, remainingQueuedCount, prefs.autoFreeFfmpeg)) {
                    val existingBytes = storagePublisher.getFfmpegRuntimeCacheBytes()
                    if (existingBytes > 0L) {
                        val freed = storagePublisher.clearFfmpegRuntimeCache()
                        engineManager.resetFfmpegToStandby()
                        if (freed > 0L) {
                            diagnostics.log(
                                "Storage",
                                "INFO",
                                "Auto-freed FFmpeg runtime (${MediaUtils.formatBytes(freed)}) after queue completed"
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun runSingleTask(task: DownloadTaskEntity) {
        val taskFinished = AtomicBoolean(false)
        try {
            runSingleTaskInternal(task, taskFinished)
        } catch (ce: CancellationException) {
            taskFinished.set(true)
            throw ce
        } catch (e: Exception) {
            taskFinished.set(true)
            val reason = e.message?.takeIf { it.isNotBlank() } ?: "Unexpected download error."
            diagnostics.log("Queue", "ERROR", "Task ${task.id} crashed unexpectedly: $reason")
            runCatching {
                repository.updateStatus(task.id, DownloadStatus.FAILED, reason)
                resultNotificationHelper.notifyDownloadFailed(task, reason)
            }
        }
    }

    private suspend fun runSingleTaskInternal(task: DownloadTaskEntity, taskFinished: AtomicBoolean) {
        val prefs = preferencesDataStore.preferencesFlow.first()

        // Guard against critically low disk space (< 50 MB)
        val freeBytes = storagePublisher.getAvailableBytes()
        if (freeBytes < 50L * 1024L * 1024L) {
            taskFinished.set(true)
            val reason = "Insufficient storage space (< 50 MB free)."
            repository.updateStatus(task.id, DownloadStatus.FAILED, reason)
            resultNotificationHelper.notifyDownloadFailed(task, reason)
            return
        }

        val workspace = storagePublisher.getTaskWorkspace(task.id)
        val baseName = task.outputFileName.substringBeforeLast(".").ifBlank { "vido_${task.id.take(8)}" }

        repository.updateProgress(task.id, DownloadStatus.DOWNLOADING, task.progressPercent, task.downloadedBytes, task.totalBytes, 0L, null)
        updateSummaryForTask(task.title, "Downloading", task.progressPercent.toInt(), task.id)

        var lastDbUpdate = 0L
        var attempt = 0
        var lastError: String? = null
        val progressMutex = Mutex()
        val progressAccumulator = StreamProgressAccumulator(initialEstimatedTotal = task.totalBytes)

        while (attempt <= prefs.maxRetries) {
            if (pauseRequested.contains(task.id) || cancelRequested.contains(task.id)) {
                taskFinished.set(true)
                return
            }

            val result = ytDlpManager.executeDownload(
                processId = task.id,
                url = task.sourceUrl,
                outputDir = workspace,
                outputBaseName = baseName,
                formatSelector = task.formatSelector,
                outputContainer = task.outputContainer,
                isAudioOnly = task.mediaKind == MediaKind.AUDIO_ONLY,
                downloadSubtitles = task.downloadSubtitles,
                subtitleLang = task.subtitleLang,
                embedMetadata = task.embedMetadata,
                embedThumbnail = task.embedThumbnail,
                preferStreamCopy = task.preferStreamCopy,
                sponsorBlockCategories = task.sponsorBlockCategories,
                preferences = prefs
            ) { rawProgress, _ ->
                if (taskFinished.get() || pauseRequested.contains(task.id) || cancelRequested.contains(task.id)) {
                    return@executeDownload
                }
                val progress = progressAccumulator.aggregate(rawProgress)
                val now = System.currentTimeMillis()
                val stage = when (progress.stageHint) {
                    "merging" -> DownloadStatus.MERGING
                    "converting" -> DownloadStatus.CONVERTING
                    else -> DownloadStatus.DOWNLOADING
                }
                val isStageBoundary = stage != DownloadStatus.DOWNLOADING ||
                    rawProgress.stageHint == "finished" ||
                    progress.percentage >= 100f
                if (now - lastDbUpdate > 350L || isStageBoundary) {
                    lastDbUpdate = now
                    scope.launch {
                        progressMutex.withLock {
                            if (taskFinished.get() || pauseRequested.contains(task.id) || cancelRequested.contains(task.id)) {
                                return@withLock
                            }
                            repository.updateProgress(
                                id = task.id,
                                status = stage,
                                progress = progress.percentage,
                                downloadedBytes = progress.downloadedBytes,
                                totalBytes = progress.totalBytes,
                                speedBytesPerSec = progress.speedBytesPerSec,
                                etaSeconds = progress.etaSeconds
                            )
                            val label = when (stage) {
                                DownloadStatus.MERGING -> "Merging streams"
                                DownloadStatus.CONVERTING -> "Converting media"
                                else -> "Downloading"
                            }
                            updateSummaryForTask(
                                title = task.title,
                                stage = label,
                                pct = progress.percentage.toInt(),
                                taskId = task.id,
                                speedBytesPerSec = progress.speedBytesPerSec,
                                etaSeconds = progress.etaSeconds,
                                downloadedBytes = progress.downloadedBytes,
                                totalBytes = progress.totalBytes
                            )
                        }
                    }
                }
            }

            if (pauseRequested.contains(task.id)) {
                taskFinished.set(true)
                repository.updateStatus(task.id, DownloadStatus.PAUSED, null)
                return
            }
            if (cancelRequested.contains(task.id)) {
                taskFinished.set(true)
                storagePublisher.cleanupTaskWorkspace(task.id)
                repository.updateStatus(task.id, DownloadStatus.CANCELLED, null)
                return
            }

            if (result.isSuccess) {
                taskFinished.set(true)
                val downloadedFile = result.getOrThrow()
                if (pauseRequested.contains(task.id)) {
                    repository.updateStatus(task.id, DownloadStatus.PAUSED, null)
                    return
                }
                if (cancelRequested.contains(task.id)) {
                    storagePublisher.cleanupTaskWorkspace(task.id)
                    repository.updateStatus(task.id, DownloadStatus.CANCELLED, null)
                    return
                }

                repository.updateStatus(task.id, DownloadStatus.PUBLISHING, null)
                updateSummaryForTask(task.title, "Saving to storage", 100, task.id)

                val finalExt = downloadedFile.extension.ifBlank { task.outputContainer }
                val publish = storagePublisher.publishFile(
                    sourceFile = downloadedFile,
                    desiredDisplayName = task.outputFileName,
                    ext = finalExt,
                    preferences = prefs
                )

                publish.fold(
                    onSuccess = { published ->
                        if (cancelRequested.contains(task.id)) {
                            // Task was cancelled while writing to MediaStore/SAF: roll back published file
                            storagePublisher.deletePublishedUri(published.uri)
                            storagePublisher.cleanupTaskWorkspace(task.id)
                            repository.updateStatus(task.id, DownloadStatus.CANCELLED, null)
                            return@fold
                        }
                        val completed = (repository.getById(task.id) ?: task).copy(
                            status = DownloadStatus.COMPLETED,
                            progressPercent = 100f,
                            downloadedBytes = published.sizeBytes,
                            totalBytes = published.sizeBytes,
                            speedBytesPerSec = 0L,
                            etaSeconds = null,
                            outputUri = published.uri,
                            outputDisplayPath = published.displayPath,
                            finalSizeBytes = published.sizeBytes,
                            outputContainer = finalExt,
                            errorMessage = null,
                            updatedAtMillis = System.currentTimeMillis(),
                            completedAtMillis = System.currentTimeMillis()
                        )
                        repository.update(completed)
                        storagePublisher.cleanupTaskWorkspace(task.id)
                        diagnostics.log("Queue", "INFO", "Published ${published.displayPath}")
                        resultNotificationHelper.notifyDownloadCompleted(completed)
                    },
                    onFailure = { err ->
                        val reason = "Storage publish failed: ${err.message}"
                        repository.updateStatus(task.id, DownloadStatus.FAILED, reason)
                        resultNotificationHelper.notifyDownloadFailed(task, reason)
                    }
                )
                return
            }

            val err = result.exceptionOrNull()
            if (err is CancellationException) {
                taskFinished.set(true)
                return
            }
            lastError = err?.message ?: "Unknown download error"
            if (err is YouTubeBotCheckException || YtDlpManager.isYouTubeBotCheckError(lastError)) {
                taskFinished.set(true)
                repository.updateStatus(task.id, DownloadStatus.FAILED, lastError)
                resultNotificationHelper.notifyDownloadFailed(task, lastError)
                return
            }
            attempt++
            if (attempt <= prefs.maxRetries) {
                progressMutex.withLock {
                    repository.incrementRetryCount(task.id, "Retrying ($attempt/${prefs.maxRetries})...")
                }
                delay(1500L * attempt)
            }
        }

        taskFinished.set(true)
        val finalError = lastError ?: "Download failed"
        repository.updateStatus(task.id, DownloadStatus.FAILED, finalError)
        resultNotificationHelper.notifyDownloadFailed(task, finalError)
    }

    private fun updateSummaryForTask(
        title: String,
        stage: String,
        pct: Int,
        taskId: String,
        queuedCount: Int = _summary.value.queuedCount,
        speedBytesPerSec: Long = 0L,
        etaSeconds: Long? = null,
        downloadedBytes: Long = 0L,
        totalBytes: Long? = null
    ) {
        _summary.value = QueueNotificationSummary(
            activeCount = activeJobs.size.coerceAtLeast(1),
            title = title,
            stageLabel = stage,
            progressPercent = pct.coerceIn(0, 100),
            primaryTaskId = taskId,
            queuedCount = queuedCount.coerceAtLeast(0),
            speedBytesPerSec = speedBytesPerSec,
            etaSeconds = etaSeconds,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes
        )
    }

    private fun refreshSummaryLocked(queuedCount: Int) {
        if (activeJobs.isEmpty()) {
            _summary.value = QueueNotificationSummary(
                activeCount = 0,
                queuedCount = queuedCount.coerceAtLeast(0)
            )
        } else {
            _summary.value = _summary.value.copy(
                activeCount = activeJobs.size,
                queuedCount = queuedCount.coerceAtLeast(0)
            )
        }
    }

    private fun triggerForegroundService() {
        runCatching {
            val intent = Intent(context, DownloadForegroundService::class.java).apply {
                action = DownloadForegroundService.ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { err ->
            diagnostics.log("Service", "WARN", "Could not promote foreground service: ${err.message}")
        }
    }

    companion object {
        internal fun shouldAutoFreeFfmpeg(
            activeCount: Int,
            queuedCount: Int,
            autoFreeEnabled: Boolean
        ): Boolean = autoFreeEnabled && activeCount <= 0 && queuedCount <= 0
    }
}
