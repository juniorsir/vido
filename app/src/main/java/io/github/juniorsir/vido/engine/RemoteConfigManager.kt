package io.github.juniorsir.vido.engine

import android.os.Build
import io.github.juniorsir.vido.BuildConfig
import io.github.juniorsir.vido.core.model.AppReleaseState
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import io.github.juniorsir.vido.core.model.RemoteAppAsset
import io.github.juniorsir.vido.core.model.RemoteConfigFetchResult
import io.github.juniorsir.vido.core.model.RemoteConfigPayload
import io.github.juniorsir.vido.core.model.RemoteUrlValidator
import io.github.juniorsir.vido.core.model.RemoteYtDlpConfig
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import io.github.juniorsir.vido.data.local.PreferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemoteConfigManager @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val preferencesDataStore: PreferencesDataStore,
    private val diagnostics: EngineDiagnosticsManager
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parseConfig(rawJson: String?): RemoteConfigPayload? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            json.decodeFromString(RemoteConfigPayload.serializer(), rawJson)
        }.getOrNull()
    }

    suspend fun fetchConfig(
        endpointUrl: String = BuildConfig.REMOTE_CONFIG_URL,
        forceRefresh: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): RemoteConfigFetchResult = fetchConfigInternal(
        endpointUrl = endpointUrl,
        forceRefresh = forceRefresh,
        nowMs = nowMs,
        allow304Retry = true
    )

    private suspend fun fetchConfigInternal(
        endpointUrl: String,
        forceRefresh: Boolean,
        nowMs: Long,
        allow304Retry: Boolean
    ): RemoteConfigFetchResult = withContext(Dispatchers.IO) {
        val prefs = preferencesDataStore.preferencesFlow.first()
        val cachedPayload = parseConfig(prefs.remoteConfigJson)
        val cachedEtag = if (forceRefresh || cachedPayload == null) null else prefs.remoteConfigEtag

        val safeEndpoint = RemoteUrlValidator.safeHttpsUrl(endpointUrl)
            ?: return@withContext RemoteConfigFetchResult.Failed(
                message = "Remote config URL must use HTTPS.",
                cachedConfig = cachedPayload
            )

        return@withContext try {
            val reqBuilder = Request.Builder()
                .url(safeEndpoint)
                .header("Accept", "application/json")
                .header("User-Agent", "Vido-Android/${BuildConfig.VERSION_NAME}")
            if (!cachedEtag.isNullOrBlank()) {
                reqBuilder.header("If-None-Match", cachedEtag)
            }

            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                when (resp.code) {
                    304 -> {
                        if (cachedPayload != null) {
                            preferencesDataStore.updateLastRemoteConfigCheckMs(nowMs)
                            diagnostics.log("RemoteConfig", "INFO", "Config unchanged (HTTP 304 Not Modified)")
                            RemoteConfigFetchResult.Success(
                                config = cachedPayload,
                                etag = resp.header("ETag")?.takeIf { it.isNotBlank() } ?: cachedEtag,
                                notModified = true
                            )
                        } else {
                            // Server replied 304 but local cache is missing/corrupt; clear ETag and retry once cleanly.
                            preferencesDataStore.updateRemoteConfigCache("", null, 0L)
                            if (allow304Retry) {
                                return@withContext fetchConfigInternal(
                                    endpointUrl = endpointUrl,
                                    forceRefresh = true,
                                    nowMs = nowMs,
                                    allow304Retry = false
                                )
                            }
                            RemoteConfigFetchResult.Failed("Remote config cache missing after 304.", null)
                        }
                    }

                    in 200..299 -> {
                        val body = resp.body?.string().orEmpty()
                        val parsed = parseConfig(body)
                            ?: return@withContext RemoteConfigFetchResult.Failed(
                                message = "Unable to parse remote config JSON.",
                                cachedConfig = cachedPayload
                            )
                        val newEtag = resp.header("ETag")?.trim()?.takeIf { it.isNotEmpty() }
                        preferencesDataStore.updateRemoteConfigCache(
                            rawJson = body,
                            etag = newEtag,
                            checkedAtMs = nowMs
                        )
                        diagnostics.log(
                            "RemoteConfig",
                            "INFO",
                            "Fetched remote config v${parsed.schemaVersion} (app=${parsed.app.latestVersion}, ytdlp=${parsed.ytdlp.latestVersion}, etag=${newEtag != null})"
                        )
                        RemoteConfigFetchResult.Success(
                            config = parsed,
                            etag = newEtag,
                            notModified = false
                        )
                    }

                    else -> {
                        diagnostics.log("RemoteConfig", "WARN", "Remote config returned HTTP ${resp.code}")
                        RemoteConfigFetchResult.Failed(
                            message = "Remote config returned HTTP ${resp.code}.",
                            cachedConfig = cachedPayload
                        )
                    }
                }
            }
        } catch (e: Exception) {
            diagnostics.log("RemoteConfig", "WARN", "Remote config fetch failed: ${e.message}")
            RemoteConfigFetchResult.Failed(
                message = e.message ?: "Unable to reach remote config.",
                cachedConfig = cachedPayload
            )
        }
    }

    companion object {
        const val MIN_POLL_INTERVAL_MINUTES = 15L
        const val MAX_POLL_INTERVAL_MINUTES = 24L * 60L
        const val DEFAULT_POLL_INTERVAL_MINUTES = 360L

        fun resolvePollCooldownMs(config: RemoteConfigPayload?): Long {
            val minutes = config?.flags?.recommendedPollIntervalMinutes?.toLong()
                ?.takeIf { it > 0L }
                ?: DEFAULT_POLL_INTERVAL_MINUTES
            return minutes.coerceIn(MIN_POLL_INTERVAL_MINUTES, MAX_POLL_INTERVAL_MINUTES) * 60L * 1000L
        }

        fun isAppUpdateRequired(
            config: RemoteConfigPayload,
            currentVersion: String = BuildConfig.VERSION_NAME
        ): Boolean {
            if (config.app.forceUpdate) {
                val latestTag = config.app.latestVersion.trim().ifEmpty { config.app.versionName.trim() }
                if (latestTag.isEmpty() || GitHubAppUpdateManager.isNewerAppVersion(latestTag, currentVersion)) {
                    return true
                }
            }
            val minSupported = config.app.minSupportedVersion.trim()
            if (minSupported.isNotEmpty() &&
                GitHubAppUpdateManager.isNewerAppVersion(minSupported, currentVersion)
            ) {
                return true
            }
            return false
        }

        fun evaluateAppUpdate(
            config: RemoteConfigPayload,
            currentVersion: String = BuildConfig.VERSION_NAME,
            repoSlug: String = BuildConfig.DEFAULT_GITHUB_REPO,
            supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList()
        ): AppReleaseState {
            val app = config.app
            val latestTag = app.latestVersion.trim().ifEmpty { app.versionName.trim() }
            if (latestTag.isEmpty()) {
                return AppReleaseState.Failed("Remote config is missing app version metadata.")
            }

            val isNewer = GitHubAppUpdateManager.isNewerAppVersion(latestTag, currentVersion)
            if (!isNewer) {
                return AppReleaseState.UpToDate(currentVersion = currentVersion, latestTag = latestTag)
            }

            val validAssets = app.assets.filter { asset ->
                asset.name.trim().endsWith(".apk", ignoreCase = true) &&
                    RemoteUrlValidator.safeHttpsUrl(asset.downloadUrl) != null
            }
            val selectedApk = selectBestApkAsset(validAssets, supportedAbis)
            val safeReleasePage = RemoteUrlValidator.safeHttpsUrl(app.releasePageUrl)
                ?: "https://github.com/$repoSlug/releases/tag/$latestTag"
            val safeChecksumUrl = RemoteUrlValidator.safeHttpsUrl(app.checksumUrl)
            val normalizedSha = selectedApk?.sha256?.let { GitHubAppUpdateManager.normalizeSha256Hex(it) }
                ?: GitHubAppUpdateManager.extractSha256FromChecksumText(app.releaseNotes, selectedApk?.name)
            val checksumAssetName = safeChecksumUrl
                ?.substringAfterLast('/')
                ?.substringBefore('?')
                ?.takeIf { it.isNotBlank() }

            val release = GitHubAppRelease(
                repoSlug = repoSlug,
                tagName = latestTag,
                releaseTitle = app.releaseTitle.trim().ifEmpty { latestTag },
                releaseNotes = app.releaseNotes.trim(),
                releasePageUrl = safeReleasePage,
                apkAssetName = selectedApk?.name?.trim()?.takeIf { it.isNotEmpty() },
                apkDownloadUrl = selectedApk?.downloadUrl?.trim()?.takeIf { it.isNotEmpty() },
                apkSizeBytes = selectedApk?.sizeBytes?.takeIf { it > 0L },
                publishedAt = app.publishedAt.trim().takeIf { it.isNotEmpty() },
                expectedSha256 = normalizedSha,
                checksumAssetName = checksumAssetName,
                checksumAssetUrl = safeChecksumUrl
            )
            return AppReleaseState.UpdateAvailable(currentVersion = currentVersion, release = release)
        }

        fun evaluateYtDlpUpdate(
            remote: RemoteYtDlpConfig,
            currentVersion: String,
            lastInstalledTag: String? = null,
            lastInstalledBinVersion: String? = null,
            installedArchiveMatches: Boolean = false
        ): UpdateCheckResult {
            if (!BuildConfig.ALLOW_RUNTIME_YTDLP_UPDATE) {
                return UpdateCheckResult.RestrictedByChannel(
                    "Runtime engine updates are disabled in this store distribution build. Updates arrive via signed app releases."
                )
            }

            val latestTag = remote.latestVersion.trim()
            if (latestTag.isEmpty()) {
                return UpdateCheckResult.Failed("Remote config is missing yt-dlp version metadata.")
            }

            val tagMatches = !lastInstalledTag.isNullOrBlank() &&
                YtDlpManager.versionsEqual(lastInstalledTag, latestTag)
            val binMatches = currentVersion.isBlank() ||
                currentVersion.equals("unknown", ignoreCase = true) ||
                lastInstalledBinVersion.isNullOrBlank() ||
                YtDlpManager.versionsEqual(lastInstalledBinVersion, currentVersion)
            val alreadyInstalledExactRelease = tagMatches && (installedArchiveMatches || binMatches)

            val needsUpdate = !alreadyInstalledExactRelease &&
                YtDlpManager.isVersionNewer(latestTag, currentVersion)
            if (!needsUpdate) {
                return UpdateCheckResult.UpToDate(currentVersion)
            }

            val safeDownloadUrl = RemoteUrlValidator.safeHttpsUrl(remote.downloadUrl)
                ?: return UpdateCheckResult.Failed("Remote config is missing a valid yt-dlp download URL.")
            val safeShaUrl = RemoteUrlValidator.safeHttpsUrl(remote.sha256Url)
            val safeNotesUrl = RemoteUrlValidator.safeHttpsUrl(remote.releasePageUrl)
                ?: "https://github.com/yt-dlp/yt-dlp/releases"

            return UpdateCheckResult.UpdateAvailable(
                currentVersion = currentVersion,
                latestVersion = latestTag,
                downloadUrl = safeDownloadUrl,
                sha256Url = safeShaUrl,
                releaseNotesUrl = safeNotesUrl
            )
        }

        internal fun selectBestApkAsset(
            candidates: List<RemoteAppAsset>,
            supportedAbis: List<String>
        ): RemoteAppAsset? {
            if (candidates.isEmpty()) return null
            val normalizedAbis = supportedAbis.map { it.lowercase(Locale.ROOT) }
            val knownArchTokens = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

            for (abi in normalizedAbis) {
                val match = candidates.firstOrNull { it.name.lowercase(Locale.ROOT).contains(abi) }
                if (match != null) return match
            }

            val universal = candidates.firstOrNull { candidate ->
                val lower = candidate.name.lowercase(Locale.ROOT)
                lower.contains("universal") || knownArchTokens.none { lower.contains(it) }
            }
            return universal ?: candidates.first()
        }
    }
}
