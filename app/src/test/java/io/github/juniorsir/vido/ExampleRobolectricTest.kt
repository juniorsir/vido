package io.github.juniorsir.vido

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.data.local.VidoDatabase
import io.github.juniorsir.vido.data.storage.MediaStoragePublisher
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var database: VidoDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, VidoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `app label matches Vido`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Vido", context.getString(R.string.app_name))
    }

    @Test
    fun `room queue lifecycle and interrupted recovery work cleanly`() = runTest {
        val dao = database.downloadDao()
        val task = DownloadTaskEntity(
            id = "task-1",
            sourceUrl = "https://example.org/watch?v=1",
            title = "Authorized Clip",
            uploader = "Studio",
            thumbnailUrl = null,
            durationSeconds = 120L,
            mediaKind = MediaKind.VIDEO_ONLY,
            videoFormatId = "137",
            audioFormatId = "251",
            formatSelector = "137+251/best",
            outputContainer = "mp4",
            outputFileName = "authorized_clip.mp4",
            qualityLabel = "1080p",
            codecSummary = "avc1 + opus",
            downloadSubtitles = false,
            subtitleLang = null,
            embedMetadata = true,
            embedThumbnail = false,
            preferStreamCopy = true,
            sponsorBlockCategories = "sponsor,intro",
            status = DownloadStatus.DOWNLOADING
        )
        dao.upsert(task)
        assertEquals(1, dao.countByUrl(task.sourceUrl))
        assertEquals("sponsor,intro", dao.getById(task.id)?.sponsorBlockCategories)

        val pausedCount = dao.pauseInterruptedTasks()
        assertEquals(1, pausedCount)

        val queue = dao.observeActiveQueue().first()
        assertEquals(DownloadStatus.PAUSED, queue.first().status)

        dao.updateStatus(task.id, DownloadStatus.COMPLETED)
        val history = dao.observeHistory().first()
        assertTrue(history.any { it.id == task.id })
    }

    @Test
    fun `unpacked runtime cache starts at 0 B and selective ffmpeg cleanup leaves python intact`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val publisher = MediaStoragePublisher(context)
        publisher.clearEngineRuntimeCache()

        assertEquals(0L, publisher.getPythonRuntimeCacheBytes())
        assertEquals(0L, publisher.getFfmpegRuntimeCacheBytes())
        assertEquals(0L, publisher.getEngineRuntimeCacheBytes())

        val ytRoot = File(context.noBackupFilesDir, "youtubedl-android")
        val pyFile = File(ytRoot, "packages/python/libpython.so").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(128))
        }
        val ffFile = File(ytRoot, "packages/ffmpeg/ffmpeg.bin").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(256))
        }

        assertEquals(128L, publisher.getPythonRuntimeCacheBytes())
        assertEquals(256L, publisher.getFfmpegRuntimeCacheBytes())

        val freed = publisher.clearFfmpegRuntimeCache()
        assertEquals(256L, freed)
        assertEquals(0L, publisher.getFfmpegRuntimeCacheBytes())
        assertEquals(128L, publisher.getPythonRuntimeCacheBytes())
        assertTrue(pyFile.exists())
        assertTrue(!ffFile.exists())

        publisher.clearEngineRuntimeCache()
        assertEquals(0L, publisher.getEngineRuntimeCacheBytes())
    }
}
