package io.github.juniorsir.vido

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.model.MediaMetadata
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.data.local.VidoDatabase
import io.github.juniorsir.vido.data.storage.MediaStoragePublisher
import io.github.juniorsir.vido.di.MIGRATION_1_2
import io.github.juniorsir.vido.di.MIGRATION_2_3
import io.github.juniorsir.vido.engine.BoundedOutputBuffer
import io.github.juniorsir.vido.engine.CookieStore
import io.github.juniorsir.vido.engine.EngineDiagnosticsManager
import io.github.juniorsir.vido.engine.FFmpegManager
import io.github.juniorsir.vido.engine.GitHubAppUpdateManager
import io.github.juniorsir.vido.engine.JavaScriptRuntimeManager
import io.github.juniorsir.vido.engine.ProcessExecutor
import io.github.juniorsir.vido.engine.YtDlpManager
import io.github.juniorsir.vido.service.DownloadForegroundService
import io.github.juniorsir.vido.service.DownloadManager
import io.github.juniorsir.vido.service.QueueNotificationSummary
import io.github.juniorsir.vido.ui.screens.isDashManifestUrl
import io.github.juniorsir.vido.ui.state.ToolboxViewModel
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditFixesTest {

    private lateinit var context: Context
    private lateinit var database: VidoDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, VidoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    // --- 1. BoundedOutputBuffer & ProcessExecutor ---

    @Test
    fun `bounded output buffer caps retained chars and marks truncation`() {
        val buf = BoundedOutputBuffer(maxChars = 16)
        buf.appendLine("0123456789")
        assertFalse(buf.wasTruncated())
        buf.appendLine("abcdefghij")
        assertTrue(buf.wasTruncated())
        val text = buf.toString()
        assertTrue(text.length <= 16)
        assertTrue(text.endsWith("abcdefghij"))

        val large = "X".repeat(64).toCharArray()
        buf.appendChunk(large, large.size)
        assertEquals(16, buf.toString().length)
        assertEquals("X".repeat(16), buf.toString())
    }

    @Test
    fun `process executor drains large stdout and stderr concurrently without deadlock`() {
        val payload = ByteArray(160 * 1024) { 'a'.code.toByte() }
        val errPayload = ByteArray(160 * 1024) { 'e'.code.toByte() }
        val fake = FakeProcess(
            stdoutBytes = payload,
            stderrBytes = errPayload,
            exitCode = 0,
            hangUntilDestroyed = false
        )

        val result = ProcessExecutor.awaitProcess(
            process = fake,
            timeoutMs = 5_000L,
            maxStreamChars = 32 * 1024
        )
        assertEquals(0, result.exitCode)
        assertEquals(32 * 1024, result.stdout.length)
        assertEquals(32 * 1024, result.stderr.length)
    }

    @Test
    fun `process executor terminates hung process and returns timeout exit code`() {
        val fake = FakeProcess(
            stdoutBytes = ByteArray(0),
            stderrBytes = ByteArray(0),
            exitCode = 0,
            hangUntilDestroyed = true
        )

        val result = ProcessExecutor.awaitProcess(
            process = fake,
            timeoutMs = 150L
        )
        assertEquals(ProcessExecutor.EXIT_CODE_TIMEOUT, result.exitCode)
        assertTrue(fake.destroyed.get())
        assertTrue(result.stderr.contains("timed out", ignoreCase = true))
    }

    // --- 2. EngineDiagnosticsManager ring buffer ---

    @Test
    fun `diagnostics ring buffer caps entries at 250 with newest first and redaction`() {
        val diagnostics = EngineDiagnosticsManager()
        repeat(260) { idx ->
            diagnostics.log(
                component = "Test",
                level = "INFO",
                message = "entry=$idx https://example.org/video?token=secret_$idx"
            )
        }
        val logs = diagnostics.logs.value
        assertEquals(250, logs.size)
        assertTrue(logs.first().message.contains("entry=259"))
        assertTrue(logs.last().message.contains("entry=10"))
        assertFalse(logs.first().message.contains("secret_259"))
    }

    // --- 3. YtDlpManager bounded LRU + TTL metadata cache ---

    @Test
    fun `ytdlp metadata cache enforces max 25 LRU entries and TTL expiry`() {
        val diagnostics = EngineDiagnosticsManager()
        val manager = YtDlpManager(
            context = context,
            ffmpegManager = FFmpegManager(context, diagnostics),
            jsRuntimeManager = JavaScriptRuntimeManager(context, diagnostics),
            cookieStore = CookieStore(context),
            diagnostics = diagnostics,
            okHttpClient = OkHttpClient()
        )
        val t0 = 1_000_000L

        for (i in 0 until YtDlpManager.MAX_METADATA_CACHE_ENTRIES) {
            manager.putCachedMetadata("k$i", dummyMetadata("k$i"), nowMs = t0)
        }
        assertEquals(YtDlpManager.MAX_METADATA_CACHE_ENTRIES, manager.metadataCacheSizeForTest())

        // Touch k0 so k1 becomes least-recently-used
        assertNotNull(manager.getCachedMetadata("k0", nowMs = t0 + 10L))
        manager.putCachedMetadata("k_new", dummyMetadata("k_new"), nowMs = t0 + 20L)

        assertEquals(YtDlpManager.MAX_METADATA_CACHE_ENTRIES, manager.metadataCacheSizeForTest())
        assertNotNull(manager.getCachedMetadata("k0", nowMs = t0 + 30L))
        assertNull(manager.getCachedMetadata("k1", nowMs = t0 + 30L))

        // Verify TTL expiration
        val afterTtl = t0 + 20L + YtDlpManager.METADATA_CACHE_TTL_MS + 1L
        assertNull(manager.getCachedMetadata("k_new", nowMs = afterTtl))
        assertEquals(0, manager.metadataCacheSizeForTest())
    }

    // --- 4. CookieStore cache & stale temp file cleanup ---

    @Test
    fun `cookie store caches status and clear deletes stale temp file`() = runTest {
        val store = CookieStore(context)
        val cookieDir = File(context.noBackupFilesDir, "cookies").apply { mkdirs() }
        val staleTmp = File(cookieDir, "cookies.txt.tmp").apply { writeText("stale") }

        val netscape = """
            # Netscape HTTP Cookie File
            .youtube.com	TRUE	/	TRUE	1893456000	SAPISID	abc123
            .youtube.com	TRUE	/	TRUE	1893456000	SID	xyz789
        """.trimIndent()
        val imported = store.importNetscapeText(netscape).getOrThrow()
        assertEquals(2, imported)

        val status1 = store.getStatus()
        val status2 = store.getStatus()
        assertTrue(status1.hasCookies)
        assertEquals(2, status1.cookieCount)
        assertEquals(status1, status2)
        assertNotNull(store.getValidCookieFile())

        staleTmp.writeText("stale-again")
        assertTrue(staleTmp.exists())
        store.clear()
        assertFalse(staleTmp.exists())
        assertFalse(store.getStatus().hasCookies)
        assertNull(store.getValidCookieFile())
    }

    // --- 5. MediaStoragePublisher single-pass getRuntimeCacheSizes ---

    @Test
    fun `getRuntimeCacheSizes accurately sums temp python ytdlp ffmpeg and other files in one pass`() {
        val publisher = MediaStoragePublisher(context)
        publisher.clearTemporaryCache()
        publisher.clearEngineRuntimeCache()

        val toolboxFile = File(publisher.getToolboxWorkspace(), "clip.tmp").apply { writeBytes(ByteArray(50)) }
        val ytRoot = File(context.noBackupFilesDir, "youtubedl-android")
        File(ytRoot, "packages/python/libpython.so").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(120))
        }
        File(ytRoot, "yt-dlp/yt-dlp").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(80))
        }
        File(ytRoot, "packages/ffmpeg/ffmpeg").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(300))
        }
        // Sibling directory with prefix collision check ("packages/ffmpeg_extra" must NOT count as ffmpeg)
        File(ytRoot, "packages/ffmpeg_extra/notes.bin").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(40))
        }

        val sizes = publisher.getRuntimeCacheSizes()
        assertEquals(50L, sizes.tempBytes)
        assertEquals(200L, sizes.pythonBytes)
        assertEquals(300L, sizes.ffmpegBytes)
        assertEquals(540L, sizes.totalEngineBytes)

        toolboxFile.delete()
        publisher.clearEngineRuntimeCache()
    }

    // --- 6. DownloadDao guarded progress & retry count ---

    @Test
    fun `guarded updateProgress and incrementRetryCount never overwrite paused cancelled failed or completed`() = runTest {
        val dao = database.downloadDao()
        val activeTask = sampleTask("t-active", DownloadStatus.DOWNLOADING)
        dao.upsert(activeTask)

        dao.updateProgress("t-active", DownloadStatus.MERGING, 75f, 750L, 1000L, 100L, 2L)
        val updatedActive = dao.getById("t-active")!!
        assertEquals(DownloadStatus.MERGING, updatedActive.status)
        assertEquals(75f, updatedActive.progressPercent, 0.001f)

        dao.incrementRetryCount("t-active", "Transient network error")
        val retried = dao.getById("t-active")!!
        assertEquals(DownloadStatus.DOWNLOADING, retried.status)
        assertEquals(1, retried.retryCount)
        assertEquals("Transient network error", retried.errorMessage)

        val protectedStatuses = listOf(
            DownloadStatus.PAUSED,
            DownloadStatus.CANCELLED,
            DownloadStatus.FAILED,
            DownloadStatus.COMPLETED
        )
        protectedStatuses.forEach { protectedStatus ->
            val id = "t-${protectedStatus.name.lowercase()}"
            dao.upsert(sampleTask(id, protectedStatus, progress = 42f, retryCount = 2))

            dao.updateProgress(id, DownloadStatus.DOWNLOADING, 99f, 990L, 1000L, 500L, 1L)
            dao.incrementRetryCount(id, "Late retry")

            val persisted = dao.getById(id)!!
            assertEquals("updateProgress leaked into $protectedStatus", protectedStatus, persisted.status)
            assertEquals(42f, persisted.progressPercent, 0.001f)
            assertEquals(2, persisted.retryCount)
        }
    }

    // --- 7. Room migrations 1->2 and 2->3 ---

    @Test
    fun `migrations 1 to 2 and 2 to 3 preserve rows and create timestamp indexes`() {
        val dbName = "migration_verify.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS download_tasks (
                                id TEXT NOT NULL PRIMARY KEY,
                                sourceUrl TEXT NOT NULL,
                                title TEXT NOT NULL,
                                uploader TEXT,
                                thumbnailUrl TEXT,
                                durationSeconds INTEGER,
                                mediaKind TEXT NOT NULL,
                                videoFormatId TEXT,
                                audioFormatId TEXT,
                                formatSelector TEXT NOT NULL,
                                outputContainer TEXT NOT NULL,
                                outputFileName TEXT NOT NULL,
                                qualityLabel TEXT NOT NULL,
                                codecSummary TEXT NOT NULL,
                                downloadSubtitles INTEGER NOT NULL,
                                subtitleLang TEXT,
                                embedMetadata INTEGER NOT NULL,
                                embedThumbnail INTEGER NOT NULL,
                                preferStreamCopy INTEGER NOT NULL,
                                status TEXT NOT NULL,
                                progressPercent REAL NOT NULL,
                                downloadedBytes INTEGER NOT NULL,
                                totalBytes INTEGER,
                                speedBytesPerSec INTEGER NOT NULL,
                                etaSeconds INTEGER,
                                retryCount INTEGER NOT NULL,
                                tempFilePath TEXT,
                                outputUri TEXT,
                                outputDisplayPath TEXT,
                                finalSizeBytes INTEGER,
                                errorMessage TEXT,
                                createdAtMillis INTEGER NOT NULL,
                                updatedAtMillis INTEGER NOT NULL,
                                completedAtMillis INTEGER
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_download_tasks_sourceUrl ON download_tasks(sourceUrl)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_download_tasks_status ON download_tasks(status)")
                        db.execSQL(
                            """
                            INSERT INTO download_tasks VALUES (
                                'legacy-1','https://example.org/v','Legacy Video',NULL,NULL,60,'VIDEO_ONLY',
                                '137','251','137+251','mp4','legacy.mp4','1080p','avc1',0,NULL,1,0,1,
                                'COMPLETED',100.0,1024,1024,0,NULL,0,NULL,'content://1','Movies/legacy.mp4',1024,NULL,
                                1000,2000,3000
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val db = helper.writableDatabase
        MIGRATION_1_2.migrate(db)
        MIGRATION_2_3.migrate(db)

        val indexes = mutableSetOf<String>()
        db.query("PRAGMA index_list(download_tasks)").use { cursor ->
            val nameCol = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                indexes.add(cursor.getString(nameCol))
            }
        }
        assertTrue(indexes.contains("index_download_tasks_createdAtMillis"))
        assertTrue(indexes.contains("index_download_tasks_completedAtMillis"))

        db.query("SELECT id, title, sponsorBlockCategories FROM download_tasks WHERE id = 'legacy-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("legacy-1", cursor.getString(0))
            assertEquals("Legacy Video", cursor.getString(1))
            assertEquals("", cursor.getString(2))
        }

        db.close()
        helper.close()
        context.deleteDatabase(dbName)
    }

    // --- 8. DownloadManager auto-free & ForegroundService throttle/stop guards ---

    @Test
    fun `shouldAutoFreeFfmpeg only returns true when enabled and fully idle`() {
        assertTrue(DownloadManager.shouldAutoFreeFfmpeg(activeCount = 0, queuedCount = 0, autoFreeEnabled = true))
        assertFalse(DownloadManager.shouldAutoFreeFfmpeg(activeCount = 1, queuedCount = 0, autoFreeEnabled = true))
        assertFalse(DownloadManager.shouldAutoFreeFfmpeg(activeCount = 0, queuedCount = 2, autoFreeEnabled = true))
        assertFalse(DownloadManager.shouldAutoFreeFfmpeg(activeCount = 0, queuedCount = 0, autoFreeEnabled = false))
    }

    @Test
    fun `foreground service stop and notification throttle helpers behave accurately`() {
        val queuedOnly = QueueNotificationSummary(activeCount = 0, queuedCount = 1, title = "Queued")
        val idle = QueueNotificationSummary(activeCount = 0, queuedCount = 0)
        assertFalse(DownloadForegroundService.shouldStopService(hasObservedActive = false, summary = idle))
        assertFalse(DownloadForegroundService.shouldStopService(hasObservedActive = true, summary = queuedOnly))
        assertTrue(DownloadForegroundService.shouldStopService(hasObservedActive = true, summary = idle))

        val s1 = QueueNotificationSummary(
            activeCount = 1,
            queuedCount = 0,
            primaryTaskId = "a",
            title = "Clip",
            stageLabel = "Downloading",
            progressPercent = 10
        )
        val s1TickFast = s1.copy(progressPercent = 12)
        val s1StageChanged = s1.copy(stageLabel = "Merging", progressPercent = 12)
        val s1Complete = s1.copy(progressPercent = 100)

        assertTrue(DownloadForegroundService.shouldPostNotification(null, s1, elapsedMs = 0L))
        assertFalse(DownloadForegroundService.shouldPostNotification(s1, s1TickFast, elapsedMs = 100L))
        assertTrue(DownloadForegroundService.shouldPostNotification(s1, s1TickFast, elapsedMs = 250L))
        assertFalse(DownloadForegroundService.shouldPostNotification(s1, s1, elapsedMs = 500L))
        assertTrue(DownloadForegroundService.shouldPostNotification(s1, s1StageChanged, elapsedMs = 20L))
        assertTrue(DownloadForegroundService.shouldPostNotification(s1, s1Complete, elapsedMs = 20L))
    }

    // --- 9. SemVer 2.0 pre-release comparison ---

    @Test
    fun `isNewerAppVersion follows SemVer 2 prerelease precedence and ignores build metadata`() {
        assertTrue(GitHubAppUpdateManager.isNewerAppVersion("1.0.0-rc.10", "1.0.0-rc.2"))
        assertTrue(GitHubAppUpdateManager.isNewerAppVersion("1.0.0", "1.0.0-rc.9"))
        assertTrue(GitHubAppUpdateManager.isNewerAppVersion("1.0.0-beta", "1.0.0-alpha.1"))
        assertTrue(GitHubAppUpdateManager.isNewerAppVersion("1.0.0-alpha.beta", "1.0.0-alpha.1"))
        assertTrue(GitHubAppUpdateManager.isNewerAppVersion("1.0.0-alpha.1", "1.0.0-alpha"))

        assertFalse(GitHubAppUpdateManager.isNewerAppVersion("1.0.0-rc.2", "1.0.0-rc.10"))
        assertFalse(GitHubAppUpdateManager.isNewerAppVersion("1.0.0+build.2", "1.0.0+build.1"))
    }

    // --- 10. MediaUtils.formatBytes bounds ---

    @Test
    fun `formatBytes handles null negative zero KB and huge TB PB EB values without crashing`() {
        assertEquals("Unknown size", MediaUtils.formatBytes(null))
        assertEquals("Unknown size", MediaUtils.formatBytes(-5L))
        assertEquals("0 B", MediaUtils.formatBytes(0L))
        assertEquals("1023 B", MediaUtils.formatBytes(1023L))
        assertEquals("1.0 KB", MediaUtils.formatBytes(1024L))
        assertEquals("1.0 TB", MediaUtils.formatBytes(1L shl 40))
        assertEquals("1.0 PB", MediaUtils.formatBytes(1L shl 50))
        assertEquals("8.0 EB", MediaUtils.formatBytes(Long.MAX_VALUE))
    }

    // --- 11. ToolboxViewModel.cleanupPartialOutput ---

    @Test
    fun `cleanupPartialOutput removes existing partial file and ignores missing file`() {
        val temp = File(context.cacheDir, "partial_test_${System.nanoTime()}.mp4")
        temp.writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(ToolboxViewModel.cleanupPartialOutput(temp))
        assertFalse(temp.exists())
        assertFalse(ToolboxViewModel.cleanupPartialOutput(temp))
    }

    // --- 12. DASH manifest URL detection ---

    @Test
    fun `isDashManifestUrl detects mpd URLs with query or fragment and skips hls or mp4`() {
        assertTrue(isDashManifestUrl("https://cdn.example.com/manifest.mpd"))
        assertTrue(isDashManifestUrl("https://cdn.example.com/manifest.MPD?token=abc#t=10"))
        assertFalse(isDashManifestUrl("https://cdn.example.com/master.m3u8?foo=bar"))
        assertFalse(isDashManifestUrl("https://cdn.example.com/video.mp4"))
        assertFalse(isDashManifestUrl("https://cdn.example.com/watch?next=file.mpd"))
    }

    private fun dummyMetadata(id: String) = MediaMetadata(
        id = id,
        sourceUrl = "https://example.org/$id",
        title = "Title $id",
        uploader = "Uploader",
        channelUrl = null,
        durationSeconds = 30L,
        thumbnailUrl = null,
        extractor = "generic"
    )

    private fun sampleTask(
        id: String,
        status: DownloadStatus,
        progress: Float = 0f,
        retryCount: Int = 0
    ) = DownloadTaskEntity(
        id = id,
        sourceUrl = "https://example.org/$id",
        title = "Task $id",
        uploader = "Creator",
        thumbnailUrl = null,
        durationSeconds = 60L,
        mediaKind = MediaKind.VIDEO_ONLY,
        videoFormatId = "137",
        audioFormatId = "251",
        formatSelector = "137+251/best",
        outputContainer = "mp4",
        outputFileName = "$id.mp4",
        qualityLabel = "1080p",
        codecSummary = "avc1 + opus",
        downloadSubtitles = false,
        subtitleLang = null,
        embedMetadata = true,
        embedThumbnail = false,
        preferStreamCopy = true,
        status = status,
        progressPercent = progress,
        retryCount = retryCount
    )

    private class FakeProcess(
        stdoutBytes: ByteArray,
        stderrBytes: ByteArray,
        private val exitCode: Int,
        private val hangUntilDestroyed: Boolean
    ) : Process() {
        val destroyed = AtomicBoolean(false)
        private val out = ByteArrayInputStream(stdoutBytes)
        private val err = ByteArrayInputStream(stderrBytes)
        private val stdin = ByteArrayOutputStream()

        override fun getOutputStream(): OutputStream = stdin
        override fun getInputStream(): InputStream = out
        override fun getErrorStream(): InputStream = err

        override fun waitFor(): Int {
            while (hangUntilDestroyed && !destroyed.get()) {
                Thread.sleep(10L)
            }
            return exitCode
        }

        override fun waitFor(timeout: Long, unit: TimeUnit): Boolean {
            if (!hangUntilDestroyed || destroyed.get()) return true
            val deadline = System.nanoTime() + unit.toNanos(timeout)
            while (!destroyed.get() && System.nanoTime() < deadline) {
                Thread.sleep(10L)
            }
            return destroyed.get()
        }

        override fun exitValue(): Int = exitCode

        override fun destroy() {
            destroyed.set(true)
        }

        override fun destroyForcibly(): Process {
            destroyed.set(true)
            return this
        }
    }
}
