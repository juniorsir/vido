package io.github.juniorsir.vido.data.repository

import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.data.local.DiagnosticDao
import io.github.juniorsir.vido.data.local.DiagnosticSnapshotEntity
import io.github.juniorsir.vido.data.local.DownloadDao
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadRepository @Inject constructor(
    private val downloadDao: DownloadDao,
    private val diagnosticDao: DiagnosticDao
) {
    val allTasks: Flow<List<DownloadTaskEntity>> = downloadDao.observeAll()
    val activeQueue: Flow<List<DownloadTaskEntity>> = downloadDao.observeActiveQueue()
    val history: Flow<List<DownloadTaskEntity>> = downloadDao.observeHistory()
    val diagnosticSnapshots: Flow<List<DiagnosticSnapshotEntity>> = diagnosticDao.observeAll()

    suspend fun getById(id: String): DownloadTaskEntity? = downloadDao.getById(id)

    suspend fun getQueuedTasks(): List<DownloadTaskEntity> = downloadDao.getQueuedTasks()

    suspend fun existsByUrl(url: String): Boolean = downloadDao.countByUrl(url.trim()) > 0

    suspend fun enqueue(task: DownloadTaskEntity) = downloadDao.upsert(task)

    suspend fun enqueueAll(tasks: List<DownloadTaskEntity>) = downloadDao.upsertAll(tasks)

    suspend fun update(task: DownloadTaskEntity) = downloadDao.update(task)

    suspend fun updateProgress(
        id: String,
        status: DownloadStatus,
        progress: Float,
        downloadedBytes: Long,
        totalBytes: Long?,
        speedBytesPerSec: Long,
        etaSeconds: Long?
    ) = downloadDao.updateProgress(id, status, progress, downloadedBytes, totalBytes, speedBytesPerSec, etaSeconds)

    suspend fun incrementRetryCount(id: String, errorMessage: String? = null) =
        downloadDao.incrementRetryCount(id, errorMessage)

    suspend fun updateStatus(id: String, status: DownloadStatus, errorMessage: String? = null) =
        downloadDao.updateStatus(id, status, errorMessage)

    suspend fun pauseInterruptedTasks(): Int = downloadDao.pauseInterruptedTasks()

    suspend fun deleteById(id: String) = downloadDao.deleteById(id)

    suspend fun clearCompleted() = downloadDao.clearCompletedAndCancelled()
}
