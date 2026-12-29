package io.github.juniorsir.vido.service

import io.github.juniorsir.vido.core.model.AppUpdateInstallState
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates active app and engine updates across [AppUpdateForegroundService] and
 * the in-app ViewModel so progress stays synced and duplicate downloads are prevented.
 */
@Singleton
class UpdateCoordinator @Inject constructor() {

    private val _appInstallState = MutableStateFlow<AppUpdateInstallState>(AppUpdateInstallState.Idle)
    val appInstallState: StateFlow<AppUpdateInstallState> = _appInstallState.asStateFlow()

    private val _engineUpdateState = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
    val engineUpdateState: StateFlow<UpdateCheckResult> = _engineUpdateState.asStateFlow()

    private val _isBackgroundRunning = MutableStateFlow(false)
    val isBackgroundRunning: StateFlow<Boolean> = _isBackgroundRunning.asStateFlow()

    @Volatile
    var latestAppRelease: GitHubAppRelease? = null
        private set

    @Volatile
    var latestEngineCandidate: UpdateCheckResult.UpdateAvailable? = null
        private set

    fun setPendingAppRelease(release: GitHubAppRelease?) {
        latestAppRelease = release
    }

    fun setPendingEngineCandidate(candidate: UpdateCheckResult.UpdateAvailable?) {
        latestEngineCandidate = candidate
    }

    fun updateAppInstallState(state: AppUpdateInstallState) {
        _appInstallState.value = state
    }

    fun updateEngineState(state: UpdateCheckResult) {
        _engineUpdateState.value = state
    }

    fun setBackgroundRunning(running: Boolean) {
        _isBackgroundRunning.value = running
    }

    fun tryBeginBackgroundUpdate(): Boolean {
        synchronized(this) {
            if (_isBackgroundRunning.value) return false
            _isBackgroundRunning.value = true
            return true
        }
    }
}
