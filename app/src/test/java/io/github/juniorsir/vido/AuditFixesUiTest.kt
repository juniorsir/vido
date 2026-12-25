package io.github.juniorsir.vido

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import io.github.juniorsir.vido.core.model.AppPreferences
import io.github.juniorsir.vido.core.model.DownloadStatus
import io.github.juniorsir.vido.core.model.MediaKind
import io.github.juniorsir.vido.core.model.StreamPlaybackRequest
import io.github.juniorsir.vido.data.local.DownloadTaskEntity
import io.github.juniorsir.vido.ui.screens.HistoryScreen
import io.github.juniorsir.vido.ui.screens.SettingsScreen
import io.github.juniorsir.vido.ui.screens.StreamPlayerScreen
import io.github.juniorsir.vido.ui.theme.VidoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditFixesUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `history search filters items and clear icon restores full list`() {
        val items = listOf(
            historyItem("h1", "Alpine Drone Tour", "alpine.mp4"),
            historyItem("h2", "Studio Podcast Ep 4", "podcast.m4a", MediaKind.AUDIO_ONLY, "m4a")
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

        assertTrue(composeTestRule.onAllNodesWithTag("history_search_clear").fetchSemanticsNodes().isEmpty())

        composeTestRule.onNodeWithTag("history_search_input").performTextInput("alpine")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Alpine Drone Tour").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Studio Podcast Ep 4").assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_search_clear").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("history_search_clear").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("history_list")
            .performScrollToNode(hasText("Studio Podcast Ep 4"))
        composeTestRule.onNodeWithText("Studio Podcast Ep 4").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("history_search_clear").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `settings filename template writes are debounced until typing settles`() {
        val emitted = mutableListOf<String>()
        val prefs = AppPreferences(filenameTemplate = "{title}")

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
                    onFilenameTemplateChange = { emitted.add(it) },
                    onOpenToolbox = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_toggle_advanced"))
        composeTestRule.onNodeWithTag("settings_toggle_advanced").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_filename_template_input"))
        composeTestRule.waitForIdle()

        // Pause clock only after expand animation and scrolling settle so debounce can be verified deterministically
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithTag("settings_filename_template_input")
            .performTextReplacement("{uploader}_{title}")
        composeTestRule.mainClock.advanceTimeBy(200L)

        // Not flushed yet during debounce window
        assertTrue("Expected no callback before 400ms debounce, got $emitted", emitted.isEmpty())

        composeTestRule.mainClock.advanceTimeBy(300L)
        assertEquals(listOf("{uploader}_{title}"), emitted)
    }

    @Test
    fun `stream player displays clear unsupported message for DASH mpd manifests`() {
        val request = StreamPlaybackRequest(
            title = "DASH Sample",
            uploader = "Test",
            thumbnailUrl = null,
            qualityLabel = "1080p",
            videoUrl = "https://cdn.example.com/stream/manifest.mpd?sig=1",
            audioUrl = null
        )
        composeTestRule.setContent {
            VidoTheme {
                StreamPlayerScreen(
                    request = request,
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(
            "DASH (.mpd) preview streams are not supported in the built-in player. Download to play locally."
        ).assertIsDisplayed()
    }

    private fun historyItem(
        id: String,
        title: String,
        fileName: String,
        kind: MediaKind = MediaKind.VIDEO_ONLY,
        container: String = "mp4"
    ) = DownloadTaskEntity(
        id = id,
        sourceUrl = "https://example.org/$id",
        title = title,
        uploader = "Creator",
        thumbnailUrl = null,
        durationSeconds = 90L,
        mediaKind = kind,
        videoFormatId = "137",
        audioFormatId = "251",
        formatSelector = "137+251/best",
        outputContainer = container,
        outputFileName = fileName,
        qualityLabel = "1080p",
        codecSummary = "avc1",
        downloadSubtitles = false,
        subtitleLang = null,
        embedMetadata = true,
        embedThumbnail = false,
        preferStreamCopy = true,
        status = DownloadStatus.COMPLETED,
        progressPercent = 100f,
        completedAtMillis = 10_000L
    )
}
