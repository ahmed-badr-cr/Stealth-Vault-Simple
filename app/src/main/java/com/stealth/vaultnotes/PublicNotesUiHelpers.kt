package com.stealth.vaultnotes

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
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

private fun sameCalendarDay(first: Calendar, second: Calendar): Boolean =
    first.get(Calendar.ERA) == second.get(Calendar.ERA) &&
        first.get(Calendar.YEAR) == second.get(Calendar.YEAR) &&
        first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR)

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

    val nowCalendar = Calendar.getInstance(timeZone, Locale.ENGLISH).apply { timeInMillis = nowMs }
    val timestampCalendar = Calendar.getInstance(timeZone, Locale.ENGLISH).apply {
        timeInMillis = timestampMs
    }
    if (sameCalendarDay(timestampCalendar, nowCalendar)) {
        val time = if (isArabic) {
            val formatter = SimpleDateFormat("h:mm", Locale.ENGLISH).apply { this.timeZone = timeZone }
            val suffix = if (timestampCalendar.get(Calendar.AM_PM) == Calendar.AM) "ص" else "م"
            "${formatter.format(timestampMs)} $suffix"
        } else {
            SimpleDateFormat("h:mm a", Locale.ENGLISH).apply { this.timeZone = timeZone }
                .format(timestampMs)
        }
        return if (isArabic) "اليوم، $time" else "Today, $time"
    }

    val yesterdayCalendar = (nowCalendar.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, -1)
    }
    if (sameCalendarDay(timestampCalendar, yesterdayCalendar)) {
        return if (isArabic) "أمس" else "Yesterday"
    }

    if (timestampCalendar.get(Calendar.ERA) == nowCalendar.get(Calendar.ERA) &&
        timestampCalendar.get(Calendar.YEAR) == nowCalendar.get(Calendar.YEAR)
    ) {
        val day = timestampCalendar.get(Calendar.DAY_OF_MONTH)
        val month = timestampCalendar.get(Calendar.MONTH)
        return if (isArabic) "$day ${arabicMonthNames[month]}" else {
            SimpleDateFormat("MMM d", Locale.ENGLISH).apply { this.timeZone = timeZone }
                .format(timestampMs)
        }
    }

    return SimpleDateFormat("yyyy/MM/dd", Locale.ENGLISH).apply { this.timeZone = timeZone }
        .format(timestampMs)
}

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
