package com.stealth.vaultnotes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultMediaViewerHelpersTest {

    @Test
    fun shouldShowPhotoViewerChrome_respectsControlsAndZoomState() {
        assertTrue(shouldShowPhotoViewerChrome(true, 1f, false, false))
        assertTrue(shouldShowPhotoViewerChrome(true, 1.01f, false, false))
        assertFalse(shouldShowPhotoViewerChrome(false, 1f, false, false))
        assertFalse(shouldShowPhotoViewerChrome(true, 1.02f, false, false))
        assertFalse(shouldShowPhotoViewerChrome(false, 2f, false, false))
    }

    @Test
    fun shouldShowPhotoViewerChrome_forcesVisibilityForErrorOrMenu() {
        assertTrue(shouldShowPhotoViewerChrome(false, 2f, true, false))
        assertTrue(shouldShowPhotoViewerChrome(false, 2f, false, true))
    }

    @Test
    fun shouldShowVideoViewerChrome_matchesControllerWhenReadyAndForcesExceptionalStates() {
        assertTrue(shouldShowVideoViewerChrome(true, true, false, false))
        assertFalse(shouldShowVideoViewerChrome(false, true, false, false))
        assertTrue(shouldShowVideoViewerChrome(false, false, false, false))
        assertTrue(shouldShowVideoViewerChrome(false, true, true, false))
        assertTrue(shouldShowVideoViewerChrome(false, true, false, true))
    }

    @Test
    fun clampZoomPanOffset_resetsWhenNotZoomedOrDimensionsAreInvalid() {
        assertEquals(0f to 0f, clampZoomPanOffset(40f, -30f, 200f, 100f, 1f))
        assertEquals(0f to 0f, clampZoomPanOffset(40f, -30f, 200f, 100f, 1.01f))
        assertEquals(0f to 0f, clampZoomPanOffset(40f, -30f, 0f, 100f, 2f))
        assertEquals(0f to 0f, clampZoomPanOffset(40f, -30f, 200f, -1f, 2f))
    }

    @Test
    fun clampZoomPanOffset_clampsPositiveAndNegativeOffsetsToCalculatedBounds() {
        // At 2x, maxX = 100 and maxY = 50 for this container.
        assertEquals(100f to 50f, clampZoomPanOffset(500f, 300f, 200f, 100f, 2f))
        assertEquals(-100f to -50f, clampZoomPanOffset(-500f, -300f, 200f, 100f, 2f))
    }

    @Test
    fun clampZoomPanOffset_preservesOffsetsAlreadyWithinBounds() {
        assertEquals(35f to -20f, clampZoomPanOffset(35f, -20f, 200f, 100f, 2f))
    }

    @Test
    fun computeFocalDoubleTapZoom_resetsAnAlreadyZoomedImage() {
        assertEquals(
            Triple(1f, 0f, 0f),
            computeFocalDoubleTapZoom(20f, 30f, 200f, 100f, currentScale = 1.06f)
        )
    }

    @Test
    fun computeFocalDoubleTapZoom_centersWhenDimensionsAreInvalidOrTapIsCentered() {
        assertEquals(
            Triple(2.5f, 0f, 0f),
            computeFocalDoubleTapZoom(0f, 50f, 0f, 100f, currentScale = 1f)
        )
        assertEquals(
            Triple(2.5f, 0f, 0f),
            computeFocalDoubleTapZoom(100f, 50f, 200f, 100f, currentScale = 1f)
        )
    }

    @Test
    fun computeFocalDoubleTapZoom_movesTowardOffCenterTap() {
        val leftTop = computeFocalDoubleTapZoom(0f, 0f, 200f, 100f, currentScale = 1f)
        assertEquals(2.5f, leftTop.first)
        assertTrue(leftTop.second > 0f)
        assertTrue(leftTop.third > 0f)

        val rightBottom = computeFocalDoubleTapZoom(200f, 100f, 200f, 100f, currentScale = 1f)
        assertTrue(rightBottom.second < 0f)
        assertTrue(rightBottom.third < 0f)
    }

    @Test
    fun computeFocalDoubleTapZoom_clampsCornerTapsToSafePanBounds() {
        val result = computeFocalDoubleTapZoom(0f, 0f, 200f, 100f, currentScale = 1f)
        assertEquals(150f, result.second)
        assertEquals(75f, result.third)
    }

    @Test
    fun formatZoomMultiplierLabel_usesExactOneDecimalAndClampsMinimum() {
        assertEquals("1.0×", formatZoomMultiplierLabel(1f))
        assertEquals("2.5×", formatZoomMultiplierLabel(2.5f))
        assertEquals("3.2×", formatZoomMultiplierLabel(3.24f))
        assertEquals("1.0×", formatZoomMultiplierLabel(0.5f))
    }

    @Test
    fun viewerMemoryThumbnailCacheKey_formatsPhotoAndVideoKeysWithCustomSizes() {
        assertEquals("photo_photo-id_480", viewerMemoryThumbnailCacheKey("photo-id", VaultMediaType.PHOTO))
        assertEquals("video_video-id_480", viewerMemoryThumbnailCacheKey("video-id", VaultMediaType.VIDEO))
        assertEquals("photo_photo-id_256", viewerMemoryThumbnailCacheKey("photo-id", VaultMediaType.PHOTO, 256))
        assertEquals("video_video-id_720", viewerMemoryThumbnailCacheKey("video-id", VaultMediaType.VIDEO, 720))
    }

    @Test
    fun viewerMemoryThumbnailCacheKey_returnsNullForDocuments() {
        assertNull(viewerMemoryThumbnailCacheKey("document-id", VaultMediaType.DOCUMENT))
        assertNull(viewerMemoryThumbnailCacheKey("document-id", VaultMediaType.DOCUMENT, 256))
    }

    @Test
    fun formatViewerPageCounter_hidesSinglePageAndEmptyCollections() {
        assertNull(formatViewerPageCounter(0, 0))
        assertNull(formatViewerPageCounter(0, 1))
    }

    @Test
    fun formatViewerPageCounter_formatsPagesAndClampsOutOfRangeIndices() {
        assertEquals("1 / 5", formatViewerPageCounter(0, 5))
        assertEquals("3 / 5", formatViewerPageCounter(2, 5))
        assertEquals("5 / 5", formatViewerPageCounter(4, 5))
        assertEquals("1 / 5", formatViewerPageCounter(-10, 5))
        assertEquals("5 / 5", formatViewerPageCounter(10, 5))
    }
}
