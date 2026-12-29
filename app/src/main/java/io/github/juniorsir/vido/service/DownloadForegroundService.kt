package io.github.juniorsir.vido.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.juniorsir.vido.MainActivity
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.util.MediaUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class DownloadForegroundService : Service() {

    @Inject lateinit var downloadManager: DownloadManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null
    private var hasObservedActive = false
    private var isInForeground = false
    private var idleStopJob: Job? = null
    private var lastNotifyAtMs = 0L
    private var lastNotifiedSummary: QueueNotificationSummary? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels(this)
        // Always satisfy Android's startForegroundService() contract immediately inside onCreate()
        // before observing the summary StateFlow (which starts with activeCount == 0).
        promoteToForeground(buildProgressNotification(QueueNotificationSummary(activeCount = 1)))

        serviceScope.launch {
            downloadManager.notificationSummary.collectLatest { summary ->
                if (summary.activeCount > 0 || summary.queuedCount > 0) {
                    if (summary.activeCount > 0) {
                        hasObservedActive = true
                    }
                    idleStopJob?.cancel()
                    idleStopJob = null
                    val now = System.currentTimeMillis()
                    if (!isInForeground) {
                        val notification = buildProgressNotification(summary)
                        promoteToForeground(notification)
                        lastNotifyAtMs = now
                        lastNotifiedSummary = summary
                    } else if (shouldPostNotification(lastNotifiedSummary, summary, now - lastNotifyAtMs)) {
                        val notification = buildProgressNotification(summary)
                        val manager = getSystemService(NotificationManager::class.java)
                        manager?.notify(NOTIFICATION_ID, notification)
                        lastNotifyAtMs = now
                        lastNotifiedSummary = summary
                    }
                } else if (shouldStopService(hasObservedActive, summary)) {
                    stopServiceCleanly()
                } else {
                    // Grace window so queued tasks have time to spin up on IO before stopping.
                    idleStopJob?.cancel()
                    idleStopJob = serviceScope.launch {
                        delay(2_500L)
                        val latest = downloadManager.notificationSummary.value
                        if (!hasObservedActive && latest.activeCount <= 0 && latest.queuedCount <= 0) {
                            stopServiceCleanly()
                        }
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!isInForeground) {
            promoteToForeground(buildProgressNotification(downloadManager.notificationSummary.value))
        }
        when (intent?.action) {
            ACTION_PAUSE -> {
                intent.getStringExtra(EXTRA_TASK_ID)?.let { downloadManager.pause(it) }
                return START_NOT_STICKY
            }
            ACTION_CANCEL -> {
                intent.getStringExtra(EXTRA_TASK_ID)?.let { downloadManager.cancel(it) }
                return START_NOT_STICKY
            }
            ACTION_CANCEL_ALL -> {
                downloadManager.cancelAllActive()
                return START_NOT_STICKY
            }
            else -> {
                acquireWakeLock()
                val summary = downloadManager.notificationSummary.value
                promoteToForeground(buildProgressNotification(summary))
                downloadManager.dispatchPending()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        idleStopJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(notification: Notification) {
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)
        if (started) {
            isInForeground = true
        }
    }

    private fun stopServiceCleanly() {
        idleStopJob?.cancel()
        idleStopJob = null
        releaseWakeLock()
        if (isInForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isInForeground = false
        }
        stopSelf()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Vido::DownloadWakeLock").apply {
            setReferenceCounted(false)
            acquire(60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
    }

    private fun buildProgressNotification(summary: QueueNotificationSummary): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (summary.title.isNotBlank()) {
            summary.title
        } else {
            getString(R.string.notification_download_preparing_title)
        }
        val stage = summary.stageLabel.ifBlank { getString(R.string.notification_download_starting) }
        val collapsedSubtitle = formatCollapsedSubtitle(summary, stage)
        val expandedDetails = formatExpandedDetails(summary, stage)
        val subText = formatQueueSubText(summary, getString(R.string.notification_subtext_queue))

        val builder = NotificationCompat.Builder(this, CHANNEL_ACTIVE_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setColor(ContextCompat.getColor(this, R.color.vido_notification_accent))
            .setContentTitle(title)
            .setContentText(collapsedSubtitle)
            .setSubText(subText)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(expandedDetails)
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, summary.progressPercent, summary.progressPercent <= 0)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        val taskId = summary.primaryTaskId
        if (taskId != null) {
            val pausePi = PendingIntent.getService(
                this,
                1,
                Intent(this, DownloadForegroundService::class.java).apply {
                    action = ACTION_PAUSE
                    putExtra(EXTRA_TASK_ID, taskId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cancelPi = PendingIntent.getService(
                this,
                2,
                Intent(this, DownloadForegroundService::class.java).apply {
                    action = ACTION_CANCEL
                    putExtra(EXTRA_TASK_ID, taskId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_notif_pause, getString(R.string.action_pause), pausePi)
            builder.addAction(R.drawable.ic_notif_cancel, getString(R.string.action_cancel), cancelPi)
        }

        return builder.build()
    }

    companion object {
        const val CHANNEL_ACTIVE_DOWNLOADS = "vido_active_downloads"
        const val CHANNEL_UPDATES = "vido_download_updates"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "io.github.juniorsir.vido.action.START_DOWNLOADS"
        const val ACTION_PAUSE = "io.github.juniorsir.vido.action.PAUSE_TASK"
        const val ACTION_CANCEL = "io.github.juniorsir.vido.action.CANCEL_TASK"
        const val ACTION_CANCEL_ALL = "io.github.juniorsir.vido.action.CANCEL_ALL"
        const val EXTRA_TASK_ID = "extra_task_id"
        private const val NOTIFY_MIN_INTERVAL_MS = 250L

        internal fun shouldStopService(
            hasObservedActive: Boolean,
            summary: QueueNotificationSummary
        ): Boolean = hasObservedActive && summary.activeCount <= 0 && summary.queuedCount <= 0

        internal fun shouldPostNotification(
            previous: QueueNotificationSummary?,
            next: QueueNotificationSummary,
            elapsedMs: Long
        ): Boolean {
            if (previous == null) return true
            if (previous.primaryTaskId != next.primaryTaskId ||
                previous.title != next.title ||
                previous.stageLabel != next.stageLabel ||
                previous.activeCount != next.activeCount ||
                previous.queuedCount != next.queuedCount ||
                next.progressPercent >= 100
            ) {
                return true
            }
            return elapsedMs >= NOTIFY_MIN_INTERVAL_MS && (
                previous.progressPercent != next.progressPercent ||
                    previous.speedBytesPerSec != next.speedBytesPerSec ||
                    previous.etaSeconds != next.etaSeconds
                )
        }

        internal fun formatQueueSubText(
            summary: QueueNotificationSummary,
            defaultLabel: String
        ): String = when {
            summary.activeCount > 1 -> "${summary.activeCount} active"
            summary.queuedCount > 0 -> "${summary.queuedCount} waiting"
            else -> defaultLabel
        }

        internal fun formatCollapsedSubtitle(
            summary: QueueNotificationSummary,
            stage: String
        ): String {
            val parts = mutableListOf<String>()
            if (summary.progressPercent in 1..99 && stage.equals("Downloading", ignoreCase = true)) {
                parts += "${summary.progressPercent}%"
            } else {
                parts += stage
            }
            if (summary.speedBytesPerSec > 0L) {
                parts += MediaUtils.formatSpeed(summary.speedBytesPerSec)
            }
            val eta = summary.etaSeconds
            if (eta != null && eta >= 0L) {
                parts += "${MediaUtils.formatEta(eta)} left"
            }
            return parts.joinToString(" · ")
        }

        internal fun formatExpandedDetails(
            summary: QueueNotificationSummary,
            stage: String
        ): String {
            val lines = mutableListOf<String>()
            val headline = if (summary.progressPercent in 1..99) {
                "$stage · ${summary.progressPercent}%"
            } else {
                stage
            }
            lines += headline

            val metrics = mutableListOf<String>()
            val total = summary.totalBytes
            if (summary.downloadedBytes > 0L) {
                val transferred = MediaUtils.formatBytes(summary.downloadedBytes)
                metrics += if (total != null && total > 0L) {
                    "$transferred / ${MediaUtils.formatBytes(total)}"
                } else {
                    transferred
                }
            }
            if (summary.speedBytesPerSec > 0L) {
                metrics += MediaUtils.formatSpeed(summary.speedBytesPerSec)
            }
            val eta = summary.etaSeconds
            if (eta != null && eta >= 0L) {
                metrics += "${MediaUtils.formatEta(eta)} remaining"
            }
            if (metrics.isNotEmpty()) {
                lines += metrics.joinToString(" · ")
            }
            if (summary.activeCount > 1 || summary.queuedCount > 0) {
                val queueInfo = buildList {
                    if (summary.activeCount > 1) add("${summary.activeCount} active")
                    if (summary.queuedCount > 0) add("${summary.queuedCount} queued")
                }.joinToString(" · ")
                lines += queueInfo
            }
            return lines.joinToString("\n")
        }

        fun createNotificationChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val activeChannel = NotificationChannel(
                CHANNEL_ACTIVE_DOWNLOADS,
                context.getString(R.string.notification_channel_downloads),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_downloads_desc)
                setShowBadge(false)
            }
            val completeChannel = NotificationChannel(
                CHANNEL_UPDATES,
                context.getString(R.string.notification_channel_complete),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_complete_desc)
            }
            manager.createNotificationChannel(activeChannel)
            manager.createNotificationChannel(completeChannel)
            UpdateNotificationHelper.createNotificationChannel(context)
        }
    }
}
