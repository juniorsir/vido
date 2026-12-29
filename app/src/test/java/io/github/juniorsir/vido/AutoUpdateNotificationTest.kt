package io.github.juniorsir.vido

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import android.app.Notification
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.service.DownloadForegroundService
import io.github.juniorsir.vido.service.DownloadResultNotificationHelper
import io.github.juniorsir.vido.service.QueueNotificationSummary
import io.github.juniorsir.vido.service.UpdateNotificationHelper
import io.github.juniorsir.vido.ui.components.VidoToastTone
import io.github.juniorsir.vido.ui.components.classifyToastTone
import io.github.juniorsir.vido.ui.state.UpdateNotificationAction
import io.github.juniorsir.vido.ui.state.VidoMainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AutoUpdateNotificationTest {

    private fun sampleRelease(
        tag: String = "v1.2.0",
        apkUrl: String? = "https://github.com/juniorsir/vido/releases/download/v1.2.0/vido.apk"
    ) = GitHubAppRelease(
        repoSlug = "juniorsir/vido",
        tagName = tag,
        releaseTitle = "Vido $tag",
        releaseNotes = "Bug fixes",
        releasePageUrl = "https://github.com/juniorsir/vido/releases/tag/$tag",
        apkDownloadUrl = apkUrl,
        apkAssetName = if (apkUrl != null) "vido.apk" else null,
        apkSizeBytes = 12_000_000L,
        publishedAt = "2026-12-25T00:00:00Z"
    )

    @Test
    fun `shouldRunAutoCheck enforces cooldown boundary and resets on clock rollback`() {
        val cooldown = VidoMainViewModel.AUTO_UPDATE_CHECK_COOLDOWN_MS
        val base = 1_000_000L

        assertTrue(VidoMainViewModel.shouldRunAutoCheck(nowMs = base, lastCheckMs = 0L, cooldownMs = cooldown))
        assertFalse(VidoMainViewModel.shouldRunAutoCheck(nowMs = base + cooldown - 1L, lastCheckMs = base, cooldownMs = cooldown))
        assertTrue(VidoMainViewModel.shouldRunAutoCheck(nowMs = base + cooldown, lastCheckMs = base, cooldownMs = cooldown))
        assertTrue(VidoMainViewModel.shouldRunAutoCheck(nowMs = base - 500L, lastCheckMs = base, cooldownMs = cooldown))
    }

    @Test
    fun `shouldNotifyUpdate deduplicates notified and skipped versions`() {
        assertTrue(VidoMainViewModel.shouldNotifyUpdate("v1.2.0", lastNotifiedTag = null, skippedTag = null))
        assertTrue(VidoMainViewModel.shouldNotifyUpdate("v1.3.0", lastNotifiedTag = "v1.2.0", skippedTag = "v1.2.0"))
        assertFalse(VidoMainViewModel.shouldNotifyUpdate("v1.2.0", lastNotifiedTag = "v1.2.0", skippedTag = null))
        assertFalse(VidoMainViewModel.shouldNotifyUpdate("v1.2.0", lastNotifiedTag = null, skippedTag = "v1.2.0"))
        assertFalse(VidoMainViewModel.shouldNotifyUpdate("   ", lastNotifiedTag = null, skippedTag = null))
    }

    @Test
    fun `parseUpdateNotificationAction maps explicit intents and ignores unrelated ones`() {
        val appIntent = Intent().apply { action = UpdateNotificationHelper.ACTION_START_APP_UPDATE }
        val ytDlpIntent = Intent().apply { action = UpdateNotificationHelper.ACTION_START_YTDLP_UPDATE }
        val shareIntent = Intent().apply { action = Intent.ACTION_SEND }

        assertEquals(UpdateNotificationAction.APP_UPDATE, MainActivity.parseUpdateNotificationAction(appIntent))
        assertEquals(UpdateNotificationAction.YTDLP_UPDATE, MainActivity.parseUpdateNotificationAction(ytDlpIntent))
        assertNull(MainActivity.parseUpdateNotificationAction(shareIntent))
        assertNull(MainActivity.parseUpdateNotificationAction(null))
    }

    @Test
    fun `createNotificationChannels registers dedicated app updates channel`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        DownloadForegroundService.createNotificationChannels(app)

        val nm = app.getSystemService(NotificationManager::class.java)
        val channel = nm.getNotificationChannel(UpdateNotificationHelper.CHANNEL_APP_UPDATES)
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel.importance)
    }

    @Test
    fun `notify helpers respect POST_NOTIFICATIONS permission and merge into a single notification`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = shadowOf(app)
        val nm = app.getSystemService(NotificationManager::class.java)
        val shadowNm = shadowOf(nm)
        val helper = UpdateNotificationHelper(app)

        // Denied permission -> no notification posted
        shadowApp.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(helper.notifyAppUpdateAvailable(sampleRelease("v1.2.0")))
        assertFalse(helper.notifyYtDlpUpdateAvailable("2026.12.25"))
        assertTrue(shadowNm.allNotifications.isEmpty())

        // Granted permission -> app first, then engine upgrades the same single notification slot
        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(helper.notifyAppUpdateAvailable(sampleRelease("v1.2.0")))
        assertEquals(1, shadowNm.allNotifications.size)

        val appOnlyNotif = shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_UPDATE)
        assertNotNull(appOnlyNotif)
        assertEquals(
            app.getString(R.string.notification_update_unified_title),
            appOnlyNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        )
        assertEquals(1, appOnlyNotif.actions?.size)
        assertEquals(
            app.getString(R.string.notification_app_update_action),
            appOnlyNotif.actions[0].title.toString()
        )

        // Posting engine update must NOT create a second notification; it upgrades the shared card
        assertTrue(helper.notifyYtDlpUpdateAvailable("2026.12.25"))
        assertEquals(1, shadowNm.allNotifications.size)

        val combinedNotif = shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_UPDATE)
        assertNotNull(combinedNotif)
        assertEquals(
            app.getString(R.string.notification_update_unified_title),
            combinedNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        )
        assertEquals(
            app.getString(R.string.notification_subtext_combined_update),
            combinedNotif.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        )
        assertEquals(1, combinedNotif.actions?.size)
        assertEquals(
            app.getString(R.string.notification_update_all_action),
            combinedNotif.actions[0].title.toString()
        )
        assertEquals(
            UpdateNotificationHelper.ACTION_START_COMBINED_UPDATE,
            shadowOf(combinedNotif.actions[0].actionIntent).savedIntent.action
        )
        assertEquals(
            UpdateNotificationHelper.ACTION_START_COMBINED_UPDATE,
            shadowOf(combinedNotif.contentIntent).savedIntent.action
        )

        // Clearing app update keeps the engine update visible in the single slot
        helper.cancelAppUpdateNotification()
        assertEquals(1, shadowNm.allNotifications.size)
        val engineOnlyNotif = shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_UPDATE)
        assertNotNull(engineOnlyNotif)
        assertEquals(
            app.getString(R.string.notification_subtext_engine_update),
            engineOnlyNotif.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        )
        assertEquals(1, engineOnlyNotif.actions?.size)
        assertEquals(
            app.getString(R.string.notification_ytdlp_update_action),
            engineOnlyNotif.actions[0].title.toString()
        )

        // Clearing engine update removes the notification completely
        helper.cancelYtDlpUpdateNotification()
        assertNull(shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_UPDATE))
        assertTrue(shadowNm.allNotifications.isEmpty())
    }

    @Test
    fun `app update notification falls back to release page copy when no apk asset exists`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val shadowNm = shadowOf(app.getSystemService(NotificationManager::class.java))
        val helper = UpdateNotificationHelper(app)

        assertTrue(helper.notifyAppUpdateAvailable(sampleRelease(tag = "v1.2.1", apkUrl = null)))
        val notif = shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_UPDATE)
        assertNotNull(notif)
        val text = notif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        assertEquals(app.getString(R.string.notification_app_update_body_no_apk, "v1.2.1"), text)
        assertEquals(R.drawable.ic_stat_vido_update, notif.smallIcon.resId)
        assertEquals(1, notif.actions?.size)
        assertEquals(app.getString(R.string.notification_app_update_view_action), notif.actions[0].title.toString())
    }

    @Test
    fun `update notifications show clean service intents, live progress bar, and Tap to install completion alert`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val shadowNm = shadowOf(app.getSystemService(NotificationManager::class.java))
        val helper = UpdateNotificationHelper(app)

        val release = sampleRelease("v1.3.0")
        assertTrue(helper.notifyAppUpdateAvailable(release))
        val appNotif = shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_UPDATE)
        assertEquals(R.drawable.ic_stat_vido_update, appNotif.smallIcon.resId)
        assertEquals(
            UpdateNotificationHelper.ACTION_START_APP_UPDATE,
            shadowOf(appNotif.contentIntent).savedIntent.action
        )
        assertEquals(
            io.github.juniorsir.vido.service.AppUpdateForegroundService::class.java.name,
            shadowOf(appNotif.contentIntent).savedIntent.component?.className
        )
        assertEquals(
            app.getString(R.string.notification_app_update_action),
            appNotif.actions[0].title.toString()
        )

        // Progress notification updates the same slot with a determinate progress bar
        helper.notifyProgress(statusText = "Downloading Vido v1.3.0 · 48%", progressPercent = 48, indeterminate = false)
        val progressNotif = shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_UPDATE)
        assertEquals(48, progressNotif.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(100, progressNotif.extras.getInt(Notification.EXTRA_PROGRESS_MAX))
        assertFalse(progressNotif.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))

        // Completion alert switches to "Update ready to install" with "Tap to install" action
        val tempApk = java.io.File(app.cacheDir, "test-update.apk").apply { writeText("apk") }
        try {
            assertTrue(helper.notifyApkReadyToInstall(release, tempApk))
            val readyNotif = shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_UPDATE)
            assertEquals(app.getString(R.string.notification_update_ready_title), readyNotif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
            assertEquals(1, readyNotif.actions?.size)
            assertEquals(app.getString(R.string.notification_update_tap_to_install), readyNotif.actions[0].title.toString())
            assertNotNull(readyNotif.contentIntent)
        } finally {
            tempApk.delete()
        }
    }

    @Test
    fun `download result notifier posts completed and failed cards with distinct icons and actions`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadowApp = shadowOf(app)
        val shadowNm = shadowOf(app.getSystemService(NotificationManager::class.java))
        val notifier = DownloadResultNotificationHelper(app)

        val completedTask = DownloadTaskEntity(
            id = "task-done-1",
            sourceUrl = "https://example.com/video",
            title = "Sample Clip",
            uploader = null,
            thumbnailUrl = null,
            durationSeconds = 120L,
            mediaKind = MediaKind.COMBINED,
            videoFormatId = "137",
            audioFormatId = "140",
            formatSelector = "best",
            outputContainer = "mp4",
            outputFileName = "sample.mp4",
            qualityLabel = "1080p",
            codecSummary = "H.264 / AAC",
            downloadSubtitles = false,
            subtitleLang = null,
            embedMetadata = true,
            embedThumbnail = true,
            preferStreamCopy = true,
            status = DownloadStatus.COMPLETED,
            outputUri = "content://media/external/video/media/42",
            outputDisplayPath = "Movies/Vido/sample.mp4",
            finalSizeBytes = 10_485_760L,
            totalBytes = 10_485_760L
        )
        val failedTask = completedTask.copy(
            id = "task-fail-1",
            title = "Broken Clip",
            status = DownloadStatus.FAILED,
            outputUri = null,
            outputDisplayPath = null
        )

        shadowApp.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(notifier.notifyDownloadCompleted(completedTask))
        assertFalse(notifier.notifyDownloadFailed(failedTask, "Network timeout"))
        assertTrue(shadowNm.allNotifications.isEmpty())

        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(notifier.notifyDownloadCompleted(completedTask))
        assertTrue(notifier.notifyDownloadFailed(failedTask, "Network timeout\nextra detail"))

        val doneNotif = shadowNm.getNotification(DownloadResultNotificationHelper.notificationIdForTask(completedTask.id))
        assertNotNull(doneNotif)
        assertEquals(R.drawable.ic_stat_vido_done, doneNotif.smallIcon.resId)
        assertEquals(app.getString(R.string.notification_subtext_saved), doneNotif.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        assertTrue(doneNotif.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().contains("Movies/Vido/sample.mp4"))
        assertEquals(2, doneNotif.actions.size)
        assertEquals(app.getString(R.string.notification_action_play), doneNotif.actions[0].title.toString())
        assertEquals(app.getString(R.string.notification_action_share), doneNotif.actions[1].title.toString())

        val failNotif = shadowNm.getNotification(DownloadResultNotificationHelper.notificationIdForTask(failedTask.id))
        assertNotNull(failNotif)
        assertEquals(R.drawable.ic_stat_vido_alert, failNotif.smallIcon.resId)
        assertEquals(app.getString(R.string.notification_subtext_failed), failNotif.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        assertTrue(failNotif.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().contains("Network timeout"))
        assertEquals(1, failNotif.actions.size)
        assertEquals(app.getString(R.string.notification_action_retry), failNotif.actions[0].title.toString())
    }

    @Test
    fun `parseDownloadNotificationAction maps history queue and retry intents`() {
        val historyIntent = Intent().apply { action = DownloadResultNotificationHelper.ACTION_OPEN_HISTORY }
        val queueIntent = Intent().apply { action = DownloadResultNotificationHelper.ACTION_OPEN_QUEUE }
        val retryIntent = Intent().apply { action = DownloadResultNotificationHelper.ACTION_RETRY_TASK }

        assertEquals(DownloadNotificationActionKind.OPEN_HISTORY, MainActivity.parseDownloadNotificationAction(historyIntent))
        assertEquals(DownloadNotificationActionKind.OPEN_QUEUE, MainActivity.parseDownloadNotificationAction(queueIntent))
        assertEquals(DownloadNotificationActionKind.RETRY_TASK, MainActivity.parseDownloadNotificationAction(retryIntent))
        assertNull(MainActivity.parseDownloadNotificationAction(Intent().apply { action = Intent.ACTION_VIEW }))
    }

    @Test
    fun `progress formatter builds structured collapsed and expanded strings`() {
        val summary = QueueNotificationSummary(
            activeCount = 2,
            queuedCount = 3,
            title = "Demo Video",
            stageLabel = "Downloading",
            progressPercent = 42,
            speedBytesPerSec = 2_097_152L,
            etaSeconds = 18L,
            downloadedBytes = 10_485_760L,
            totalBytes = 25_165_824L
        )
        assertEquals("2 active", DownloadForegroundService.formatQueueSubText(summary, "Queue"))
        val collapsed = DownloadForegroundService.formatCollapsedSubtitle(summary, "Downloading")
        assertTrue(collapsed.contains("42%"))
        assertTrue(collapsed.contains("2.0 MB/s"))
        assertTrue(collapsed.contains("18s left"))

        val expanded = DownloadForegroundService.formatExpandedDetails(summary, "Downloading")
        assertTrue(expanded.contains("10.0 MB / 24.0 MB"))
        assertTrue(expanded.contains("2 active · 3 queued"))
    }

    @Test
    fun `classifyToastTone separates success error and info messages`() {
        assertEquals(VidoToastTone.SUCCESS, classifyToastTone("Saved 3 YouTube cookies locally"))
        assertEquals(VidoToastTone.SUCCESS, classifyToastTone("APK verified via SHA-256 — ready to install"))
        assertEquals(VidoToastTone.ERROR, classifyToastTone("Could not read selected cookies.txt file"))
        assertEquals(VidoToastTone.ERROR, classifyToastTone("Enter a valid domain (e.g. youtube.com)"))
        assertEquals(VidoToastTone.INFO, classifyToastTone("Processing shared link..."))
    }
}
