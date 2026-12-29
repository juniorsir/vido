package io.github.juniorsir.vido.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.juniorsir.vido.BuildConfig
import io.github.juniorsir.vido.core.model.AppPreferences
import io.github.juniorsir.vido.core.model.SitePreset
import io.github.juniorsir.vido.core.model.SponsorBlockCategory
import io.github.juniorsir.vido.core.model.StorageMode
import io.github.juniorsir.vido.core.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.vidoPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "vido_settings")

@Singleton
class PreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val STORAGE_MODE = stringPreferencesKey("storage_mode")
        val SAF_TREE_URI = stringPreferencesKey("saf_tree_uri")
        val SAF_DISPLAY_NAME = stringPreferencesKey("saf_display_name")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent")
        val SPEED_LIMIT_KBPS = intPreferencesKey("speed_limit_kbps")
        val MAX_RETRIES = intPreferencesKey("max_retries")
        val DUPLICATE_CHECK = booleanPreferencesKey("duplicate_check")
        val EMBED_METADATA = booleanPreferencesKey("embed_metadata")
        val EMBED_THUMBNAIL = booleanPreferencesKey("embed_thumbnail")
        val PREFER_STREAM_COPY = booleanPreferencesKey("prefer_stream_copy")
        val DEFAULT_VIDEO_CONTAINER = stringPreferencesKey("default_video_container")
        val DEFAULT_AUDIO_FORMAT = stringPreferencesKey("default_audio_format")
        val DEFAULT_SUBTITLE_LANG = stringPreferencesKey("default_subtitle_lang")
        val FILENAME_TEMPLATE = stringPreferencesKey("filename_template")
        val AUTHORIZED_ACK = booleanPreferencesKey("authorized_ack")
        val COOKIES_ENABLED = booleanPreferencesKey("cookies_enabled")
        val GITHUB_RELEASE_REPO = stringPreferencesKey("github_release_repo")
        val AUTO_CHECK_APP_UPDATES = booleanPreferencesKey("auto_check_app_updates")
        val SKIPPED_APP_RELEASE_TAG = stringPreferencesKey("skipped_app_release_tag")
        val SPONSOR_BLOCK_ENABLED = booleanPreferencesKey("sponsor_block_enabled")
        val SPONSOR_BLOCK_CATEGORIES = stringPreferencesKey("sponsor_block_categories")
        val AUTO_FREE_FFMPEG = booleanPreferencesKey("auto_free_ffmpeg")
        val SITE_PRESETS = stringPreferencesKey("site_presets")
        val LAST_APP_UPDATE_CHECK_MS = longPreferencesKey("last_app_update_check_ms")
        val LAST_YTDLP_UPDATE_CHECK_MS = longPreferencesKey("last_ytdlp_update_check_ms")
        val LAST_NOTIFIED_APP_TAG = stringPreferencesKey("last_notified_app_tag")
        val LAST_NOTIFIED_YTDLP_TAG = stringPreferencesKey("last_notified_ytdlp_tag")
        val REMOTE_CONFIG_JSON = stringPreferencesKey("remote_config_json")
        val REMOTE_CONFIG_ETAG = stringPreferencesKey("remote_config_etag")
        val LAST_REMOTE_CONFIG_CHECK_MS = longPreferencesKey("last_remote_config_check_ms")
        val DISMISSED_ANNOUNCEMENT_ID = stringPreferencesKey("dismissed_announcement_id")
    }

    val preferencesFlow: Flow<AppPreferences> = context.vidoPrefsDataStore.data.map { prefs ->
        val rawSb = prefs[Keys.SPONSOR_BLOCK_CATEGORIES]
        val parsedSb = if (rawSb == null) {
            SponsorBlockCategory.defaultSelection
        } else {
            SponsorBlockCategory.parse(rawSb)
        }
        AppPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM_DYNAMIC,
            storageMode = prefs[Keys.STORAGE_MODE]?.let { runCatching { StorageMode.valueOf(it) }.getOrNull() }
                ?: StorageMode.MEDIASTORE,
            safTreeUri = prefs[Keys.SAF_TREE_URI],
            safDisplayName = prefs[Keys.SAF_DISPLAY_NAME],
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 2).coerceIn(1, 4),
            speedLimitKbps = (prefs[Keys.SPEED_LIMIT_KBPS] ?: 0).coerceAtLeast(0),
            maxRetries = (prefs[Keys.MAX_RETRIES] ?: 3).coerceIn(0, 10),
            duplicateCheckEnabled = prefs[Keys.DUPLICATE_CHECK] ?: true,
            embedMetadata = prefs[Keys.EMBED_METADATA] ?: true,
            embedThumbnail = prefs[Keys.EMBED_THUMBNAIL] ?: false,
            preferStreamCopy = prefs[Keys.PREFER_STREAM_COPY] ?: true,
            defaultVideoContainer = prefs[Keys.DEFAULT_VIDEO_CONTAINER] ?: "mp4",
            defaultAudioFormat = prefs[Keys.DEFAULT_AUDIO_FORMAT] ?: "m4a",
            defaultSubtitleLang = prefs[Keys.DEFAULT_SUBTITLE_LANG] ?: "en",
            filenameTemplate = prefs[Keys.FILENAME_TEMPLATE] ?: "{title} [{resolution}]",
            authorizedUseAcknowledged = prefs[Keys.AUTHORIZED_ACK] ?: false,
            cookiesEnabled = prefs[Keys.COOKIES_ENABLED] ?: true,
            githubReleaseRepo = prefs[Keys.GITHUB_RELEASE_REPO]?.takeIf { it.isNotBlank() } ?: BuildConfig.DEFAULT_GITHUB_REPO,
            autoCheckAppUpdates = prefs[Keys.AUTO_CHECK_APP_UPDATES] ?: true,
            skippedAppReleaseTag = prefs[Keys.SKIPPED_APP_RELEASE_TAG],
            sponsorBlockEnabled = prefs[Keys.SPONSOR_BLOCK_ENABLED] ?: false,
            sponsorBlockCategories = parsedSb,
            autoFreeFfmpeg = prefs[Keys.AUTO_FREE_FFMPEG] ?: false,
            sitePresets = SitePreset.parseList(prefs[Keys.SITE_PRESETS]),
            lastAppUpdateCheckMs = prefs[Keys.LAST_APP_UPDATE_CHECK_MS] ?: 0L,
            lastYtDlpUpdateCheckMs = prefs[Keys.LAST_YTDLP_UPDATE_CHECK_MS] ?: 0L,
            lastNotifiedAppTag = prefs[Keys.LAST_NOTIFIED_APP_TAG],
            lastNotifiedYtDlpTag = prefs[Keys.LAST_NOTIFIED_YTDLP_TAG],
            remoteConfigJson = prefs[Keys.REMOTE_CONFIG_JSON],
            remoteConfigEtag = prefs[Keys.REMOTE_CONFIG_ETAG],
            lastRemoteConfigCheckMs = prefs[Keys.LAST_REMOTE_CONFIG_CHECK_MS] ?: 0L,
            dismissedAnnouncementId = prefs[Keys.DISMISSED_ANNOUNCEMENT_ID]
        )
    }

    suspend fun updateThemeMode(mode: ThemeMode) = edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun updateStorageMode(mode: StorageMode) = edit { it[Keys.STORAGE_MODE] = mode.name }
    suspend fun updateSafFolder(uri: String?, displayName: String?) = edit {
        if (uri == null) {
            it.remove(Keys.SAF_TREE_URI)
            it.remove(Keys.SAF_DISPLAY_NAME)
            it[Keys.STORAGE_MODE] = StorageMode.MEDIASTORE.name
        } else {
            it[Keys.SAF_TREE_URI] = uri
            it[Keys.SAF_DISPLAY_NAME] = displayName ?: "Selected Folder"
            it[Keys.STORAGE_MODE] = StorageMode.SAF.name
        }
    }
    suspend fun updateMaxConcurrent(value: Int) = edit { it[Keys.MAX_CONCURRENT] = value.coerceIn(1, 4) }
    suspend fun updateSpeedLimitKbps(value: Int) = edit { it[Keys.SPEED_LIMIT_KBPS] = value.coerceAtLeast(0) }
    suspend fun updateMaxRetries(value: Int) = edit { it[Keys.MAX_RETRIES] = value.coerceIn(0, 10) }
    suspend fun updateDuplicateCheck(enabled: Boolean) = edit { it[Keys.DUPLICATE_CHECK] = enabled }
    suspend fun updateEmbedMetadata(enabled: Boolean) = edit { it[Keys.EMBED_METADATA] = enabled }
    suspend fun updateEmbedThumbnail(enabled: Boolean) = edit { it[Keys.EMBED_THUMBNAIL] = enabled }
    suspend fun updatePreferStreamCopy(enabled: Boolean) = edit { it[Keys.PREFER_STREAM_COPY] = enabled }
    suspend fun updateDefaultVideoContainer(container: String) = edit { it[Keys.DEFAULT_VIDEO_CONTAINER] = container }
    suspend fun updateDefaultAudioFormat(format: String) = edit { it[Keys.DEFAULT_AUDIO_FORMAT] = format }
    suspend fun updateDefaultSubtitleLang(lang: String) = edit { it[Keys.DEFAULT_SUBTITLE_LANG] = lang }
    suspend fun updateFilenameTemplate(template: String) = edit { it[Keys.FILENAME_TEMPLATE] = template.ifBlank { "{title}" } }
    suspend fun acknowledgeAuthorizedUse() = edit { it[Keys.AUTHORIZED_ACK] = true }
    suspend fun updateCookiesEnabled(enabled: Boolean) = edit { it[Keys.COOKIES_ENABLED] = enabled }
    suspend fun updateGithubReleaseRepo(repoSlug: String) = edit {
        val cleaned = repoSlug.trim()
        if (cleaned.isEmpty()) it.remove(Keys.GITHUB_RELEASE_REPO) else it[Keys.GITHUB_RELEASE_REPO] = cleaned
    }
    suspend fun updateAutoCheckAppUpdates(enabled: Boolean) = edit { it[Keys.AUTO_CHECK_APP_UPDATES] = enabled }
    suspend fun updateSkippedAppReleaseTag(tag: String?) = edit {
        val cleaned = tag?.trim().orEmpty()
        if (cleaned.isEmpty()) it.remove(Keys.SKIPPED_APP_RELEASE_TAG) else it[Keys.SKIPPED_APP_RELEASE_TAG] = cleaned
    }
    suspend fun updateSponsorBlockEnabled(enabled: Boolean) = edit { it[Keys.SPONSOR_BLOCK_ENABLED] = enabled }
    suspend fun updateSponsorBlockCategories(categories: Set<SponsorBlockCategory>) = edit {
        it[Keys.SPONSOR_BLOCK_CATEGORIES] = SponsorBlockCategory.serialize(categories)
    }
    suspend fun updateAutoFreeFfmpeg(enabled: Boolean) = edit { it[Keys.AUTO_FREE_FFMPEG] = enabled }
    suspend fun updateSitePresets(presets: List<SitePreset>) = edit {
        val sorted = presets.distinctBy { it.domain }.sortedBy { it.domain }
        if (sorted.isEmpty()) it.remove(Keys.SITE_PRESETS) else it[Keys.SITE_PRESETS] = SitePreset.serializeList(sorted)
    }
    suspend fun updateLastAppUpdateCheckMs(timestampMs: Long) = edit {
        it[Keys.LAST_APP_UPDATE_CHECK_MS] = timestampMs.coerceAtLeast(0L)
    }
    suspend fun updateLastYtDlpUpdateCheckMs(timestampMs: Long) = edit {
        it[Keys.LAST_YTDLP_UPDATE_CHECK_MS] = timestampMs.coerceAtLeast(0L)
    }
    suspend fun updateLastNotifiedAppTag(tag: String?) = edit {
        val cleaned = tag?.trim().orEmpty()
        if (cleaned.isEmpty()) it.remove(Keys.LAST_NOTIFIED_APP_TAG) else it[Keys.LAST_NOTIFIED_APP_TAG] = cleaned
    }
    suspend fun updateLastNotifiedYtDlpTag(tag: String?) = edit {
        val cleaned = tag?.trim().orEmpty()
        if (cleaned.isEmpty()) it.remove(Keys.LAST_NOTIFIED_YTDLP_TAG) else it[Keys.LAST_NOTIFIED_YTDLP_TAG] = cleaned
    }
    suspend fun updateRemoteConfigCache(rawJson: String, etag: String?, checkedAtMs: Long) = edit {
        it[Keys.REMOTE_CONFIG_JSON] = rawJson
        val cleanEtag = etag?.trim().orEmpty()
        if (cleanEtag.isEmpty()) it.remove(Keys.REMOTE_CONFIG_ETAG) else it[Keys.REMOTE_CONFIG_ETAG] = cleanEtag
        it[Keys.LAST_REMOTE_CONFIG_CHECK_MS] = checkedAtMs.coerceAtLeast(0L)
    }
    suspend fun updateLastRemoteConfigCheckMs(checkedAtMs: Long) = edit {
        it[Keys.LAST_REMOTE_CONFIG_CHECK_MS] = checkedAtMs.coerceAtLeast(0L)
    }
    suspend fun updateDismissedAnnouncementId(id: String?) = edit {
        val cleaned = id?.trim().orEmpty()
        if (cleaned.isEmpty()) it.remove(Keys.DISMISSED_ANNOUNCEMENT_ID) else it[Keys.DISMISSED_ANNOUNCEMENT_ID] = cleaned
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.vidoPrefsDataStore.edit(block)
    }
}
