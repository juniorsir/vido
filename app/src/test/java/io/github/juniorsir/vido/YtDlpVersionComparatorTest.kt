package io.github.juniorsir.vido

import io.github.juniorsir.vido.engine.YtDlpManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpVersionComparatorTest {

    @Test
    fun normalizeVersion_trimsWhitespaceAndLeadingV() {
        assertEquals("2026.12.24", YtDlpManager.normalizeVersion("  v2026.12.24\n"))
        assertEquals("2026.12.24", YtDlpManager.normalizeVersion("V2026.12.24"))
        assertEquals("2026.12.24", YtDlpManager.normalizeVersion("2026.12.24"))
    }

    @Test
    fun isVersionNewer_sameVersionReturnsFalse() {
        assertFalse(YtDlpManager.isVersionNewer("2026.12.24", "2026.12.24"))
        assertFalse(YtDlpManager.isVersionNewer("v2026.12.24", "2026.12.24\n"))
        assertFalse(YtDlpManager.isVersionNewer("2026.03.03.0", "2026.03.03"))
    }

    @Test
    fun isVersionNewer_olderUpstreamDoesNotDowngrade() {
        assertFalse(YtDlpManager.isVersionNewer("2026.03.03", "2026.12.24"))
        assertFalse(YtDlpManager.isVersionNewer("2026.03.03", "2026.03.03.120000"))
    }

    @Test
    fun isVersionNewer_newerUpstreamReturnsTrue() {
        assertTrue(YtDlpManager.isVersionNewer("2026.12.24", "2026.03.03"))
        assertTrue(YtDlpManager.isVersionNewer("2026.03.17.120000", "2026.03.17"))
        assertTrue(YtDlpManager.isVersionNewer("2027.01.01", "2026.12.31"))
    }

    @Test
    fun isVersionNewer_unknownOrEmptyCurrentReturnsTrue() {
        assertTrue(YtDlpManager.isVersionNewer("2026.12.24", "unknown"))
        assertTrue(YtDlpManager.isVersionNewer("2026.12.24", ""))
        assertFalse(YtDlpManager.isVersionNewer("", "2026.12.24"))
    }
}
