package com.stealth.vaultnotes

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicNotesUiHelpersTest {

    @Test
    fun isWidePublicLayout_returnsFalseBelowThreshold() {
        listOf(360, 412, 519).forEach { width ->
            assertFalse("Expected $width dp to use the narrow layout", isWidePublicLayout(width))
        }
    }

    @Test
    fun isWidePublicLayout_returnsTrueAtAndAboveThreshold() {
        listOf(520, 597, 600, 840).forEach { width ->
            assertTrue("Expected $width dp to use the wide layout", isWidePublicLayout(width))
        }
    }

    @Test
    fun computeTrashDaysRemaining_returnsThirtyForNullOrFreshTrash() {
        val nowMs = 1_700_000_000_000L
        assertEquals(30L, computeTrashDaysRemaining(null, nowMs))
        assertEquals(30L, computeTrashDaysRemaining(nowMs, nowMs))
    }

    @Test
    fun computeTrashDaysRemaining_usesCeilingForPartialDays() {
        val nowMs = 1_700_000_000_000L
        val hourMs = 60L * 60L * 1_000L
        val dayMs = 24L * hourMs

        assertEquals(30L, computeTrashDaysRemaining(nowMs - hourMs, nowMs))
        assertEquals(29L, computeTrashDaysRemaining(nowMs - dayMs - 60L * 1_000L, nowMs))
    }

    @Test
    fun computeTrashDaysRemaining_reportsNearExpiryAndExpiredItems() {
        val nowMs = 1_700_000_000_000L
        val dayMs = 24L * 60L * 60L * 1_000L

        assertEquals(5L, computeTrashDaysRemaining(nowMs - 25L * dayMs, nowMs))
        assertEquals(1L, computeTrashDaysRemaining(nowMs - 29L * dayMs - dayMs / 2L, nowMs))
        assertEquals(0L, computeTrashDaysRemaining(nowMs - 30L * dayMs, nowMs))
        assertEquals(0L, computeTrashDaysRemaining(nowMs - 31L * dayMs, nowMs))
    }

    @Test
    fun isTrashUrgent_isTrueAtFiveDaysOrLess() {
        listOf(0L, 1L, 5L).forEach { assertTrue(isTrashUrgent(it)) }
        listOf(6L, 30L).forEach { assertFalse(isTrashUrgent(it)) }
    }

    @Test
    fun hasNoteDrawing_returnsFalseForEmptyOrEmptyArrayJson() {
        listOf(null, "", "   ", "[]", "  []  ").forEach {
            assertFalse("Expected no drawing for: $it", hasNoteDrawing(it))
        }
    }

    @Test
    fun hasNoteDrawing_returnsTrueForNonEmptyDrawingJson() {
        assertTrue(hasNoteDrawing("""[{"points":[]}]"""))
    }

    @Test
    fun isNoteRtl_defaultsToRtlAndRecognizesRtlCaseInsensitively() {
        listOf("rtl", "RTL", null, "", "   ").forEach {
            assertTrue("Expected RTL for: $it", isNoteRtl(it))
        }
    }

    @Test
    fun isNoteRtl_returnsFalseForLtrCaseInsensitively() {
        assertFalse(isNoteRtl("ltr"))
        assertFalse(isNoteRtl("LTR"))
    }

    @Test
    fun formatRelativeNoteTimestamp_returnsJustNowForRecentAndFutureTimestamps() {
        val nowMs = utcMillis(2024, 6, 15, 15, 30)
        val justUnderMinuteAgo = nowMs - 59_999L
        val slightFuture = nowMs + 5_000L

        assertEquals("Just now", formatRelativeNoteTimestamp(justUnderMinuteAgo, nowMs, false, utc))
        assertEquals("الآن", formatRelativeNoteTimestamp(justUnderMinuteAgo, nowMs, true, utc))
        assertEquals("Just now", formatRelativeNoteTimestamp(slightFuture, nowMs, false, utc))
        assertEquals("الآن", formatRelativeNoteTimestamp(slightFuture, nowMs, true, utc))
    }

    @Test
    fun formatRelativeNoteTimestamp_formatsMinutesAgoInBothLanguages() {
        val nowMs = utcMillis(2024, 6, 15, 15, 30)
        val timestampMs = nowMs - 12L * 60L * 1_000L

        assertEquals("12m ago", formatRelativeNoteTimestamp(timestampMs, nowMs, false, utc))
        assertEquals("منذ 12 د", formatRelativeNoteTimestamp(timestampMs, nowMs, true, utc))
    }

    @Test
    fun formatRelativeNoteTimestamp_formatsSameCalendarDayInBothLanguages() {
        val nowMs = utcMillis(2024, 6, 15, 15, 30)
        val timestampMs = utcMillis(2024, 6, 15, 13, 30)

        assertEquals("Today, 1:30 PM", formatRelativeNoteTimestamp(timestampMs, nowMs, false, utc))
        assertEquals("اليوم، 1:30 م", formatRelativeNoteTimestamp(timestampMs, nowMs, true, utc))
    }

    @Test
    fun formatRelativeNoteTimestamp_formatsYesterdayInBothLanguages() {
        val nowMs = utcMillis(2024, 6, 15, 15, 30)
        val timestampMs = utcMillis(2024, 6, 14, 9, 0)

        assertEquals("Yesterday", formatRelativeNoteTimestamp(timestampMs, nowMs, false, utc))
        assertEquals("أمس", formatRelativeNoteTimestamp(timestampMs, nowMs, true, utc))
    }

    @Test
    fun formatRelativeNoteTimestamp_formatsEarlierMonthInCurrentYear() {
        val nowMs = utcMillis(2024, 6, 15, 15, 30)
        val timestampMs = utcMillis(2024, 5, 3, 10, 0)

        assertEquals("May 3", formatRelativeNoteTimestamp(timestampMs, nowMs, false, utc))
        assertEquals("3 مايو", formatRelativeNoteTimestamp(timestampMs, nowMs, true, utc))
    }

    @Test
    fun formatRelativeNoteTimestamp_formatsPreviousYearAsNumericDate() {
        val nowMs = utcMillis(2024, 6, 15, 15, 30)
        val timestampMs = utcMillis(2023, 12, 31, 10, 0)

        assertEquals("2023/12/31", formatRelativeNoteTimestamp(timestampMs, nowMs, false, utc))
        assertEquals("2023/12/31", formatRelativeNoteTimestamp(timestampMs, nowMs, true, utc))
    }

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        java.util.Calendar.getInstance(utc).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    private companion object {
        val utc: TimeZone = TimeZone.getTimeZone("UTC")
    }
}
