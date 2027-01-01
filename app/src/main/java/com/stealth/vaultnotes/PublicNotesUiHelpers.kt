package com.stealth.vaultnotes

import android.content.Context
import androidx.compose.runtime.Immutable
import java.time.Instant
import java.util.TimeZone
import java.util.concurrent.TimeUnit

fun isWidePublicLayout(widthDp: Int): Boolean = widthDp >= 520

fun computeTrashDaysRemaining(
    trashedAt: Long?,
    nowMs: Long = System.currentTimeMillis()
): Long {
    if (trashedAt == null) return 30L
    val dayMs = TimeUnit.DAYS.toMillis(1)
    val remainingMillis = (30L * dayMs) - (nowMs - trashedAt)
    if (remainingMillis <= 0L) return 0L
    return ((remainingMillis + dayMs - 1L) / dayMs).coerceIn(1L, 30L)
}

fun isTrashUrgent(daysLeft: Long): Boolean = daysLeft <= 5L

fun hasNoteDrawing(drawingPathsJson: String?): Boolean =
    !drawingPathsJson.isNullOrBlank() && drawingPathsJson.trim() != "[]"

fun isNoteRtl(textDirection: String?): Boolean =
    !textDirection.equals("ltr", ignoreCase = true)

private val arabicMonthNames = arrayOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
)

private val englishShortMonths = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

private fun pad2(value: Int): String = value.toString().padStart(2, '0')

fun formatRelativeNoteTimestamp(
    timestampMs: Long,
    nowMs: Long = System.currentTimeMillis(),
    isArabic: Boolean = false,
    timeZone: TimeZone = TimeZone.getDefault()
): String {
    val diffMs = nowMs - timestampMs
    if (diffMs < 60_000L) return if (isArabic) "الآن" else "Just now"
    if (diffMs < 3_600_000L) {
        val minutes = (diffMs / 60_000L).coerceAtLeast(1L)
        return if (isArabic) "منذ ${minutes} د" else "${minutes}m ago"
    }

    val zoneId = timeZone.toZoneId()
    val tsZdt = Instant.ofEpochMilli(timestampMs).atZone(zoneId)
    val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)
    val tsDate = tsZdt.toLocalDate()
    val nowDate = nowZdt.toLocalDate()

    if (tsDate == nowDate) {
        val hour12 = ((tsZdt.hour + 11) % 12) + 1
        val minStr = if (tsZdt.minute < 10) "0${tsZdt.minute}" else "${tsZdt.minute}"
        val isAm = tsZdt.hour < 12
        return if (isArabic) {
            "اليوم، $hour12:$minStr ${if (isAm) "ص" else "م"}"
        } else {
            "Today, $hour12:$minStr ${if (isAm) "AM" else "PM"}"
        }
    }

    if (tsDate == nowDate.minusDays(1)) {
        return if (isArabic) "أمس" else "Yesterday"
    }

    if (tsDate.year == nowDate.year) {
        return if (isArabic) {
            "${tsDate.dayOfMonth} ${arabicMonthNames[tsDate.monthValue - 1]}"
        } else {
            "${englishShortMonths[tsDate.monthValue - 1]} ${tsDate.dayOfMonth}"
        }
    }

    return "${tsDate.year}/${pad2(tsDate.monthValue)}/${pad2(tsDate.dayOfMonth)}"
}

@Immutable
data class PublicNoteCardModel(
    val id: String,
    val title: String,
    val isTitleBlank: Boolean,
    val preview: String,
    val formattedTimestamp: String,
    val isPinned: Boolean,
    val inTrash: Boolean,
    val isRtl: Boolean,
    val hasDrawing: Boolean,
    val daysLeft: Long,
    val isTrashUrgent: Boolean
)

object PublicNotesPrefs {
    private const val PREFS_NAME = "public_notes_ui_preferences"
    private const val KEY_USE_GRID_LAYOUT = "use_grid_layout"

    fun getUseGridLayout(context: Context, defaultValue: Boolean): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_USE_GRID_LAYOUT, defaultValue)

    fun setUseGridLayout(context: Context, useGrid: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_USE_GRID_LAYOUT, useGrid)
            .apply()
    }
}
