package com.stealth.vaultnotes

import java.util.Locale

fun shouldShowPhotoViewerChrome(
    showPhotoControls: Boolean,
    photoScale: Float,
    previewFailed: Boolean,
    showViewerMenu: Boolean
): Boolean = (showPhotoControls && photoScale <= 1.01f) || previewFailed || showViewerMenu

fun shouldShowVideoViewerChrome(
    controllerVisible: Boolean,
    isPreviewReady: Boolean,
    previewFailed: Boolean,
    showViewerMenu: Boolean
): Boolean = controllerVisible || !isPreviewReady || previewFailed || showViewerMenu

fun clampZoomPanOffset(
    offsetX: Float,
    offsetY: Float,
    containerWidth: Float,
    containerHeight: Float,
    scale: Float
): Pair<Float, Float> {
    if (scale <= 1.01f || containerWidth <= 0f || containerHeight <= 0f) {
        return 0f to 0f
    }
    val maxX = (containerWidth * (scale - 1f)) / 2f
    val maxY = (containerHeight * (scale - 1f)) / 2f
    return offsetX.coerceIn(-maxX, maxX) to offsetY.coerceIn(-maxY, maxY)
}

fun computeFocalDoubleTapZoom(
    tapX: Float,
    tapY: Float,
    containerWidth: Float,
    containerHeight: Float,
    currentScale: Float,
    targetScale: Float = 2.5f
): Triple<Float, Float, Float> {
    if (currentScale > 1.05f) return Triple(1f, 0f, 0f)
    if (containerWidth <= 0f || containerHeight <= 0f) {
        return Triple(targetScale, 0f, 0f)
    }
    val rawX = (containerWidth / 2f - tapX) * (targetScale - 1f)
    val rawY = (containerHeight / 2f - tapY) * (targetScale - 1f)
    val clamped = clampZoomPanOffset(rawX, rawY, containerWidth, containerHeight, targetScale)
    return Triple(targetScale, clamped.first, clamped.second)
}

fun formatZoomMultiplierLabel(scale: Float): String =
    String.format(Locale.US, "%.1f×", scale.coerceAtLeast(1f))

fun viewerMemoryThumbnailCacheKey(
    itemId: String,
    mediaType: VaultMediaType,
    targetSize: Int = 480
): String? = when (mediaType) {
    VaultMediaType.PHOTO -> "photo_${itemId}_$targetSize"
    VaultMediaType.VIDEO -> "video_${itemId}_$targetSize"
    else -> null
}

fun formatViewerPageCounter(currentPage: Int, totalCount: Int): String? =
    if (totalCount <= 1) null else "${(currentPage + 1).coerceIn(1, totalCount)} / $totalCount"
