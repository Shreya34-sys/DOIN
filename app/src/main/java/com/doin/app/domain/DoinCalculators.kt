package com.doin.app.domain

import com.doin.app.model.ActiveTimerState
import com.doin.app.model.DoinDate
import com.doin.app.model.FocusMode
import com.doin.app.data.DEVICE_PREFIX
import com.doin.app.data.deviceOnly
import com.doin.app.model.FocusSessionRecord
import com.doin.app.model.FocusTimerStatus
import com.doin.app.model.InsightsPeriod
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class DayConflictReport(
    val conflictPairCount: Int,
    val overlapMinutesByBlockId: Map<String, Int>,
    val conflictingBlockIds: Set<String>
)

data class FreeTimeSlot(
    val startMinute: Int,
    val endMinute: Int
) {
    val durationMinutes: Int get() = (endMinute - startMinute).coerceAtLeast(0)
}

data class DailyProgressSummary(
    val totalCount: Int,
    val completedCount: Int,
    val remainingCount: Int,
    val completionPercent: Int,
    val trackedMinutes: Int,
    val statusLabel: String
)

data class PeriodBarPoint(
    val label: String,
    val fullLabel: String,
    val minutes: Int,
    val isHighlighted: Boolean,
    val isPrimaryAccent: Boolean
)

data class CategoryBreakdownSlice(
    val category: TaskCategory,
    val minutes: Int,
    val percentage: Int
)

data class ConsistencyCell(
    val date: DoinDate,
    val activeMinutes: Int,
    val completedTasks: Int,
    val intensity: Float,
    val isAlternateHighlight: Boolean
)

data class InsightsReport(
    val period: InsightsPeriod,
    val hasEnoughData: Boolean,
    val productivityScore: Int?,
    val comparisonLabel: String,
    val tasksDonePercent: Int,
    val completedTasksCount: Int,
    val totalTasksCount: Int,
    val focusMinutes: Int,
    val streakDays: Int,
    val bestStreakDays: Int,
    val plannedMinutes: Int,
    val actualMinutes: Int,
    val alignmentPercent: Int,
    val untrackedWithinWindowMinutes: Int?,
    val periodSummaryNote: String,
    val peakWindowLabel: String?,
    val periodBars: List<PeriodBarPoint>,
    val categorySlices: List<CategoryBreakdownSlice>,
    val consistencyCells: List<ConsistencyCell>
)

object DoinCalculators {

    fun computeOverlapMinutes(
        aStartMinute: Int,
        aEndMinute: Int,
        bStartMinute: Int,
        bEndMinute: Int
    ): Int {
        val overlapStart = max(aStartMinute, bStartMinute)
        val overlapEnd = min(aEndMinute, bEndMinute)
        return max(0, overlapEnd - overlapStart)
    }

    fun analyzeDayConflicts(blocks: List<TaskBlock>): DayConflictReport {
        if (blocks.size < 2) {
            return DayConflictReport(
                conflictPairCount = 0,
                overlapMinutesByBlockId = emptyMap(),
                conflictingBlockIds = emptySet()
            )
        }
        val sorted = blocks.sortedWith(compareBy<TaskBlock> { it.startMinute }.thenBy { it.endMinute })
        var conflictPairs = 0
        val overlapById = mutableMapOf<String, Int>()
        val conflictingIds = mutableSetOf<String>()

        for (i in sorted.indices) {
            val a = sorted[i]
            for (j in i + 1 until sorted.size) {
                val b = sorted[j]
                if (b.startMinute >= a.endMinute) break
                val overlap = computeOverlapMinutes(a.startMinute, a.endMinute, b.startMinute, b.endMinute)
                if (overlap > 0) {
                    conflictPairs++
                    conflictingIds.add(a.id)
                    conflictingIds.add(b.id)
                    overlapById[a.id] = max(overlapById[a.id] ?: 0, overlap)
                    overlapById[b.id] = max(overlapById[b.id] ?: 0, overlap)
                }
            }
        }

        return DayConflictReport(
            conflictPairCount = conflictPairs,
            overlapMinutesByBlockId = overlapById,
            conflictingBlockIds = conflictingIds
        )
    }

    fun computeFreeGaps(
        blocks: List<TaskBlock>,
        minGapMinutes: Int = 15,
        busyIntervals: List<Pair<Int, Int>> = emptyList()
    ): List<FreeTimeSlot> {
        if (blocks.size + busyIntervals.size < 2) return emptyList()
        val sorted = (blocks.map { it.startMinute to it.endMinute } + busyIntervals).sortedBy { it.first }
        val merged = mutableListOf<Pair<Int, Int>>()
        for ((start, end) in sorted) {
            if (merged.isEmpty()) {
                merged.add(start to end)
            } else {
                val last = merged.last()
                if (start <= last.second) {
                    merged[merged.lastIndex] = last.first to max(last.second, end)
                } else {
                    merged.add(start to end)
                }
            }
        }
        val gaps = mutableListOf<FreeTimeSlot>()
        for (i in 0 until merged.lastIndex) {
            val gapStart = merged[i].second
            val gapEnd = merged[i + 1].first
            if (gapEnd - gapStart >= minGapMinutes) {
                gaps.add(FreeTimeSlot(gapStart, gapEnd))
            }
        }
        return gaps
    }

    fun computeDailyProgress(
        date: DoinDate,
        today: DoinDate,
        blocksForDate: List<TaskBlock>,
        sessionsForDate: List<FocusSessionRecord>
    ): DailyProgressSummary {
        val total = blocksForDate.size
        val completed = blocksForDate.count { it.isCompleted }
        val remaining = (total - completed).coerceAtLeast(0)
        val completionPercent = if (total == 0) {
            0
        } else {
            ((completed.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        }
        val trackedMs = sessionsForDate.filter { it.isCountedWork }.sumOf { it.durationMs }
        val trackedMinutes = (trackedMs / 60_000L).toInt()

        val statusLabel = when {
            total == 0 && trackedMinutes == 0 -> "No tasks yet"
            total == 0 && trackedMinutes > 0 -> "Focusing"
            date > today && completed == 0 -> "Scheduled"
            completed == total -> "All done"
            completionPercent >= 60 -> "On track"
            completed > 0 || trackedMinutes > 0 -> "In progress"
            else -> "Ready"
        }

        return DailyProgressSummary(
            totalCount = total,
            completedCount = completed,
            remainingCount = remaining,
            completionPercent = completionPercent,
            trackedMinutes = trackedMinutes,
            statusLabel = statusLabel
        )
    }

    fun computeInsightsReport(
        period: InsightsPeriod,
        anchorDate: DoinDate,
        today: DoinDate,
        nowMinuteOfDay: Int,
        wakeUpMinute: Int,
        tasks: List<TaskBlock>,
        sessions: List<FocusSessionRecord>,
        categories: List<TaskCategory>,
        dailyGoalMinutes: Int
    ): InsightsReport {
        val rangeDates = when (period) {
            InsightsPeriod.DAILY -> listOf(anchorDate)
            InsightsPeriod.WEEKLY -> anchorDate.weekDates()
            InsightsPeriod.MONTHLY -> {
                val start = anchorDate.monthStart()
                val days = DoinDate.daysInMonth(anchorDate.year, anchorDate.month)
                List(days) { start.plusDays(it) }
            }
        }
        val rangeIsoSet = rangeDates.map { it.toIsoString() }.toSet()

        val prevDates = when (period) {
            InsightsPeriod.DAILY -> listOf(anchorDate.minusDays(1))
            InsightsPeriod.WEEKLY -> anchorDate.minusDays(7).weekDates()
            InsightsPeriod.MONTHLY -> {
                val prevAnchor = anchorDate.plusMonths(-1)
                val start = prevAnchor.monthStart()
                val days = DoinDate.daysInMonth(prevAnchor.year, prevAnchor.month)
                List(days) { start.plusDays(it) }
            }
        }
        val prevIsoSet = prevDates.map { it.toIsoString() }.toSet()

        val allNeededDates = rangeDates + prevDates + listOf(today.minusDays(29), today)
        val minNeeded = allNeededDates.min()
        val maxNeeded = allNeededDates.max()
        val expandedTasks = RecurrenceEngine.expandForRange(tasks, minNeeded, maxNeeded)

        val periodTasks = expandedTasks.filter { it.dateIso in rangeIsoSet }
        val periodWorkSessions = sessions.filter { it.dateIso in rangeIsoSet && it.isCountedWork }

        val prevTasks = expandedTasks.filter { it.dateIso in prevIsoSet }
        val prevWorkSessions = sessions.filter { it.dateIso in prevIsoSet && it.isCountedWork }

        val totalTasks = periodTasks.size
        val completedTasks = periodTasks.count { it.isCompleted }
        val tasksDonePercent = if (totalTasks == 0) 0 else {
            ((completedTasks.toDouble() / totalTasks) * 100.0).roundToInt().coerceIn(0, 100)
        }

        val focusMinutes = (periodWorkSessions.sumOf { it.durationMs } / 60_000L).toInt()
        val plannedMinutes = periodTasks.sumOf { it.durationMinutes }

        // Actual accomplished combines recorded focus sessions plus completed tasks without focus sessions,
        // avoiding double-counting when a task has recorded focus sessions.
        val sessionMinutesByTaskId = periodWorkSessions
            .filter { it.taskId != null }
            .groupBy { it.taskId!! }
            .mapValues { (_, list) -> (list.sumOf { it.durationMs } / 60_000L).toInt() }

        val unlinkedSessionMinutes = (periodWorkSessions
            .filter { it.taskId == null }
            .sumOf { it.durationMs } / 60_000L).toInt()

        val taskCreditedMinutes = periodTasks.sumOf { task ->
            val focused = sessionMinutesByTaskId[task.id] ?: 0
            when {
                focused > 0 -> focused
                task.isCompleted -> task.durationMinutes
                else -> 0
            }
        }
        val orphanTaskSessionMinutes = sessionMinutesByTaskId
            .filterKeys { taskId -> periodTasks.none { it.id == taskId } }
            .values
            .sum()

        val actualMinutes = taskCreditedMinutes + unlinkedSessionMinutes + orphanTaskSessionMinutes

        val alignmentPercent = when {
            plannedMinutes == 0 && actualMinutes == 0 -> 0
            plannedMinutes == 0 -> 0
            else -> ((min(actualMinutes, plannedMinutes).toDouble() / plannedMinutes) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        }

        val activeDayGoal = dailyGoalMinutes.coerceAtLeast(30) * rangeDates.count { it <= today }.coerceAtLeast(1)
        val hasEnoughData = totalTasks > 0 || focusMinutes > 0
        val currentScore = if (!hasEnoughData) {
            null
        } else {
            val taskComponent = if (totalTasks > 0) tasksDonePercent else 0
            val focusComponent = ((focusMinutes.toDouble() / activeDayGoal.toDouble()) * 100.0)
                .coerceIn(0.0, 100.0)
                .roundToInt()
            when {
                totalTasks > 0 && focusMinutes > 0 -> ((taskComponent * 0.5) + (focusComponent * 0.5)).roundToInt()
                totalTasks > 0 -> taskComponent
                else -> focusComponent
            }.coerceIn(0, 100)
        }

        val prevHasData = prevTasks.isNotEmpty() || prevWorkSessions.isNotEmpty()
        val prevScore = if (!prevHasData) {
            null
        } else {
            val prevTotal = prevTasks.size
            val prevCompleted = prevTasks.count { it.isCompleted }
            val prevTaskPct = if (prevTotal == 0) 0 else ((prevCompleted.toDouble() / prevTotal) * 100.0).roundToInt()
            val prevFocusMin = (prevWorkSessions.sumOf { it.durationMs } / 60_000L).toInt()
            val prevGoal = dailyGoalMinutes.coerceAtLeast(30) * prevDates.size.coerceAtLeast(1)
            val prevFocusPct = ((prevFocusMin.toDouble() / prevGoal) * 100.0).coerceIn(0.0, 100.0).roundToInt()
            when {
                prevTotal > 0 && prevFocusMin > 0 -> ((prevTaskPct * 0.5) + (prevFocusPct * 0.5)).roundToInt()
                prevTotal > 0 -> prevTaskPct
                else -> prevFocusPct
            }.coerceIn(0, 100)
        }

        val periodUnitLabel = when (period) {
            InsightsPeriod.DAILY -> "yesterday"
            InsightsPeriod.WEEKLY -> "last wk"
            InsightsPeriod.MONTHLY -> "last mo"
        }
        val comparisonLabel = when {
            currentScore == null -> "No data yet"
            prevScore == null -> "Baseline period"
            else -> {
                val delta = currentScore - prevScore
                val sign = if (delta >= 0) "+" else ""
                "$sign$delta% vs $periodUnitLabel"
            }
        }

        // Compute streaks across all dates up to today
        val activeDateSet = mutableSetOf<String>()
        expandedTasks.filter { it.isCompleted }.forEach { activeDateSet.add(it.dateIso) }
        sessions.filter { it.isCountedWork && it.durationMs >= 60_000L }.forEach { activeDateSet.add(it.dateIso) }

        var currentStreak = 0
        var cursor = today
        while (cursor.toIsoString() in activeDateSet) {
            currentStreak++
            cursor = cursor.minusDays(1)
        }
        if (currentStreak == 0 && today.minusDays(1).toIsoString() in activeDateSet) {
            cursor = today.minusDays(1)
            while (cursor.toIsoString() in activeDateSet) {
                currentStreak++
                cursor = cursor.minusDays(1)
            }
        }

        val sortedActiveDates = activeDateSet.mapNotNull { DoinDate.fromIsoString(it) }.sorted()
        var bestStreak = 0
        var runStreak = 0
        var prevDate: DoinDate? = null
        for (d in sortedActiveDates) {
            if (prevDate != null && d.toEpochDay() - prevDate.toEpochDay() == 1L) {
                runStreak++
            } else {
                runStreak = 1
            }
            if (runStreak > bestStreak) bestStreak = runStreak
            prevDate = d
        }

        // Untracked time only for defined observation window (planned blocks that have already elapsed)
        val elapsedPlannedMinutes = periodTasks.sumOf { task ->
            val taskDate = DoinDate.fromIsoString(task.dateIso)
            when {
                taskDate == null -> 0
                taskDate < today -> task.durationMinutes
                taskDate == today -> {
                    val effectiveEnd = min(task.endMinute, nowMinuteOfDay)
                    max(0, effectiveEnd - task.startMinute)
                }
                else -> 0
            }
        }
        val untrackedWithinWindow = if (elapsedPlannedMinutes > 0) {
            max(0, elapsedPlannedMinutes - actualMinutes)
        } else {
            null
        }

        val periodSummaryNote = when {
            plannedMinutes == 0 && actualMinutes == 0 ->
                "No scheduled blocks or tracked focus logged in this period."
            anchorDate > today ->
                "Future schedule — tracked hours will appear once sessions begin."
            plannedMinutes > 0 && actualMinutes == 0 ->
                "Scheduled blocks have no tracked focus or completed tasks yet."
            untrackedWithinWindow != null && untrackedWithinWindow > 0 ->
                "Elapsed scheduled gap without logs: ${formatDurationCompact(untrackedWithinWindow)}."
            else ->
                "All elapsed scheduled work has been logged."
        }

        val peakWindowLabel = computePeakWindowLabel(periodTasks, periodWorkSessions)

        val periodBars = buildPeriodBars(
            period = period,
            rangeDates = rangeDates,
            today = today,
            tasks = periodTasks,
            sessions = periodWorkSessions
        )

        val categorySlices = buildCategorySlices(
            tasks = periodTasks,
            sessions = periodWorkSessions,
            categories = categories
        )

        val consistencyCells = buildConsistencyCells(
            today = today,
            tasks = expandedTasks,
            sessions = sessions,
            dailyGoalMinutes = dailyGoalMinutes
        )

        return InsightsReport(
            period = period,
            hasEnoughData = hasEnoughData,
            productivityScore = currentScore,
            comparisonLabel = comparisonLabel,
            tasksDonePercent = tasksDonePercent,
            completedTasksCount = completedTasks,
            totalTasksCount = totalTasks,
            focusMinutes = focusMinutes,
            streakDays = currentStreak,
            bestStreakDays = bestStreak,
            plannedMinutes = plannedMinutes,
            actualMinutes = actualMinutes,
            alignmentPercent = alignmentPercent,
            untrackedWithinWindowMinutes = untrackedWithinWindow,
            periodSummaryNote = periodSummaryNote,
            peakWindowLabel = peakWindowLabel,
            periodBars = periodBars,
            categorySlices = categorySlices,
            consistencyCells = consistencyCells
        )
    }

    private fun computePeakWindowLabel(
        tasks: List<TaskBlock>,
        sessions: List<FocusSessionRecord>
    ): String? {
        if (tasks.none { it.isCompleted } && sessions.isEmpty()) return null
        val buckets = IntArray(4) // 0: 06-10, 1: 10-14, 2: 14-18, 3: 18-22
        for (task in tasks.filter { it.isCompleted }) {
            val mid = (task.startMinute + task.endMinute) / 2
            val idx = when {
                mid < 10 * 60 -> 0
                mid < 14 * 60 -> 1
                mid < 18 * 60 -> 2
                else -> 3
            }
            buckets[idx] += task.durationMinutes
        }
        val maxVal = buckets.maxOrNull() ?: 0
        if (maxVal <= 0) return null
        return when (buckets.indexOfFirst { it == maxVal }) {
            0 -> "06:00 – 10:00"
            1 -> "10:00 – 14:00"
            2 -> "14:00 – 18:00"
            else -> "18:00 – 22:00"
        }
    }

    private fun buildPeriodBars(
        period: InsightsPeriod,
        rangeDates: List<DoinDate>,
        today: DoinDate,
        tasks: List<TaskBlock>,
        sessions: List<FocusSessionRecord>
    ): List<PeriodBarPoint> {
        return when (period) {
            InsightsPeriod.WEEKLY -> {
                val points = rangeDates.map { date ->
                    val iso = date.toIsoString()
                    val mins = dayTrackedMinutes(iso, tasks, sessions)
                    Triple(date, date.dayOfWeekLetter(), mins)
                }
                val maxMins = points.maxOfOrNull { it.third } ?: 0
                points.map { (date, letter, mins) ->
                    val isToday = date == today
                    val isPeak = maxMins > 0 && mins == maxMins
                    PeriodBarPoint(
                        label = letter,
                        fullLabel = "${date.fullDayName()} ${date.dayOfMonth}",
                        minutes = mins,
                        isHighlighted = mins > 0,
                        isPrimaryAccent = isToday || isPeak
                    )
                }
            }

            InsightsPeriod.DAILY -> {
                val iso = rangeDates.first().toIsoString()
                val dayTasks = tasks.filter { it.dateIso == iso && it.isCompleted }
                val daySessions = sessions.filter { it.dateIso == iso }
                val buckets = listOf(
                    "AM" to "Morning (00–12)",
                    "PM" to "Afternoon (12–17)",
                    "EVE" to "Evening (17–21)",
                    "LATE" to "Night (21–24)"
                )
                val minutesByBucket = IntArray(4)
                for (task in dayTasks) {
                    val idx = when {
                        task.startMinute < 12 * 60 -> 0
                        task.startMinute < 17 * 60 -> 1
                        task.startMinute < 21 * 60 -> 2
                        else -> 3
                    }
                    minutesByBucket[idx] += task.durationMinutes
                }
                if (minutesByBucket.sum() == 0 && daySessions.isNotEmpty()) {
                    minutesByBucket[0] = (daySessions.sumOf { it.durationMs } / 60_000L).toInt()
                }
                val maxMins = minutesByBucket.maxOrNull() ?: 0
                buckets.mapIndexed { idx, (shortLabel, full) ->
                    val mins = minutesByBucket[idx]
                    PeriodBarPoint(
                        label = shortLabel,
                        fullLabel = full,
                        minutes = mins,
                        isHighlighted = mins > 0,
                        isPrimaryAccent = maxMins > 0 && mins == maxMins
                    )
                }
            }

            InsightsPeriod.MONTHLY -> {
                val weeks = rangeDates.chunked(7)
                val minsPerWeek = weeks.map { chunk ->
                    chunk.sumOf { d -> dayTrackedMinutes(d.toIsoString(), tasks, sessions) }
                }
                val maxMins = minsPerWeek.maxOrNull() ?: 0
                weeks.mapIndexed { idx, chunk ->
                    val mins = minsPerWeek[idx]
                    PeriodBarPoint(
                        label = "W${idx + 1}",
                        fullLabel = "Week ${idx + 1} (${chunk.first().dayOfMonth}–${chunk.last().dayOfMonth})",
                        minutes = mins,
                        isHighlighted = mins > 0,
                        isPrimaryAccent = maxMins > 0 && mins == maxMins
                    )
                }
            }
        }
    }

    private fun dayTrackedMinutes(
        dateIso: String,
        tasks: List<TaskBlock>,
        sessions: List<FocusSessionRecord>
    ): Int {
        val daySessions = sessions.filter { it.dateIso == dateIso && it.isCountedWork }
        val sessionByTask = daySessions
            .filter { it.taskId != null }
            .groupBy { it.taskId!! }
            .mapValues { (_, list) -> (list.sumOf { it.durationMs } / 60_000L).toInt() }
        val unlinked = (daySessions.filter { it.taskId == null }.sumOf { it.durationMs } / 60_000L).toInt()
        val dayTasks = tasks.filter { it.dateIso == dateIso }
        val taskCredited = dayTasks.sumOf { task ->
            val focused = sessionByTask[task.id] ?: 0
            when {
                focused > 0 -> focused
                task.isCompleted -> task.durationMinutes
                else -> 0
            }
        }
        val orphan = sessionByTask.filterKeys { tid -> dayTasks.none { it.id == tid } }.values.sum()
        return taskCredited + unlinked + orphan
    }

    private fun buildCategorySlices(
        tasks: List<TaskBlock>,
        sessions: List<FocusSessionRecord>,
        categories: List<TaskCategory>
    ): List<CategoryBreakdownSlice> {
        val minutesByCategory = mutableMapOf<String, Int>()
        val sessionByTask = sessions
            .filter { it.isCountedWork && it.taskId != null }
            .groupBy { it.taskId!! }
            .mapValues { (_, list) -> (list.sumOf { it.durationMs } / 60_000L).toInt() }

        for (task in tasks) {
            val focused = sessionByTask[task.id] ?: 0
            val mins = when {
                focused > 0 -> focused
                task.isCompleted -> task.durationMinutes
                else -> 0
            }
            if (mins > 0) {
                minutesByCategory[task.categoryId] = (minutesByCategory[task.categoryId] ?: 0) + mins
            }
        }
        for (session in sessions.filter { it.isCountedWork && (it.taskId == null || tasks.none { t -> t.id == it.taskId }) }) {
            val mins = (session.durationMs / 60_000L).toInt()
            if (mins > 0) {
                minutesByCategory[session.categoryId] = (minutesByCategory[session.categoryId] ?: 0) + mins
            }
        }

        val total = minutesByCategory.values.sum()
        if (total == 0) return emptyList()

        return categories.mapNotNull { cat ->
            val mins = minutesByCategory[cat.id] ?: 0
            if (mins <= 0) null else {
                val pct = ((mins.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(1, 100)
                CategoryBreakdownSlice(cat, mins, pct)
            }
        }.sortedByDescending { it.minutes }
    }

    private fun buildConsistencyCells(
        today: DoinDate,
        tasks: List<TaskBlock>,
        sessions: List<FocusSessionRecord>,
        dailyGoalMinutes: Int
    ): List<ConsistencyCell> {
        val goal = dailyGoalMinutes.coerceAtLeast(30).toFloat()
        val start = today.minusDays(29)
        return List(30) { index ->
            val date = start.plusDays(index)
            val iso = date.toIsoString()
            val mins = dayTrackedMinutes(iso, tasks, sessions)
            val completed = tasks.count { it.dateIso == iso && it.isCompleted }
            val intensity = when {
                mins > 0 -> (mins / goal).coerceIn(0.25f, 1.0f)
                completed > 0 -> 0.4f
                else -> 0f
            }
            val studyMins = tasks
                .filter { it.dateIso == iso && it.isCompleted && it.categoryId == "study" }
                .sumOf { it.durationMinutes }
            ConsistencyCell(
                date = date,
                activeMinutes = mins,
                completedTasks = completed,
                intensity = intensity,
                isAlternateHighlight = studyMins > 0 && studyMins >= mins / 2
            )
        }
    }

    fun formatDurationCompact(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceAtLeast(0)
        val hours = clamped / 60
        val mins = clamped % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h 00m"
            else -> "${mins}m"
        }
    }
}

object TimerEngine {

    fun elapsedActiveMs(timer: ActiveTimerState, nowWallMs: Long): Long {
        if (timer.status == FocusTimerStatus.IDLE) return 0L
        val runningSlice = if (timer.status == FocusTimerStatus.RUNNING && timer.activeRunStartWallMs != null) {
            max(0L, nowWallMs - timer.activeRunStartWallMs)
        } else {
            0L
        }
        return max(0L, timer.accumulatedActiveMs + runningSlice)
    }

    fun remainingMs(timer: ActiveTimerState, nowWallMs: Long): Long {
        if (timer.mode == FocusMode.STOPWATCH) return 0L
        val target = timer.targetDurationMs
        if (timer.status == FocusTimerStatus.IDLE) return target
        return max(0L, target - elapsedActiveMs(timer, nowWallMs))
    }

    fun displaySeconds(timer: ActiveTimerState, nowWallMs: Long): Long {
        return if (timer.mode == FocusMode.STOPWATCH) {
            elapsedActiveMs(timer, nowWallMs) / 1000L
        } else {
            val rem = remainingMs(timer, nowWallMs)
            // Ceiling to whole seconds when > 0 so 25:00 displays cleanly at start
            if (rem == 0L) 0L else (rem + 999L) / 1000L
        }
    }

    fun progressFraction(timer: ActiveTimerState, nowWallMs: Long): Float {
        if (timer.mode == FocusMode.STOPWATCH) {
            val secs = elapsedActiveMs(timer, nowWallMs) / 1000L
            return ((secs % 60L).toFloat() / 60f).coerceIn(0f, 1f)
        }
        val target = timer.targetDurationMs
        if (target <= 0L) return 0f
        if (timer.status == FocusTimerStatus.IDLE) return 0f
        val elapsed = elapsedActiveMs(timer, nowWallMs).coerceAtMost(target)
        return (elapsed.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    }

    fun shouldAutoFinish(timer: ActiveTimerState, nowWallMs: Long): Boolean {
        if (timer.status != FocusTimerStatus.RUNNING) return false
        if (timer.mode == FocusMode.STOPWATCH) return false
        return remainingMs(timer, nowWallMs) == 0L
    }

    fun startOrResume(
        timer: ActiveTimerState,
        nowWallMs: Long,
        taskId: String? = timer.taskId
    ): ActiveTimerState {
        return when (timer.status) {
            FocusTimerStatus.RUNNING -> timer
            FocusTimerStatus.PAUSED -> timer.copy(
                status = FocusTimerStatus.RUNNING,
                taskId = taskId,
                activeRunStartWallMs = nowWallMs
            )
            FocusTimerStatus.IDLE -> timer.copy(
                status = FocusTimerStatus.RUNNING,
                taskId = taskId,
                accumulatedActiveMs = 0L,
                activeRunStartWallMs = nowWallMs,
                sessionStartedWallMs = nowWallMs
            )
        }
    }

    fun pause(timer: ActiveTimerState, nowWallMs: Long): ActiveTimerState {
        if (timer.status != FocusTimerStatus.RUNNING) return timer
        val totalElapsed = elapsedActiveMs(timer, nowWallMs)
        return timer.copy(
            status = FocusTimerStatus.PAUSED,
            accumulatedActiveMs = totalElapsed,
            activeRunStartWallMs = null
        )
    }

    fun reset(timer: ActiveTimerState): ActiveTimerState {
        return timer.copy(
            status = FocusTimerStatus.IDLE,
            accumulatedActiveMs = 0L,
            activeRunStartWallMs = null,
            sessionStartedWallMs = null
        )
    }

    fun finish(
        timer: ActiveTimerState,
        nowWallMs: Long,
        tasks: List<TaskBlock>,
        newSessionId: String,
        dateIso: String
    ): Pair<ActiveTimerState, FocusSessionRecord?> {
        if (timer.status == FocusTimerStatus.IDLE && timer.accumulatedActiveMs <= 0L) {
            return timer to null
        }
        val rawElapsed = elapsedActiveMs(timer, nowWallMs)
        val cappedElapsed = if (timer.mode == FocusMode.STOPWATCH) {
            rawElapsed
        } else {
            min(rawElapsed, timer.targetDurationMs)
        }

        val linkedTask = timer.taskId?.let { id -> tasks.firstOrNull { it.id == id } }
        val record = if (!timer.mode.isBreak && cappedElapsed >= 1000L) {
            FocusSessionRecord(
                id = if (timer.taskId.deviceOnly()) DEVICE_PREFIX + newSessionId else newSessionId,
                taskId = linkedTask?.id,
                categoryId = linkedTask?.categoryId ?: "study",
                dateIso = dateIso,
                startWallMs = timer.sessionStartedWallMs ?: (nowWallMs - cappedElapsed),
                endWallMs = nowWallMs,
                durationMs = cappedElapsed,
                mode = timer.mode
            )
        } else {
            null
        }

        val nextSessionNumber = if (!timer.mode.isBreak && record != null) {
            if (timer.sessionNumber >= timer.totalSessionsInCycle) 1 else timer.sessionNumber + 1
        } else {
            timer.sessionNumber
        }

        val nextTimer = timer.copy(
            status = FocusTimerStatus.IDLE,
            accumulatedActiveMs = 0L,
            activeRunStartWallMs = null,
            sessionStartedWallMs = null,
            sessionNumber = nextSessionNumber
        )

        return nextTimer to record
    }
}
