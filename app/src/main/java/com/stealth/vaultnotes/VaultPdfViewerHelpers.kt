package com.stealth.vaultnotes

import kotlin.math.abs

const val PDF_TEXT_PREVIEW_MAX_CHARS = 2_000_000
const val PDF_TEXT_SAFE_COPY_MAX_CHARS = 250_000
const val PDF_TEXT_FONT_MIN_SP = 13
const val PDF_TEXT_FONT_MAX_SP = 22
const val PDF_TEXT_FONT_DEFAULT_SP = 15

fun stepTextReaderFontSize(currentSp: Int, delta: Int): Int =
    (currentSp + delta).coerceIn(PDF_TEXT_FONT_MIN_SP, PDF_TEXT_FONT_MAX_SP)

fun canSafelyCopyTextDocument(text: String): Boolean =
    text.isNotEmpty() && text.length <= PDF_TEXT_SAFE_COPY_MAX_CHARS

fun formatDocumentHeaderSubtitle(
    isTextDocument: Boolean,
    pageCount: Int,
    formattedSize: String,
    isArabic: Boolean
): String = when {
    isTextDocument -> "TXT • $formattedSize"
    pageCount > 0 -> if (isArabic) {
        "PDF • $pageCount صفحة • $formattedSize"
    } else {
        "PDF • $pageCount ${if (pageCount == 1) "page" else "pages"} • $formattedSize"
    }
    else -> "PDF • $formattedSize"
}

fun parseTargetPdfPageIndex(rawInput: String, pageCount: Int): Int? {
    if (pageCount <= 0) return null
    val parsed = rawInput.trim().toIntOrNull()
    return parsed?.takeIf { it in 1..pageCount }?.minus(1)
}

fun pdfNightModeSoftInvertMatrixValues(): FloatArray = floatArrayOf(
    -0.86f, 0f, 0f, 0f, 238f,
    0f, -0.86f, 0f, 0f, 238f,
    0f, 0f, -0.86f, 0f, 238f,
    0f, 0f, 0f, 1f, 0f
)

fun computePdfFocalDoubleTapZoom(
    tapX: Float,
    tapY: Float,
    containerWidth: Float,
    containerHeight: Float,
    currentScale: Float,
    targetScale: Float = 2.2f
): Triple<Float, Float, Float> = computeFocalDoubleTapZoom(
    tapX, tapY, containerWidth, containerHeight, currentScale, targetScale
)

fun shouldConsumePdfPanOrZoom(
    isMultiTouch: Boolean,
    prevOffsetX: Float,
    prevOffsetY: Float,
    nextOffsetX: Float,
    nextOffsetY: Float
): Boolean = isMultiTouch ||
    abs(nextOffsetX - prevOffsetX) > 0.5f ||
    abs(nextOffsetY - prevOffsetY) > 0.5f
