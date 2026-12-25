package io.github.juniorsir.vido.core.util

import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import java.util.Locale

data class FormatStat(
    val label: String,
    val count: Int,
    val totalBytes: Long
)

data class HistoryStatsSnapshot(
    val totalSavedFiles: Int = 0,
    val totalStorageBytes: Long = 0L,
    val averageFileBytes: Long = 0L,
    val videoCount: Int = 0,
    val audioCount: Int = 0,
    val liveSpeedBytesPerSec: Long = 0L,
    val peakActiveSpeedBytesPerSec: Long = 0L,
    val activeDownloadingCount: Int = 0,
    val runtimeCacheBytes: Long = 0L,
    val topFormats: List<FormatStat> = emptyList()
)

object HistoryStatsCalculator {
    fun compute(
        historyItems: List<DownloadTaskEntity>,
        activeQueue: List<DownloadTaskEntity> = emptyList(),
        runtimeCacheBytes: Long = 0L
    ): HistoryStatsSnapshot {
        var totalStorage = 0L
        var videoCount = 0
        var audioCount = 0
        val formatMap = LinkedHashMap<String, Pair<Int, Long>>()

        for (task in historyItems) {
            val size = (task.finalSizeBytes ?: task.totalBytes ?: 0L).coerceAtLeast(0L)
            totalStorage += size

            val isAudio = task.mediaKind == MediaKind.AUDIO_ONLY ||
                MediaUtils.isAudioExtension(task.outputContainer)
            if (isAudio) audioCount++ else videoCount++

            val key = task.outputContainer.trim().uppercase(Locale.ROOT).ifBlank { "FILE" }
            val existing = formatMap[key]
            formatMap[key] = if (existing == null) {
                1 to size
            } else {
                (existing.first + 1) to (existing.second + size)
            }
        }

        val topFormats = formatMap.entries
            .map { (label, pair) -> FormatStat(label = label, count = pair.first, totalBytes = pair.second) }
            .sortedWith(compareByDescending<FormatStat> { it.count }.thenByDescending { it.totalBytes }.thenBy { it.label })
            .take(4)

        var liveSpeed = 0L
        var peakSpeed = 0L
        var downloadingCount = 0
        for (task in activeQueue) {
            if (task.status == DownloadStatus.DOWNLOADING ||
                task.status == DownloadStatus.MERGING ||
                task.status == DownloadStatus.CONVERTING
            ) {
                val speed = task.speedBytesPerSec.coerceAtLeast(0L)
                if (speed > 0L) {
                    liveSpeed += speed
                    if (speed > peakSpeed) peakSpeed = speed
                    downloadingCount++
                }
            }
        }

        val avgFileBytes = if (historyItems.isNotEmpty()) totalStorage / historyItems.size else 0L

        return HistoryStatsSnapshot(
            totalSavedFiles = historyItems.size,
            totalStorageBytes = totalStorage,
            averageFileBytes = avgFileBytes,
            videoCount = videoCount,
            audioCount = audioCount,
            liveSpeedBytesPerSec = liveSpeed,
            peakActiveSpeedBytesPerSec = peakSpeed,
            activeDownloadingCount = downloadingCount,
            runtimeCacheBytes = runtimeCacheBytes.coerceAtLeast(0L),
            topFormats = topFormats
        )
    }
}
