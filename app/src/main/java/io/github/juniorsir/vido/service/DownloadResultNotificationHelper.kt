package io.github.juniorsir.vido.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.juniorsir.vido.MainActivity
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Posts rich expandable completion and failure notifications on the download-updates channel,
 * reusing Vido's custom monochrome V-play status-bar silhouettes and safe permission gating.
 */
@Singleton
class DownloadResultNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun notifyDownloadCompleted(task: DownloadTaskEntity): Boolean {
        if (!UpdateNotificationHelper.canPostNotifications(context)) return false
        DownloadForegroundService.createNotificationChannels(context)

        val notificationId = notificationIdForTask(task.id)
        val displayTitle = task.title.ifBlank { task.outputFileName.ifBlank { "Saved media" } }
        val sizeText = MediaUtils.formatBytes(task.finalSizeBytes?.takeIf { it > 0L } ?: task.totalBytes)
        val formatLabel = task.outputContainer.ifBlank { "media" }.uppercase(Locale.ROOT)
        val location = task.outputDisplayPath?.takeIf { it.isNotBlank() }

        val collapsedText = buildString {
            append(displayTitle)
            if (sizeText != "Unknown size") {
                append(" · ")
                append(sizeText)
            }
        }
        val expandedText = buildString {
            append(displayTitle)
            append('\n')
            append(formatLabel)
            if (sizeText != "Unknown size") {
                append(" · ")
                append(sizeText)
            }
            if (location != null) {
                append("\nSaved to ")
                append(location)
            }
        }

        val openHistoryPi = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_HISTORY
                putExtra(EXTRA_TASK_ID, task.id)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, DownloadForegroundService.CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_vido_done)
            .setColor(ContextCompat.getColor(context, R.color.vido_notification_success))
            .setContentTitle(context.getString(R.string.notification_download_completed_title))
            .setContentText(collapsedText)
            .setSubText(context.getString(R.string.notification_subtext_saved))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(context.getString(R.string.notification_download_completed_title))
                    .bigText(expandedText)
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(openHistoryPi)

        val parsedUri = task.outputUri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (parsedUri != null) {
            val mimeType = MediaUtils.mimeTypeForExtension(task.outputContainer)
            val playIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(parsedUri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val playPi = PendingIntent.getActivity(
                context,
                notificationId + PLAY_REQUEST_OFFSET,
                playIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                R.drawable.ic_notif_play,
                context.getString(R.string.notification_action_play),
                playPi
            )

            val shareIntent = Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, parsedUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },
                context.getString(R.string.notification_action_share)
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val sharePi = PendingIntent.getActivity(
                context,
                notificationId + SHARE_REQUEST_OFFSET,
                shareIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                R.drawable.ic_notif_share,
                context.getString(R.string.notification_action_share),
                sharePi
            )
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        }.getOrDefault(false)
    }

    fun notifyDownloadFailed(task: DownloadTaskEntity, reason: String?): Boolean {
        if (!UpdateNotificationHelper.canPostNotifications(context)) return false
        DownloadForegroundService.createNotificationChannels(context)

        val notificationId = notificationIdForTask(task.id)
        val displayTitle = task.title.ifBlank { task.outputFileName.ifBlank { "Download task" } }
        val cleanReason = sanitizeFailureReason(reason)
            ?: context.getString(R.string.notification_download_failed_default)

        val collapsedText = "$displayTitle · $cleanReason"
        val expandedText = "$displayTitle\n$cleanReason"

        val openQueuePi = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_QUEUE
                putExtra(EXTRA_TASK_ID, task.id)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val retryPi = PendingIntent.getActivity(
            context,
            notificationId + RETRY_REQUEST_OFFSET,
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_RETRY_TASK
                putExtra(EXTRA_TASK_ID, task.id)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, DownloadForegroundService.CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_vido_alert)
            .setColor(ContextCompat.getColor(context, R.color.vido_notification_error))
            .setContentTitle(context.getString(R.string.notification_download_failed_title))
            .setContentText(collapsedText)
            .setSubText(context.getString(R.string.notification_subtext_failed))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(context.getString(R.string.notification_download_failed_title))
                    .bigText(expandedText)
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setAutoCancel(true)
            .setContentIntent(openQueuePi)
            .addAction(
                R.drawable.ic_notif_retry,
                context.getString(R.string.notification_action_retry),
                retryPi
            )
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelTaskNotification(taskId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationIdForTask(taskId))
        }
    }

    companion object {
        const val ACTION_OPEN_HISTORY = "io.github.juniorsir.vido.action.OPEN_HISTORY"
        const val ACTION_OPEN_QUEUE = "io.github.juniorsir.vido.action.OPEN_QUEUE"
        const val ACTION_RETRY_TASK = "io.github.juniorsir.vido.action.RETRY_TASK"
        const val EXTRA_TASK_ID = "extra_task_id"

        private const val BASE_NOTIFICATION_ID = 4300
        private const val PLAY_REQUEST_OFFSET = 10000
        private const val SHARE_REQUEST_OFFSET = 20000
        private const val RETRY_REQUEST_OFFSET = 30000

        internal fun notificationIdForTask(taskId: String): Int =
            BASE_NOTIFICATION_ID + (taskId.hashCode() and 0x0FFF)

        internal fun sanitizeFailureReason(raw: String?): String? {
            val cleaned = raw
                ?.lineSequence()
                ?.map { it.trim() }
                ?.firstOrNull { it.isNotEmpty() }
                ?.take(220)
                ?: return null
            return cleaned.takeIf { it.isNotBlank() }
        }
    }
}
