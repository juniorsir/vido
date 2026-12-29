package io.github.juniorsir.vido.service

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import dagger.hilt.android.AndroidEntryPoint
import io.github.juniorsir.vido.BuildConfig
import io.github.juniorsir.vido.R
import io.github.juniorsir.vido.core.model.AppReleaseState
import io.github.juniorsir.vido.core.model.AppUpdateInstallState
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import io.github.juniorsir.vido.core.model.RemoteConfigFetchResult
import io.github.juniorsir.vido.core.model.RemoteConfigPayload
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import io.github.juniorsir.vido.data.local.PreferencesDataStore
import io.github.juniorsir.vido.engine.GitHubAppUpdateManager
import io.github.juniorsir.vido.engine.RemoteConfigManager
import io.github.juniorsir.vido.engine.YtDlpManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * Executes app APK and/or yt-dlp engine updates silently in the background when triggered
 * from a notification, displaying live progress in the notification shade and posting a
 * completion alert ("Tap to install" for verified APKs) without opening the app UI.
 */
@AndroidEntryPoint
class AppUpdateForegroundService : Service() {

    @Inject lateinit var ytDlpManager: YtDlpManager
    @Inject lateinit var gitHubAppUpdateManager: GitHubAppUpdateManager
    @Inject lateinit var remoteConfigManager: RemoteConfigManager
    @Inject lateinit var preferencesDataStore: PreferencesDataStore
    @Inject lateinit var updateNotificationHelper: UpdateNotificationHelper
    @Inject lateinit var updateCoordinator: UpdateCoordinator

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wakeLock: PowerManager.WakeLock? = null
    private var isInForeground = false
    private var lastProgressNotifyMs = 0L
    private var lastProgressPercent = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        UpdateNotificationHelper.createNotificationChannel(this)
        promoteToForeground(
            updateNotificationHelper.buildProgressNotification(
                statusText = getString(R.string.notification_update_progress_title),
                indeterminate = true
            )
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: UpdateNotificationHelper.ACTION_START_APP_UPDATE
        if (!updateCoordinator.tryBeginBackgroundUpdate()) {
            return START_NOT_STICKY
        }

        acquireWakeLock()
        updateNotificationHelper.clearPendingStateWithoutCanceling()

        serviceScope.launch {
            try {
                runUpdatePipeline(action, intent)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val msg = e.message?.takeIf { it.isNotBlank() } ?: "Unexpected update error."
                val fallbackRelease = UpdateNotificationHelper.readReleaseFromIntent(intent)
                    ?: updateCoordinator.latestAppRelease
                val fallbackEngine = UpdateNotificationHelper.readEngineCandidateFromIntent(intent)
                    ?: updateCoordinator.latestEngineCandidate
                val retryAction = resolveEffectiveAction(
                    defaultAction = action,
                    release = fallbackRelease,
                    engineCandidate = fallbackEngine
                )
                if (fallbackRelease == null && fallbackEngine != null) {
                    updateCoordinator.updateEngineState(UpdateCheckResult.Failed(msg))
                } else {
                    updateCoordinator.updateAppInstallState(AppUpdateInstallState.Failed(msg))
                }
                updateNotificationHelper.notifyUpdateFailed(
                    errorMessage = msg,
                    retryAction = retryAction,
                    release = fallbackRelease,
                    engineCandidate = fallbackEngine
                )
            } finally {
                updateCoordinator.setBackgroundRunning(false)
                releaseWakeLock()
                stopForegroundKeepingNotification()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runUpdatePipeline(action: String, intent: Intent?) {
        val prefs = preferencesDataStore.preferencesFlow.first()
        val repoSlug = GitHubAppUpdateManager.normalizeRepoSlug(prefs.githubReleaseRepo)
            ?: BuildConfig.DEFAULT_GITHUB_REPO
        val remoteConfig = fetchBestRemoteConfig()

        // Always resolve both engine and app updates so a single update pass completes
        // everything pending before restarting or prompting "Tap to install".
        var release = resolveEffectiveAppRelease(intent, remoteConfig, repoSlug)
        var engineCandidate = resolveEffectiveEngineCandidate(intent, remoteConfig)

        val effectiveAction = resolveEffectiveAction(
            defaultAction = action,
            release = release,
            engineCandidate = engineCandidate
        )

        var engineUpdatedVersion: String? = null

        val activeEngineCandidate = engineCandidate
        if (activeEngineCandidate != null) {
            updateCoordinator.setPendingEngineCandidate(activeEngineCandidate)
            updateNotificationHelper.notifyProgress(
                statusText = getString(R.string.notification_update_updating_engine),
                indeterminate = true
            )
            updateCoordinator.updateEngineState(
                UpdateCheckResult.Updating(
                    activeEngineCandidate.latestVersion,
                    getString(R.string.notification_update_updating_engine)
                )
            )
            val result = ytDlpManager.installVerifiedUpdate(activeEngineCandidate) { stage ->
                updateCoordinator.updateEngineState(UpdateCheckResult.Updating(activeEngineCandidate.latestVersion, stage))
                updateNotificationHelper.notifyProgress(statusText = stage, indeterminate = true)
            }
            when (result) {
                is UpdateCheckResult.Updated -> {
                    engineUpdatedVersion = result.newVersion
                    preferencesDataStore.updateLastNotifiedYtDlpTag(null)
                    updateCoordinator.setPendingEngineCandidate(null)
                    updateCoordinator.updateEngineState(
                        if (release != null) {
                            UpdateCheckResult.UpToDate(result.newVersion)
                        } else {
                            result
                        }
                    )
                }
                is UpdateCheckResult.RestrictedByChannel -> {
                    preferencesDataStore.updateLastNotifiedYtDlpTag(null)
                    updateCoordinator.setPendingEngineCandidate(null)
                    updateCoordinator.updateEngineState(result)
                    engineCandidate = null
                }
                is UpdateCheckResult.UpToDate -> {
                    preferencesDataStore.updateLastNotifiedYtDlpTag(null)
                    updateCoordinator.setPendingEngineCandidate(null)
                    updateCoordinator.updateEngineState(result)
                    engineCandidate = null
                }
                is UpdateCheckResult.Failed -> {
                    updateCoordinator.updateEngineState(result)
                    updateNotificationHelper.notifyUpdateFailed(
                        errorMessage = result.error,
                        retryAction = effectiveAction,
                        release = release,
                        engineCandidate = activeEngineCandidate
                    )
                    return
                }
                else -> {
                    val errorMsg = "Engine update did not complete. Tap to retry."
                    updateCoordinator.updateEngineState(UpdateCheckResult.Failed(errorMsg))
                    updateNotificationHelper.notifyUpdateFailed(
                        errorMessage = errorMsg,
                        retryAction = effectiveAction,
                        release = release,
                        engineCandidate = activeEngineCandidate
                    )
                    return
                }
            }
        }

        if (release != null) {
            updateCoordinator.setPendingAppRelease(release)
            val retryActionForApp = if (engineUpdatedVersion != null || engineCandidate == null) {
                UpdateNotificationHelper.ACTION_START_APP_UPDATE
            } else {
                effectiveAction
            }
            val retryEngineCandidate = if (engineUpdatedVersion != null) null else engineCandidate

            if (release.apkDownloadUrl.isNullOrBlank()) {
                updateNotificationHelper.notifyUpdateFailed(
                    errorMessage = "Open GitHub Releases to download Vido ${release.tagName}.",
                    retryAction = retryActionForApp,
                    release = release,
                    engineCandidate = retryEngineCandidate
                )
                return
            }

            lastProgressNotifyMs = 0L
            lastProgressPercent = -1
            val targetDir = File(cacheDir, "app_updates")
            updateNotificationHelper.notifyProgress(
                statusText = getString(R.string.notification_update_downloading_apk, release.tagName),
                progressPercent = 0,
                indeterminate = release.apkSizeBytes == null || release.apkSizeBytes <= 0L
            )
            updateCoordinator.updateAppInstallState(
                AppUpdateInstallState.Downloading(0, 0L, release.apkSizeBytes)
            )

            val finalState = gitHubAppUpdateManager.downloadAndVerifyApk(
                release = release,
                targetDir = targetDir,
                onState = { state ->
                    updateCoordinator.updateAppInstallState(state)
                    postThrottledAppProgress(release, state)
                }
            )
            updateCoordinator.updateAppInstallState(finalState)

            when (finalState) {
                is AppUpdateInstallState.Verified -> {
                    preferencesDataStore.updateLastNotifiedAppTag(null)
                    updateNotificationHelper.notifyApkReadyToInstall(release, File(finalState.apkFilePath))
                }
                is AppUpdateInstallState.VerificationFailed -> {
                    updateNotificationHelper.notifyUpdateFailed(
                        errorMessage = finalState.reason,
                        retryAction = retryActionForApp,
                        release = release,
                        engineCandidate = retryEngineCandidate
                    )
                }
                is AppUpdateInstallState.Failed -> {
                    updateNotificationHelper.notifyUpdateFailed(
                        errorMessage = finalState.message,
                        retryAction = retryActionForApp,
                        release = release,
                        engineCandidate = retryEngineCandidate
                    )
                }
                else -> Unit
            }
            return
        }

        if (engineUpdatedVersion != null) {
            updateNotificationHelper.notifyEngineUpdated(engineUpdatedVersion)
            return
        }

        // Neither payload could be resolved (e.g., stale intent after process kill).
        updateNotificationHelper.notifyUpdateFailed(
            errorMessage = "Could not load update details. Tap to retry.",
            retryAction = effectiveAction,
            release = release,
            engineCandidate = engineCandidate
        )
    }

    private fun resolveEffectiveAction(
        defaultAction: String,
        release: GitHubAppRelease?,
        engineCandidate: UpdateCheckResult.UpdateAvailable?
    ): String {
        return when {
            release != null && engineCandidate != null -> UpdateNotificationHelper.ACTION_START_COMBINED_UPDATE
            release != null -> UpdateNotificationHelper.ACTION_START_APP_UPDATE
            engineCandidate != null -> UpdateNotificationHelper.ACTION_START_YTDLP_UPDATE
            else -> defaultAction
        }
    }

    private fun postThrottledAppProgress(release: GitHubAppRelease, state: AppUpdateInstallState) {
        val now = System.currentTimeMillis()
        when (state) {
            is AppUpdateInstallState.Downloading -> {
                val pct = state.progressPercent.coerceIn(0, 100)
                val indeterminate = state.totalBytes == null || state.totalBytes <= 0L
                val changedEnough = pct != lastProgressPercent && (pct >= lastProgressPercent + 2 || pct == 100)
                val timeElapsed = now - lastProgressNotifyMs >= PROGRESS_THROTTLE_MS
                if (timeElapsed || changedEnough || lastProgressNotifyMs == 0L) {
                    val label = if (!indeterminate && pct > 0) {
                        "Downloading Vido ${release.tagName} · $pct%"
                    } else {
                        getString(R.string.notification_update_downloading_apk, release.tagName)
                    }
                    updateNotificationHelper.notifyProgress(
                        statusText = label,
                        progressPercent = pct,
                        indeterminate = indeterminate
                    )
                    lastProgressNotifyMs = now
                    lastProgressPercent = pct
                }
            }
            is AppUpdateInstallState.Verifying -> {
                updateNotificationHelper.notifyProgress(
                    statusText = getString(R.string.notification_update_verifying_apk, release.tagName),
                    indeterminate = true
                )
            }
            else -> Unit
        }
    }

    private suspend fun fetchBestRemoteConfig(): RemoteConfigPayload? {
        return when (val remote = remoteConfigManager.fetchConfig(forceRefresh = false)) {
            is RemoteConfigFetchResult.Success -> remote.config
            is RemoteConfigFetchResult.Failed -> remote.cachedConfig
        }
    }

    private suspend fun resolveEffectiveAppRelease(
        intent: Intent?,
        remoteConfig: RemoteConfigPayload?,
        repoSlug: String
    ): GitHubAppRelease? {
        val remoteState = if (remoteConfig != null) {
            RemoteConfigManager.evaluateAppUpdate(config = remoteConfig, repoSlug = repoSlug)
        } else {
            null
        }
        if (remoteState is AppReleaseState.UpToDate) {
            return null
        }
        return (remoteState as? AppReleaseState.UpdateAvailable)?.release
            ?: UpdateNotificationHelper.readReleaseFromIntent(intent)
            ?: updateCoordinator.latestAppRelease
            ?: (gitHubAppUpdateManager.fetchLatestRelease(repoSlug) as? AppReleaseState.UpdateAvailable)?.release
    }

    private suspend fun resolveEffectiveEngineCandidate(
        intent: Intent?,
        remoteConfig: RemoteConfigPayload?
    ): UpdateCheckResult.UpdateAvailable? {
        val remoteYtDlp = remoteConfig?.ytdlp
        if (remoteYtDlp != null) {
            val remoteState = ytDlpManager.evaluateRemoteUpdate(remote = remoteYtDlp)
            return when (remoteState) {
                is UpdateCheckResult.UpToDate,
                is UpdateCheckResult.RestrictedByChannel -> null
                is UpdateCheckResult.UpdateAvailable -> remoteState
                else -> UpdateNotificationHelper.readEngineCandidateFromIntent(intent)
                    ?: updateCoordinator.latestEngineCandidate
            }
        }
        return UpdateNotificationHelper.readEngineCandidateFromIntent(intent)
            ?: updateCoordinator.latestEngineCandidate
            ?: (ytDlpManager.checkForUpdates() as? UpdateCheckResult.UpdateAvailable)
    }

    private fun promoteToForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                UpdateNotificationHelper.NOTIFICATION_ID_UPDATE,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(UpdateNotificationHelper.NOTIFICATION_ID_UPDATE, notification)
        }
        isInForeground = true
    }

    private fun stopForegroundKeepingNotification() {
        if (!isInForeground) return
        stopForeground(STOP_FOREGROUND_DETACH)
        isInForeground = false
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vido:app_update").apply {
                setReferenceCounted(false)
                acquire(15 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
            wakeLock = null
        }
    }

    override fun onDestroy() {
        updateCoordinator.setBackgroundRunning(false)
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val PROGRESS_THROTTLE_MS = 350L
    }
}
