package io.github.juniorsir.vido

import io.github.juniorsir.vido.core.model.SponsorBlockCategory
import io.github.juniorsir.vido.engine.YtDlpManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SponsorBlockTest {

    @Test
    fun `serialize and parse round-trip preserves valid categories in canonical order`() {
        val input = setOf(SponsorBlockCategory.OUTRO, SponsorBlockCategory.SPONSOR, SponsorBlockCategory.MUSIC_OFFTOPIC)
        val serialized = SponsorBlockCategory.serialize(input)
        assertEquals("sponsor,outro,music_offtopic", serialized)

        val parsed = SponsorBlockCategory.parse("MUSIC_OFFTOPIC, unknown_tag , sponsor , outro")
        assertEquals(input, parsed)
    }

    @Test
    fun `parse returns empty set for null blank or unknown keys`() {
        assertEquals(emptySet<SponsorBlockCategory>(), SponsorBlockCategory.parse(null))
        assertEquals(emptySet<SponsorBlockCategory>(), SponsorBlockCategory.parse("   "))
        assertEquals(emptySet<SponsorBlockCategory>(), SponsorBlockCategory.parse("invalid,other"))
    }

    @Test
    fun `formatSummary shows Off for empty, labels for up to two, and count suffix beyond two`() {
        assertEquals("Off", SponsorBlockCategory.formatSummary(emptySet()))
        assertEquals("Sponsor", SponsorBlockCategory.formatSummary(setOf(SponsorBlockCategory.SPONSOR)))
        assertEquals(
            "Sponsor, Self-Promo",
            SponsorBlockCategory.formatSummary(setOf(SponsorBlockCategory.SELF_PROMO, SponsorBlockCategory.SPONSOR))
        )
        assertEquals(
            "Sponsor, Intro +1",
            SponsorBlockCategory.formatSummary(
                setOf(SponsorBlockCategory.SPONSOR, SponsorBlockCategory.INTRO, SponsorBlockCategory.FILLER)
            )
        )
    }

    @Test
    fun `buildSponsorBlockOption sanitizes category strings for yt-dlp CLI`() {
        assertNull(YtDlpManager.buildSponsorBlockOption(null))
        assertNull(YtDlpManager.buildSponsorBlockOption(""))
        assertNull(YtDlpManager.buildSponsorBlockOption("unknown"))
        assertEquals("sponsor,selfpromo", YtDlpManager.buildSponsorBlockOption("selfpromo, sponsor, bogus"))
    }
}
