package com.stealth.vaultnotes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultUiHelpersTest {

    @Test
    fun vaultMediaGridColumns_usesTwoColumnsBelow520Dp() {
        listOf(360, 411, 519).forEach { width ->
            assertEquals(2, vaultMediaGridColumns(width))
        }
    }

    @Test
    fun vaultMediaGridColumns_usesThreeColumnsAtAndAbove520Dp() {
        listOf(520, 597, 840).forEach { width ->
            assertEquals(3, vaultMediaGridColumns(width))
        }
    }

    @Test
    fun vaultHiddenNotesGridColumns_usesTwoColumnsWhenGridIsEnabledAtAnyWidth() {
        listOf(360, 519, 520, 840).forEach { width ->
            assertEquals(2, vaultHiddenNotesGridColumns(width, useGrid = true))
        }
    }

    @Test
    fun vaultHiddenNotesGridColumns_usesOneColumnWhenGridIsDisabledAtAnyWidth() {
        listOf(360, 519, 520, 840).forEach { width ->
            assertEquals(1, vaultHiddenNotesGridColumns(width, useGrid = false))
        }
    }

    @Test
    fun computeVaultFolderCounts_returnsEmptyMapForEmptyFiles() {
        assertEquals(emptyMap<String, Int>(), computeVaultFolderCounts(emptyList(), VaultMediaType.PHOTO))
    }

    @Test
    fun computeVaultFolderCounts_countsOnlyMatchingNonTrashedFilesBySubFolder() {
        val files = listOf(
            vaultFile("photo-general-1", VaultMediaType.PHOTO, "General"),
            vaultFile("photo-general-2", VaultMediaType.PHOTO, "General"),
            vaultFile("photo-trips", VaultMediaType.PHOTO, "Trips"),
            vaultFile("trashed-photo", VaultMediaType.PHOTO, "General", isTrashed = true),
            vaultFile("video-general", VaultMediaType.VIDEO, "General"),
            vaultFile("document-trips", VaultMediaType.DOCUMENT, "Trips")
        )

        assertEquals(
            mapOf("General" to 2, "Trips" to 1),
            computeVaultFolderCounts(files, VaultMediaType.PHOTO)
        )
        assertEquals(
            mapOf("General" to 1),
            computeVaultFolderCounts(files, VaultMediaType.VIDEO)
        )
        assertEquals(
            mapOf("Trips" to 1),
            computeVaultFolderCounts(files, VaultMediaType.DOCUMENT)
        )
    }

    @Test
    fun isVaultTrashUrgent_returnsTrueAtFiveDaysOrLess() {
        listOf(0L, 1L, 5L).forEach { assertTrue(isVaultTrashUrgent(it)) }
    }

    @Test
    fun isVaultTrashUrgent_returnsFalseAboveFiveDays() {
        listOf(6L, 30L).forEach { assertFalse(isVaultTrashUrgent(it)) }
    }

    @Test
    fun vaultDocumentBadgeLabel_returnsTxtForTextMimeTypesAndTxtFilenames() {
        assertEquals("TXT", vaultDocumentBadgeLabel("text/plain", "notes"))
        assertEquals("TXT", vaultDocumentBadgeLabel("TEXT/HTML", "page.html"))
        assertEquals("TXT", vaultDocumentBadgeLabel("application/octet-stream", "notes.txt"))
        assertEquals("TXT", vaultDocumentBadgeLabel("application/octet-stream", "NOTES.TXT"))
    }

    @Test
    fun vaultDocumentBadgeLabel_returnsPdfForPdfAndOtherDocumentTypes() {
        assertEquals("PDF", vaultDocumentBadgeLabel("application/pdf", "report"))
        assertEquals("PDF", vaultDocumentBadgeLabel("application/octet-stream", "report.pdf"))
        assertEquals("PDF", vaultDocumentBadgeLabel("application/msword", "report.doc"))
        assertEquals("PDF", vaultDocumentBadgeLabel("image/png", "scan.png"))
    }

    @Test
    fun formatVaultDuration_returnsZeroForZeroAndNegativeDurations() {
        assertEquals("00:00", formatVaultDuration(0L))
        assertEquals("00:00", formatVaultDuration(-1L))
        assertEquals("00:00", formatVaultDuration(-65_000L))
    }

    @Test
    fun formatVaultDuration_formatsSubMinuteAndMinuteSecondDurations() {
        assertEquals("00:05", formatVaultDuration(5_000L))
        assertEquals("00:59", formatVaultDuration(59_999L))
        assertEquals("01:05", formatVaultDuration(65_000L))
    }

    @Test
    fun formatVaultDuration_formatsHourMinuteSecondDurations() {
        assertEquals("1:01:01", formatVaultDuration(3_661_000L))
    }

    @Test
    fun nextVaultSortOption_cyclesThroughAllOptions() {
        assertEquals(SortOption.NAME_ASC, nextVaultSortOption(SortOption.DATE_DESC))
        assertEquals(SortOption.SIZE_DESC, nextVaultSortOption(SortOption.NAME_ASC))
        assertEquals(SortOption.DATE_DESC, nextVaultSortOption(SortOption.SIZE_DESC))
    }

    @Test
    fun vaultSortLabel_returnsExactEnglishLabels() {
        assertEquals("Date Added", vaultSortLabel(SortOption.DATE_DESC, isArabic = false))
        assertEquals("Name", vaultSortLabel(SortOption.NAME_ASC, isArabic = false))
        assertEquals("Size", vaultSortLabel(SortOption.SIZE_DESC, isArabic = false))
    }

    @Test
    fun vaultSortLabel_returnsExactArabicLabels() {
        assertEquals("تاريخ الإضافة", vaultSortLabel(SortOption.DATE_DESC, isArabic = true))
        assertEquals("الاسم", vaultSortLabel(SortOption.NAME_ASC, isArabic = true))
        assertEquals("الحجم", vaultSortLabel(SortOption.SIZE_DESC, isArabic = true))
    }

    @Test
    fun vaultGridPrefKeyForTab_returnsDistinctPrimaryKeysForKnownTabs() {
        assertEquals(
            listOf(
                "grid_view_photos",
                "grid_view_videos",
                "grid_view_docs",
                "grid_view_notes",
                "grid_view_trash"
            ),
            (0..4).map { vaultGridPrefKeyForTab(isDecoyMode = false, tab = it) }
        )
    }

    @Test
    fun vaultGridPrefKeyForTab_returnsDistinctDecoyKeysForKnownTabs() {
        assertEquals(
            listOf(
                "decoy_grid_view_photos",
                "decoy_grid_view_videos",
                "decoy_grid_view_docs",
                "decoy_grid_view_notes",
                "decoy_grid_view_trash"
            ),
            (0..4).map { vaultGridPrefKeyForTab(isDecoyMode = true, tab = it) }
        )
    }

    @Test
    fun vaultGridPrefKeyForTab_usesTabIndexForUnknownTabs() {
        assertEquals("grid_view_tab_5", vaultGridPrefKeyForTab(isDecoyMode = false, tab = 5))
        assertEquals("decoy_grid_view_tab_9", vaultGridPrefKeyForTab(isDecoyMode = true, tab = 9))
    }

    private fun vaultFile(
        id: String,
        mediaType: VaultMediaType,
        subFolder: String,
        isTrashed: Boolean = false
    ) = VaultFileItem(
        id = id,
        originalName = "$id.dat",
        encryptedFileName = "$id.enc",
        mimeType = "application/octet-stream",
        mediaType = mediaType,
        sizeBytes = 1L,
        subFolder = subFolder,
        isTrashed = isTrashed
    )
}
