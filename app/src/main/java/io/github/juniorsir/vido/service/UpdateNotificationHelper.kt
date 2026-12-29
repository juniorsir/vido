package io.github.juniorsir.vido.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.juniorsir.vido.MainActivity
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import io.github.juniorsir.vido.core.model.RemoteUrlValidator
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.engine.ApkCompatibilityResult
import io.github.juniorsir.vido.engine.ApkInstallValidator
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Posts and updates a single unified status-bar notification for GitHub app releases
 * and yt-dlp engine updates. Tapping either the notification body or its action button
 * starts [AppUpdateForegroundService] quietly in the background without opening Vido.
 */
@Singleton
class UpdateNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val stateLock = Any()
    private var pendingAppRelease: GitHubAppRelease? = null
    private var pendingYtDlpVersion: String? = null
    private var pendingEngineCandidate: UpdateCheckResult.UpdateAvailable? = null

    fun notifyAppUpdateAvailable(release: GitHubAppRelease): Boolean {
        if (!canPostNotifications(context)) return false
        createNotificationChannel(context)
        return synchronized(stateLock) {
            pendingAppRelease = release
            postUnifiedNotificationLocked()
        }
    }

    fun notifyYtDlpUpdateAvailable(
        latestVersion: String,
        candidate: UpdateCheckResult.UpdateAvailable? = null
    ): Boolean {
        if (!canPostNotifications(context)) return false
        createNotificationChannel(context)
        return synchronized(stateLock) {
            pendingYtDlpVersion = latestVersion.ifBlank { "latest" }
            if (candidate != null) {
                pendingEngineCandidate = candidate
            }
            postUnifiedNotificationLocked()
        }
    }

    fun cancelAppUpdateNotification() {
        synchronized(stateLock) {
            pendingAppRelease = null
            reconcileNotificationLocked()
        }
    }

    fun cancelYtDlpUpdateNotification() {
        synchronized(stateLock) {
            pendingYtDlpVersion = null
            pendingEngineCandidate = null
            reconcileNotificationLocked()
        }
    }

    fun cancelAllUpdateNotifications() {
        synchronized(stateLock) {
            pendingAppRelease = null
            pendingYtDlpVersion = null
            pendingEngineCandidate = null
            cancelSlot()
        }
    }

    fun clearPendingStateWithoutCanceling() {
        synchronized(stateLock) {
            pendingAppRelease = null
            pendingYtDlpVersion = null
            pendingEngineCandidate = null
        }
    }

    private fun reconcileNotificationLocked() {
        if (pendingAppRelease == null && pendingYtDlpVersion == null) {
            cancelSlot()
            return
        }
        if (canPostNotifications(context)) {
            postUnifiedNotificationLocked()
        } else {
            cancelSlot()
        }
    }

    private fun postUnifiedNotificationLocked(): Boolean {
        val appRelease = pendingAppRelease
        val ytDlpVersion = pendingYtDlpVersion
        val engineCandidate = pendingEngineCandidate
        if (appRelease == null && ytDlpVersion == null) {
            cancelSlot()
            return false
        }

        val title = context.getString(R.string.notification_update_unified_title)
        val hasDirectApk = appRelease != null && !appRelease.apkDownloadUrl.isNullOrBlank()

        val primaryIntent: PendingIntent
        val actionLabel: String
        val subText: String
        val body: String
        val expandedBody: String

        when {
            appRelease != null && ytDlpVersion != null -> {
                primaryIntent = buildBackgroundServicePendingIntent(
                    action = ACTION_START_COMBINED_UPDATE,
                    requestCode = REQUEST_CODE_COMBINED_UPDATE,
                    release = appRelease,
                    engineCandidate = engineCandidate
                )
                actionLabel = context.getString(R.string.notification_update_all_action)
                subText = context.getString(R.string.notification_subtext_combined_update)
                body = context.getString(
                    R.string.notification_combined_update_body,
                    appRelease.tagName,
                    ytDlpVersion
                )
                expandedBody = buildCombinedExpandedText(appRelease, ytDlpVersion)
            }
            appRelease != null -> {
                subText = context.getString(R.string.notification_subtext_app_update)
                if (hasDirectApk) {
                    primaryIntent = buildBackgroundServicePendingIntent(
                        action = ACTION_START_APP_UPDATE,
                        requestCode = REQUEST_CODE_APP_UPDATE,
                        release = appRelease,
                        engineCandidate = null
                    )
                    actionLabel = context.getString(R.string.notification_app_update_action)
                    body = context.getString(R.string.notification_app_update_body, appRelease.tagName)
                } else {
                    val safeReleaseUrl = RemoteUrlValidator.safeHttpsUrl(appRelease.releasePageUrl)
                    primaryIntent = if (safeReleaseUrl != null) {
                        buildBrowserPendingIntent(safeReleaseUrl, REQUEST_CODE_APP_UPDATE)
                    } else {
                        buildBackgroundServicePendingIntent(
                            action = ACTION_START_APP_UPDATE,
                            requestCode = REQUEST_CODE_APP_UPDATE,
                            release = appRelease,
                            engineCandidate = null
                        )
                    }
                    actionLabel = context.getString(R.string.notification_app_update_view_action)
                    body = context.getString(R.string.notification_app_update_body_no_apk, appRelease.tagName)
                }
                expandedBody = buildAppUpdateExpandedText(appRelease, body)
            }
            else -> {
                val versionLabel = ytDlpVersion.orEmpty().ifBlank { "latest" }
                primaryIntent = buildBackgroundServicePendingIntent(
                    action = ACTION_START_YTDLP_UPDATE,
                    requestCode = REQUEST_CODE_YTDLP_UPDATE,
                    release = null,
                    engineCandidate = engineCandidate
                )
                actionLabel = context.getString(R.string.notification_ytdlp_update_action)
                subText = context.getString(R.string.notification_subtext_engine_update)
                body = context.getString(R.string.notification_ytdlp_update_body, versionLabel)
                expandedBody = "$body\nDownloads and verifies the updated engine package in the background."
            }
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_vido_update)
            .setColor(ContextCompat.getColor(context, R.color.vido_notification_accent))
            .setContentTitle(title)
            .setContentText(body)
            .setSubText(subText)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .setBigContentTitle(title)
                    .bigText(expandedBody)
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(primaryIntent)
            .addAction(R.drawable.ic_notif_update, actionLabel, primaryIntent)

        return runCatching {
            val manager = NotificationManagerCompat.from(context)
            manager.cancel(LEGACY_NOTIFICATION_ID_YTDLP_UPDATE)
            manager.notify(NOTIFICATION_ID_UPDATE, builder.build())
            true
        }.getOrDefault(false)
    }

    fun buildProgressNotification(
        statusText: String,
        progressPercent: Int? = null,
        indeterminate: Boolean = progressPercent == null
    ): Notification {
        createNotificationChannel(context)
        val clamped = (progressPercent ?: 0).coerceIn(0, 100)
        return NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_vido_update)
            .setColor(ContextCompat.getColor(context, R.color.vido_notification_accent))
            .setContentTitle(context.getString(R.string.notification_update_progress_title))
            .setContentText(statusText)
            .setProgress(100, clamped, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
    }

    fun notifyProgress(
        statusText: String,
        progressPercent: Int? = null,
        indeterminate: Boolean = progressPercent == null
    ) {
        if (!canPostNotifications(context)) return
        val notification = buildProgressNotification(statusText, progressPercent, indeterminate)
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_UPDATE, notification)
        }
    }

    fun notifyApkReadyToInstall(release: GitHubAppRelease, apkFile: File): Boolean {
        if (!canPostNotifications(context)) return false
        createNotificationChannel(context)
        val installIntent = buildInstallApkPendingIntent(release, apkFile)
        val title = context.getString(R.string.notification_update_ready_title)
        val body = context.getString(R.string.notification_update_ready_body, release.tagName)
        val actionLabel = context.getString(R.string.notification_update_tap_to_install)

        val notification = NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_vido_done)
            .setColor(ContextCompat.getColor(context, R.color.vido_notification_accent))
            .setContentTitle(title)
            .setContentText(body)
            .setSubText(context.getString(R.string.notification_subtext_app_update))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOngoing(false)
            .setAutoCancel(true)
            .setContentIntent(installIntent)
            .addAction(R.drawable.ic_notif_update, actionLabel, installIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_UPDATE, notification)
            true
        }.getOrDefault(false)
    }

    fun notifyEngineUpdated(newVersion: String): Boolean {
        if (!canPostNotifications(context)) return false
        createNotificationChannel(context)
        val title = context.getString(R.string.notification_update_engine_done_title)
        val body = context.getString(R.string.notification_update_engine_done_body, newVersion)
        val notification = NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_vido_done)
            .setColor(ContextCompat.getColor(context, R.color.vido_notification_accent))
            .setContentTitle(title)
            .setContentText(body)
            .setSubText(context.getString(R.string.notification_subtext_engine_update))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOngoing(false)
            .setAutoCancel(true)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_UPDATE, notification)
            true
        }.getOrDefault(false)
    }

    fun notifyUpdateFailed(
        errorMessage: String,
        retryAction: String,
        release: GitHubAppRelease?,
        engineCandidate: UpdateCheckResult.UpdateAvailable?
    ): Boolean {
        if (!canPostNotifications(context)) return false
        createNotificationChannel(context)
        val retryIntent = buildBackgroundServicePendingIntent(
            action = retryAction,
            requestCode = REQUEST_CODE_RETRY_UPDATE,
            release = release,
            engineCandidate = engineCandidate
        )
        val title = context.getString(R.string.notification_update_failed_title)
        val cleanMsg = errorMessage.lineSequence().firstOrNull()?.take(120).orEmpty().ifBlank { "Tap to retry." }

        val notification = NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_vido_alert)
            .setColor(ContextCompat.getColor(context, R.color.vido_notification_accent))
            .setContentTitle(title)
            .setContentText(cleanMsg)
            .setStyle(NotificationCompat.BigTextStyle().setBigContentTitle(title).bigText(cleanMsg))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .setOngoing(false)
            .setAutoCancel(true)
            .setContentIntent(retryIntent)
            .addAction(R.drawable.ic_notif_update, context.getString(R.string.action_retry), retryIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_UPDATE, notification)
            true
        }.getOrDefault(false)
    }

    private fun buildBackgroundServicePendingIntent(
        action: String,
        requestCode: Int,
        release: GitHubAppRelease?,
        engineCandidate: UpdateCheckResult.UpdateAvailable?
    ): PendingIntent {
        val serviceIntent = Intent(context, AppUpdateForegroundService::class.java).apply {
            this.action = action
            if (release != null) {
                putExtra(EXTRA_RELEASE_REPO, release.repoSlug)
                putExtra(EXTRA_RELEASE_TAG, release.tagName)
                putExtra(EXTRA_RELEASE_TITLE, release.releaseTitle)
                putExtra(EXTRA_RELEASE_PAGE_URL, release.releasePageUrl)
                putExtra(EXTRA_RELEASE_APK_NAME, release.apkAssetName)
                putExtra(EXTRA_RELEASE_APK_URL, release.apkDownloadUrl)
                release.apkSizeBytes?.let { putExtra(EXTRA_RELEASE_APK_SIZE, it) }
                putExtra(EXTRA_RELEASE_SHA256, release.expectedSha256)
                putExtra(EXTRA_RELEASE_CHECKSUM_NAME, release.checksumAssetName)
                putExtra(EXTRA_RELEASE_CHECKSUM_URL, release.checksumAssetUrl)
            }
            if (engineCandidate != null) {
                putExtra(EXTRA_ENGINE_CURRENT_VERSION, engineCandidate.currentVersion)
                putExtra(EXTRA_ENGINE_LATEST_VERSION, engineCandidate.latestVersion)
                putExtra(EXTRA_ENGINE_DOWNLOAD_URL, engineCandidate.downloadUrl)
                putExtra(EXTRA_ENGINE_SHA256_URL, engineCandidate.sha256Url)
                putExtra(EXTRA_ENGINE_NOTES_URL, engineCandidate.releaseNotesUrl)
            }
        }
        return PendingIntent.getForegroundService(
            context,
            requestCode,
            serviceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildInstallApkPendingIntent(release: GitHubAppRelease, apkFile: File): PendingIntent {
        val canDirectInstall = runCatching {
            context.packageManager.canRequestPackageInstalls() &&
                ApkInstallValidator.checkCompatibility(context, apkFile) == ApkCompatibilityResult.Compatible
        }.getOrDefault(false)

        if (canDirectInstall) {
            val directIntent = runCatching {
                apkFile.setReadable(true, false)
                val apkUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    clipData = ClipData.newRawUri(apkFile.name, apkUri)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }.getOrNull()
            if (directIntent != null) {
                return PendingIntent.getActivity(
                    context,
                    REQUEST_CODE_INSTALL_APK,
                    directIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            }
        }

        val fallbackIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_INSTALL_VERIFIED_APK
            putExtra(EXTRA_APK_PATH, apkFile.absolutePath)
            putExtra(EXTRA_RELEASE_TAG, release.tagName)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_INSTALL_APK,
            fallbackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildBrowserPendingIntent(url: String, requestCode: Int): PendingIntent {
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            viewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelSlot() {
        runCatching {
            val manager = NotificationManagerCompat.from(context)
            manager.cancel(NOTIFICATION_ID_UPDATE)
            manager.cancel(LEGACY_NOTIFICATION_ID_YTDLP_UPDATE)
        }
    }

    companion object {
        const val CHANNEL_APP_UPDATES = "vido_app_updates"
        const val NOTIFICATION_ID_UPDATE = 4210
        const val NOTIFICATION_ID_APP_UPDATE = NOTIFICATION_ID_UPDATE
        private const val LEGACY_NOTIFICATION_ID_YTDLP_UPDATE = 4211

        private const val REQUEST_CODE_APP_UPDATE = 4210
        private const val REQUEST_CODE_YTDLP_UPDATE = 4211
        private const val REQUEST_CODE_COMBINED_UPDATE = 4212
        private const val REQUEST_CODE_INSTALL_APK = 4213
        private const val REQUEST_CODE_RETRY_UPDATE = 4214

        const val ACTION_START_APP_UPDATE = "io.github.juniorsir.vido.action.START_APP_UPDATE"
        const val ACTION_START_YTDLP_UPDATE = "io.github.juniorsir.vido.action.START_YTDLP_UPDATE"
        const val ACTION_START_COMBINED_UPDATE = "io.github.juniorsir.vido.action.START_COMBINED_UPDATE"
        const val ACTION_INSTALL_VERIFIED_APK = "io.github.juniorsir.vido.action.INSTALL_VERIFIED_APK"

        const val EXTRA_APK_PATH = "extra_apk_path"
        const val EXTRA_RELEASE_REPO = "extra_release_repo"
        const val EXTRA_RELEASE_TAG = "extra_release_tag"
        const val EXTRA_RELEASE_TITLE = "extra_release_title"
        const val EXTRA_RELEASE_PAGE_URL = "extra_release_page_url"
        const val EXTRA_RELEASE_APK_NAME = "extra_release_apk_name"
        const val EXTRA_RELEASE_APK_URL = "extra_release_apk_url"
        const val EXTRA_RELEASE_APK_SIZE = "extra_release_apk_size"
        const val EXTRA_RELEASE_SHA256 = "extra_release_sha256"
        const val EXTRA_RELEASE_CHECKSUM_NAME = "extra_release_checksum_name"
        const val EXTRA_RELEASE_CHECKSUM_URL = "extra_release_checksum_url"

        const val EXTRA_ENGINE_CURRENT_VERSION = "extra_engine_current_version"
        const val EXTRA_ENGINE_LATEST_VERSION = "extra_engine_latest_version"
        const val EXTRA_ENGINE_DOWNLOAD_URL = "extra_engine_download_url"
        const val EXTRA_ENGINE_SHA256_URL = "extra_engine_sha256_url"
        const val EXTRA_ENGINE_NOTES_URL = "extra_engine_notes_url"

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

        internal fun readReleaseFromIntent(intent: Intent?): GitHubAppRelease? {
            if (intent == null) return null
            val tag = intent.getStringExtra(EXTRA_RELEASE_TAG)?.takeIf { it.isNotBlank() } ?: return null
            val pageUrl = intent.getStringExtra(EXTRA_RELEASE_PAGE_URL)?.takeIf { it.isNotBlank() } ?: return null
            val size = if (intent.hasExtra(EXTRA_RELEASE_APK_SIZE)) {
                intent.getLongExtra(EXTRA_RELEASE_APK_SIZE, -1L).takeIf { it > 0L }
            } else {
                null
            }
            return GitHubAppRelease(
                repoSlug = intent.getStringExtra(EXTRA_RELEASE_REPO).orEmpty(),
                tagName = tag,
                releaseTitle = intent.getStringExtra(EXTRA_RELEASE_TITLE).orEmpty().ifBlank { "Vido $tag" },
                releaseNotes = "",
                releasePageUrl = pageUrl,
                apkAssetName = intent.getStringExtra(EXTRA_RELEASE_APK_NAME),
                apkDownloadUrl = intent.getStringExtra(EXTRA_RELEASE_APK_URL),
                apkSizeBytes = size,
                publishedAt = null,
                expectedSha256 = intent.getStringExtra(EXTRA_RELEASE_SHA256),
                checksumAssetName = intent.getStringExtra(EXTRA_RELEASE_CHECKSUM_NAME),
                checksumAssetUrl = intent.getStringExtra(EXTRA_RELEASE_CHECKSUM_URL)
            )
        }

        internal fun readEngineCandidateFromIntent(intent: Intent?): UpdateCheckResult.UpdateAvailable? {
            if (intent == null) return null
            val latest = intent.getStringExtra(EXTRA_ENGINE_LATEST_VERSION)?.takeIf { it.isNotBlank() } ?: return null
            val downloadUrl = intent.getStringExtra(EXTRA_ENGINE_DOWNLOAD_URL)?.takeIf { it.isNotBlank() } ?: return null
            return UpdateCheckResult.UpdateAvailable(
                currentVersion = intent.getStringExtra(EXTRA_ENGINE_CURRENT_VERSION).orEmpty(),
                latestVersion = latest,
                downloadUrl = downloadUrl,
                sha256Url = intent.getStringExtra(EXTRA_ENGINE_SHA256_URL),
                releaseNotesUrl = intent.getStringExtra(EXTRA_ENGINE_NOTES_URL).orEmpty()
            )
        }

        internal fun buildCombinedExpandedText(
            release: GitHubAppRelease,
            ytDlpVersion: String
        ): String {
            val sizeText = release.apkSizeBytes?.takeIf { it > 0L }?.let { " · ${MediaUtils.formatBytes(it)}" }.orEmpty()
            return "App: Vido ${release.tagName}$sizeText\nEngine: yt-dlp $ytDlpVersion · updates in background"
        }

        internal fun buildAppUpdateExpandedText(
            release: GitHubAppRelease,
            fallbackBody: String
        ): String {
            val sizeBytes = release.apkSizeBytes
            if (sizeBytes != null && sizeBytes > 0L) {
                return "$fallbackBody\nPackage size: ${MediaUtils.formatBytes(sizeBytes)}"
            }
            return fallbackBody
        }
    }
}
