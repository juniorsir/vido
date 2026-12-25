package io.github.juniorsir.vido.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import io.github.juniorsir.vido.core.model.DownloadStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM download_tasks ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query(
        "SELECT * FROM download_tasks WHERE status IN ('QUEUED','FETCHING','DOWNLOADING','MERGING','CONVERTING','PUBLISHING','PAUSED','FAILED') ORDER BY createdAtMillis DESC"
    )
    fun observeActiveQueue(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE status = 'COMPLETED' ORDER BY completedAtMillis DESC")
    fun observeHistory(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE status = 'QUEUED' ORDER BY createdAtMillis ASC")
    suspend fun getQueuedTasks(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadTaskEntity?

    @Query("SELECT COUNT(*) FROM download_tasks WHERE sourceUrl = :url AND status != 'CANCELLED'")
    suspend fun countByUrl(url: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: DownloadTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tasks: List<DownloadTaskEntity>)

    @Update
    suspend fun update(task: DownloadTaskEntity)

    @Query(
        "UPDATE download_tasks SET status = :status, progressPercent = :progress, downloadedBytes = :downloaded, totalBytes = :total, speedBytesPerSec = :speed, etaSeconds = :eta, updatedAtMillis = :updatedAt WHERE id = :id AND status IN ('QUEUED','FETCHING','DOWNLOADING','MERGING','CONVERTING','PUBLISHING')"
    )
    suspend fun updateProgress(
        id: String,
        status: DownloadStatus,
        progress: Float,
        downloaded: Long,
        total: Long?,
        speed: Long,
        eta: Long?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE download_tasks SET status = 'DOWNLOADING', retryCount = retryCount + 1, errorMessage = :error, speedBytesPerSec = 0, etaSeconds = NULL, updatedAtMillis = :updatedAt WHERE id = :id AND status IN ('QUEUED','FETCHING','DOWNLOADING','MERGING','CONVERTING','PUBLISHING')"
    )
    suspend fun incrementRetryCount(
        id: String,
        error: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE download_tasks SET status = :status, errorMessage = :error, speedBytesPerSec = 0, etaSeconds = NULL, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateStatus(
        id: String,
        status: DownloadStatus,
        error: String? = null,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE download_tasks SET status = 'PAUSED', speedBytesPerSec = 0, etaSeconds = NULL, errorMessage = 'Interrupted — tap Resume to continue', updatedAtMillis = :updatedAt WHERE status IN ('FETCHING','DOWNLOADING','MERGING','CONVERTING','PUBLISHING')"
    )
    suspend fun pauseInterruptedTasks(updatedAt: Long = System.currentTimeMillis()): Int

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM download_tasks WHERE status IN ('COMPLETED','CANCELLED')")
    suspend fun clearCompletedAndCancelled()
}

@Dao
interface DiagnosticDao {
    @Query("SELECT * FROM diagnostic_snapshots ORDER BY componentName ASC")
    fun observeAll(): Flow<List<DiagnosticSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DiagnosticSnapshotEntity>)
}
