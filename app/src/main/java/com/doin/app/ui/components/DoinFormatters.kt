package com.doin.app.ui.components

import com.doin.app.model.DoinDate
import java.util.Locale

object DoinFormatters {

    fun formatClockTime(minuteOfDay: Int, use24Hour: Boolean): String {
        val clamped = minuteOfDay.coerceIn(0, 24 * 60)
        val normalized = if (clamped == 24 * 60) 0 else clamped
        val h24 = normalized / 60
        val m = normalized % 60
        return if (use24Hour) {
            String.format(Locale.US, "%02d:%02d", h24, m)
        } else {
            val period = if (h24 < 12) "AM" else "PM"
            val h12 = when {
                h24 == 0 -> 12
                h24 > 12 -> h24 - 12
                else -> h24
            }
            String.format(Locale.US, "%02d:%02d %s", h12, m, period)
        }
    }

    fun formatTimeRange(startMinute: Int, endMinute: Int, use24Hour: Boolean): String {
        return "${formatClockTime(startMinute, use24Hour)} – ${formatClockTime(endMinute, use24Hour)}"
    }

    fun formatDurationShort(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceAtLeast(0)
        val h = clamped / 60
        val m = clamped % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun formatDurationPadded(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceAtLeast(0)
        val h = clamped / 60
        val m = clamped % 60
        return when {
            h > 0 -> String.format(Locale.US, "%dh %02dm", h, m)
            else -> "${m}m"
        }
    }

    fun formatMmSs(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val mins = safe / 60L
        val secs = safe % 60L
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun formatTimerClock(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        return if (safe >= 3600L) {
            val hours = safe / 3600L
            val mins = (safe % 3600L) / 60L
            val secs = safe % 60L
            String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
        } else {
            formatMmSs(safe)
        }
    }

    fun formatHmsCompact(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        val parts = mutableListOf<String>()
        if (h > 0L) parts.add("${h}h")
        if (m > 0L) parts.add("${m}m")
        if (s > 0L || parts.isEmpty()) parts.add("${s}s")
        return parts.joinToString(" ")
    }

    fun formatDayHeaderDate(date: DoinDate): String {
        return "${date.fullDayName()}, ${date.shortMonthName()} ${date.dayOfMonth}"
    }

    fun formatMonthYear(date: DoinDate): String {
        return "${date.fullMonthName()} ${date.year}"
    }

    fun timeOfDayGreeting(hourOfDay: Int, firstName: String?): String {
        val base = when {
            hourOfDay < 12 -> "Good morning"
            hourOfDay < 17 -> "Good afternoon"
            else -> "Good evening"
        }
        return if (firstName.isNullOrBlank()) base else "$base, $firstName"
    }
}
