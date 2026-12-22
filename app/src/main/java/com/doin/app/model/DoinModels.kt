package com.doin.app.model

import com.doin.app.model.DoinDate
import kotlin.math.roundToInt
import java.util.Calendar

data class DoinDate(
    val year: Int,
    val month: Int,
    val dayOfMonth: Int
) : Comparable<DoinDate> {

    init {
        require(month in 1..12) { "Invalid month: $month" }
        require(dayOfMonth in 1..daysInMonth(year, month)) {
            "Invalid dayOfMonth $dayOfMonth for $year-$month"
        }
    }

    override fun compareTo(other: DoinDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return dayOfMonth.compareTo(other.dayOfMonth)
    }

    fun toIsoString(): String {
        val y = year.toString().padStart(4, '0')
        val m = month.toString().padStart(2, '0')
        val d = dayOfMonth.toString().padStart(2, '0')
        return "$y-$m-$d"
    }

    /**
     * Converts civil date to days since 1970-01-01 using Howard Hinnant's algorithm.
     */
    fun toEpochDay(): Long {
        var y = year.toLong()
        val m = month.toLong()
        val d = dayOfMonth.toLong()
        if (m <= 2L) y -= 1L
        val era = (if (y >= 0L) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val doy = (153L * (m + (if (m > 2L) -3L else 9L)) + 2L) / 5L + d - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    fun plusDays(days: Int): DoinDate = fromEpochDay(toEpochDay() + days.toLong())

    fun minusDays(days: Int): DoinDate = fromEpochDay(toEpochDay() - days.toLong())

    /**
     * 1 = Monday .. 7 = Sunday.
     */
    fun dayOfWeekIso(): Int {
        val epoch = toEpochDay()
        val zeroBased = ((epoch + 3L) % 7L + 7L) % 7L
        return zeroBased.toInt() + 1
    }

    fun dayOfWeekLetter(): String = when (dayOfWeekIso()) {
        1 -> "M"
        2 -> "T"
        3 -> "W"
        4 -> "T"
        5 -> "F"
        6 -> "S"
        else -> "S"
    }

    fun fullDayName(): String = when (dayOfWeekIso()) {
        1 -> "Monday"
        2 -> "Tuesday"
        3 -> "Wednesday"
        4 -> "Thursday"
        5 -> "Friday"
        6 -> "Saturday"
        else -> "Sunday"
    }

    fun shortMonthName(): String = when (month) {
        1 -> "Jan"
        2 -> "Feb"
        3 -> "Mar"
        4 -> "Apr"
        5 -> "May"
        6 -> "Jun"
        7 -> "Jul"
        8 -> "Aug"
        9 -> "Sep"
        10 -> "Oct"
        11 -> "Nov"
        else -> "Dec"
    }

    fun fullMonthName(): String = when (month) {
        1 -> "January"
        2 -> "February"
        3 -> "March"
        4 -> "April"
        5 -> "May"
        6 -> "June"
        7 -> "July"
        8 -> "August"
        9 -> "September"
        10 -> "October"
        11 -> "November"
        else -> "December"
    }

    fun weekStartMonday(): DoinDate = minusDays(dayOfWeekIso() - 1)

    fun weekDates(): List<DoinDate> {
        val start = weekStartMonday()
        return List(7) { offset -> start.plusDays(offset) }
    }

    fun monthStart(): DoinDate = DoinDate(year, month, 1)

    fun monthEnd(): DoinDate = DoinDate(year, month, daysInMonth(year, month))

    fun plusMonths(delta: Int): DoinDate {
        val totalMonths = year * 12 + (month - 1) + delta
        val targetYear = Math.floorDiv(totalMonths, 12)
        val targetMonth = Math.floorMod(totalMonths, 12) + 1
        val clampedDay = dayOfMonth.coerceAtMost(daysInMonth(targetYear, targetMonth))
        return DoinDate(targetYear, targetMonth, clampedDay)
    }

    fun monthGridDates(): List<DoinDate> {
        val first = monthStart()
        val last = monthEnd()
        val gridStart = first.weekStartMonday()
        val gridEnd = last.plusDays(7 - last.dayOfWeekIso())
        val totalDays = (gridEnd.toEpochDay() - gridStart.toEpochDay()).toInt() + 1
        return List(totalDays) { offset -> gridStart.plusDays(offset) }
    }

    companion object {
        fun isLeapYear(year: Int): Boolean =
            (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

        fun daysInMonth(year: Int, month: Int): Int = when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> throw IllegalArgumentException("Invalid month: $month")
        }

        fun fromEpochDay(epochDay: Long): DoinDate {
            val z = epochDay + 719468L
            val era = (if (z >= 0L) z else z - 146096L) / 146097L
            val doe = z - era * 146097L
            val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
            var y = yoe + era * 400L
            val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
            val mp = (5L * doy + 2L) / 153L
            val d = doy - (153L * mp + 2L) / 5L + 1L
            val m = mp + (if (mp < 10L) 3L else -9L)
            if (m <= 2L) y += 1L
            return DoinDate(y.toInt(), m.toInt(), d.toInt())
        }

        fun fromIsoString(iso: String): DoinDate? {
            val parts = iso.trim().split("-")
            if (parts.size != 3) return null
            val y = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            val d = parts[2].toIntOrNull() ?: return null
            return runCatching { DoinDate(y, m, d) }.getOrNull()
        }

        fun today(): DoinDate {
            val cal = Calendar.getInstance()
            return DoinDate(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH) + 1,
                dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
            )
        }
    }
}

enum class DoinTab(val label: String) {
    HOME("Home"),
    PLANNER("Planner"),
    FOCUS("Focus"),
    INSIGHTS("Insights"),
    PROFILE("Profile")
}

enum class PlannerViewMode(val label: String) {
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month")
}

enum class FocusMode(val label: String, val isBreak: Boolean, val defaultMinutes: Int) {
    POMODORO("Pomodoro", isBreak = false, defaultMinutes = 25),
    STOPWATCH("Stopwatch", isBreak = false, defaultMinutes = 0),
    CUSTOM("Custom", isBreak = false, defaultMinutes = 45),
    SHORT_BREAK("Short Break", isBreak = true, defaultMinutes = 5)
}

enum class FocusTimerStatus {
    IDLE,
    RUNNING,
    PAUSED
}

enum class InsightsPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

enum class TaskPriority(val label: String, val shortLabel: String, val sortRank: Int) {
    HIGH("High Priority", "High", 0),
    MEDIUM("Medium Priority", "Med", 1),
    LOW("Low Priority", "Low", 2),
    NONE("No Priority", "None", 3)
}

enum class TaskSortMode(val label: String) {
    CHRONOLOGICAL("Time"),
    PRIORITY("Priority")
}

enum class RecurrenceFrequency(val label: String) {
    NONE("Does not repeat"),
    DAILY("Every day"),
    WEEKLY("Every week"),
    MONTHLY("Every month"),
    WEEKDAYS("Weekdays"),
    WEEKENDS("Weekends"),
    CUSTOM("Custom")
}

enum class RecurrenceEndType(val label: String) {
    NEVER("Never"),
    ON_DATE("On date"),
    AFTER_COUNT("After count")
}

enum class RecurrenceEditScope {
    THIS_OCCURRENCE,
    THIS_AND_FUTURE,
    ENTIRE_SERIES
}

data class RecurrenceRule(
    val frequency: RecurrenceFrequency = RecurrenceFrequency.NONE,
    val interval: Int = 1,
    val daysOfWeek: Set<Int> = emptySet(),
    val endType: RecurrenceEndType = RecurrenceEndType.NEVER,
    val endDateIso: String? = null,
    val endCount: Int? = null
) {
    val isRepeating: Boolean
        get() = frequency != RecurrenceFrequency.NONE

    fun summaryLabel(anchorDate: DoinDate? = null): String {
        if (!isRepeating) return RecurrenceFrequency.NONE.label
        val base = when (frequency) {
            RecurrenceFrequency.NONE -> "Does not repeat"
            RecurrenceFrequency.DAILY -> "Every day"
            RecurrenceFrequency.WEEKLY -> if (anchorDate != null) {
                "Every week on ${anchorDate.fullDayName().take(3)}"
            } else {
                "Every week"
            }
            RecurrenceFrequency.MONTHLY -> if (anchorDate != null) {
                "Monthly on day ${anchorDate.dayOfMonth}"
            } else {
                "Every month"
            }
            RecurrenceFrequency.WEEKDAYS -> "Weekdays (Mon–Fri)"
            RecurrenceFrequency.WEEKENDS -> "Weekends (Sat–Sun)"
            RecurrenceFrequency.CUSTOM -> {
                val safeInterval = interval.coerceAtLeast(1)
                val dayNames = daysOfWeek.sorted().map { iso ->
                    when (iso) {
                        1 -> "Mon"
                        2 -> "Tue"
                        3 -> "Wed"
                        4 -> "Thu"
                        5 -> "Fri"
                        6 -> "Sat"
                        else -> "Sun"
                    }
                }
                val prefix = if (safeInterval == 1) "Every week" else "Every $safeInterval weeks"
                if (dayNames.isEmpty()) "Every $safeInterval day${if (safeInterval == 1) "" else "s"}"
                else "$prefix · ${dayNames.joinToString(", ")}"
            }
        }
        val endSuffix = when (endType) {
            RecurrenceEndType.NEVER -> ""
            RecurrenceEndType.ON_DATE -> endDateIso?.let { " · until $it" } ?: ""
            RecurrenceEndType.AFTER_COUNT -> endCount?.let { " · $it times" } ?: ""
        }
        return base + endSuffix
    }
}

data class TaskCategory(
    val id: String,
    val name: String,
    val colorHex: Long
) {
    companion object {
        val DEFAULT_CATEGORIES: List<TaskCategory> = listOf(
            TaskCategory(id = "study", name = "Study", colorHex = 0xFFB5A2FF),
            TaskCategory(id = "health", name = "Health", colorHex = 0xFF83E8BC),
            TaskCategory(id = "work", name = "Work", colorHex = 0xFF83C9FF),
            TaskCategory(id = "coding", name = "Coding", colorHex = 0xFFFFAC69),
            TaskCategory(id = "growth", name = "Personal Growth", colorHex = 0xFFC7F431)
        )
    }
}

data class SubtaskItem(
    val id: String,
    val title: String,
    val isCompleted: Boolean = false
)

data class TaskBlock(
    val id: String,
    val title: String,
    val dateIso: String,
    val startMinute: Int,
    val endMinute: Int,
    val categoryId: String,
    val isCompleted: Boolean = false,
    val isRecurring: Boolean = false,
    val isCalendarImported: Boolean = false,
    val notes: String = "",
    val priority: TaskPriority = TaskPriority.NONE,
    val seriesId: String? = null,
    val occurrenceDateIso: String? = null,
    val recurrence: RecurrenceRule = RecurrenceRule(),
    val skippedDates: Set<String> = emptySet(),
    val completedDates: Set<String> = emptySet(),
    val subtasks: List<SubtaskItem> = emptyList(),
    val subtaskCompletedByDate: Map<String, Set<String>> = emptyMap()
) {
    val durationMinutes: Int
        get() = (endMinute - startMinute).coerceAtLeast(0)

    val isRecurringInstance: Boolean
        get() = recurrence.isRepeating || seriesId != null

    val effectiveOccurrenceDateIso: String
        get() = occurrenceDateIso ?: dateIso

    val hasSubtasks: Boolean
        get() = subtasks.isNotEmpty()

    val completedSubtasksCount: Int
        get() = subtasks.count { it.isCompleted }

    val subtaskProgressPercent: Int
        get() = if (subtasks.isEmpty()) {
            0
        } else {
            ((completedSubtasksCount.toDouble() / subtasks.size.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        }

    val hasIncompleteSubtasks: Boolean
        get() = subtasks.any { !it.isCompleted }
}

data class FocusSessionRecord(
    val id: String,
    val taskId: String?,
    val categoryId: String,
    val dateIso: String,
    val startWallMs: Long,
    val endWallMs: Long,
    val durationMs: Long,
    val mode: FocusMode
) {
    val isCountedWork: Boolean
        get() = !mode.isBreak && durationMs > 0L
}

data class ActiveTimerState(
    val status: FocusTimerStatus = FocusTimerStatus.IDLE,
    val mode: FocusMode = FocusMode.POMODORO,
    val taskId: String? = null,
    val customMinutes: Int = 45,
    val customSeconds: Int = 0,
    val accumulatedActiveMs: Long = 0L,
    val activeRunStartWallMs: Long? = null,
    val sessionStartedWallMs: Long? = null,
    val sessionNumber: Int = 1,
    val totalSessionsInCycle: Int = 4
) {
    val customTotalSeconds: Long
        get() = (customMinutes.coerceIn(0, 5999) * 60L) + customSeconds.coerceIn(0, 59)

    val customHoursPart: Int
        get() = (customTotalSeconds / 3600L).toInt().coerceIn(0, 99)

    val customMinutesPart: Int
        get() = ((customTotalSeconds % 3600L) / 60L).toInt().coerceIn(0, 59)

    val customSecondsPart: Int
        get() = (customTotalSeconds % 60L).toInt().coerceIn(0, 59)

    val canStart: Boolean
        get() = mode != FocusMode.CUSTOM || customTotalSeconds > 0L

    val targetDurationMs: Long
        get() = when (mode) {
            FocusMode.POMODORO -> FocusMode.POMODORO.defaultMinutes * 60_000L
            FocusMode.SHORT_BREAK -> FocusMode.SHORT_BREAK.defaultMinutes * 60_000L
            FocusMode.CUSTOM -> customTotalSeconds * 1000L
            FocusMode.STOPWATCH -> 0L
        }

    val hasUnfinishedProgress: Boolean
        get() = status != FocusTimerStatus.IDLE || accumulatedActiveMs > 0L
}

data class TemplateBlockSpec(
    val title: String,
    val startMinute: Int,
    val endMinute: Int,
    val categoryId: String,
    val isRecurring: Boolean = true,
    val subtasks: List<SubtaskItem> = emptyList(),
    val priority: TaskPriority = TaskPriority.NONE
)

data class RoutineTemplate(
    val id: String,
    val name: String,
    val blocks: List<TemplateBlockSpec>
) {
    companion object {
        val DEFAULT_TEMPLATES: List<RoutineTemplate> = listOf(
            RoutineTemplate(
                id = "weekday_routine",
                name = "Weekday Focus Routine",
                blocks = listOf(
                    TemplateBlockSpec("Morning Workout", 7 * 60, 7 * 60 + 45, "health", true),
                    TemplateBlockSpec("Core Study Block", 8 * 60, 9 * 60 + 30, "study", true),
                    TemplateBlockSpec("Deep Work Session", 10 * 60, 12 * 60, "work", true),
                    TemplateBlockSpec("Practice & Coding", 17 * 60, 18 * 60 + 15, "coding", true)
                )
            ),
            RoutineTemplate(
                id = "light_weekend",
                name = "Light Reset Routine",
                blocks = listOf(
                    TemplateBlockSpec("Morning Walk", 8 * 60, 8 * 60 + 45, "health", true),
                    TemplateBlockSpec("Weekly Review", 10 * 60, 11 * 60, "growth", true),
                    TemplateBlockSpec("Reading & Notes", 17 * 60, 17 * 60 + 45, "growth", true)
                )
            )
        )
    }
}

data class UserProfile(
    val displayName: String = "",
    val subtitle: String = "Local workspace",
    val focusGoalMinutes: Int = 240,
    val wakeUpMinute: Int = 6 * 60 + 30,
    val sleepMinute: Int = 23 * 60,
    val selectedGoals: Set<String> = setOf("Study"),
    val isSignedIn: Boolean = false
) {
    val firstNameOrNull: String?
        get() = displayName.trim().split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotEmpty() }

    val initials: String
        get() {
            val words = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                words.isEmpty() -> "DU"
                words.size == 1 -> words[0].take(2).uppercase()
                else -> "${words.first().first()}${words.last().first()}".uppercase()
            }
        }

    companion object {
        val AVAILABLE_GOAL_TAGS: List<String> = listOf("Study", "Coding", "Fitness", "Reading")
    }
}

data class UserPreferences(
    val darkMode: Boolean = true,
    val notificationsEnabled: Boolean = false
)

data class NotificationItem(
    val id: String,
    val title: String,
    val body: String,
    val isRead: Boolean = false
)

data class DoinPersistentState(
    val tasks: List<TaskBlock> = emptyList(),
    val sessions: List<FocusSessionRecord> = emptyList(),
    val categories: List<TaskCategory> = TaskCategory.DEFAULT_CATEGORIES,
    val templates: List<RoutineTemplate> = RoutineTemplate.DEFAULT_TEMPLATES,
    val profile: UserProfile = UserProfile(),
    val preferences: UserPreferences = UserPreferences(),
    val activeTimer: ActiveTimerState = ActiveTimerState(),
    val appliedDayRoutines: Map<String, String> = emptyMap(),
    val readNotificationIds: Set<String> = emptySet()
)
