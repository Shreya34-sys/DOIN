package com.doin.app.domain

import com.doin.app.data.DEVICE_PREFIX
import com.doin.app.data.deviceOnly
import com.doin.app.model.DoinDate
import com.doin.app.model.RecurrenceEndType
import com.doin.app.model.RecurrenceFrequency
import com.doin.app.model.RecurrenceRule
import com.doin.app.model.TaskBlock

object RecurrenceEngine {

    fun occurrenceId(seriesId: String, occurrenceDateIso: String): String {
        return if (seriesId.deviceOnly()) {
            "${DEVICE_PREFIX}${seriesId.removePrefix(DEVICE_PREFIX)}_occ_$occurrenceDateIso"
        } else {
            "${seriesId}_occ_$occurrenceDateIso"
        }
    }

    fun expandForDate(tasks: List<TaskBlock>, targetDate: DoinDate): List<TaskBlock> {
        return expandForRange(tasks, targetDate, targetDate)
    }

    fun expandForRange(
        tasks: List<TaskBlock>,
        rangeStart: DoinDate,
        rangeEnd: DoinDate
    ): List<TaskBlock> {
        if (rangeEnd < rangeStart || tasks.isEmpty()) return emptyList()

        val result = mutableListOf<TaskBlock>()
        val overridesBySeriesAndDate = mutableMapOf<Pair<String, String>, TaskBlock>()
        val masters = mutableListOf<TaskBlock>()

        for (task in tasks) {
            when {
                task.recurrence.isRepeating -> masters.add(task)
                task.seriesId != null -> {
                    val occDate = task.effectiveOccurrenceDateIso
                    overridesBySeriesAndDate[task.seriesId to occDate] = task
                    val actualDate = DoinDate.fromIsoString(task.dateIso)
                    if (actualDate != null && actualDate >= rangeStart && actualDate <= rangeEnd) {
                        result.add(task)
                    }
                }
                else -> {
                    val d = DoinDate.fromIsoString(task.dateIso)
                    if (d != null && d >= rangeStart && d <= rangeEnd) {
                        result.add(task)
                    }
                }
            }
        }

        for (master in masters) {
            val sId = master.seriesId ?: master.id
            val occurrences = generateOccurrenceDatesInRange(master, rangeStart, rangeEnd)
            for (occDate in occurrences) {
                val occIso = occDate.toIsoString()
                if (occIso in master.skippedDates) continue
                if (overridesBySeriesAndDate.containsKey(sId to occIso)) continue

                val isDone = occIso in master.completedDates ||
                    (master.isCompleted && occIso == master.dateIso)
                val occId = if (occIso == master.dateIso) master.id else occurrenceId(sId, occIso)
                val expandedSubtasks = if (master.subtasks.isEmpty()) {
                    emptyList()
                } else {
                    val doneSubIds = master.subtaskCompletedByDate[occIso]
                    master.subtasks.map { sub ->
                        val subDone = if (doneSubIds != null) {
                            sub.id in doneSubIds
                        } else {
                            occIso == master.dateIso && sub.isCompleted
                        }
                        sub.copy(isCompleted = subDone)
                    }
                }

                result.add(
                    master.copy(
                        id = occId,
                        dateIso = occIso,
                        isCompleted = isDone,
                        isRecurring = true,
                        seriesId = sId,
                        occurrenceDateIso = occIso,
                        subtasks = expandedSubtasks
                    )
                )
            }
        }

        return result.sortedWith(compareBy<TaskBlock> { it.dateIso }.thenBy { it.startMinute }.thenBy { it.endMinute })
    }

    fun generateOccurrenceDatesInRange(
        master: TaskBlock,
        rangeStart: DoinDate,
        rangeEnd: DoinDate
    ): List<DoinDate> {
        val anchor = DoinDate.fromIsoString(master.dateIso) ?: return emptyList()
        if (rangeEnd < anchor || rangeEnd < rangeStart) return emptyList()

        val rule = master.recurrence
        if (!rule.isRepeating) {
            return if (anchor >= rangeStart && anchor <= rangeEnd) listOf(anchor) else emptyList()
        }

        val effectiveEnd = when (rule.endType) {
            RecurrenceEndType.ON_DATE -> {
                val endDate = rule.endDateIso?.let { DoinDate.fromIsoString(it) } ?: rangeEnd
                if (endDate < rangeEnd) endDate else rangeEnd
            }
            else -> rangeEnd
        }
        if (effectiveEnd < anchor) return emptyList()

        val maxCount = if (rule.endType == RecurrenceEndType.AFTER_COUNT) {
            (rule.endCount ?: 1).coerceAtLeast(1)
        } else {
            Int.MAX_VALUE
        }

        val result = mutableListOf<DoinDate>()
        var generatedCount = 0

        if (rule.frequency == RecurrenceFrequency.MONTHLY) {
            val intervalMonths = rule.interval.coerceAtLeast(1)
            var monthStep = 0
            while (generatedCount < maxCount) {
                val candidate = anchor.plusMonths(monthStep * intervalMonths)
                if (candidate > effectiveEnd) break
                generatedCount++
                if (candidate >= rangeStart) {
                    result.add(candidate)
                }
                monthStep++
            }
            return result
        }

        val anchorEpoch = anchor.toEpochDay()
        val effectiveStartEpoch = if (rule.endType == RecurrenceEndType.AFTER_COUNT) {
            anchorEpoch
        } else {
            maxOf(anchorEpoch, rangeStart.toEpochDay())
        }
        val effectiveEndEpoch = effectiveEnd.toEpochDay()

        if (rule.frequency == RecurrenceFrequency.DAILY) {
            val stepDays = rule.interval.coerceAtLeast(1).toLong()
            val firstOffset = ((effectiveStartEpoch - anchorEpoch + stepDays - 1L) / stepDays) * stepDays
            var epoch = anchorEpoch + firstOffset
            while (epoch <= effectiveEndEpoch) {
                val indexFromAnchor = ((epoch - anchorEpoch) / stepDays).toInt()
                if (indexFromAnchor >= maxCount) break
                val date = DoinDate.fromEpochDay(epoch)
                if (date >= rangeStart) {
                    result.add(date)
                }
                epoch += stepDays
            }
            return result
        }

        if (rule.frequency == RecurrenceFrequency.WEEKLY) {
            val stepDays = 7L * rule.interval.coerceAtLeast(1)
            val firstOffset = ((effectiveStartEpoch - anchorEpoch + stepDays - 1L) / stepDays) * stepDays
            var epoch = anchorEpoch + firstOffset
            while (epoch <= effectiveEndEpoch) {
                val indexFromAnchor = ((epoch - anchorEpoch) / stepDays).toInt()
                if (indexFromAnchor >= maxCount) break
                val date = DoinDate.fromEpochDay(epoch)
                if (date >= rangeStart) {
                    result.add(date)
                }
                epoch += stepDays
            }
            return result
        }

        // WEEKDAYS, WEEKENDS, or CUSTOM
        val anchorWeekStartEpoch = anchor.weekStartMonday().toEpochDay()
        var epoch = effectiveStartEpoch
        while (epoch <= effectiveEndEpoch && generatedCount < maxCount) {
            val date = DoinDate.fromEpochDay(epoch)
            if (matchesDayRule(date, anchor, anchorWeekStartEpoch, rule)) {
                generatedCount++
                if (date >= rangeStart) {
                    result.add(date)
                }
            }
            epoch++
        }
        return result
    }

    fun countOccurrencesUpTo(master: TaskBlock, inclusiveEnd: DoinDate): Int {
        val anchor = DoinDate.fromIsoString(master.dateIso) ?: return 0
        if (inclusiveEnd < anchor) return 0
        return generateOccurrenceDatesInRange(master, anchor, inclusiveEnd).size
    }

    private fun matchesDayRule(
        date: DoinDate,
        anchor: DoinDate,
        anchorWeekStartEpoch: Long,
        rule: RecurrenceRule
    ): Boolean {
        val dow = date.dayOfWeekIso()
        return when (rule.frequency) {
            RecurrenceFrequency.WEEKDAYS -> dow in 1..5
            RecurrenceFrequency.WEEKENDS -> dow == 6 || dow == 7
            RecurrenceFrequency.CUSTOM -> {
                val interval = rule.interval.coerceAtLeast(1)
                if (rule.daysOfWeek.isEmpty()) {
                    val daysDiff = date.toEpochDay() - anchor.toEpochDay()
                    daysDiff >= 0L && daysDiff % interval.toLong() == 0L
                } else {
                    val weekDiff = (date.weekStartMonday().toEpochDay() - anchorWeekStartEpoch) / 7L
                    weekDiff >= 0L && weekDiff % interval.toLong() == 0L && dow in rule.daysOfWeek
                }
            }
            else -> false
        }
    }
}
