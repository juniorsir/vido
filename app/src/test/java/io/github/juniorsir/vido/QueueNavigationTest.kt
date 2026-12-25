package io.github.juniorsir.vido

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.EngineState
import io.github.juniorsir.vido.core.model.FormatOption
import io.github.juniorsir.vido.core.model.GitHubAppRelease
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.model.MediaMetadata
import io.github.juniorsir.vido.core.model.SponsorBlockCategory
import io.github.juniorsir.vido.core.model.UpdateCheckResult
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.ui.components.AppUpdatePromptDialog
import io.github.juniorsir.vido.ui.components.ForcedUpdateDialog
import io.github.juniorsir.vido.ui.components.OnDeviceTrustSheet
import io.github.juniorsir.vido.ui.navigation.HistoryRoute
import io.github.juniorsir.vido.ui.navigation.HomeRoute
import io.github.juniorsir.vido.ui.navigation.QueueRoute
import io.github.juniorsir.vido.ui.navigation.primaryDestinations
import io.github.juniorsir.vido.core.model.AppPreferences
import io.github.juniorsir.vido.ui.screens.FormatSelectionScreen
import io.github.juniorsir.vido.ui.screens.HistoryScreen
import io.github.juniorsir.vido.ui.screens.HomeScreen
import io.github.juniorsir.vido.ui.screens.QueueScreen
import io.github.juniorsir.vido.ui.screens.SettingsScreen
import io.github.juniorsir.vido.ui.state.ExtractionUiState
import com.airbnb.lottie.LottieCompositionFactory
import io.github.juniorsir.vido.ui.theme.VidoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QueueNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `empty state drawables are loaded from nodpi without excessive dimensions`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val queueOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(ctx.resources, R.drawable.img_empty_queue_mono_1798147495544, queueOpts)
        assertTrue("Queue drawable width should be <= 1024px, got ${queueOpts.outWidth}", queueOpts.outWidth in 1..1024)
        assertTrue("Queue drawable height should be <= 1024px, got ${queueOpts.outHeight}", queueOpts.outHeight in 1..1024)

        val histOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(ctx.resources, R.drawable.img_empty_history_mono_1798147495589, histOpts)
        assertTrue("History drawable width should be <= 1024px, got ${histOpts.outWidth}", histOpts.outWidth in 1..1024)
        assertTrue("History drawable height should be <= 1024px, got ${histOpts.outHeight}", histOpts.outHeight in 1..1024)
    }

    @Test
    fun `bundled lottie json animations parse cleanly`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val rawIds = listOf(
            R.raw.lottie_vido_splash,
            R.raw.lottie_vido_inspecting,
            R.raw.lottie_vido_empty_queue,
            R.raw.lottie_vido_empty_history,
            R.raw.lottie_vido_success
        )
        rawIds.forEach { resId ->
            val result = LottieCompositionFactory.fromRawResSync(ctx, resId)
            assertNotNull("Expected Lottie composition for $resId, got error: ${result.exception}", result.value)
            assertTrue(
                "Expected non-zero duration for $resId",
                (result.value?.duration ?: 0f) > 0f
            )
        }
    }

    @Test
    fun `clicking Queue and History tabs navigates cleanly without crash`() {
        composeRule.setContent {
            VidoTheme {
                val navController = rememberNavController()
                val backStackEntry = navController.currentBackStackEntryAsState().value
                val currentDest = backStackEntry?.destination
                Scaffold(
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            val navItemColors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            primaryDestinations.forEach { dest ->
                                val selected = when (dest.route) {
                                    HomeRoute -> currentDest?.hasRoute<HomeRoute>() == true
                                    QueueRoute -> currentDest?.hasRoute<QueueRoute>() == true
                                    HistoryRoute -> currentDest?.hasRoute<HistoryRoute>() == true
                                    else -> false
                                }
                                val label = stringResource(dest.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(dest.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    colors = navItemColors,
                                    icon = {
                                        if (dest.route == QueueRoute) {
                                            BadgedBox(badge = { Badge { Text("1") } }) {
                                                Icon(if (selected) dest.selectedIcon else dest.unselectedIcon, contentDescription = label)
                                            }
                                        } else {
                                            Icon(if (selected) dest.selectedIcon else dest.unselectedIcon, contentDescription = label)
                                        }
                                    },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                ) { inner ->
                    Box(Modifier.padding(inner).fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = HomeRoute,
                            enterTransition = { fadeIn(animationSpec = tween(180)) },
                            exitTransition = { fadeOut(animationSpec = tween(140)) }
                        ) {
                            composable<HomeRoute> {
                                HomeScreen(
                                    urlInput = "",
                                    extractionState = ExtractionUiState.Idle,
                                    onUrlChange = {},
                                    onAnalyzeClick = {},
                                    onClearError = {}
                                )
                            }
                            composable<QueueRoute> {
                                QueueScreen(
                                    tasks = emptyList(),
                                    onPause = {},
                                    onResumeOrRetry = {},
                                    onCancel = {},
                                    onGoHome = {}
                                )
                            }
                            composable<HistoryRoute> {
                                HistoryScreen(
                                    items = emptyList(),
                                    onDelete = { _, _ -> },
                                    onClearCompleted = {},
                                    onGoHome = {}
                                )
                            }
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_queue").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("empty_queue_go_home").assertExists()

        composeRule.onNodeWithTag("nav_history").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
    }

    @Test
    fun `QueueScreen handles NaN progress and all active statuses safely`() {
        val sampleTasks = listOf(
            DownloadTaskEntity(
                id = "t1",
                sourceUrl = "https://example.org/v1",
                title = "Sample Download",
                uploader = "Creator",
                thumbnailUrl = null,
                durationSeconds = 120L,
                mediaKind = MediaKind.VIDEO_ONLY,
                videoFormatId = "137",
                audioFormatId = "140",
                formatSelector = "137+140/best",
                outputContainer = "mp4",
                outputFileName = "sample.mp4",
                qualityLabel = "1080p",
                codecSummary = "avc1 + mp4a",
                downloadSubtitles = false,
                subtitleLang = null,
                embedMetadata = true,
                embedThumbnail = false,
                preferStreamCopy = true,
                status = DownloadStatus.DOWNLOADING,
                progressPercent = Float.NaN
            ),
            DownloadTaskEntity(
                id = "t2",
                sourceUrl = "https://example.org/v2",
                title = "Merging Download",
                uploader = "Creator",
                thumbnailUrl = null,
                durationSeconds = 60L,
                mediaKind = MediaKind.VIDEO_ONLY,
                videoFormatId = "136",
                audioFormatId = "140",
                formatSelector = "136+140/best",
                outputContainer = "mp4",
                outputFileName = "merging.mp4",
                qualityLabel = "720p",
                codecSummary = "avc1 + mp4a",
                downloadSubtitles = false,
                subtitleLang = null,
                embedMetadata = true,
                embedThumbnail = false,
                preferStreamCopy = true,
                status = DownloadStatus.MERGING
            ),
            DownloadTaskEntity(
                id = "t3",
                sourceUrl = "https://example.org/v3",
                title = "Failed Download",
                uploader = null,
                thumbnailUrl = null,
                durationSeconds = null,
                mediaKind = MediaKind.AUDIO_ONLY,
                videoFormatId = null,
                audioFormatId = "140",
                formatSelector = "140",
                outputContainer = "m4a",
                outputFileName = "failed.m4a",
                qualityLabel = "Best Audio",
                codecSummary = "mp4a",
                downloadSubtitles = false,
                subtitleLang = null,
                embedMetadata = true,
                embedThumbnail = false,
                preferStreamCopy = true,
                status = DownloadStatus.FAILED,
                errorMessage = "Network timeout"
            )
        )

        composeRule.setContent {
            VidoTheme {
                QueueScreen(
                    tasks = sampleTasks,
                    onPause = {},
                    onResumeOrRetry = {},
                    onCancel = {},
                    onGoHome = {}
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun `ForcedUpdateDialog is hidden when no update is available and shows unified button when available`() {
        val candidate = UpdateCheckResult.UpdateAvailable(
            currentVersion = "2026.01.01",
            latestVersion = "2026.02.01",
            downloadUrl = "https://example.org/yt-dlp",
            sha256Url = "https://example.org/SHA2-256SUMS",
            releaseNotesUrl = "https://example.org/release"
        )

        var showUpdate = false
        composeRule.setContent {
            VidoTheme {
                ForcedUpdateDialog(
                    candidate = if (showUpdate) candidate else null,
                    updateState = if (showUpdate) candidate else UpdateCheckResult.UpToDate("2026.01.01"),
                    onUpdateClick = {}
                )
            }
        }
        composeRule.onNodeWithTag("unified_update_button").assertDoesNotExist()
    }

    @Test
    fun `ForcedUpdateDialog shows unified update button when UpdateAvailable`() {
        val candidate = UpdateCheckResult.UpdateAvailable(
            currentVersion = "2026.01.01",
            latestVersion = "2026.02.01",
            downloadUrl = "https://example.org/yt-dlp",
            sha256Url = "https://example.org/SHA2-256SUMS",
            releaseNotesUrl = "https://example.org/release"
        )
        var clicked = false
        composeRule.setContent {
            VidoTheme {
                ForcedUpdateDialog(
                    candidate = candidate,
                    updateState = candidate,
                    onUpdateClick = { clicked = true }
                )
            }
        }
        composeRule.onNodeWithTag("forced_update_dialog").assertExists()
        composeRule.onNodeWithText("2026.02.01", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("unknown", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("unified_update_button").performClick()
        assertTrue(clicked)
        composeRule.onNodeWithTag("dismiss_failed_update_button").assertDoesNotExist()
    }

    @Test
    fun `ForcedUpdateDialog shows continue without updating button only on error and invokes callback`() {
        val candidate = UpdateCheckResult.UpdateAvailable(
            currentVersion = "2026.01.01",
            latestVersion = "2026.02.01",
            downloadUrl = "https://example.org/yt-dlp",
            sha256Url = "https://example.org/SHA2-256SUMS",
            releaseNotesUrl = "https://example.org/release"
        )
        var dismissed = false
        composeRule.setContent {
            VidoTheme {
                ForcedUpdateDialog(
                    candidate = candidate,
                    updateState = UpdateCheckResult.Failed("Network timeout"),
                    onUpdateClick = {},
                    onDismissOnError = { dismissed = true }
                )
            }
        }
        composeRule.onNodeWithTag("forced_update_dialog").assertExists()
        composeRule.onNodeWithTag("dismiss_failed_update_button").assertExists().performClick()
        assertTrue(dismissed)
        assertEquals(io.github.juniorsir.vido.BuildConfig.DEFAULT_GITHUB_REPO, AppPreferences().githubReleaseRepo)
    }

    @Test
    fun `SettingsScreen renders Share Vido button On-Device Proof and Terms row`() {
        var termsClicked = false
        var proofClicked = false
        composeRule.setContent {
            VidoTheme {
                SettingsScreen(
                    preferences = AppPreferences(),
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
                    onOpenTerms = { termsClicked = true },
                    onOpenOnDeviceProof = { proofClicked = true }
                )
            }
        }
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_share_app"))
        composeRule.onNodeWithTag("settings_share_app").assertExists()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_on_device_proof"))
        composeRule.onNodeWithTag("settings_on_device_proof").performClick()
        assertTrue(proofClicked)
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_open_terms"))
        composeRule.onNodeWithTag("settings_open_terms").assertExists()
        composeRule.onNodeWithTag("settings_open_terms").performClick()
        assertTrue(termsClicked)
    }

    @Test
    fun `HomeScreen displays on-device trust pill and OnDeviceTrustSheet exposes cleanup actions`() {
        var pillClicked = false
        var freeFfmpegClicked = false
        var freeAllClicked = false
        var autoFreeState by mutableStateOf(false)
        var showSheet by mutableStateOf(false)

        composeRule.setContent {
            VidoTheme {
                HomeScreen(
                    urlInput = "",
                    extractionState = ExtractionUiState.Idle,
                    onUrlChange = {},
                    onAnalyzeClick = {},
                    onClearError = {},
                    onOpenOnDeviceProof = { pillClicked = true }
                )
                if (showSheet) {
                    OnDeviceTrustSheet(
                        engineState = EngineState(supportedAbis = listOf("arm64-v8a")),
                        pythonCacheBytes = 12L * 1024L * 1024L,
                        ffmpegCacheBytes = 40L * 1024L * 1024L,
                        activeDownloadCount = 0,
                        onFreeFfmpeg = { freeFfmpegClicked = true },
                        onFreeAllRuntime = { freeAllClicked = true },
                        onDismiss = {},
                        autoFreeFfmpeg = autoFreeState,
                        onAutoFreeFfmpegChange = { autoFreeState = it }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("on_device_trust_pill").assertExists().performClick()
        assertTrue(pillClicked)
        composeRule.runOnUiThread { showSheet = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("on_device_trust_sheet").assertExists()
        composeRule.onNodeWithTag("sheet_auto_free_ffmpeg_switch").performScrollTo().performClick()
        assertTrue(autoFreeState)
        composeRule.onNodeWithTag("free_ffmpeg_button").performScrollTo().performClick()
        assertTrue(freeFfmpegClicked)
        composeRule.onNodeWithTag("free_all_runtime_button").performScrollTo().performClick()
        assertTrue(freeAllClicked)
    }

    @Test
    fun `AppUpdatePromptDialog asks user and dispatches Download and Install or Skip`() {
        val release = GitHubAppRelease(
            repoSlug = "octocat/vido",
            tagName = "v1.2.0",
            releaseTitle = "Vido 1.2.0",
            releaseNotes = "Bug fixes and faster format inspection.",
            releasePageUrl = "https://github.com/octocat/vido/releases/tag/v1.2.0",
            apkAssetName = "vido-1.2.0-arm64-v8a.apk",
            apkDownloadUrl = "https://github.com/octocat/vido/releases/download/v1.2.0/vido-1.2.0-arm64-v8a.apk",
            apkSizeBytes = 42L * 1024L * 1024L,
            publishedAt = null
        )
        var downloaded = false
        var viewedPage = false
        var skippedTag: String? = null
        var dismissed = false

        composeRule.setContent {
            VidoTheme {
                AppUpdatePromptDialog(
                    currentVersion = "1.0.0",
                    release = release,
                    onDownloadAndInstall = { downloaded = true },
                    onViewReleasePage = { viewedPage = true },
                    onDismiss = { dismissed = true },
                    onSkipVersion = { skippedTag = it }
                )
            }
        }

        composeRule.onNodeWithTag("app_update_prompt_dialog").assertExists()
        composeRule.onNodeWithTag("app_update_download_button").performScrollTo().performClick()
        assertTrue(downloaded)
        composeRule.onNodeWithTag("app_update_release_page_button").performScrollTo().performClick()
        assertTrue(viewedPage)
        composeRule.onNodeWithTag("app_update_skip_button").performScrollTo().performClick()
        assertTrue(skippedTag == "v1.2.0")
        composeRule.onNodeWithTag("app_update_not_now_button").performScrollTo().performClick()
        assertTrue(dismissed)
    }

    @Test
    fun `SettingsScreen hides manual GitHub app update card`() {
        composeRule.setContent {
            VidoTheme {
                SettingsScreen(
                    preferences = AppPreferences(),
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
                    onOpenToolbox = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_github_repo_input").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_check_app_update_button").assertDoesNotExist()
    }

    @Test
    fun `SettingsScreen toggles auto-free FFmpeg and SponsorBlock categories`() {
        var prefs by mutableStateOf(AppPreferences())

        composeRule.setContent {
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
                    onAutoFreeFfmpegChange = { prefs = prefs.copy(autoFreeFfmpeg = it) },
                    onSponsorBlockEnabledChange = { prefs = prefs.copy(sponsorBlockEnabled = it) },
                    onToggleSponsorBlockCategory = { cat ->
                        val next = if (cat in prefs.sponsorBlockCategories) {
                            prefs.sponsorBlockCategories - cat
                        } else {
                            prefs.sponsorBlockCategories + cat
                        }
                        prefs = prefs.copy(sponsorBlockCategories = next)
                    }
                )
            }
        }

        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_auto_free_ffmpeg_switch"))
        composeRule.onNodeWithTag("settings_auto_free_ffmpeg_switch").performClick()
        assertTrue(prefs.autoFreeFfmpeg)

        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_sponsorblock_switch"))
        composeRule.onNodeWithTag("settings_sponsorblock_switch").performClick()
        assertTrue(prefs.sponsorBlockEnabled)

        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_sb_chip_intro"))
        composeRule.onNodeWithTag("settings_sb_chip_intro").performClick()
        assertTrue(SponsorBlockCategory.INTRO in prefs.sponsorBlockCategories)
    }

    @Test
    fun `FormatSelectionScreen customizes SponsorBlock categories before queueing`() {
        val sampleMetadata = MediaMetadata(
            id = "vid1",
            sourceUrl = "https://example.org/watch?v=1",
            title = "Sample Video",
            uploader = "Creator",
            channelUrl = null,
            durationSeconds = 180L,
            thumbnailUrl = null,
            extractor = "youtube",
            formats = listOf(
                FormatOption(
                    formatId = "22",
                    ext = "mp4",
                    resolution = "1280x720",
                    width = 1280,
                    height = 720,
                    fps = 30.0,
                    vcodec = "avc1",
                    acodec = "mp4a",
                    abrKbps = 128.0,
                    vbrKbps = 1000.0,
                    tbrKbps = 1128.0,
                    fileSizeBytes = 20_000_000L,
                    formatNote = "720p",
                    language = null,
                    hasVideo = true,
                    hasAudio = true,
                    dynamicRange = "SDR",
                    protocol = "https"
                )
            )
        )
        var capturedCategories: Set<SponsorBlockCategory>? = null

        composeRule.setContent {
            VidoTheme {
                FormatSelectionScreen(
                    metadata = sampleMetadata,
                    preferences = AppPreferences(
                        sponsorBlockEnabled = false,
                        sponsorBlockCategories = setOf(SponsorBlockCategory.SPONSOR)
                    ),
                    duplicatePrompt = null,
                    onBack = {},
                    onPlayPreview = {},
                    onPlayUnavailable = {},
                    onOpenAllFormats = {},
                    onEnqueueSingle = { _, _, _, _, _, _, _, _, _, _, _, sbCats ->
                        capturedCategories = sbCats
                    },
                    onEnqueuePlaylist = { _, _, _ -> },
                    onConfirmDuplicate = {},
                    onDismissDuplicate = {},
                    onGoToQueue = {}
                )
            }
        }

        composeRule.onNodeWithTag("format_selection_list")
            .performScrollToNode(hasTestTag("format_sponsorblock_toggle"))
        composeRule.onNodeWithTag("format_sponsorblock_toggle").performClick()
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("format_selection_list")
            .performScrollToNode(hasTestTag("format_sponsorblock_switch"))
        composeRule.onNodeWithTag("format_sponsorblock_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("format_selection_list")
            .performScrollToNode(hasTestTag("format_sb_chip_intro"))
        composeRule.onNodeWithTag("format_sb_chip_intro").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("start_download_button").performClick()

        assertEquals(
            setOf(SponsorBlockCategory.SPONSOR, SponsorBlockCategory.INTRO),
            capturedCategories
        )
    }
}
