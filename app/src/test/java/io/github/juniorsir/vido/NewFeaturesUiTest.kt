package io.github.juniorsir.vido

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import io.github.juniorsir.vido.core.model.AppPreferences
import io.github.juniorsir.vido.core.model.AppUpdateInstallState
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.model.SitePreset
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.core.model.AppReleaseState
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import io.github.juniorsir.vido.ui.components.UnifiedUpdateDialog
import io.github.juniorsir.vido.ui.screens.HistoryScreen
import io.github.juniorsir.vido.ui.screens.SettingsScreen
import io.github.juniorsir.vido.ui.theme.VidoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NewFeaturesUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `history screen displays stats summary card with top format and storage`() {
        val items = listOf(
            historyItem("1", "Track One", "mp4", MediaKind.VIDEO_ONLY, 2048L),
            historyItem("2", "Track Two", "mp4", MediaKind.VIDEO_ONLY, 4096L),
            historyItem("3", "Podcast", "m4a", MediaKind.AUDIO_ONLY, 1024L)
        )
        composeTestRule.setContent {
            VidoTheme {
                HistoryScreen(
                    items = items,
                    onDelete = { _, _ -> },
                    onClearCompleted = {},
                    onGoHome = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("history_stats_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 video · 1 audio").assertIsDisplayed()
        composeTestRule.onNodeWithText("MP4 · 2").assertIsDisplayed()
        composeTestRule.onNodeWithText("M4A · 1").assertIsDisplayed()
    }

    @Test
    fun `app update prompt displays verified install button only after SHA-256 verification`() {
        val release = GitHubAppRelease(
            repoSlug = "octocat/vido",
            tagName = "v2.0.0",
            releaseTitle = "Vido 2.0",
            releaseNotes = "Notes",
            releasePageUrl = "https://github.com/octocat/vido/releases/tag/v2.0.0",
            apkAssetName = "vido-2.0.0.apk",
            apkDownloadUrl = "https://github.com/octocat/vido/releases/download/v2.0.0/vido-2.0.0.apk",
            apkSizeBytes = 1024L,
            publishedAt = null,
            expectedSha256 = "a".repeat(64)
        )
        var installedPath: String? = null

        composeTestRule.setContent {
            VidoTheme {
                UnifiedUpdateDialog(
                    appUpdate = AppReleaseState.UpdateAvailable(currentVersion = "1.0.0", release = release),
                    appInstallState = AppUpdateInstallState.Verified(
                        apkFilePath = "/tmp/vido-2.0.0.apk",
                        sha256Hex = "a".repeat(64),
                        verifiedSource = "SHA256SUMS.txt"
                    ),
                    engineCandidate = null,
                    engineUpdateState = UpdateCheckResult.Idle,
                    onUpdateApp = {},
                    onInstallVerifiedApk = { installedPath = it },
                    onUpdateEngine = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_update_verified_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_update_unknown_apps_hint").assertDoesNotExist()
        composeTestRule.onNodeWithTag("app_update_install_verified_button").performClick()
        assertEquals("/tmp/vido-2.0.0.apk", installedPath)
    }

    @Test
    fun `app update prompt guides unknown apps permission when install permission missing`() {
        val release = GitHubAppRelease(
            repoSlug = "juniorsir/vido",
            tagName = "v2.0.0",
            releaseTitle = "Vido 2.0",
            releaseNotes = "Notes",
            releasePageUrl = "https://github.com/juniorsir/vido/releases/tag/v2.0.0",
            apkAssetName = "vido-2.0.0.apk",
            apkDownloadUrl = "https://github.com/juniorsir/vido/releases/download/v2.0.0/vido-2.0.0.apk",
            apkSizeBytes = 1024L,
            publishedAt = null,
            expectedSha256 = "a".repeat(64)
        )
        var actionTapped = false

        composeTestRule.setContent {
            VidoTheme {
                UnifiedUpdateDialog(
                    appUpdate = AppReleaseState.UpdateAvailable(currentVersion = "1.1.1", release = release),
                    appInstallState = AppUpdateInstallState.Verified(
                        apkFilePath = "/tmp/vido-2.0.0.apk",
                        sha256Hex = "a".repeat(64),
                        verifiedSource = "SHA256SUMS.txt"
                    ),
                    engineCandidate = null,
                    engineUpdateState = UpdateCheckResult.Idle,
                    canInstallUnknownApps = false,
                    onUpdateApp = {},
                    onInstallVerifiedApk = { actionTapped = true },
                    onUpdateEngine = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_update_unknown_apps_hint").assertIsDisplayed()
        composeTestRule.onNodeWithText("Allow Install Permission").assertIsDisplayed().performClick()
        assertEquals(true, actionTapped)
    }

    @Test
    fun `app update prompt shows install error card and Open Release Page button`() {
        val release = GitHubAppRelease(
            repoSlug = "juniorsir/vido",
            tagName = "v2.0.0",
            releaseTitle = "Vido 2.0",
            releaseNotes = "Notes",
            releasePageUrl = "https://github.com/juniorsir/vido/releases/tag/v2.0.0",
            apkAssetName = "vido-2.0.0.apk",
            apkDownloadUrl = "https://github.com/juniorsir/vido/releases/download/v2.0.0/vido-2.0.0.apk",
            apkSizeBytes = 1024L,
            publishedAt = null,
            expectedSha256 = "a".repeat(64)
        )
        var openedReleasePage = false
        var continuedAnyway = false
        var installClicked = false

        composeTestRule.setContent {
            VidoTheme {
                UnifiedUpdateDialog(
                    appUpdate = AppReleaseState.UpdateAvailable(currentVersion = "1.1.1", release = release),
                    appInstallState = AppUpdateInstallState.Verified(
                        apkFilePath = "/tmp/vido-2.0.0.apk",
                        sha256Hex = "a".repeat(64),
                        verifiedSource = "SHA256SUMS.txt"
                    ),
                    engineCandidate = null,
                    engineUpdateState = UpdateCheckResult.Idle,
                    appInstallError = "Signing key does not match the installed version of Vido.",
                    onUpdateApp = {},
                    onInstallVerifiedApk = { installClicked = true },
                    onOpenReleasePage = { openedReleasePage = true },
                    onContinueAnyway = { continuedAnyway = true },
                    onUpdateEngine = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_update_install_error_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_update_verified_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("app_update_unknown_apps_hint").assertDoesNotExist()
        composeTestRule.onNodeWithText("Signing key does not match the installed version of Vido.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Open Release Page").assertIsDisplayed().performClick()
        assertEquals(true, openedReleasePage)
        assertEquals(false, installClicked)
        composeTestRule.onNodeWithTag("app_update_continue_anyway_button").assertIsDisplayed().performClick()
        assertEquals(true, continuedAnyway)
    }

    @Test
    fun `app update prompt shows Retry button only on error with no skip or dismiss controls`() {
        val release = GitHubAppRelease(
            repoSlug = "juniorsir/vido",
            tagName = "v2.0.0",
            releaseTitle = "Vido 2.0",
            releaseNotes = "Notes",
            releasePageUrl = "https://github.com/juniorsir/vido/releases/tag/v2.0.0",
            apkAssetName = "vido-2.0.0.apk",
            apkDownloadUrl = "https://github.com/juniorsir/vido/releases/download/v2.0.0/vido-2.0.0.apk",
            apkSizeBytes = 1024L,
            publishedAt = null,
            expectedSha256 = "a".repeat(64)
        )
        var retried = false

        composeTestRule.setContent {
            VidoTheme {
                UnifiedUpdateDialog(
                    appUpdate = AppReleaseState.UpdateAvailable(currentVersion = "1.1.1", release = release),
                    appInstallState = AppUpdateInstallState.Failed("Connection lost"),
                    engineCandidate = null,
                    engineUpdateState = UpdateCheckResult.Idle,
                    onUpdateApp = { retried = true },
                    onInstallVerifiedApk = {},
                    onUpdateEngine = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_update_skip_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("app_update_not_now_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("app_update_continue_anyway_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("Retry").assertIsDisplayed().performClick()
        assertEquals(true, retried)
    }

    @Test
    fun `settings screen adds and deletes per-site download presets`() {
        var savedPreset: SitePreset? = null
        var deletedDomain: String? = null
        val prefs = AppPreferences(
            sitePresets = listOf(SitePreset("youtube.com", audioOnly = false, maxHeight = 1080, container = "mp4"))
        )

        composeTestRule.setContent {
            VidoTheme {
                SettingsScreen(
                    preferences = prefs,
                    tempCacheBytes = 0L,
                    onStorageModeChange = {},
                    onSafFolderPicked = {},
                    onClearTempCache = {},
                    onMaxConcurrentChange = {},
                    onSpeedLimitChange = {},
                    onMaxRetriesChange = {},
                    onDuplicateCheckChange = {},
                    onPreferStreamCopyChange = {},
                    onEmbedMetadataChange = {},
                    onEmbedThumbnailChange = {},
                    onDefaultVideoContainerChange = {},
                    onDefaultAudioFormatChange = {},
                    onFilenameTemplateChange = {},
                    onOpenToolbox = {},
                    onSaveSitePreset = { savedPreset = it },
                    onDeleteSitePreset = { deletedDomain = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("site_preset_delete_youtube.com"))
        composeTestRule.onNodeWithTag("site_preset_delete_youtube.com").performClick()
        assertEquals("youtube.com", deletedDomain)

        composeTestRule.onNodeWithTag("site_preset_add_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("site_preset_domain_input").performTextInput("https://www.soundcloud.com/artist")
        composeTestRule.onNodeWithTag("site_preset_mode_audio").performClick()
        composeTestRule.onNodeWithTag("site_preset_save_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("soundcloud.com", savedPreset?.domain)
        assertEquals(true, savedPreset?.audioOnly)
        assertEquals("m4a", savedPreset?.container)
    }

    private fun historyItem(
        id: String,
        title: String,
        ext: String,
        kind: MediaKind,
        bytes: Long
    ) = DownloadTaskEntity(
        id = id,
        sourceUrl = "https://example.org/$id",
        title = title,
        uploader = "Creator",
        thumbnailUrl = null,
        durationSeconds = 60L,
        mediaKind = kind,
        videoFormatId = "137",
        audioFormatId = "251",
        formatSelector = "best",
        outputContainer = ext,
        outputFileName = "$id.$ext",
        qualityLabel = "1080p",
        codecSummary = "avc1",
        downloadSubtitles = false,
        subtitleLang = null,
        embedMetadata = true,
        embedThumbnail = false,
        preferStreamCopy = true,
        status = DownloadStatus.COMPLETED,
        finalSizeBytes = bytes
    )
}
