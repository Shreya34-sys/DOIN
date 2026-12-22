package com.doin.app

import com.doin.app.data.InMemoryDoinStore
import com.doin.app.domain.DoinCalculators
import com.doin.app.domain.TimerEngine
import com.doin.app.model.ActiveTimerState
import com.doin.app.model.DoinDate
import com.doin.app.model.FocusMode
import com.doin.app.model.FocusSessionRecord
import com.doin.app.model.FocusTimerStatus
import com.doin.app.model.InsightsPeriod
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.ui.components.DoinFormatters
import com.doin.app.viewmodel.DoinClock
import com.doin.app.viewmodel.DoinViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoinDomainTests {

    private class FakeClock(
        var currentDate: DoinDate = DoinDate(2026, 12, 18),
        var wallMs: Long = 1_000_000L,
        var minuteOfDay: Int = 10 * 60 + 24
    ) : DoinClock {
        override fun today(): DoinDate = currentDate
        override fun nowWallMs(): Long = wallMs
        override fun currentHourOfDay(): Int = minuteOfDay / 60
        override fun currentMinuteOfDay(): Int = minuteOfDay
    }

    @Test
    fun overlapCalculation_handlesOverlappingAndAdjacentBlocks() {
        // 13:00-14:15 (780..855) and 14:00-16:30 (840..990) overlap by 15 minutes
        val overlap = DoinCalculators.computeOverlapMinutes(
            aStartMinute = 13 * 60,
            aEndMinute = 14 * 60 + 15,
            bStartMinute = 14 * 60,
            bEndMinute = 16 * 60 + 30
        )
        assertEquals(15, overlap)

        // Adjacent intervals: 12:00-13:00 and 13:00-14:00 have zero overlap
        val adjacent = DoinCalculators.computeOverlapMinutes(
            aStartMinute = 12 * 60,
            aEndMinute = 13 * 60,
            bStartMinute = 13 * 60,
            bEndMinute = 14 * 60
        )
        assertEquals(0, adjacent)

        val blocks = listOf(
            TaskBlock("a", "Block A", "2026-12-18", 12 * 60, 13 * 60, "study"),
            TaskBlock("b", "Block B", "2026-12-18", 13 * 60, 14 * 60 + 15, "work"),
            TaskBlock("c", "Block C", "2026-12-18", 14 * 60, 16 * 60 + 30, "work")
        )
        val report = DoinCalculators.analyzeDayConflicts(blocks)
        assertEquals(1, report.conflictPairCount)
        assertFalse("a" in report.conflictingBlockIds)
        assertEquals(15, report.overlapMinutesByBlockId["b"])
        assertEquals(15, report.overlapMinutesByBlockId["c"])
    }

    @Test
    fun completionCalculation_roundsFourOfSixTo67AndHandlesZeroDenominator() {
        val today = DoinDate(2026, 12, 18)
        val dateIso = today.toIsoString()

        val emptySummary = DoinCalculators.computeDailyProgress(today, today, emptyList(), emptyList())
        assertEquals(0, emptySummary.completionPercent)
        assertEquals("No tasks yet", emptySummary.statusLabel)

        val futureSummary = DoinCalculators.computeDailyProgress(
            date = today.plusDays(2),
            today = today,
            blocksForDate = listOf(TaskBlock("1", "Future", today.plusDays(2).toIsoString(), 540, 600, "study")),
            sessionsForDate = emptyList()
        )
        assertEquals(0, futureSummary.completionPercent)
        assertEquals("Scheduled", futureSummary.statusLabel)

        val sixTasks = List(6) { idx ->
            TaskBlock(
                id = "t_$idx",
                title = "Task $idx",
                dateIso = dateIso,
                startMinute = 480 + idx * 60,
                endMinute = 525 + idx * 60,
                categoryId = "study",
                isCompleted = idx < 4
            )
        }
        val summary = DoinCalculators.computeDailyProgress(today, today, sixTasks, emptyList())
        assertEquals(4, summary.completedCount)
        assertEquals(2, summary.remainingCount)
        assertEquals(67, summary.completionPercent)
    }

    @Test
    fun emptyInsightsReport_hasNullScoreAndZeroValues() {
        val today = DoinDate(2026, 12, 18)
        val report = DoinCalculators.computeInsightsReport(
            period = InsightsPeriod.WEEKLY,
            anchorDate = today,
            today = today,
            nowMinuteOfDay = 10 * 60,
            wakeUpMinute = 6 * 60 + 30,
            tasks = emptyList(),
            sessions = emptyList(),
            categories = TaskCategory.DEFAULT_CATEGORIES,
            dailyGoalMinutes = 240
        )
        assertFalse(report.hasEnoughData)
        assertNull(report.productivityScore)
        assertEquals(0, report.tasksDonePercent)
        assertEquals(0, report.focusMinutes)
        assertEquals(0, report.streakDays)
        assertEquals(0, report.alignmentPercent)
        assertEquals(7, report.periodBars.size)
        assertTrue(report.periodBars.all { it.minutes == 0 })
        assertTrue(report.categorySlices.isEmpty())
        assertEquals(30, report.consistencyCells.size)
    }

    @Test
    fun timerPauseResumeAndFinish_avoidsDoubleCountingAndExcludesBreaks() {
        var timer = ActiveTimerState(mode = FocusMode.POMODORO)
        // Start at t = 10_000 ms
        timer = TimerEngine.startOrResume(timer, nowWallMs = 10_000L, taskId = "t1")
        // Pause after 5 minutes (300_000 ms)
        timer = TimerEngine.pause(timer, nowWallMs = 310_000L)
        assertEquals(FocusTimerStatus.PAUSED, timer.status)
        assertEquals(300_000L, TimerEngine.elapsedActiveMs(timer, nowWallMs = 999_999L))

        // Calling pause again while already paused does not add time
        timer = TimerEngine.pause(timer, nowWallMs = 999_999L)
        assertEquals(300_000L, timer.accumulatedActiveMs)

        // Resume at t = 1_000_000 ms, run for 2 minutes (120_000 ms) -> total 7 minutes (420_000 ms)
        timer = TimerEngine.startOrResume(timer, nowWallMs = 1_000_000L, taskId = "t1")
        val tasks = listOf(TaskBlock("t1", "Study", "2026-12-18", 600, 720, "study"))
        val (finishedTimer, record) = TimerEngine.finish(
            timer = timer,
            nowWallMs = 1_120_000L,
            tasks = tasks,
            newSessionId = "s1",
            dateIso = "2026-12-18"
        )
        assertNotNull(record)
        assertEquals(420_000L, record!!.durationMs)
        assertEquals(FocusTimerStatus.IDLE, finishedTimer.status)

        // Second finish call on IDLE timer must not create another record
        val (_, duplicateRecord) = TimerEngine.finish(
            timer = finishedTimer,
            nowWallMs = 1_200_000L,
            tasks = tasks,
            newSessionId = "s2",
            dateIso = "2026-12-18"
        )
        assertNull(duplicateRecord)

        // Short Break must not produce a counted work record
        var breakTimer = ActiveTimerState(mode = FocusMode.SHORT_BREAK)
        breakTimer = TimerEngine.startOrResume(breakTimer, nowWallMs = 10_000L, taskId = null)
        val (_, breakRecord) = TimerEngine.finish(
            timer = breakTimer,
            nowWallMs = 310_000L,
            tasks = tasks,
            newSessionId = "s_break",
            dateIso = "2026-12-18"
        )
        assertNull(breakRecord)
    }

    @Test
    fun endToEndFlow_tasksFocusConflictsAndStorePersistence() {
        val clock = FakeClock(currentDate = DoinDate(2026, 12, 18), wallMs = 100_000L)
        val store = InMemoryDoinStore()
        val vm = DoinViewModel(store = store, clock = clock, autoTickEnabled = false)

        // 1. Start empty and add two tasks on selected date
        assertTrue(vm.uiState.value.data.tasks.isEmpty())
        val t1 = vm.addTask("DBMS Revision", clock.today(), 8 * 60, 9 * 60 + 30, "study")!!
        val t2 = vm.addTask("Coding Practice", clock.today(), 10 * 60, 11 * 60, "coding")!!
        assertEquals(2, vm.uiState.value.data.tasks.size)

        // 2. Start task 1, pause after 10m, resume, run 5m, finish once -> Insights gets 15m
        vm.startTaskFocus(t1.id)
        clock.wallMs += 10 * 60_000L
        vm.toggleTimerPlayPause() // pause
        clock.wallMs += 20 * 60_000L // paused time must NOT count
        vm.toggleTimerPlayPause() // resume
        clock.wallMs += 5 * 60_000L
        vm.finishFocusSession()

        assertEquals(1, vm.uiState.value.data.sessions.size)
        assertEquals(15 * 60_000L, vm.uiState.value.data.sessions.first().durationMs)

        // 3. Create an overlap on another day and then resolve it
        val nextDay = clock.today().plusDays(1)
        vm.selectDate(nextDay)
        val b1 = vm.addTask("Morning Block", nextDay, 9 * 60, 10 * 60 + 15, "work")!!
        val b2 = vm.addTask("Overlap Block", nextDay, 10 * 60, 11 * 60, "work")!!
        val dayBlocks = vm.uiState.value.data.tasks.filter { it.dateIso == nextDay.toIsoString() }
        assertEquals(1, DoinCalculators.analyzeDayConflicts(dayBlocks).conflictPairCount)

        // Shift b2 +15m to 10:15..11:15 (adjacent, zero overlap)
        vm.rescheduleTaskByMinutes(b2.id, 15)
        val resolvedBlocks = vm.uiState.value.data.tasks.filter { it.dateIso == nextDay.toIsoString() }
        assertEquals(0, DoinCalculators.analyzeDayConflicts(resolvedBlocks).conflictPairCount)

        // Verify store persistence across ViewModel recreation
        val reloadedVm = DoinViewModel(store = store, clock = clock, autoTickEnabled = false)
        assertEquals(4, reloadedVm.uiState.value.data.tasks.size)
        assertEquals(1, reloadedVm.uiState.value.data.sessions.size)
    }

    @Test
    fun customHmsDuration_calculatesTotalsGuardsZeroAndLocksWhileRunning() {
        val clock = FakeClock(currentDate = DoinDate(2026, 12, 18), wallMs = 500_000L)
        val store = InMemoryDoinStore()
        val vm = DoinViewModel(store = store, clock = clock, autoTickEnabled = false)

        // Default Custom duration is 45m (00:45:00)
        assertEquals(45 * 60_000L, ActiveTimerState(mode = FocusMode.CUSTOM).targetDurationMs)
        assertEquals("00:45", DoinFormatters.formatTimerClock(45))
        assertEquals("02:30:45", DoinFormatters.formatTimerClock(2 * 3600L + 30 * 60L + 45L))
        assertEquals("2h 30m 45s", DoinFormatters.formatHmsCompact(2 * 3600L + 30 * 60L + 45L))

        vm.selectFocusMode(FocusMode.CUSTOM)

        // Setting 00:00:00 disables Start
        vm.setCustomFocusDuration(0, 0, 0)
        assertEquals(0L, vm.uiState.value.data.activeTimer.targetDurationMs)
        assertFalse(vm.uiState.value.data.activeTimer.canStart)
        vm.toggleTimerPlayPause()
        assertEquals(FocusTimerStatus.IDLE, vm.uiState.value.data.activeTimer.status)

        // Setting 1h 2m 30s calculates total = 3750s (3_750_000 ms)
        vm.setCustomFocusDuration(1, 2, 30)
        val configured = vm.uiState.value.data.activeTimer
        assertEquals(1, configured.customHoursPart)
        assertEquals(2, configured.customMinutesPart)
        assertEquals(30, configured.customSecondsPart)
        assertEquals(3_750_000L, configured.targetDurationMs)
        assertTrue(configured.canStart)

        // Start running -> duration changes are blocked while running or paused
        vm.toggleTimerPlayPause()
        assertEquals(FocusTimerStatus.RUNNING, vm.uiState.value.data.activeTimer.status)
        vm.setCustomFocusDuration(0, 10, 0)
        assertEquals(3_750_000L, vm.uiState.value.data.activeTimer.targetDurationMs)

        clock.wallMs += 30_000L
        vm.toggleTimerPlayPause() // Pause
        assertEquals(FocusTimerStatus.PAUSED, vm.uiState.value.data.activeTimer.status)
        vm.setCustomFocusDuration(0, 5, 0)
        assertEquals(3_750_000L, vm.uiState.value.data.activeTimer.targetDurationMs)

        // Resume, advance 30s, finish -> records 60s into Focus History and preserves configured duration
        vm.toggleTimerPlayPause()
        clock.wallMs += 30_000L
        vm.finishFocusSession()
        assertEquals(FocusTimerStatus.IDLE, vm.uiState.value.data.activeTimer.status)
        assertEquals(1, vm.uiState.value.data.sessions.size)
        assertEquals(60_000L, vm.uiState.value.data.sessions.single().durationMs)
        assertEquals(3_750_000L, vm.uiState.value.data.activeTimer.targetDurationMs)
    }
}
