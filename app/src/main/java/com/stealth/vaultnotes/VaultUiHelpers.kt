package com.stealth.vaultnotes

import androidx.compose.runtime.Immutable
import java.util.Locale

fun vaultMediaGridColumns(widthDp: Int): Int = if (widthDp >= 520) 3 else 2

fun vaultHiddenNotesGridColumns(widthDp: Int, useGrid: Boolean): Int = if (useGrid) 2 else 1

fun computeVaultFolderCounts(
    files: List<VaultFileItem>,
    mediaType: VaultMediaType
): Map<String, Int> = files.asSequence()
    .filter { !it.isTrashed && it.mediaType == mediaType }
    .groupingBy { it.subFolder }
    .eachCount()

fun isVaultTrashUrgent(daysLeft: Long): Boolean = daysLeft <= 5L

fun vaultDocumentBadgeLabel(mimeType: String, originalName: String): String =
    if (mimeType.startsWith("text/", ignoreCase = true) ||
        originalName.endsWith(".txt", ignoreCase = true)
    ) "TXT" else "PDF"

fun formatVaultDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "00:00"
    val totalSeconds = durationMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun nextVaultSortOption(current: SortOption): SortOption = when (current) {
    SortOption.DATE_DESC -> SortOption.NAME_ASC
    SortOption.NAME_ASC -> SortOption.SIZE_DESC
    SortOption.SIZE_DESC -> SortOption.DATE_DESC
}

fun vaultSortLabel(option: SortOption, isArabic: Boolean): String = when (option) {
    SortOption.DATE_DESC -> if (isArabic) "تاريخ الإضافة" else "Date Added"
    SortOption.NAME_ASC -> if (isArabic) "الاسم" else "Name"
    SortOption.SIZE_DESC -> if (isArabic) "الحجم" else "Size"
}

@Immutable
data class VaultMediaTileModel(
    val id: String,
    val originalName: String,
    val formattedSize: String,
    val formattedDate: String,
    val isAlbumCover: Boolean,
    val isTrashed: Boolean,
    val daysLeft: Long,
    val isTrashUrgent: Boolean,
    val isPhoto: Boolean,
    val isVideo: Boolean,
    val isDocument: Boolean
)
