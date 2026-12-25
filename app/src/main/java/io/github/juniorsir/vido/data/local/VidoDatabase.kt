package io.github.juniorsir.vido.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.MediaKind

class VidoTypeConverters {
    @TypeConverter
    fun fromStatus(value: DownloadStatus): String = value.name

    @TypeConverter
    fun toStatus(value: String): DownloadStatus =
        runCatching { DownloadStatus.valueOf(value) }.getOrDefault(DownloadStatus.FAILED)

    @TypeConverter
    fun fromMediaKind(value: MediaKind): String = value.name

    @TypeConverter
    fun toMediaKind(value: String): MediaKind =
        runCatching { MediaKind.valueOf(value) }.getOrDefault(MediaKind.COMBINED)
}

@Database(
    entities = [DownloadTaskEntity::class, DiagnosticSnapshotEntity::class],
    version = 3,
    exportSchema = false
)
@TypeConverters(VidoTypeConverters::class)
abstract class VidoDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun diagnosticDao(): DiagnosticDao
}
