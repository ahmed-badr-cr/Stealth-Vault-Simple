package com.stealth.vaultnotes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultPdfViewerHelpersTest {

    @Test
    fun stepTextReaderFontSize_incrementsAndDecrementsWithinBounds() {
        assertEquals(16, stepTextReaderFontSize(15, 1))
        assertEquals(14, stepTextReaderFontSize(15, -1))
    }

    @Test
    fun stepTextReaderFontSize_clampsToMinimumAndMaximum() {
        assertEquals(PDF_TEXT_FONT_MIN_SP, stepTextReaderFontSize(15, -100))
        assertEquals(13, stepTextReaderFontSize(13, -1))
        assertEquals(PDF_TEXT_FONT_MAX_SP, stepTextReaderFontSize(15, 100))
        assertEquals(22, stepTextReaderFontSize(22, 1))
    }

    @Test
    fun canSafelyCopyTextDocument_rejectsEmptyAndOversizedText() {
        assertFalse(canSafelyCopyTextDocument(""))
        assertFalse(canSafelyCopyTextDocument("x".repeat(PDF_TEXT_SAFE_COPY_MAX_CHARS + 1)))
    }

    @Test
    fun canSafelyCopyTextDocument_acceptsNormalTextAndExactLimit() {
        assertTrue(canSafelyCopyTextDocument("A readable document."))
        assertTrue(canSafelyCopyTextDocument("x".repeat(PDF_TEXT_SAFE_COPY_MAX_CHARS)))
        assertEquals(250_000, PDF_TEXT_SAFE_COPY_MAX_CHARS)
    }

    @Test
    fun formatDocumentHeaderSubtitle_formatsPlainTextAndPdfInEnglish() {
        assertEquals("TXT • 2 KB", formatDocumentHeaderSubtitle(true, 14, "2 KB", false))
        assertEquals("PDF • 1 page • 2 KB", formatDocumentHeaderSubtitle(false, 1, "2 KB", false))
        assertEquals("PDF • 14 pages • 2 KB", formatDocumentHeaderSubtitle(false, 14, "2 KB", false))
    }

    @Test
    fun formatDocumentHeaderSubtitle_formatsArabicAndFallsBackForInvalidPageCount() {
        assertEquals("PDF • 14 صفحة • 2 KB", formatDocumentHeaderSubtitle(false, 14, "2 KB", true))
        assertEquals("PDF • 2 KB", formatDocumentHeaderSubtitle(false, 0, "2 KB", false))
        assertEquals("PDF • 2 KB", formatDocumentHeaderSubtitle(false, -3, "2 KB", true))
    }

    @Test
    fun parseTargetPdfPageIndex_parsesValidOneBasedPagesAndWhitespace() {
        assertEquals(0, parseTargetPdfPageIndex("1", 14))
        assertEquals(4, parseTargetPdfPageIndex(" 5 ", 14))
        assertEquals(13, parseTargetPdfPageIndex("14", 14))
    }

    @Test
    fun parseTargetPdfPageIndex_rejectsInvalidInputsAndPageCounts() {
        assertNull(parseTargetPdfPageIndex("0", 14))
        assertNull(parseTargetPdfPageIndex("-1", 14))
        assertNull(parseTargetPdfPageIndex("15", 14))
        assertNull(parseTargetPdfPageIndex("page", 14))
        assertNull(parseTargetPdfPageIndex("", 14))
        assertNull(parseTargetPdfPageIndex("   ", 14))
        assertNull(parseTargetPdfPageIndex("1", 0))
        assertNull(parseTargetPdfPageIndex("1", -1))
    }

    @Test
    fun pdfNightModeSoftInvertMatrixValues_hasExpectedMatrixAndSoftInvertedRgbValues() {
        val matrix = pdfNightModeSoftInvertMatrixValues()

        assertEquals(20, matrix.size)
        assertEquals(-0.86f, matrix[0], 0f)
        assertEquals(-0.86f, matrix[6], 0f)
        assertEquals(-0.86f, matrix[12], 0f)
        assertEquals(238f, matrix[4], 0f)
        assertEquals(238f, matrix[9], 0f)
        assertEquals(238f, matrix[14], 0f)
        assertEquals(1f, matrix[18], 0f)
        assertEquals(0f, matrix[19], 0f)

        val softCharcoal = 255f * matrix[0] + matrix[4]
        val readableLightText = 0f * matrix[0] + matrix[4]
        assertEquals(18.7f, softCharcoal, 0.001f)
        assertEquals(238f, readableLightText, 0f)
    }

    @Test
    fun computePdfFocalDoubleTapZoom_resetsWhenAlreadyZoomed() {
        assertEquals(
            Triple(1f, 0f, 0f),
            computePdfFocalDoubleTapZoom(20f, 30f, 200f, 100f, currentScale = 1.06f)
        )
    }

    @Test
    fun computePdfFocalDoubleTapZoom_usesDefaultScaleAndCentersTapOrInvalidContainer() {
        assertEquals(
            Triple(2.2f, 0f, 0f),
            computePdfFocalDoubleTapZoom(100f, 50f, 200f, 100f, currentScale = 1f)
        )
        assertEquals(
            Triple(2.2f, 0f, 0f),
            computePdfFocalDoubleTapZoom(20f, 30f, 0f, 100f, currentScale = 1f)
        )
        assertEquals(
            Triple(2.2f, 0f, 0f),
            computePdfFocalDoubleTapZoom(20f, 30f, 200f, 0f, currentScale = 1f)
        )
    }

    @Test
    fun computePdfFocalDoubleTapZoom_movesTowardOffCenterTapWithinClampedBounds() {
        val leftTop = computePdfFocalDoubleTapZoom(-100f, -100f, 200f, 100f, currentScale = 1f)

        assertEquals(2.2f, leftTop.first, 0.001f)
        assertEquals(120f, leftTop.second, 0.001f)
        assertEquals(60f, leftTop.third, 0.001f)

        val rightBottom = computePdfFocalDoubleTapZoom(300f, 200f, 200f, 100f, currentScale = 1f)
        assertEquals(-120f, rightBottom.second, 0.001f)
        assertEquals(-60f, rightBottom.third, 0.001f)
    }

    @Test
    fun shouldConsumePdfPanOrZoom_consumesMultiTouchWithoutOffsetDelta() {
        assertTrue(shouldConsumePdfPanOrZoom(true, 10f, 20f, 10f, 20f))
    }

    @Test
    fun shouldConsumePdfPanOrZoom_consumesSingleTouchMovementAboveThreshold() {
        assertTrue(shouldConsumePdfPanOrZoom(false, 0f, 0f, 0.51f, 0f))
        assertTrue(shouldConsumePdfPanOrZoom(false, 0f, 0f, 0f, -0.51f))
    }

    @Test
    fun shouldConsumePdfPanOrZoom_preservesLazyColumnScrollAtOrBelowThreshold() {
        assertFalse(shouldConsumePdfPanOrZoom(false, 0f, 0f, 0.5f, 0.5f))
        assertFalse(shouldConsumePdfPanOrZoom(false, 0f, 0f, -0.5f, -0.5f))
    }
}
