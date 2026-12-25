package io.github.juniorsir.vido

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import io.github.juniorsir.vido.service.DownloadForegroundService
import io.github.juniorsir.vido.service.UpdateNotificationHelper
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
    fun `notify helpers respect POST_NOTIFICATIONS permission and post distinct actions`() {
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

        // Granted permission -> both notifications posted with distinct IDs and tap actions
        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(helper.notifyAppUpdateAvailable(sampleRelease("v1.2.0")))
        assertTrue(helper.notifyYtDlpUpdateAvailable("2026.12.25"))

        val appNotif = shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_APP_UPDATE)
        val ytNotif = shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_YTDLP_UPDATE)
        assertNotNull(appNotif)
        assertNotNull(ytNotif)

        val appPendingIntent = shadowOf(appNotif.contentIntent)
        val ytPendingIntent = shadowOf(ytNotif.contentIntent)
        assertEquals(UpdateNotificationHelper.ACTION_START_APP_UPDATE, appPendingIntent.savedIntent.action)
        assertEquals(UpdateNotificationHelper.ACTION_START_YTDLP_UPDATE, ytPendingIntent.savedIntent.action)

        // Verify distinct cancellation
        helper.cancelAppUpdateNotification()
        assertNull(shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_APP_UPDATE))
        assertNotNull(shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_YTDLP_UPDATE))

        helper.cancelYtDlpUpdateNotification()
        assertNull(shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_YTDLP_UPDATE))
    }

    @Test
    fun `app update notification falls back to release page copy when no apk asset exists`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val shadowNm = shadowOf(app.getSystemService(NotificationManager::class.java))
        val helper = UpdateNotificationHelper(app)

        assertTrue(helper.notifyAppUpdateAvailable(sampleRelease(tag = "v1.2.1", apkUrl = null)))
        val notif = shadowNm.getNotification(UpdateNotificationHelper.NOTIFICATION_ID_APP_UPDATE)
        assertNotNull(notif)
        val text = notif.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()
        assertEquals(app.getString(R.string.notification_app_update_body_no_apk), text)
    }
}
