package io.github.juniorsir.vido.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.MediaKind

@Entity(
    tableName = "download_tasks",
    indices = [
        Index(value = ["sourceUrl"]),
        Index(value = ["status"]),
        Index(value = ["createdAtMillis"]),
        Index(value = ["completedAtMillis"])
    ]
)
data class DownloadTaskEntity(
    @PrimaryKey val id: String,
    val sourceUrl: String,
    val title: String,
    val uploader: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long?,
    val mediaKind: MediaKind,
    val videoFormatId: String?,
    val audioFormatId: String?,
    val formatSelector: String,
    val outputContainer: String,
    val outputFileName: String,
    val qualityLabel: String,
    val codecSummary: String,
    val downloadSubtitles: Boolean,
    val subtitleLang: String?,
    val embedMetadata: Boolean,
    val embedThumbnail: Boolean,
    val preferStreamCopy: Boolean,
    val status: DownloadStatus,
    val progressPercent: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long? = null,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val retryCount: Int = 0,
    val tempFilePath: String? = null,
    val outputUri: String? = null,
    val outputDisplayPath: String? = null,
    val finalSizeBytes: Long? = null,
    val errorMessage: String? = null,
    val sponsorBlockCategories: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null
)

@Entity(tableName = "diagnostic_snapshots")
data class DiagnosticSnapshotEntity(
    @PrimaryKey val componentName: String,
    val version: String?,
    val resolvedPath: String?,
    val health: String,
    val detail: String,
    val exitCode: Int?,
    val checkedAtMillis: Long = System.currentTimeMillis()
)
