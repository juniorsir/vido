package io.github.juniorsir.vido.ui.state

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.juniorsir.vido.core.model.AppPreferences
import io.github.juniorsir.vido.core.model.AppReleaseState
import io.github.juniorsir.vido.core.model.AppUpdateInstallState
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.EngineState
import io.github.juniorsir.vido.core.model.FormatOption
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.model.MediaMetadata
import io.github.juniorsir.vido.core.model.PlaylistEntry
import io.github.juniorsir.vido.core.model.SitePreset
import io.github.juniorsir.vido.core.model.SponsorBlockCategory
import io.github.juniorsir.vido.core.model.StorageMode
import io.github.juniorsir.vido.core.model.StreamPlaybackRequest
import io.github.juniorsir.vido.core.model.ThemeMode
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import io.github.juniorsir.vido.core.util.FormatCurator
import io.github.juniorsir.vido.core.util.MediaUtils
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.data.local.PreferencesDataStore
import io.github.juniorsir.vido.data.repository.DownloadRepository
import io.github.juniorsir.vido.data.storage.MediaStoragePublisher
import io.github.juniorsir.vido.core.model.DiagnosticLogEntry
import io.github.juniorsir.vido.core.model.RemoteConfigFetchResult
import io.github.juniorsir.vido.core.model.RemoteConfigPayload
import io.github.juniorsir.vido.core.model.RemoteUrlValidator
import io.github.juniorsir.vido.engine.CookieStore
import io.github.juniorsir.vido.engine.CookieStoreStatus
import io.github.juniorsir.vido.engine.EngineDiagnosticsManager
import io.github.juniorsir.vido.engine.EngineManager
import io.github.juniorsir.vido.engine.GitHubAppUpdateManager
import io.github.juniorsir.vido.engine.RemoteConfigManager
import io.github.juniorsir.vido.engine.YouTubeBotCheckException
import io.github.juniorsir.vido.engine.YtDlpManager
import io.github.juniorsir.vido.service.DownloadManager
import io.github.juniorsir.vido.service.UpdateCoordinator
import io.github.juniorsir.vido.service.UpdateNotificationHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

sealed interface ExtractionUiState {
    data object Idle : ExtractionUiState
    data class Loading(val url: String) : ExtractionUiState
    data class Success(val metadata: MediaMetadata) : ExtractionUiState
    data class Error(
        val message: String,
        val url: String,
        val needsCookies: Boolean = false
    ) : ExtractionUiState
}

enum class UpdateNotificationAction {
    APP_UPDATE,
    YTDLP_UPDATE
}

@HiltViewModel
class VidoMainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engineManager: EngineManager,
    private val ytDlpManager: YtDlpManager,
    private val cookieStore: CookieStore,
    private val diagnosticsManager: EngineDiagnosticsManager,
    private val repository: DownloadRepository,
    private val preferencesDataStore: PreferencesDataStore,
    private val downloadManager: DownloadManager,
    private val storagePublisher: MediaStoragePublisher,
    private val gitHubAppUpdateManager: GitHubAppUpdateManager,
    private val updateNotificationHelper: UpdateNotificationHelper,
    private val updateCoordinator: UpdateCoordinator,
    private val remoteConfigManager: RemoteConfigManager
) : ViewModel() {

    val engineState: StateFlow<EngineState> = engineManager.state
    val diagnosticLogs: StateFlow<List<DiagnosticLogEntry>> = diagnosticsManager.logs

    val preferences: StateFlow<AppPreferences> = preferencesDataStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val termsAccepted: StateFlow<Boolean?> = preferencesDataStore.preferencesFlow
        .map { it.authorizedUseAcknowledged }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeQueue: StateFlow<List<DownloadTaskEntity>> = repository.activeQueue
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<DownloadTaskEntity>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _extractionState = MutableStateFlow<ExtractionUiState>(ExtractionUiState.Idle)
    val extractionState: StateFlow<ExtractionUiState> = _extractionState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _openHomeEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val openHomeEvent: SharedFlow<Unit> = _openHomeEvent.asSharedFlow()

    private val _openFormatSelection = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val openFormatSelection: SharedFlow<Unit> = _openFormatSelection.asSharedFlow()

    private var analyzeJob: Job? = null

    private val _duplicatePrompt = MutableStateFlow<DownloadTaskEntity?>(null)
    val duplicatePrompt: StateFlow<DownloadTaskEntity?> = _duplicatePrompt.asStateFlow()

    private val _tempCacheBytes = MutableStateFlow(0L)
    val tempCacheBytes: StateFlow<Long> = _tempCacheBytes.asStateFlow()

    private val _engineCacheBytes = MutableStateFlow(0L)
    val engineCacheBytes: StateFlow<Long> = _engineCacheBytes.asStateFlow()

    private val _pythonCacheBytes = MutableStateFlow(0L)
    val pythonCacheBytes: StateFlow<Long> = _pythonCacheBytes.asStateFlow()

    private val _ffmpegCacheBytes = MutableStateFlow(0L)
    val ffmpegCacheBytes: StateFlow<Long> = _ffmpegCacheBytes.asStateFlow()

    private val _activePlayback = MutableStateFlow<StreamPlaybackRequest?>(null)
    val activePlayback: StateFlow<StreamPlaybackRequest?> = _activePlayback.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
    val updateState: StateFlow<UpdateCheckResult> = _updateState.asStateFlow()

    private val _pendingUpdate = MutableStateFlow<UpdateCheckResult.UpdateAvailable?>(null)
    val pendingUpdate: StateFlow<UpdateCheckResult.UpdateAvailable?> = _pendingUpdate.asStateFlow()

    private val _appReleaseState = MutableStateFlow<AppReleaseState>(AppReleaseState.Idle)
    val appReleaseState: StateFlow<AppReleaseState> = _appReleaseState.asStateFlow()

    private val _appUpdatePrompt = MutableStateFlow<AppReleaseState.UpdateAvailable?>(null)
    val appUpdatePrompt: StateFlow<AppReleaseState.UpdateAvailable?> = _appUpdatePrompt.asStateFlow()

    private val _appUpdateInstallState = MutableStateFlow<AppUpdateInstallState>(AppUpdateInstallState.Idle)
    val appUpdateInstallState: StateFlow<AppUpdateInstallState> = _appUpdateInstallState.asStateFlow()

    private val _remoteConfig = MutableStateFlow<RemoteConfigPayload?>(null)
    val remoteConfig: StateFlow<RemoteConfigPayload?> = _remoteConfig.asStateFlow()

    private val _isCheckingRemoteConfig = MutableStateFlow(false)
    val isCheckingRemoteConfig: StateFlow<Boolean> = _isCheckingRemoteConfig.asStateFlow()

    private var appUpdateDownloadJob: Job? = null
    private var ytDlpCheckJob: Job? = null
    private var remoteConfigCheckJob: Job? = null
    private var bypassedAppUpdateTag: String? = null

    private val _openReleasePageEvent = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val openReleasePageEvent: SharedFlow<String> = _openReleasePageEvent.asSharedFlow()

    private val _restartAppEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val restartAppEvent: SharedFlow<Unit> = _restartAppEvent.asSharedFlow()

    private val _cookieStatus = MutableStateFlow(CookieStoreStatus())
    val cookieStatus: StateFlow<CookieStoreStatus> = _cookieStatus.asStateFlow()

    private val _cookieSaving = MutableStateFlow(false)
    val cookieSaving: StateFlow<Boolean> = _cookieSaving.asStateFlow()

    private val _cookieError = MutableStateFlow<String?>(null)
    val cookieError: StateFlow<String?> = _cookieError.asStateFlow()

    private var pendingRetryUrlAfterCookies: String? = null
    private var inAppEngineUpdateActive: Boolean = false

    init {
        refreshTempCacheSize()
        refreshCookieStatus()
        observeQueueForRuntimeCacheRefresh()
        hydrateCachedRemoteConfig()
        observeBackgroundUpdateState()
    }

    private fun observeBackgroundUpdateState() {
        viewModelScope.launch {
            updateCoordinator.appInstallState.collect { state ->
                if (state !is AppUpdateInstallState.Idle) {
                    _appUpdateInstallState.value = state
                }
            }
        }
        viewModelScope.launch {
            updateCoordinator.engineUpdateState.collect { state ->
                when (state) {
                    is UpdateCheckResult.Idle -> Unit
                    is UpdateCheckResult.Updated -> {
                        if (!inAppEngineUpdateActive && appUpdateDownloadJob?.isActive != true) {
                            engineManager.refreshFromDisk()
                            _pendingUpdate.value = null
                            val upToDate = UpdateCheckResult.UpToDate(state.newVersion)
                            _updateState.value = upToDate
                            updateCoordinator.setPendingEngineCandidate(null)
                            updateCoordinator.updateEngineState(upToDate)
                            _snackbarEvents.tryEmit("Engine updated to ${state.newVersion}")
                        } else {
                            _updateState.value = state
                        }
                    }
                    is UpdateCheckResult.UpToDate -> {
                        if (!inAppEngineUpdateActive && updateCoordinator.latestEngineCandidate == null) {
                            engineManager.refreshFromDisk()
                            _pendingUpdate.value = null
                        }
                        _updateState.value = state
                    }
                    else -> {
                        _updateState.value = state
                    }
                }
            }
        }
    }

    private fun hydrateCachedRemoteConfig() {
        viewModelScope.launch {
            val prefs = preferencesDataStore.preferencesFlow.first()
            val cached = remoteConfigManager.parseConfig(prefs.remoteConfigJson)
            if (cached != null && _remoteConfig.value == null) {
                _remoteConfig.value = cached
            }
        }
    }

    fun dismissAnnouncement(id: String) {
        viewModelScope.launch {
            preferencesDataStore.updateDismissedAnnouncementId(id)
        }
    }

    fun notifyMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    fun refreshRemoteConfig(
        forceRefresh: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (remoteConfigCheckJob?.isActive == true) return
        remoteConfigCheckJob = viewModelScope.launch {
            _isCheckingRemoteConfig.value = true
            try {
                val prefs = preferencesDataStore.preferencesFlow.first()
                when (val result = remoteConfigManager.fetchConfig(forceRefresh = forceRefresh, nowMs = nowMs)) {
                    is RemoteConfigFetchResult.Success -> {
                        _remoteConfig.value = result.config
                        applyRemoteUpdates(result.config, prefs, notify = true)
                    }
                    is RemoteConfigFetchResult.Failed -> {
                        if (result.cachedConfig != null && _remoteConfig.value == null) {
                            _remoteConfig.value = result.cachedConfig
                        }
                    }
                }
            } finally {
                _isCheckingRemoteConfig.value = false
            }
        }
    }

    private fun observeQueueForRuntimeCacheRefresh() {
        viewModelScope.launch {
            downloadManager.notificationSummary
                .map { it.activeCount }
                .distinctUntilChanged()
                .collect {
                    refreshTempCacheSize()
                }
        }
    }

    private var cacheRefreshJob: Job? = null

    fun refreshCookieStatus() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _cookieStatus.value = cookieStore.getStatus()
        }
    }

    fun clearCookieError() {
        _cookieError.value = null
    }

    fun rememberUrlForCookieRetry(url: String?) {
        pendingRetryUrlAfterCookies = url?.trim()?.takeIf { MediaUtils.isValidHttpUrl(it) }
    }

    fun saveCookiesFromWebView(onSaved: () -> Unit) {
        if (_cookieSaving.value) return
        _cookieSaving.value = true
        _cookieError.value = null
        viewModelScope.launch {
            cookieStore.saveFromWebView().fold(
                onSuccess = { count ->
                    _cookieSaving.value = false
                    preferencesDataStore.updateCookiesEnabled(true)
                    ytDlpManager.invalidateMetadataCache()
                    refreshCookieStatus()
                    _snackbarEvents.tryEmit("Saved $count YouTube cookies locally")
                    onSaved()
                    retryPendingUrlAfterCookies()
                },
                onFailure = { err ->
                    _cookieSaving.value = false
                    _cookieError.value = err.message ?: "Could not save YouTube cookies."
                }
            )
        }
    }

    fun importCookiesFromUri(uri: Uri, retryUrl: String? = null) {
        if (!retryUrl.isNullOrBlank()) {
            rememberUrlForCookieRetry(retryUrl)
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val rawText = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()

            if (rawText.isNullOrBlank()) {
                _snackbarEvents.tryEmit("Could not read selected cookies.txt file")
                return@launch
            }

            cookieStore.importNetscapeText(rawText).fold(
                onSuccess = { count ->
                    preferencesDataStore.updateCookiesEnabled(true)
                    ytDlpManager.invalidateMetadataCache()
                    refreshCookieStatus()
                    _snackbarEvents.tryEmit("Imported $count cookies from file")
                    retryPendingUrlAfterCookies()
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.message ?: "Invalid cookies.txt file")
                }
            )
        }
    }

    fun clearSavedCookies() {
        viewModelScope.launch {
            cookieStore.clear()
            ytDlpManager.invalidateMetadataCache()
            refreshCookieStatus()
            _snackbarEvents.tryEmit("Deleted saved cookies")
        }
    }

    fun setCookiesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.updateCookiesEnabled(enabled)
            ytDlpManager.invalidateMetadataCache()
        }
    }

    fun buildTechnicalDetailsReport(): String {
        val report = diagnosticsManager.buildExportReport(engineState.value)
        val status = _cookieStatus.value
        val authEnabled = preferences.value.cookiesEnabled
        val authLine = "Cookies configured: ${status.hasCookies} (count=${status.cookieCount}, enabled=$authEnabled)"
        return buildString {
            appendLine(authLine)
            appendLine()
            append(report)
        }
    }

    private fun retryPendingUrlAfterCookies() {
        val retry = pendingRetryUrlAfterCookies ?: return
        pendingRetryUrlAfterCookies = null
        _openHomeEvent.tryEmit(Unit)
        analyzeUrl(retry, forceRefresh = true)
    }

    fun onAppForegrounded(nowMs: Long = System.currentTimeMillis()) {
        if (remoteConfigCheckJob?.isActive == true) return
        remoteConfigCheckJob = viewModelScope.launch {
            val prefs = preferencesDataStore.preferencesFlow.first()
            if (!prefs.authorizedUseAcknowledged) return@launch

            val cached = _remoteConfig.value ?: remoteConfigManager.parseConfig(prefs.remoteConfigJson)?.also {
                _remoteConfig.value = it
            }
            val pollCooldownMs = RemoteConfigManager.resolvePollCooldownMs(cached)

            if (shouldRunAutoCheck(nowMs, prefs.lastRemoteConfigCheckMs, pollCooldownMs)) {
                _isCheckingRemoteConfig.value = true
                try {
                    when (val result = remoteConfigManager.fetchConfig(nowMs = nowMs)) {
                        is RemoteConfigFetchResult.Success -> {
                            _remoteConfig.value = result.config
                            applyRemoteUpdates(result.config, prefs, notify = true)
                        }
                        is RemoteConfigFetchResult.Failed -> {
                            if (result.cachedConfig != null && _remoteConfig.value == null) {
                                _remoteConfig.value = result.cachedConfig
                            }
                            // Fallback to direct GitHub checks only when Remote Config endpoint fails.
                            if (shouldRunAutoCheck(nowMs, prefs.lastYtDlpUpdateCheckMs)) {
                                checkYtDlpUpdatesWhenReady(nowMs = nowMs, force = false)
                            }
                            val fallbackRepo = prefs.githubReleaseRepo.trim()
                                .ifEmpty { io.github.juniorsir.vido.BuildConfig.DEFAULT_GITHUB_REPO.trim() }
                            if (fallbackRepo.isEmpty()) {
                                if (_appReleaseState.value is AppReleaseState.Idle) {
                                    _appReleaseState.value = AppReleaseState.NotConfigured
                                }
                            } else if (prefs.autoCheckAppUpdates && shouldRunAutoCheck(nowMs, prefs.lastAppUpdateCheckMs)) {
                                checkForAppUpdate(
                                    repoInput = fallbackRepo,
                                    userInitiated = false,
                                    nowMs = nowMs
                                )
                            }
                        }
                    }
                } finally {
                    _isCheckingRemoteConfig.value = false
                }
            } else if (cached != null && _appReleaseState.value is AppReleaseState.Idle) {
                applyRemoteUpdates(cached, prefs, notify = false)
            }
        }
    }

    private suspend fun applyRemoteUpdates(
        config: RemoteConfigPayload,
        prefs: AppPreferences,
        notify: Boolean
    ) {
        val forceRequired = RemoteConfigManager.isAppUpdateRequired(config)
        if (prefs.autoCheckAppUpdates || forceRequired) {
            val repoSlug = GitHubAppUpdateManager.normalizeRepoSlug(prefs.githubReleaseRepo)
                ?: io.github.juniorsir.vido.BuildConfig.DEFAULT_GITHUB_REPO
            val appState = RemoteConfigManager.evaluateAppUpdate(config = config, repoSlug = repoSlug)
            _appReleaseState.value = appState
            when (appState) {
                is AppReleaseState.UpdateAvailable -> {
                    val alreadyShowingSame = _appUpdatePrompt.value?.release?.tagName == appState.release.tagName
                    val bypassedSame = bypassedAppUpdateTag == appState.release.tagName
                    if (!alreadyShowingSame && !bypassedSame) {
                        _appUpdatePrompt.value = appState
                    }
                    updateCoordinator.setPendingAppRelease(appState.release)
                    if (notify) {
                        val latestPrefs = preferencesDataStore.preferencesFlow.first()
                        if (shouldNotifyUpdate(appState.release.tagName, latestPrefs.lastNotifiedAppTag)) {
                            val posted = updateNotificationHelper.notifyAppUpdateAvailable(appState.release)
                            if (posted) {
                                preferencesDataStore.updateLastNotifiedAppTag(appState.release.tagName)
                            }
                        }
                    }
                }
                is AppReleaseState.UpToDate -> {
                    bypassedAppUpdateTag = null
                    _appUpdatePrompt.value = null
                    updateNotificationHelper.cancelAppUpdateNotification()
                }
                else -> Unit
            }
        }

        if (ytDlpCheckJob?.isActive != true &&
            !updateCoordinator.isBackgroundRunning.value &&
            _updateState.value !is UpdateCheckResult.Updating &&
            _updateState.value !is UpdateCheckResult.Updated
        ) {
            ytDlpCheckJob = viewModelScope.launch {
                val readyState = awaitEngineReady() ?: return@launch
                if (updateCoordinator.isBackgroundRunning.value || _updateState.value is UpdateCheckResult.Updating) {
                    return@launch
                }
                val ytdlpResult = ytDlpManager.evaluateRemoteUpdate(
                    remote = config.ytdlp,
                    knownBinaryVersion = readyState.ytDlp.version
                )
                if (updateCoordinator.isBackgroundRunning.value || _updateState.value is UpdateCheckResult.Updating) {
                    return@launch
                }
                when (ytdlpResult) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        val latestPrefs = preferencesDataStore.preferencesFlow.first()
                        _pendingUpdate.value = ytdlpResult
                        _updateState.value = ytdlpResult
                        updateCoordinator.setPendingEngineCandidate(ytdlpResult)
                        if (notify && shouldNotifyUpdate(ytdlpResult.latestVersion, latestPrefs.lastNotifiedYtDlpTag)) {
                            val posted = updateNotificationHelper.notifyYtDlpUpdateAvailable(
                                latestVersion = ytdlpResult.latestVersion,
                                candidate = ytdlpResult
                            )
                            if (posted) {
                                preferencesDataStore.updateLastNotifiedYtDlpTag(ytdlpResult.latestVersion)
                            }
                        }
                    }
                    is UpdateCheckResult.UpToDate -> {
                        _pendingUpdate.value = null
                        _updateState.value = ytdlpResult
                        updateNotificationHelper.cancelYtDlpUpdateNotification()
                    }
                    else -> Unit
                }
            }
        }
    }

    private suspend fun awaitEngineReady(): EngineState? {
        val current = engineState.value
        if (current.isReady) return current
        val verified = runCatching { engineManager.verifyStandbyOrInstalled() }.getOrNull()
        if (verified?.isReady == true) return verified
        return withTimeoutOrNull(15_000L) {
            engineState.first { it.isReady }
        }
    }

    fun handleUpdateNotificationAction(action: UpdateNotificationAction) {
        when (action) {
            UpdateNotificationAction.APP_UPDATE -> {
                updateNotificationHelper.cancelAppUpdateNotification()
                val existing = _appReleaseState.value as? AppReleaseState.UpdateAvailable
                if (existing != null) {
                    startAppUpdateFlow(existing)
                } else {
                    viewModelScope.launch {
                        val prefs = preferencesDataStore.preferencesFlow.first()
                        val repoSlug = GitHubAppUpdateManager.normalizeRepoSlug(prefs.githubReleaseRepo)
                            ?: io.github.juniorsir.vido.BuildConfig.DEFAULT_GITHUB_REPO
                        _appReleaseState.value = AppReleaseState.Checking
                        val remoteResult = remoteConfigManager.fetchConfig(forceRefresh = false)
                        val remoteConfig = when (remoteResult) {
                            is RemoteConfigFetchResult.Success -> remoteResult.config.also { _remoteConfig.value = it }
                            is RemoteConfigFetchResult.Failed -> remoteResult.cachedConfig
                        }
                        val result = if (remoteConfig != null) {
                            RemoteConfigManager.evaluateAppUpdate(config = remoteConfig, repoSlug = repoSlug)
                        } else {
                            if (repoSlug.isBlank()) {
                                _appReleaseState.value = AppReleaseState.NotConfigured
                                return@launch
                            }
                            gitHubAppUpdateManager.fetchLatestRelease(repoSlug)
                        }
                        _appReleaseState.value = result
                        if (result is AppReleaseState.UpdateAvailable) {
                            startAppUpdateFlow(result)
                        } else if (result is AppReleaseState.UpToDate) {
                            bypassedAppUpdateTag = null
                            _appUpdatePrompt.value = null
                            updateNotificationHelper.cancelAppUpdateNotification()
                            _snackbarEvents.tryEmit("Vido v${result.currentVersion} is up to date")
                        } else if (result is AppReleaseState.Failed) {
                            _snackbarEvents.tryEmit(result.message)
                        }
                    }
                }
            }
            UpdateNotificationAction.YTDLP_UPDATE -> {
                updateNotificationHelper.cancelYtDlpUpdateNotification()
                val existing = _pendingUpdate.value
                if (existing != null) {
                    _updateState.value = existing
                    installRequiredUpdate()
                } else {
                    viewModelScope.launch {
                        val readyState = awaitEngineReady() ?: run {
                            _snackbarEvents.tryEmit("Engine is not ready yet. Please try again.")
                            return@launch
                        }
                        val result = ytDlpManager.checkForUpdates(knownBinaryVersion = readyState.ytDlp.version)
                        when (result) {
                            is UpdateCheckResult.UpdateAvailable -> {
                                _pendingUpdate.value = result
                                _updateState.value = result
                                installRequiredUpdate()
                            }
                            is UpdateCheckResult.UpToDate -> {
                                _pendingUpdate.value = null
                                _updateState.value = result
                                _snackbarEvents.tryEmit("Engine is up to date")
                            }
                            is UpdateCheckResult.RestrictedByChannel -> {
                                _snackbarEvents.tryEmit(result.message)
                            }
                            is UpdateCheckResult.Failed -> {
                                _snackbarEvents.tryEmit(result.error)
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }

    private fun startAppUpdateFlow(available: AppReleaseState.UpdateAvailable) {
        val release = available.release
        val needsEngineUpdate = _pendingUpdate.value != null && _updateState.value !is UpdateCheckResult.Updated
        if (needsEngineUpdate) {
            _appUpdatePrompt.value = available
            installCombinedUpdate(release)
        } else if (!release.apkDownloadUrl.isNullOrBlank()) {
            _appUpdatePrompt.value = available
            downloadAndVerifyAppUpdate(release)
        } else {
            _appUpdatePrompt.value = null
            _openReleasePageEvent.tryEmit(release.releasePageUrl)
        }
    }

    private fun checkYtDlpUpdatesWhenReady(
        nowMs: Long = System.currentTimeMillis(),
        force: Boolean = false
    ) {
        if (!force && ytDlpCheckJob?.isActive == true) return
        if (!force && (updateCoordinator.isBackgroundRunning.value || _updateState.value is UpdateCheckResult.Updating)) return
        ytDlpCheckJob = viewModelScope.launch {
            preferencesDataStore.updateLastYtDlpUpdateCheckMs(nowMs)
            val readyState = awaitEngineReady() ?: return@launch
            val result = ytDlpManager.checkForUpdates(knownBinaryVersion = readyState.ytDlp.version)
            if (result is UpdateCheckResult.UpdateAvailable) {
                val prefs = preferencesDataStore.preferencesFlow.first()
                _pendingUpdate.value = result
                _updateState.value = result
                updateCoordinator.setPendingEngineCandidate(result)
                if (shouldNotifyUpdate(result.latestVersion, prefs.lastNotifiedYtDlpTag)) {
                    val posted = updateNotificationHelper.notifyYtDlpUpdateAvailable(
                        latestVersion = result.latestVersion,
                        candidate = result
                    )
                    if (posted) {
                        preferencesDataStore.updateLastNotifiedYtDlpTag(result.latestVersion)
                    }
                }
            }
        }
    }

    private suspend fun resolvePendingEngineUpdate(): UpdateCheckResult.UpdateAvailable? {
        val currentState = _updateState.value
        val existing = _pendingUpdate.value
        if (existing != null &&
            currentState !is UpdateCheckResult.Updated &&
            currentState !is UpdateCheckResult.UpToDate
        ) {
            return existing
        }
        val activeCheck = ytDlpCheckJob
        if (activeCheck?.isActive == true) {
            activeCheck.join()
            val afterJoin = _pendingUpdate.value
            if (afterJoin != null &&
                _updateState.value !is UpdateCheckResult.Updated &&
                _updateState.value !is UpdateCheckResult.UpToDate
            ) {
                return afterJoin
            }
            if (_updateState.value is UpdateCheckResult.UpToDate ||
                _updateState.value is UpdateCheckResult.Updated
            ) {
                return null
            }
        }
        val readyState = awaitEngineReady()
        val config = _remoteConfig.value ?: run {
            val prefs = preferencesDataStore.preferencesFlow.first()
            remoteConfigManager.parseConfig(prefs.remoteConfigJson)
        }
        val evaluated = if (config != null) {
            ytDlpManager.evaluateRemoteUpdate(
                remote = config.ytdlp,
                knownBinaryVersion = readyState?.ytDlp?.version
            )
        } else {
            ytDlpManager.checkForUpdates(knownBinaryVersion = readyState?.ytDlp?.version)
        }
        return when (evaluated) {
            is UpdateCheckResult.UpdateAvailable -> {
                _pendingUpdate.value = evaluated
                _updateState.value = evaluated
                updateCoordinator.setPendingEngineCandidate(evaluated)
                evaluated
            }
            is UpdateCheckResult.UpToDate -> {
                _pendingUpdate.value = null
                _updateState.value = evaluated
                updateCoordinator.setPendingEngineCandidate(null)
                null
            }
            else -> null
        }
    }

    private suspend fun resolvePendingAppUpdate(): AppReleaseState.UpdateAvailable? {
        _appUpdatePrompt.value?.let { return it }
        (_appReleaseState.value as? AppReleaseState.UpdateAvailable)?.let { return it }
        val prefs = preferencesDataStore.preferencesFlow.first()
        val config = _remoteConfig.value ?: remoteConfigManager.parseConfig(prefs.remoteConfigJson) ?: return null
        val repoSlug = GitHubAppUpdateManager.normalizeRepoSlug(prefs.githubReleaseRepo)
            ?: io.github.juniorsir.vido.BuildConfig.DEFAULT_GITHUB_REPO
        val evaluated = RemoteConfigManager.evaluateAppUpdate(config = config, repoSlug = repoSlug)
        return (evaluated as? AppReleaseState.UpdateAvailable)?.also {
            _appReleaseState.value = it
            updateCoordinator.setPendingAppRelease(it.release)
        }
    }

    fun installRequiredUpdate() {
        val candidate = _pendingUpdate.value ?: return
        if (updateCoordinator.isBackgroundRunning.value ||
            appUpdateDownloadJob?.isActive == true ||
            _updateState.value is UpdateCheckResult.Updating
        ) return
        inAppEngineUpdateActive = true
        updateNotificationHelper.cancelYtDlpUpdateNotification()
        _updateState.value = UpdateCheckResult.Updating(candidate.latestVersion, "Downloading update...")
        updateCoordinator.updateEngineState(_updateState.value)
        viewModelScope.launch {
            try {
                val res = ytDlpManager.installVerifiedUpdate(candidate) { stage ->
                    val updating = UpdateCheckResult.Updating(candidate.latestVersion, stage)
                    _updateState.value = updating
                    updateCoordinator.updateEngineState(updating)
                }
                _updateState.value = res
                updateCoordinator.updateEngineState(res)
                if (res is UpdateCheckResult.Updated) {
                    preferencesDataStore.updateLastNotifiedYtDlpTag(null)
                    updateCoordinator.setPendingEngineCandidate(null)
                    engineManager.refreshFromDisk()

                    // If an app update is also pending, complete it in the same flow before restarting.
                    val pendingApp = resolvePendingAppUpdate()
                    if (pendingApp != null) {
                        _pendingUpdate.value = null
                        val upToDate = UpdateCheckResult.UpToDate(res.newVersion)
                        _updateState.value = upToDate
                        updateCoordinator.updateEngineState(upToDate)
                        _appUpdatePrompt.value = pendingApp
                        inAppEngineUpdateActive = false
                        val release = pendingApp.release
                        if (!release.apkDownloadUrl.isNullOrBlank()) {
                            downloadAndVerifyAppUpdate(release)
                        } else {
                            RemoteUrlValidator.safeHttpsUrl(release.installActionUrl)?.let { safeUrl ->
                                _openReleasePageEvent.tryEmit(safeUrl)
                            }
                        }
                        return@launch
                    }

                    delay(650L)
                    _restartAppEvent.tryEmit(Unit)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val failed = UpdateCheckResult.Failed(e.message?.takeIf { it.isNotBlank() } ?: "Update failed. Please retry.")
                _updateState.value = failed
                updateCoordinator.updateEngineState(failed)
            } finally {
                inAppEngineUpdateActive = false
            }
        }
    }

    fun saveGithubReleaseRepo(rawInput: String) {
        val cleaned = GitHubAppUpdateManager.normalizeRepoSlug(rawInput) ?: rawInput.trim()
        viewModelScope.launch {
            val current = preferencesDataStore.preferencesFlow.first().githubReleaseRepo
            preferencesDataStore.updateGithubReleaseRepo(cleaned)
            if (current != cleaned) {
                preferencesDataStore.updateSkippedAppReleaseTag(null)
                preferencesDataStore.updateLastNotifiedAppTag(null)
                preferencesDataStore.updateLastAppUpdateCheckMs(0L)
            }
        }
    }

    fun setAutoCheckAppUpdates(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.updateAutoCheckAppUpdates(enabled)
        }
    }

    fun checkForAppUpdate(
        repoInput: String? = null,
        userInitiated: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (_appReleaseState.value is AppReleaseState.Checking) return
        viewModelScope.launch {
            val prefs = preferencesDataStore.preferencesFlow.first()
            val targetRepo = (repoInput ?: prefs.githubReleaseRepo).trim()
            if (targetRepo.isEmpty()) {
                if (prefs.githubReleaseRepo.isNotEmpty()) {
                    preferencesDataStore.updateGithubReleaseRepo("")
                }
                _appReleaseState.value = AppReleaseState.NotConfigured
                if (userInitiated) {
                    _snackbarEvents.tryEmit("Enter a GitHub repository (owner/repo) first")
                }
                return@launch
            }

            val normalized = GitHubAppUpdateManager.normalizeRepoSlug(targetRepo)
            if (normalized != null && normalized != prefs.githubReleaseRepo) {
                preferencesDataStore.updateGithubReleaseRepo(normalized)
            }

            preferencesDataStore.updateLastAppUpdateCheckMs(nowMs)
            _appReleaseState.value = AppReleaseState.Checking
            val result = gitHubAppUpdateManager.fetchLatestRelease(normalized ?: targetRepo)
            _appReleaseState.value = result

            when (result) {
                is AppReleaseState.UpdateAvailable -> {
                    // All newer app releases are mandatory — ignore any legacy skipped tag.
                    _appUpdatePrompt.value = result
                    if (!userInitiated && shouldNotifyUpdate(result.release.tagName, prefs.lastNotifiedAppTag)) {
                        val posted = updateNotificationHelper.notifyAppUpdateAvailable(result.release)
                        if (posted) {
                            preferencesDataStore.updateLastNotifiedAppTag(result.release.tagName)
                        }
                    }
                }
                is AppReleaseState.UpToDate -> {
                    bypassedAppUpdateTag = null
                    _appUpdatePrompt.value = null
                    updateNotificationHelper.cancelAppUpdateNotification()
                    if (userInitiated) {
                        _snackbarEvents.tryEmit("Vido v${result.currentVersion} is up to date")
                    }
                }
                is AppReleaseState.Failed -> {
                    if (userInitiated) {
                        _snackbarEvents.tryEmit(result.message)
                    }
                }
                else -> Unit
            }
        }
    }

    fun openCurrentAppUpdatePrompt() {
        val current = _appReleaseState.value as? AppReleaseState.UpdateAvailable ?: return
        bypassedAppUpdateTag = null
        _appUpdateInstallState.value = AppUpdateInstallState.Idle
        _appUpdatePrompt.value = current
    }

    /** Dismisses the update prompt for the current session when Android cannot install the APK in place. */
    fun bypassIncompatibleAppUpdate() {
        bypassedAppUpdateTag = _appUpdatePrompt.value?.release?.tagName
        _appUpdatePrompt.value = null
        _appUpdateInstallState.value = AppUpdateInstallState.Idle
    }

    fun installCombinedUpdate(release: GitHubAppRelease) {
        if (updateCoordinator.isBackgroundRunning.value ||
            appUpdateDownloadJob?.isActive == true ||
            _updateState.value is UpdateCheckResult.Updating
        ) return

        updateNotificationHelper.cancelAppUpdateNotification()
        updateNotificationHelper.cancelYtDlpUpdateNotification()
        val targetDir = java.io.File(context.cacheDir, "app_updates")

        appUpdateDownloadJob = viewModelScope.launch {
            inAppEngineUpdateActive = true
            try {
                val candidate = resolvePendingEngineUpdate()
                if (candidate != null) {
                    val engineStart = UpdateCheckResult.Updating(candidate.latestVersion, "Updating engine…")
                    _updateState.value = engineStart
                    updateCoordinator.updateEngineState(engineStart)
                    val engineRes = ytDlpManager.installVerifiedUpdate(candidate) { stage ->
                        val updating = UpdateCheckResult.Updating(candidate.latestVersion, stage)
                        _updateState.value = updating
                        updateCoordinator.updateEngineState(updating)
                    }
                    when (engineRes) {
                        is UpdateCheckResult.Updated -> {
                            preferencesDataStore.updateLastNotifiedYtDlpTag(null)
                            updateCoordinator.setPendingEngineCandidate(null)
                            _pendingUpdate.value = null
                            val upToDate = UpdateCheckResult.UpToDate(engineRes.newVersion)
                            _updateState.value = upToDate
                            updateCoordinator.updateEngineState(upToDate)
                            engineManager.refreshFromDisk()
                        }
                        is UpdateCheckResult.Failed -> {
                            _updateState.value = engineRes
                            updateCoordinator.updateEngineState(engineRes)
                            val failed = AppUpdateInstallState.Failed(engineRes.error)
                            _appUpdateInstallState.value = failed
                            updateCoordinator.updateAppInstallState(failed)
                            return@launch
                        }
                        is UpdateCheckResult.RestrictedByChannel,
                        is UpdateCheckResult.UpToDate -> {
                            _pendingUpdate.value = null
                            updateCoordinator.setPendingEngineCandidate(null)
                            _updateState.value = engineRes
                            updateCoordinator.updateEngineState(engineRes)
                        }
                        else -> {
                            val msg = "Engine update did not complete. Please retry."
                            val engineFailed = UpdateCheckResult.Failed(msg)
                            _updateState.value = engineFailed
                            updateCoordinator.updateEngineState(engineFailed)
                            val failed = AppUpdateInstallState.Failed(msg)
                            _appUpdateInstallState.value = failed
                            updateCoordinator.updateAppInstallState(failed)
                            return@launch
                        }
                    }
                }
                inAppEngineUpdateActive = false

                if (!release.apkDownloadUrl.isNullOrBlank()) {
                    val dlStart = AppUpdateInstallState.Downloading(0, 0L, release.apkSizeBytes)
                    _appUpdateInstallState.value = dlStart
                    updateCoordinator.updateAppInstallState(dlStart)
                    val finalState = gitHubAppUpdateManager.downloadAndVerifyApk(
                        release = release,
                        targetDir = targetDir,
                        onState = { state ->
                            _appUpdateInstallState.value = state
                            updateCoordinator.updateAppInstallState(state)
                        }
                    )
                    _appUpdateInstallState.value = finalState
                    updateCoordinator.updateAppInstallState(finalState)
                    if (finalState is AppUpdateInstallState.Verified) {
                        _snackbarEvents.tryEmit("APK verified via SHA-256 — ready to install")
                    } else if (finalState is AppUpdateInstallState.VerificationFailed) {
                        _snackbarEvents.tryEmit("Update verification failed — file discarded")
                    }
                } else {
                    RemoteUrlValidator.safeHttpsUrl(release.installActionUrl)?.let { safeUrl ->
                        _openReleasePageEvent.tryEmit(safeUrl)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val msg = e.message?.takeIf { it.isNotBlank() } ?: "Update failed. Please retry."
                if (_updateState.value is UpdateCheckResult.Updating) {
                    val engineFailed = UpdateCheckResult.Failed(msg)
                    _updateState.value = engineFailed
                    updateCoordinator.updateEngineState(engineFailed)
                }
                val failed = AppUpdateInstallState.Failed(msg)
                _appUpdateInstallState.value = failed
                updateCoordinator.updateAppInstallState(failed)
            } finally {
                inAppEngineUpdateActive = false
            }
        }
    }

    fun downloadAndVerifyAppUpdate(release: GitHubAppRelease) {
        if (updateCoordinator.isBackgroundRunning.value || appUpdateDownloadJob?.isActive == true) return
        updateNotificationHelper.cancelAppUpdateNotification()
        val targetDir = java.io.File(context.cacheDir, "app_updates")
        val dlStart = AppUpdateInstallState.Downloading(0, 0L, release.apkSizeBytes)
        _appUpdateInstallState.value = dlStart
        updateCoordinator.updateAppInstallState(dlStart)
        appUpdateDownloadJob = viewModelScope.launch {
            try {
                val finalState = gitHubAppUpdateManager.downloadAndVerifyApk(
                    release = release,
                    targetDir = targetDir,
                    onState = { state ->
                        _appUpdateInstallState.value = state
                        updateCoordinator.updateAppInstallState(state)
                    }
                )
                _appUpdateInstallState.value = finalState
                updateCoordinator.updateAppInstallState(finalState)
                if (finalState is AppUpdateInstallState.Verified) {
                    _snackbarEvents.tryEmit("APK verified via SHA-256 — ready to install")
                } else if (finalState is AppUpdateInstallState.VerificationFailed) {
                    _snackbarEvents.tryEmit("Update verification failed — file discarded")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val failed = AppUpdateInstallState.Failed(e.message?.takeIf { it.isNotBlank() } ?: "Download failed. Please retry.")
                _appUpdateInstallState.value = failed
                updateCoordinator.updateAppInstallState(failed)
            }
        }
    }

    fun startStreamPlayback(request: StreamPlaybackRequest) {
        _activePlayback.value = request
    }

    fun clearStreamPlayback() {
        _activePlayback.value = null
    }

    fun notifyPlaybackUnavailable() {
        _snackbarEvents.tryEmit("No direct stream URL available for preview")
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
    }

    fun handleSharedText(text: String?) {
        handleSharedContent(listOf(text))
    }

    fun handleSharedContent(candidates: List<String?>) {
        val extracted = MediaUtils.extractSharedUrl(candidates)
        if (extracted == null) {
            _snackbarEvents.tryEmit("No valid HTTP or HTTPS link found in shared content")
            return
        }
        clearStreamPlayback()
        dismissDuplicatePrompt()
        _urlInput.value = extracted
        _openHomeEvent.tryEmit(Unit)
        if (_pendingUpdate.value != null) {
            _snackbarEvents.tryEmit("Shared link loaded — finish updating to process")
            return
        }
        _snackbarEvents.tryEmit("Processing shared link...")
        analyzeUrl(extracted)
    }

    fun analyzeUrl(overrideUrl: String? = null, forceRefresh: Boolean = false) {
        val target = (overrideUrl ?: _urlInput.value).trim()
        if (!MediaUtils.isValidHttpUrl(target)) {
            analyzeJob?.cancel()
            _extractionState.value = ExtractionUiState.Error("Enter a valid HTTP or HTTPS media URL.", target)
            return
        }
        val current = _extractionState.value
        if (!forceRefresh && current is ExtractionUiState.Loading && current.url == target) {
            return
        }
        analyzeJob?.cancel()
        _urlInput.value = target
        _extractionState.value = ExtractionUiState.Loading(target)

        analyzeJob = viewModelScope.launch {
            val state = engineState.value
            if (!state.isReady) {
                val refreshed = engineManager.verifyStandbyOrInstalled()
                if (!isActive) return@launch
                if (!refreshed.isReady) {
                    _extractionState.value = ExtractionUiState.Error(
                        refreshed.lastError ?: "Engine is still getting ready. Please try again in a moment.",
                        target
                    )
                    return@launch
                }
            }

            ytDlpManager.fetchMetadata(
                url = target,
                useCookies = preferences.value.cookiesEnabled,
                forceRefresh = forceRefresh
            ).fold(
                onSuccess = { metadata ->
                    refreshTempCacheSize()
                    if (!isActive) return@launch
                    _extractionState.value = ExtractionUiState.Success(metadata)
                    _openFormatSelection.tryEmit(Unit)
                },
                onFailure = { err ->
                    refreshTempCacheSize()
                    if (!isActive) return@launch
                    val needsCookies = err is YouTubeBotCheckException ||
                        (YtDlpManager.isYouTubeUrl(target) && YtDlpManager.isYouTubeBotCheckError(err.message))
                    _extractionState.value = ExtractionUiState.Error(
                        message = err.message ?: "Could not extract metadata for this URL.",
                        url = target,
                        needsCookies = needsCookies
                    )
                }
            )
        }
    }

    fun retryAnalyze(url: String) {
        analyzeUrl(overrideUrl = url, forceRefresh = true)
    }

    fun clearExtractionError() {
        if (_extractionState.value is ExtractionUiState.Error) {
            _extractionState.value = ExtractionUiState.Idle
        }
    }

    fun requestSingleDownload(
        metadata: MediaMetadata,
        mediaKind: MediaKind,
        videoFormat: FormatOption?,
        audioFormat: FormatOption?,
        outputContainer: String,
        filenameBase: String,
        downloadSubtitles: Boolean,
        subtitleLang: String?,
        embedMetadata: Boolean,
        embedThumbnail: Boolean,
        preferStreamCopy: Boolean,
        sponsorBlockCategories: Set<SponsorBlockCategory> = emptySet(),
        forceDuplicate: Boolean = false
    ) {
        val formatSelector = when (mediaKind) {
            MediaKind.COMBINED -> videoFormat?.formatId ?: "best"
            MediaKind.VIDEO_ONLY -> {
                val v = videoFormat?.formatId ?: "bestvideo"
                val a = audioFormat?.formatId ?: "bestaudio"
                "$v+$a/best"
            }
            MediaKind.AUDIO_ONLY -> audioFormat?.formatId ?: "bestaudio/best"
            MediaKind.PLAYLIST_ITEM -> "bestvideo+bestaudio/best"
        }

        val qualityLabel = when (mediaKind) {
            MediaKind.COMBINED -> videoFormat?.qualityLabel ?: "Best"
            MediaKind.VIDEO_ONLY -> videoFormat?.qualityLabel ?: "Best Video"
            MediaKind.AUDIO_ONLY -> audioFormat?.qualityLabel ?: outputContainer.uppercase()
            MediaKind.PLAYLIST_ITEM -> "Best"
        }

        val codecSummary = buildString {
            when (mediaKind) {
                MediaKind.COMBINED -> append(videoFormat?.codecSummary ?: outputContainer.uppercase())
                MediaKind.VIDEO_ONLY -> {
                    append(videoFormat?.vcodec?.substringBefore(".") ?: "video")
                    append(" + ")
                    append(audioFormat?.acodec?.substringBefore(".") ?: "audio")
                }
                MediaKind.AUDIO_ONLY -> append(audioFormat?.acodec?.substringBefore(".") ?: outputContainer)
                MediaKind.PLAYLIST_ITEM -> append("auto")
            }
        }

        val estimatedBytes = when (mediaKind) {
            MediaKind.COMBINED -> FormatCurator.estimateFormatBytes(videoFormat, metadata.durationSeconds)
            MediaKind.VIDEO_ONLY -> FormatCurator.estimateTotalBytes(videoFormat, audioFormat, metadata.durationSeconds)
            MediaKind.AUDIO_ONLY -> FormatCurator.estimateFormatBytes(audioFormat, metadata.durationSeconds)
            MediaKind.PLAYLIST_ITEM -> null
        }

        val safeName = MediaUtils.sanitizeFilename(filenameBase.ifBlank { metadata.title })
        val task = DownloadTaskEntity(
            id = UUID.randomUUID().toString(),
            sourceUrl = metadata.sourceUrl,
            title = metadata.title,
            uploader = metadata.uploader,
            thumbnailUrl = metadata.thumbnailUrl,
            durationSeconds = metadata.durationSeconds,
            mediaKind = mediaKind,
            videoFormatId = videoFormat?.formatId,
            audioFormatId = audioFormat?.formatId,
            formatSelector = formatSelector,
            outputContainer = outputContainer.lowercase(),
            outputFileName = "$safeName.${outputContainer.lowercase()}",
            qualityLabel = qualityLabel,
            codecSummary = codecSummary,
            downloadSubtitles = downloadSubtitles,
            subtitleLang = subtitleLang,
            embedMetadata = embedMetadata,
            embedThumbnail = embedThumbnail,
            preferStreamCopy = preferStreamCopy,
            sponsorBlockCategories = SponsorBlockCategory.serialize(sponsorBlockCategories),
            status = DownloadStatus.QUEUED,
            totalBytes = estimatedBytes
        )

        viewModelScope.launch {
            val prefs = preferences.value
            if (!forceDuplicate && prefs.duplicateCheckEnabled && repository.existsByUrl(metadata.sourceUrl)) {
                _duplicatePrompt.value = task
            } else {
                downloadManager.enqueueAndStart(task)
                _snackbarEvents.tryEmit("Added to download queue")
            }
        }
    }

    fun confirmDuplicateDownload() {
        val pending = _duplicatePrompt.value ?: return
        _duplicatePrompt.value = null
        viewModelScope.launch {
            downloadManager.enqueueAndStart(pending)
            _snackbarEvents.tryEmit("Added to download queue")
        }
    }

    fun dismissDuplicatePrompt() {
        _duplicatePrompt.value = null
    }

    fun enqueuePlaylistEntries(
        entries: List<PlaylistEntry>,
        audioOnly: Boolean,
        outputContainer: String
    ) {
        if (entries.isEmpty()) return
        val prefs = preferences.value
        val tasks = entries.map { entry ->
            val safeName = MediaUtils.sanitizeFilename(entry.title)
            DownloadTaskEntity(
                id = UUID.randomUUID().toString(),
                sourceUrl = entry.url,
                title = entry.title,
                uploader = entry.uploader,
                thumbnailUrl = entry.thumbnailUrl,
                durationSeconds = entry.durationSeconds,
                mediaKind = if (audioOnly) MediaKind.AUDIO_ONLY else MediaKind.PLAYLIST_ITEM,
                videoFormatId = null,
                audioFormatId = null,
                formatSelector = if (audioOnly) "bestaudio/best" else "bestvideo+bestaudio/best",
                outputContainer = outputContainer.lowercase(),
                outputFileName = "$safeName.${outputContainer.lowercase()}",
                qualityLabel = if (audioOnly) outputContainer.uppercase() else "Best Available",
                codecSummary = if (audioOnly) outputContainer.uppercase() else "auto merge",
                downloadSubtitles = false,
                subtitleLang = null,
                embedMetadata = prefs.embedMetadata,
                embedThumbnail = prefs.embedThumbnail,
                preferStreamCopy = prefs.preferStreamCopy,
                sponsorBlockCategories = if (prefs.sponsorBlockEnabled) {
                    SponsorBlockCategory.serialize(prefs.sponsorBlockCategories)
                } else {
                    ""
                },
                status = DownloadStatus.QUEUED
            )
        }
        viewModelScope.launch {
            downloadManager.enqueueBatchAndStart(tasks)
            _snackbarEvents.tryEmit("Queued ${tasks.size} playlist items")
        }
    }

    fun pauseTask(taskId: String) = downloadManager.pause(taskId)
    fun resumeOrRetryTask(taskId: String) = downloadManager.resumeOrRetry(taskId)
    fun cancelTask(taskId: String) = downloadManager.cancel(taskId)

    fun deleteTask(task: DownloadTaskEntity, deleteMediaFile: Boolean) {
        viewModelScope.launch {
            if (deleteMediaFile) {
                storagePublisher.deletePublishedUri(task.outputUri)
            }
            storagePublisher.cleanupTaskWorkspace(task.id)
            repository.deleteById(task.id)
            _snackbarEvents.tryEmit(if (deleteMediaFile) "Deleted record and file" else "Removed from list")
        }
    }

    fun clearCompleted() {
        viewModelScope.launch {
            repository.clearCompleted()
            _snackbarEvents.tryEmit("Cleared completed items")
        }
    }

    // Settings updates
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferencesDataStore.updateThemeMode(mode) }
    fun setStorageMode(mode: StorageMode) = viewModelScope.launch { preferencesDataStore.updateStorageMode(mode) }
    fun setSafFolder(uri: Uri?) = viewModelScope.launch {
        if (uri == null) {
            preferencesDataStore.updateSafFolder(null, null)
        } else {
            val name = DocumentFile.fromTreeUri(context, uri)?.name ?: uri.lastPathSegment ?: "Selected Folder"
            preferencesDataStore.updateSafFolder(uri.toString(), name)
        }
    }
    fun setMaxConcurrent(value: Int) = viewModelScope.launch {
        preferencesDataStore.updateMaxConcurrent(value)
        downloadManager.dispatchPending()
    }
    fun setSpeedLimitKbps(value: Int) = viewModelScope.launch { preferencesDataStore.updateSpeedLimitKbps(value) }
    fun setMaxRetries(value: Int) = viewModelScope.launch { preferencesDataStore.updateMaxRetries(value) }
    fun setDuplicateCheck(enabled: Boolean) = viewModelScope.launch { preferencesDataStore.updateDuplicateCheck(enabled) }
    fun setEmbedMetadata(enabled: Boolean) = viewModelScope.launch { preferencesDataStore.updateEmbedMetadata(enabled) }
    fun setEmbedThumbnail(enabled: Boolean) = viewModelScope.launch { preferencesDataStore.updateEmbedThumbnail(enabled) }
    fun setPreferStreamCopy(enabled: Boolean) = viewModelScope.launch { preferencesDataStore.updatePreferStreamCopy(enabled) }
    fun setDefaultVideoContainer(value: String) = viewModelScope.launch { preferencesDataStore.updateDefaultVideoContainer(value) }
    fun setDefaultAudioFormat(value: String) = viewModelScope.launch { preferencesDataStore.updateDefaultAudioFormat(value) }
    fun setDefaultSubtitleLang(value: String) = viewModelScope.launch { preferencesDataStore.updateDefaultSubtitleLang(value) }
    fun setFilenameTemplate(value: String) = viewModelScope.launch { preferencesDataStore.updateFilenameTemplate(value) }
    fun setAutoFreeFfmpeg(enabled: Boolean) = viewModelScope.launch { preferencesDataStore.updateAutoFreeFfmpeg(enabled) }
    fun setSponsorBlockEnabled(enabled: Boolean) = viewModelScope.launch { preferencesDataStore.updateSponsorBlockEnabled(enabled) }
    fun toggleSponsorBlockCategory(category: SponsorBlockCategory) = viewModelScope.launch {
        val current = preferencesDataStore.preferencesFlow.first().sponsorBlockCategories
        val updated = if (category in current) current - category else current + category
        preferencesDataStore.updateSponsorBlockCategories(updated)
    }
    fun saveSitePreset(preset: SitePreset) = viewModelScope.launch {
        val normalized = SitePreset.normalizeDomain(preset.domain) ?: run {
            _snackbarEvents.tryEmit("Enter a valid domain (e.g. youtube.com)")
            return@launch
        }
        val allowed = if (preset.audioOnly) SitePreset.audioContainers else SitePreset.videoContainers
        val cleanExt = preset.container.lowercase().takeIf { it in allowed } ?: allowed.first()
        val cleanPreset = preset.copy(domain = normalized, container = cleanExt)
        val current = preferencesDataStore.preferencesFlow.first().sitePresets
        val updated = current.filterNot { it.domain.equals(normalized, ignoreCase = true) } + cleanPreset
        preferencesDataStore.updateSitePresets(updated)
        _snackbarEvents.tryEmit("Saved preset for $normalized")
    }
    fun deleteSitePreset(domain: String) = viewModelScope.launch {
        val normalized = SitePreset.normalizeDomain(domain) ?: domain.lowercase()
        val current = preferencesDataStore.preferencesFlow.first().sitePresets
        val updated = current.filterNot { it.domain.equals(normalized, ignoreCase = true) }
        preferencesDataStore.updateSitePresets(updated)
        _snackbarEvents.tryEmit("Removed preset for $normalized")
    }
    fun acknowledgeAuthorizedUse() = viewModelScope.launch { preferencesDataStore.acknowledgeAuthorizedUse() }

    fun refreshTempCacheSize() {
        if (cacheRefreshJob?.isActive == true) return
        cacheRefreshJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val sizes = storagePublisher.getRuntimeCacheSizes()
            _tempCacheBytes.value = sizes.tempBytes
            _pythonCacheBytes.value = sizes.pythonBytes
            _ffmpegCacheBytes.value = sizes.ffmpegBytes
            _engineCacheBytes.value = sizes.totalEngineBytes
            engineManager.refreshFromDisk()
        }
    }

    fun clearTempCache() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val freed = storagePublisher.clearTemporaryCache()
            _tempCacheBytes.value = storagePublisher.getTemporaryCacheBytes()
            _snackbarEvents.tryEmit(
                if (freed > 0L) "Freed ${MediaUtils.formatBytes(freed)} of temporary cache"
                else "Temporary cache is already clean"
            )
        }
    }

    fun clearFfmpegRuntimeCache() {
        val summary = downloadManager.notificationSummary.value
        if (summary.activeCount > 0 || summary.queuedCount > 0) {
            _snackbarEvents.tryEmit("Finish or pause active downloads before freeing FFmpeg cache")
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val freed = storagePublisher.clearFfmpegRuntimeCache()
            engineManager.resetFfmpegToStandby()
            val sizes = storagePublisher.getRuntimeCacheSizes()
            _pythonCacheBytes.value = sizes.pythonBytes
            _ffmpegCacheBytes.value = sizes.ffmpegBytes
            _engineCacheBytes.value = sizes.totalEngineBytes
            _snackbarEvents.tryEmit(
                if (freed > 0L) "Freed ${MediaUtils.formatBytes(freed)} of FFmpeg files"
                else "FFmpeg runtime cache is already clean"
            )
        }
    }

    fun clearEngineRuntimeCache() {
        val summary = downloadManager.notificationSummary.value
        if (summary.activeCount > 0 || summary.queuedCount > 0) {
            _snackbarEvents.tryEmit("Finish or pause active downloads before clearing engine runtime cache")
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val freed = storagePublisher.clearEngineRuntimeCache()
            engineManager.resetToStandby()
            val sizes = storagePublisher.getRuntimeCacheSizes()
            _pythonCacheBytes.value = sizes.pythonBytes
            _ffmpegCacheBytes.value = sizes.ffmpegBytes
            _engineCacheBytes.value = sizes.totalEngineBytes
            _snackbarEvents.tryEmit(
                if (freed > 0L) "Reclaimed ${MediaUtils.formatBytes(freed)} of unpacked engine files"
                else "Engine runtime cache is already clean"
            )
        }
    }

    companion object {
        const val AUTO_UPDATE_CHECK_COOLDOWN_MS = 15L * 60L * 1000L

        internal fun shouldRunAutoCheck(
            nowMs: Long,
            lastCheckMs: Long,
            cooldownMs: Long = AUTO_UPDATE_CHECK_COOLDOWN_MS
        ): Boolean {
            if (lastCheckMs <= 0L) return true
            if (nowMs < lastCheckMs) return true
            return (nowMs - lastCheckMs) >= cooldownMs
        }

        internal fun shouldNotifyUpdate(
            candidateTag: String,
            lastNotifiedTag: String?,
            skippedTag: String? = null
        ): Boolean {
            val normalized = candidateTag.trim()
            if (normalized.isEmpty()) return false
            if (!skippedTag.isNullOrBlank() && normalized == skippedTag.trim()) return false
            if (!lastNotifiedTag.isNullOrBlank() && normalized == lastNotifiedTag.trim()) return false
            return true
        }
    }
}
