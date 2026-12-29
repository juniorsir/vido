package io.github.juniorsir.vido

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.juniorsir.vido.core.model.RemoteAnnouncementConfig
import io.github.juniorsir.vido.core.model.RemoteSocial
import io.github.juniorsir.vido.core.model.RemoteSponsor
import io.github.juniorsir.vido.ui.components.AnnouncementBanner
import io.github.juniorsir.vido.ui.components.MaintenanceModeDialog
import io.github.juniorsir.vido.ui.components.SocialsCard
import io.github.juniorsir.vido.ui.components.SponsorsCard
import io.github.juniorsir.vido.ui.theme.VidoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RemoteConfigUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `announcement banner shows CTA and invokes dismiss`() {
        var openedUrl: String? = null
        var dismissedId: String? = null
        val announcement = RemoteAnnouncementConfig(
            enabled = true,
            id = "notice-1",
            title = "Scheduled update",
            message = "Version 1.3.0 is rolling out.",
            severity = "info",
            ctaLabel = "Details",
            ctaUrl = "https://github.com/juniorsir/vido",
            dismissible = true
        )

        composeTestRule.setContent {
            VidoTheme {
                AnnouncementBanner(
                    announcement = announcement,
                    onOpenUrl = { openedUrl = it },
                    onDismiss = { dismissedId = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("remote_announcement_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("remote_announcement_cta").performClick()
        assertEquals("https://github.com/juniorsir/vido", openedUrl)
        composeTestRule.onNodeWithTag("remote_announcement_dismiss").performClick()
        assertEquals("notice-1", dismissedId)
    }

    @Test
    fun `maintenance mode dialog shows message and invokes retry`() {
        var retried = false
        composeTestRule.setContent {
            VidoTheme {
                MaintenanceModeDialog(
                    message = "Back in 15 minutes.",
                    onRetry = { retried = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("maintenance_mode_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Back in 15 minutes.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("maintenance_retry_button").performClick()
        assertEquals(true, retried)
    }

    @Test
    fun `sponsors and socials cards open safe external URLs`() {
        var openedUrl: String? = null
        composeTestRule.setContent {
            VidoTheme {
                SponsorsCard(
                    sponsors = listOf(
                        RemoteSponsor(
                            id = 7,
                            name = "OpenPartner",
                            tagline = "Supports Vido",
                            ctaUrl = "https://example.org",
                            tier = "partner",
                            sortOrder = 0
                        )
                    ),
                    onOpenUrl = { openedUrl = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sponsor_item_7").performClick()
        assertEquals("https://example.org", openedUrl)
    }

    @Test
    fun `socials card skips unsafe URLs and opens valid entries`() {
        var openedUrl: String? = null
        composeTestRule.setContent {
            VidoTheme {
                SocialsCard(
                    socials = listOf(
                        RemoteSocial(1, "bad", "Unsafe", "javascript:alert(1)", "", 0),
                        RemoteSocial(2, "github", "GitHub", "https://github.com/juniorsir/vido", "@juniorsir", 1)
                    ),
                    onOpenUrl = { openedUrl = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("social_item_bad").assertDoesNotExist()
        composeTestRule.onNodeWithTag("social_item_github").performClick()
        assertEquals("https://github.com/juniorsir/vido", openedUrl)
    }

    @Test
    fun `sponsor carousel renders profile card with handle, followers, promo copy, and CTA`() {
        var openedUrl: String? = null
        var copiedCode: String? = null
        composeTestRule.setContent {
            VidoTheme {
                io.github.juniorsir.vido.ui.components.SponsorCarousel(
                    sponsors = listOf(
                        RemoteSponsor(
                            id = 11,
                            name = "Maya Lin Creates",
                            tagline = "Filmmaking tips & gear.",
                            handle = "@mayalincreates",
                            followersLabel = "128K followers",
                            promoCode = "MAYA10",
                            ctaLabel = "Visit Profile",
                            ctaUrl = "https://example.org/maya",
                            type = "profile",
                            sortOrder = 0
                        ),
                        RemoteSponsor(
                            id = 12,
                            name = "OpenMedia Hub",
                            tagline = "Ambient loops.",
                            ctaLabel = "Open",
                            ctaUrl = "https://example.org/hub",
                            type = "compact",
                            sortOrder = 1
                        )
                    ),
                    onOpenUrl = { openedUrl = it },
                    onCopyPromoCode = { copiedCode = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sponsor_carousel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sponsor_carousel_dots").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sponsor_profile_card_11").assertIsDisplayed()
        composeTestRule.onNodeWithText("@mayalincreates").assertIsDisplayed()
        composeTestRule.onNodeWithText("128K followers").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sponsor_promo_11").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sponsor_cta_11").performClick()
        assertEquals("https://example.org/maya", openedUrl)
    }

    @Test
    fun `sponsor know more icon opens details sheet with description, domain, promo copy, and close`() {
        var openedUrl: String? = null
        var copiedCode: String? = null
        composeTestRule.setContent {
            VidoTheme {
                io.github.juniorsir.vido.ui.components.SponsorCarousel(
                    sponsors = listOf(
                        RemoteSponsor(
                            id = 21,
                            name = "ClipFlow Studio",
                            tagline = "Fast mobile video trimming and color presets built for creators.",
                            promoCode = "VIDO20",
                            ctaLabel = "Try ClipFlow",
                            ctaUrl = "https://www.example.org/clipflow",
                            bannerUrl = "https://example.org/banner.jpg",
                            type = "banner",
                            sortOrder = 0
                        )
                    ),
                    onOpenUrl = { openedUrl = it },
                    onCopyPromoCode = { copiedCode = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sponsor_banner_card_21").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sponsor_info_21").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sponsor_details_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Why you see this")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Opens example.org")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("sponsor_sheet_copy_promo")
            .performScrollTo()
            .performClick()
        assertEquals("VIDO20", copiedCode)
        composeTestRule.onNodeWithTag("sponsor_sheet_cta")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("https://www.example.org/clipflow", openedUrl)
        composeTestRule.onNodeWithTag("sponsor_details_sheet").assertDoesNotExist()
    }

    @Test
    fun `home socials bar filters unsafe urls and shows overflow menu`() {
        var openedUrl: String? = null
        composeTestRule.setContent {
            VidoTheme {
                io.github.juniorsir.vido.ui.components.HomeSocialsBar(
                    socials = listOf(
                        RemoteSocial(1, "bad", "Unsafe", "javascript:alert(1)", "", 0),
                        RemoteSocial(2, "github", "GitHub", "https://github.com/juniorsir/vido", "@juniorsir", 1),
                        RemoteSocial(3, "youtube", "YouTube", "https://youtube.com/@vido", "@vido", 2),
                        RemoteSocial(4, "x", "X", "https://x.com/vido", "@vido", 3),
                        RemoteSocial(5, "telegram", "Telegram", "https://t.me/vido", "@vido", 4)
                    ),
                    onOpenUrl = { openedUrl = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_socials_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_social_bad").assertDoesNotExist()
        composeTestRule.onNodeWithTag("home_social_github").performClick()
        assertEquals("https://github.com/juniorsir/vido", openedUrl)

        composeTestRule.onNodeWithTag("home_socials_more_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("home_social_menu_telegram").performClick()
        assertEquals("https://t.me/vido", openedUrl)
    }
}
