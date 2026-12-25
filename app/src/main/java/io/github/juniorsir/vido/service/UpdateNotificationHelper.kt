package io.github.juniorsir.vido.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.juniorsir.vido.MainActivity
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Posts and cancels status-bar notifications for GitHub app releases and yt-dlp engine updates.
 * Tapping either notification launches [MainActivity] with an explicit action extra that
 * opens the matching popup and immediately starts downloading & verifying the update.
 */
@Singleton
class UpdateNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun notifyAppUpdateAvailable(release: GitHubAppRelease): Boolean {
        if (!canPostNotifications(context)) return false
        createNotificationChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_START_APP_UPDATE
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_APP_UPDATE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyRes = if (!release.apkDownloadUrl.isNullOrBlank()) {
            R.string.notification_app_update_body
        } else {
            R.string.notification_app_update_body_no_apk
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(context.getString(R.string.notification_app_update_title, release.tagName))
            .setContentText(context.getString(bodyRes))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_APP_UPDATE, notification)
            true
        }.getOrDefault(false)
    }

    fun notifyYtDlpUpdateAvailable(latestVersion: String): Boolean {
        if (!canPostNotifications(context)) return false
        createNotificationChannel(context)

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_START_YTDLP_UPDATE
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_YTDLP_UPDATE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(context.getString(R.string.notification_ytdlp_update_title))
            .setContentText(context.getString(R.string.notification_ytdlp_update_body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_YTDLP_UPDATE, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelAppUpdateNotification() {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_APP_UPDATE)
        }
    }

    fun cancelYtDlpUpdateNotification() {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID_YTDLP_UPDATE)
        }
    }

    companion object {
        const val CHANNEL_APP_UPDATES = "vido_app_updates"
        const val NOTIFICATION_ID_APP_UPDATE = 4210
        const val NOTIFICATION_ID_YTDLP_UPDATE = 4211

        const val ACTION_START_APP_UPDATE = "io.github.juniorsir.vido.action.START_APP_UPDATE"
        const val ACTION_START_YTDLP_UPDATE = "io.github.juniorsir.vido.action.START_YTDLP_UPDATE"

        fun createNotificationChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_APP_UPDATES,
                context.getString(R.string.notification_channel_app_updates),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_app_updates_desc)
            }
            manager.createNotificationChannel(channel)
        }

        fun canPostNotifications(context: Context): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return false
            }
            return NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }
}
