package io.github.juniorsir.vido.data.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import io.github.juniorsir.vido.core.model.AppPreferences
import io.github.juniorsir.vido.core.model.StorageMode
import io.github.juniorsir.vido.core.util.MediaUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class PublishedMedia(
    val uri: String,
    val displayPath: String,
    val sizeBytes: Long
)

data class RuntimeCacheSizes(
    val tempBytes: Long = 0L,
    val pythonBytes: Long = 0L,
    val ffmpegBytes: Long = 0L,
    val totalEngineBytes: Long = 0L
)

@Singleton
class MediaStoragePublisher @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun getTaskWorkspace(taskId: String): File {
        val dir = File(context.filesDir, "vido_media/tasks/$taskId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getToolboxWorkspace(): File {
        val dir = File(context.filesDir, "vido_media/toolbox")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getAvailableBytes(): Long {
        return try {
            val stat = StatFs(context.filesDir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            Long.MAX_VALUE
        }
    }

    fun cleanupTaskWorkspace(taskId: String) {
        runCatching {
            val dir = File(context.filesDir, "vido_media/tasks/$taskId")
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    fun cleanupToolboxWorkspace() {
        runCatching {
            val dir = File(context.filesDir, "vido_media/toolbox")
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    fun getRuntimeCacheSizes(): RuntimeCacheSizes {
        val tempBytes = getTemporaryCacheBytes()
        val ytDlpRoot = File(context.noBackupFilesDir, "youtubedl-android")
        if (!ytDlpRoot.exists()) {
            return RuntimeCacheSizes(tempBytes = tempBytes)
        }
        val pythonPath = File(ytDlpRoot, "packages/python").path
        val ytDlpPath = File(ytDlpRoot, "yt-dlp").path
        val ffmpegPath = File(ytDlpRoot, "packages/ffmpeg").path

        var pythonBytes = 0L
        var ffmpegBytes = 0L
        var totalEngineBytes = 0L

        ytDlpRoot.walkTopDown().forEach { file ->
            if (!file.isFile) return@forEach
            val len = file.length()
            totalEngineBytes += len
            val p = file.path
            when {
                isSameOrChild(p, ffmpegPath) -> ffmpegBytes += len
                isSameOrChild(p, pythonPath) || isSameOrChild(p, ytDlpPath) -> pythonBytes += len
            }
        }
        return RuntimeCacheSizes(
            tempBytes = tempBytes,
            pythonBytes = pythonBytes,
            ffmpegBytes = ffmpegBytes,
            totalEngineBytes = totalEngineBytes
        )
    }

    private fun isSameOrChild(path: String, rootPath: String): Boolean {
        return path == rootPath || (path.startsWith(rootPath) && path.getOrNull(rootPath.length) == File.separatorChar)
    }

    fun getTemporaryCacheBytes(): Long {
        val targets = listOf(
            File(context.filesDir, "vido_media/toolbox"),
            File(context.cacheDir, "diagnostics"),
            File(context.cacheDir, "image_cache")
        )
        return targets.sumOf { folderSizeBytes(it) }
    }

    fun getPythonRuntimeCacheBytes(): Long {
        val ytDlpRoot = File(context.noBackupFilesDir, "youtubedl-android")
        return folderSizeBytes(File(ytDlpRoot, "packages/python")) +
            folderSizeBytes(File(ytDlpRoot, "yt-dlp"))
    }

    fun getFfmpegRuntimeCacheBytes(): Long {
        return folderSizeBytes(File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg"))
    }

    fun getEngineRuntimeCacheBytes(): Long {
        return folderSizeBytes(File(context.noBackupFilesDir, "youtubedl-android"))
    }

    fun clearTemporaryCache(): Long {
        val before = getTemporaryCacheBytes()
        runCatching { File(context.filesDir, "vido_media/toolbox").deleteRecursively() }
        runCatching { File(context.cacheDir, "diagnostics").deleteRecursively() }
        runCatching { File(context.cacheDir, "image_cache").deleteRecursively() }
        return (before - getTemporaryCacheBytes()).coerceAtLeast(0L)
    }

    fun clearFfmpegRuntimeCache(): Long {
        val before = getFfmpegRuntimeCacheBytes()
        runCatching { File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg").deleteRecursively() }
        return (before - getFfmpegRuntimeCacheBytes()).coerceAtLeast(0L)
    }

    fun clearEngineRuntimeCache(): Long {
        val before = getEngineRuntimeCacheBytes()
        runCatching { File(context.noBackupFilesDir, "youtubedl-android").deleteRecursively() }
        return (before - getEngineRuntimeCacheBytes()).coerceAtLeast(0L)
    }

    fun cleanupStaleWorkspaces(activeTaskIds: Set<String>) {
        runCatching {
            val tasksRoot = File(context.filesDir, "vido_media/tasks")
            tasksRoot.listFiles()?.forEach { dir ->
                if (dir.isDirectory && dir.name !in activeTaskIds) {
                    val ageMs = System.currentTimeMillis() - dir.lastModified()
                    if (ageMs > 24L * 60L * 60L * 1000L) {
                        dir.deleteRecursively()
                    }
                }
            }
        }
    }

    private fun folderSizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun copyUriToWorkspace(sourceUri: Uri, fallbackName: String = "input_media"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = MediaUtils.sanitizeFilename(fallbackName)
                val outFile = File(getToolboxWorkspace(), "${System.currentTimeMillis()}_$safeName")
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IOException("Unable to read selected file URI.")
                outFile
            }
        }

    suspend fun publishFile(
        sourceFile: File,
        desiredDisplayName: String,
        ext: String,
        preferences: AppPreferences
    ): Result<PublishedMedia> = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            return@withContext Result.failure(IOException("Source output file is missing or empty."))
        }

        val cleanBase = MediaUtils.sanitizeFilename(desiredDisplayName.substringBeforeLast("."))
        val finalFileName = "$cleanBase.${ext.lowercase()}"
        val mimeType = MediaUtils.mimeTypeForExtension(ext)
        val isAudio = MediaUtils.isAudioExtension(ext)

        if (preferences.storageMode == StorageMode.SAF && !preferences.safTreeUri.isNullOrBlank()) {
            val safResult = publishToSaf(sourceFile, finalFileName, mimeType, Uri.parse(preferences.safTreeUri))
            if (safResult.isSuccess) return@withContext safResult
            // Fall through to MediaStore if SAF permission was revoked
        }

        publishToMediaStore(sourceFile, finalFileName, mimeType, isAudio)
    }

    private fun publishToSaf(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        treeUri: Uri
    ): Result<PublishedMedia> = runCatching {
        val tree = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IOException("SAF folder is no longer accessible.")
        val doc = tree.createFile(mimeType, fileName)
            ?: throw IOException("Could not create file in chosen SAF folder.")
        context.contentResolver.openOutputStream(doc.uri)?.use { out ->
            sourceFile.inputStream().use { input -> input.copyTo(out) }
        } ?: throw IOException("Could not open SAF output stream.")

        PublishedMedia(
            uri = doc.uri.toString(),
            displayPath = "${tree.name ?: "SAF Folder"}/$fileName",
            sizeBytes = sourceFile.length()
        )
    }

    private fun publishToMediaStore(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        isAudio: Boolean
    ): Result<PublishedMedia> = runCatching {
        val resolver = context.contentResolver
        val relativeFolder = if (isAudio) "${Environment.DIRECTORY_MUSIC}/Vido" else "${Environment.DIRECTORY_MOVIES}/Vido"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isAudio) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeFolder)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(collection, values)
                ?: throw IOException("MediaStore rejected insert for $fileName")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                } ?: throw IOException("Unable to open MediaStore output stream.")

                val publishValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(itemUri, publishValues, null, null)
            } catch (e: Exception) {
                resolver.delete(itemUri, null, null)
                throw e
            }

            PublishedMedia(
                uri = itemUri.toString(),
                displayPath = "$relativeFolder/$fileName",
                sizeBytes = sourceFile.length()
            )
        } else {
            @Suppress("DEPRECATION")
            val baseDir = Environment.getExternalStoragePublicDirectory(
                if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
            )
            val vidoDir = File(baseDir, "Vido").apply { mkdirs() }
            val dest = File(vidoDir, fileName)
            sourceFile.copyTo(dest, overwrite = true)
            val collection = if (isAudio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                @Suppress("DEPRECATION")
                put(MediaStore.MediaColumns.DATA, dest.absolutePath)
            }
            val itemUri = resolver.insert(collection, values) ?: Uri.fromFile(dest)
            PublishedMedia(
                uri = itemUri.toString(),
                displayPath = "$relativeFolder/$fileName",
                sizeBytes = dest.length()
            )
        }
    }

    suspend fun deletePublishedUri(uriString: String?) = withContext(Dispatchers.IO) {
        if (uriString.isNullOrBlank()) return@withContext
        runCatching {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "content") {
                context.contentResolver.delete(uri, null, null)
            } else if (uri.scheme == "file" && uri.path != null) {
                File(uri.path!!).delete()
            }
        }
    }
}
