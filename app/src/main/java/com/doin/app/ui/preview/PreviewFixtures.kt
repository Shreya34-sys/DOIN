package com.doin.app.ui.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.doin.app.model.ActiveTimerState
import com.doin.app.model.DoinDate
import com.doin.app.model.DoinPersistentState
import com.doin.app.model.DoinTab
import com.doin.app.model.FocusMode
import com.doin.app.model.FocusSessionRecord
import com.doin.app.model.FocusTimerStatus
import com.doin.app.model.InsightsPeriod
import com.doin.app.model.PlannerViewMode
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.model.UserPreferences
import com.doin.app.model.UserProfile
import com.doin.app.ui.DoinApp
import com.doin.app.ui.theme.DOINTheme
import com.doin.app.viewmodel.DoinUiState
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Preview-only sample fixtures used exclusively by @Preview composables.
 * Never loaded as initial runtime data.
 */
object PreviewFixtures {
    val sampleToday = DoinDate(2026, 12, 18)
    const val sampleNowWallMs = 1_797_589_440_000L // Deterministic anchor for preview timer

    fun samplePersistentState(): DoinPersistentState {
        val dec18 = sampleToday.toIsoString()
        val dec17 = sampleToday.minusDays(1).toIsoString()
        val dec16 = sampleToday.minusDays(2).toIsoString()
        val dec15 = sampleToday.minusDays(3).toIsoString()
        val dec14 = sampleToday.minusDays(4).toIsoString()

        val tasks = listOf(
            TaskBlock(
                id = "p_1",
                title = "Morning Workout",
                dateIso = dec18,
                startMinute = 7 * 60,
                endMinute = 7 * 60 + 45,
                categoryId = "health",
                isCompleted = true,
                isRecurring = true
            ),
            TaskBlock(
                id = "p_2",
                title = "DBMS Revision",
                dateIso = dec18,
                startMinute = 8 * 60,
                endMinute = 9 * 60 + 30,
                categoryId = "study",
                isCompleted = true
            ),
            TaskBlock(
                id = "p_3",
                title = "GATE Preparation",
                dateIso = dec18,
                startMinute = 10 * 60,
                endMinute = 12 * 60,
                categoryId = "study",
                isCompleted = false
            ),
            TaskBlock(
                id = "p_4",
                title = "Capstone Sync",
                dateIso = dec18,
                startMinute = 13 * 60,
                endMinute = 14 * 60 + 15,
                categoryId = "work",
                isCompleted = false
            ),
            TaskBlock(
                id = "p_5",
                title = "Project Development",
                dateIso = dec18,
                startMinute = 14 * 60,
                endMinute = 16 * 60 + 30,
                categoryId = "work",
                isCompleted = false
            ),
            TaskBlock(
                id = "p_6",
                title = "Coding Practice",
                dateIso = dec18,
                startMinute = 17 * 60,
                endMinute = 18 * 60 + 15,
                categoryId = "coding",
                isCompleted = false
            ),
            // Prior week days for realistic Insights preview
            TaskBlock("p_prev1", "Algorithms", dec17, 9 * 60, 11 * 60, "study", isCompleted = true),
            TaskBlock("p_prev2", "Operating Systems", dec16, 10 * 60, 12 * 60, "study", isCompleted = true),
            TaskBlock("p_prev3", "Backend API", dec15, 14 * 60, 16 * 60, "coding", isCompleted = true),
            TaskBlock("p_prev4", "Evening Run", dec14, 18 * 60, 18 * 60 + 45, "health", isCompleted = true)
        )

        val sessions = listOf(
            FocusSessionRecord("s_1", "p_1", "health", dec18, 0L, 45 * 60_000L, 45 * 60_000L, FocusMode.POMODORO),
            FocusSessionRecord("s_2", "p_2", "study", dec18, 0L, 90 * 60_000L, 90 * 60_000L, FocusMode.CUSTOM),
            FocusSessionRecord("s_3", "p_prev1", "study", dec17, 0L, 120 * 60_000L, 120 * 60_000L, FocusMode.POMODORO),
            FocusSessionRecord("s_4", "p_prev2", "study", dec16, 0L, 95 * 60_000L, 95 * 60_000L, FocusMode.POMODORO),
            FocusSessionRecord("s_5", "p_prev3", "coding", dec15, 0L, 110 * 60_000L, 110 * 60_000L, FocusMode.CUSTOM),
            FocusSessionRecord("s_6", "p_prev4", "health", dec14, 0L, 45 * 60_000L, 45 * 60_000L, FocusMode.STOPWATCH)
        )

        return DoinPersistentState(
            tasks = tasks,
            sessions = sessions,
            categories = TaskCategory.DEFAULT_CATEGORIES,
            profile = UserProfile(
                displayName = "Alex Mercer",
                subtitle = "CS & GATE Prep",
                focusGoalMinutes = 240,
                wakeUpMinute = 6 * 60 + 30,
                sleepMinute = 23 * 60,
                selectedGoals = setOf("Study")
            ),
            preferences = UserPreferences(darkMode = true, notificationsEnabled = true),
            activeTimer = ActiveTimerState(
                status = FocusTimerStatus.PAUSED,
                mode = FocusMode.POMODORO,
                taskId = "p_3",
                accumulatedActiveMs = 41_000L,
                sessionNumber = 2,
                totalSessionsInCycle = 4
            ),
            appliedDayRoutines = mapOf(dec18 to "Weekday Routine")
        )
    }

    fun stateFor(tab: DoinTab, empty: Boolean = false): DoinUiState {
        return DoinUiState(
            selectedTab = tab,
            selectedDate = sampleToday,
            today = sampleToday,
            currentHourOfDay = 10,
            currentMinuteOfDay = 10 * 60 + 24,
            plannerViewMode = PlannerViewMode.DAY,
            insightsPeriod = InsightsPeriod.WEEKLY,
            data = if (empty) DoinPersistentState() else samplePersistentState(),
            unreadNotificationCount = if (empty) 0 else 1
        )
    }
}

@Composable
private fun PreviewHost(state: DoinUiState) {
    val nowFlow = MutableStateFlow(PreviewFixtures.sampleNowWallMs)
    DOINTheme(darkTheme = state.data.preferences.darkMode, dynamicColor = false) {
        DoinApp(
            state = state,
            nowWallMsFlow = nowFlow,
            use24Hour = true,
            notificationRefresh = 0,
            onSelectTab = {},
            onSelectDate = {},
            onSelectPlannerMode = {},
            onSelectInsightsPeriod = {},
            onAddTask = { _, _, _, _, _, _ -> },
            onUpdateTask = {},
            onDeleteTask = {},
            onToggleTaskCompleted = {},
            onRescheduleTaskByMinutes = { _, _ -> },
            onCopyDayTasks = { _, _, _ -> },
            onApplyTemplate = { _, _, _ -> },
            onSaveDayAsTemplate = { _, _ -> },
            onDeleteTemplate = {},
            onStartTaskFocus = { _, _ -> },
            onSelectFocusTask = {},
            onSelectFocusMode = {},
            onSetCustomDuration = { _, _, _ -> },
            onTogglePlayPause = {},
            onResetTimer = {},
            onFinishFocusSession = {},
            onCompleteActiveTaskAndSession = {},
            onConfirmPendingSessionReplacement = {},
            onDismissPendingSessionReplacement = {},
            onMarkAllNotificationsRead = {},
            onUpdateProfileIdentity = { _, _ -> },
            onUpdateScheduleAndGoal = { _, _, _ -> },
            onTogglePersonalGoal = {},
            onAddCategory = { _, _ -> },
            onDeleteCategory = {},
            onSetNotificationsEnabled = {},
            onSetDarkModeEnabled = {},
            onClearBannerMessage = {}
        )
    }
}

@Preview(name = "01 Home 390dp", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun HomePreview390() {
    PreviewHost(PreviewFixtures.stateFor(DoinTab.HOME))
}

@Preview(name = "01 Home Empty 360dp", widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun HomeEmptyPreview360() {
    PreviewHost(PreviewFixtures.stateFor(DoinTab.HOME, empty = true))
}

@Preview(name = "02 Planner 390dp", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun PlannerPreview390() {
    PreviewHost(PreviewFixtures.stateFor(DoinTab.PLANNER))
}

@Preview(name = "03 Focus 390dp", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun FocusPreview390() {
    PreviewHost(PreviewFixtures.stateFor(DoinTab.FOCUS))
}

@Preview(name = "03 Focus Compact 360dp", widthDp = 360, heightDp = 740, showBackground = true)
@Composable
private fun FocusCompactPreview360() {
    PreviewHost(PreviewFixtures.stateFor(DoinTab.FOCUS))
}

@Preview(name = "03 Focus Custom Wheel Dark 390dp", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun FocusCustomWheelPreview390() {
    val base = PreviewFixtures.stateFor(DoinTab.FOCUS)
    PreviewHost(
        base.copy(
            data = base.data.copy(
                activeTimer = ActiveTimerState(
                    status = FocusTimerStatus.IDLE,
                    mode = FocusMode.CUSTOM,
                    taskId = "p_3",
                    customMinutes = 90,
                    customSeconds = 30
                )
            )
        )
    )
}

@Preview(name = "03 Focus Custom Wheel Light 360dp", widthDp = 360, heightDp = 740, showBackground = true)
@Composable
private fun FocusCustomWheelLightPreview360() {
    val base = PreviewFixtures.stateFor(DoinTab.FOCUS)
    PreviewHost(
        base.copy(
            data = base.data.copy(
                preferences = UserPreferences(darkMode = false, notificationsEnabled = true),
                activeTimer = ActiveTimerState(
                    status = FocusTimerStatus.IDLE,
                    mode = FocusMode.CUSTOM,
                    taskId = "p_3",
                    customMinutes = 45,
                    customSeconds = 0
                )
            )
        )
    )
}

@Preview(name = "04 Insights 390dp", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun InsightsPreview390() {
    PreviewHost(PreviewFixtures.stateFor(DoinTab.INSIGHTS))
}

@Preview(name = "04 Insights Empty 360dp", widthDp = 360, heightDp = 760, showBackground = true)
@Composable
private fun InsightsEmptyPreview360() {
    PreviewHost(PreviewFixtures.stateFor(DoinTab.INSIGHTS, empty = true))
}

@Preview(name = "05 Profile 390dp", widthDp = 390, heightDp = 844, showBackground = true)
@Composable
private fun ProfilePreview390() {
    PreviewHost(PreviewFixtures.stateFor(DoinTab.PROFILE))
}
