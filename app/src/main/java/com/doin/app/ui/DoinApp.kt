package com.doin.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.doin.app.domain.RecurrenceEngine
import com.doin.app.model.DoinDate
import com.doin.app.model.DoinTab
import com.doin.app.model.FocusMode
import com.doin.app.model.RecurrenceEditScope
import com.doin.app.model.RecurrenceRule
import com.doin.app.model.RoutineTemplate
import com.doin.app.model.SubtaskItem
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.model.TaskPriority
import com.doin.app.model.TaskSortMode
import com.doin.app.screentime.ScreenTimeControl
import com.doin.app.calendar.CalendarControl
import com.doin.app.ui.components.DoinBottomNavPill
import com.doin.app.ui.components.DoinFormatters
import com.doin.app.ui.components.TaskEditorInitial
import com.doin.app.ui.components.TaskEditorSheet
import com.doin.app.ui.icons.DoinIcons
import com.doin.app.ui.screens.FocusScreen
import com.doin.app.ui.screens.HomeScreen
import com.doin.app.ui.screens.InsightsScreen
import com.doin.app.ui.screens.PlannerScreen
import com.doin.app.ui.screens.ProfileScreen
import com.doin.app.ui.theme.DoinTheme
import com.doin.app.viewmodel.DoinUiState
import com.doin.app.viewmodel.PendingSessionAction
import kotlinx.coroutines.flow.StateFlow

sealed interface ActiveSheet {
    data class TaskEditor(val initial: TaskEditorInitial) : ActiveSheet
    data object Notifications : ActiveSheet
    data object TaskPicker : ActiveSheet
    data object CopyDay : ActiveSheet
    data object Templates : ActiveSheet
    data class RescheduleBlock(val taskId: String) : ActiveSheet
    data object EditIdentity : ActiveSheet
    data object EditGoalsSchedule : ActiveSheet
    data object ManageCategories : ActiveSheet
}

sealed interface ActiveDialog {
    data object RainUnavailable : ActiveDialog
    data object ScoreFormulaInfo : ActiveDialog
}

@Composable
fun DoinApp(
    state: DoinUiState,
    nowWallMsFlow: StateFlow<Long>,
    use24Hour: Boolean,
    notificationRefresh: Int,
    onSelectTab: (DoinTab) -> Unit,
    onSelectDate: (DoinDate) -> Unit,
    onSelectPlannerMode: (com.doin.app.model.PlannerViewMode) -> Unit,
    onSelectInsightsPeriod: (com.doin.app.model.InsightsPeriod) -> Unit,
    onAddTask: (String, DoinDate, Int, Int, String, Boolean) -> Unit,
    onAddRecurringTask: ((String, DoinDate, Int, Int, String, Boolean, RecurrenceRule, List<SubtaskItem>, TaskPriority) -> Unit)? = null,
    onSetTaskSortMode: (TaskSortMode) -> Unit = {},
    onSetPriorityFilter: (TaskPriority?) -> Unit = {},
    onUpdateTask: (TaskBlock) -> Unit,
    onUpdateTaskWithScope: ((TaskBlock, RecurrenceEditScope) -> Unit)? = null,
    onDeleteTask: (String) -> Unit,
    onDeleteTaskWithScope: ((String, RecurrenceEditScope) -> Unit)? = null,
    onSkipTaskOccurrence: (String) -> Unit = {},
    onToggleSubtaskCompleted: (String, String) -> Unit = { _, _ -> },
    onToggleTaskCompleted: (String) -> Unit,
    onRescheduleTaskByMinutes: (String, Int) -> Unit,
    onCopyDayTasks: (DoinDate, DoinDate, Boolean) -> Unit,
    onApplyTemplate: (String, DoinDate, Boolean) -> Unit,
    onSaveDayAsTemplate: (String, DoinDate) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onStartTaskFocus: (String, Boolean) -> Unit,
    onSelectFocusTask: (String?) -> Unit,
    onSelectFocusMode: (FocusMode) -> Unit,
    onSetCustomDuration: (hours: Int, minutes: Int, seconds: Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onResetTimer: () -> Unit,
    onFinishFocusSession: () -> Unit,
    onCompleteActiveTaskAndSession: () -> Unit,
    onConfirmPendingSessionReplacement: (Boolean) -> Unit,
    onDismissPendingSessionReplacement: () -> Unit,
    onMarkAllNotificationsRead: () -> Unit,
    onUpdateProfileIdentity: (String, String) -> Unit,
    onUpdateScheduleAndGoal: (Int, Int, Int) -> Unit,
    onTogglePersonalGoal: (String) -> Unit,
    onAddCategory: (String, Long) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSetDarkModeEnabled: (Boolean) -> Unit,
    onClearBannerMessage: () -> Unit,
    plannerTarget: String? = null,
    onTargetShown: () -> Unit = {},
    widgetAddTaskSignal: Int = 0,
    onWidgetAddTaskHandled: () -> Unit = {},
    taskReminders: Boolean = false,
    onTaskReminders: (Boolean) -> Unit = {},
    sync: com.doin.app.data.SyncStatus = com.doin.app.data.SyncStatus(),
    deviceSummary: () -> String = { "" },
    configureSync: (Boolean, Boolean) -> Unit = { _, _ -> },
    onAccountAction: () -> Unit = {},
    calendar: CalendarControl? = null,
    screenTime: ScreenTimeControl? = null
) {
    val colors = DoinTheme.colors
    var activeSheet by remember { mutableStateOf<ActiveSheet?>(null) }
    var activeDialog by remember { mutableStateOf<ActiveDialog?>(null) }

    LaunchedEffect(plannerTarget) {
        if (plannerTarget != null) {
            activeSheet = null
            activeDialog = null
        }
    }
    LaunchedEffect(widgetAddTaskSignal) {
        if (widgetAddTaskSignal > 0) {
            activeDialog = null
            activeSheet = ActiveSheet.TaskEditor(
                TaskEditorInitial(
                    initialDate = state.selectedDate,
                    initialStartMinute = 9 * 60,
                    initialEndMinute = 10 * 60,
                    initialCategoryId = state.data.categories.firstOrNull()?.id ?: "study"
                )
            )
            onWidgetAddTaskHandled()
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.statusBannerMessage) {
        val msg = state.statusBannerMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            onClearBannerMessage()
        }
    }

    // Back dismisses open sheets/dialogs first, then returns non-Home tabs back to Home
    BackHandler(enabled = activeSheet != null || activeDialog != null || state.selectedTab != DoinTab.HOME) {
        when {
            activeDialog != null -> activeDialog = null
            activeSheet != null -> activeSheet = null
            state.selectedTab != DoinTab.HOME -> onSelectTab(DoinTab.HOME)
        }
    }

    val saveableStateHolder = rememberSaveableStateHolder()

    Scaffold(
        containerColor = colors.canvas,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = colors.surfaceActive,
                    contentColor = colors.textPrimary,
                    shape = RoundedCornerShape(16.dp)
                )
            }
        },
        bottomBar = {
            DoinBottomNavPill(
                selectedTab = state.selectedTab,
                onSelectTab = onSelectTab
            )
        },
        floatingActionButton = {
            if (state.selectedTab == DoinTab.HOME) {
                FloatingActionButton(
                    onClick = {
                        activeSheet = ActiveSheet.TaskEditor(
                            TaskEditorInitial(
                                initialDate = state.selectedDate,
                                initialStartMinute = 9 * 60,
                                initialEndMinute = 10 * 60,
                                initialCategoryId = state.data.categories.firstOrNull()?.id ?: "study"
                            )
                        )
                    },
                    shape = CircleShape,
                    containerColor = colors.lime,
                    contentColor = colors.onLime,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 2.dp,
                        pressedElevation = 4.dp
                    ),
                    modifier = Modifier
                        .size(56.dp)
                        .semantics { contentDescription = "Add task" }
                ) {
                    Icon(
                        imageVector = DoinIcons.PlusIcon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        // Scaffold measures the floating pill, its margins and navigation bar inset.
        // Keep every tab's scroll viewport above it, including during transitions.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .clipToBounds()
        ) {
            Crossfade(
                targetState = state.selectedTab,
                animationSpec = tween(durationMillis = 160),
                label = "tabCrossfade"
            ) { tab ->
                saveableStateHolder.SaveableStateProvider(key = tab.name) {
                    when (tab) {
                        DoinTab.HOME -> HomeScreen(
                            state = state,
                            nowWallMsFlow = nowWallMsFlow,
                            use24Hour = use24Hour,
                            onSelectDate = onSelectDate,
                            onOpenNotifications = { activeSheet = ActiveSheet.Notifications },
                            onOpenProfile = { onSelectTab(DoinTab.PROFILE) },
                            onOpenFullPlanner = { onSelectTab(DoinTab.PLANNER) },
                            onOpenFocus = { onSelectTab(DoinTab.FOCUS) },
                            onTogglePlayPause = onTogglePlayPause,
                            onCompleteActiveTask = onCompleteActiveTaskAndSession,
                            onStartTaskFocus = { taskId -> onStartTaskFocus(taskId, false) },
                            onToggleTaskCompleted = onToggleTaskCompleted,
                            onToggleSubtaskCompleted = onToggleSubtaskCompleted,
                            onSetTaskSortMode = onSetTaskSortMode,
                            onSetPriorityFilter = onSetPriorityFilter,
                            onEditTask = { task ->
                                activeSheet = ActiveSheet.TaskEditor(
                                    TaskEditorInitial(
                                        existingTask = task,
                                        initialDate = DoinDate.fromIsoString(task.dateIso) ?: state.selectedDate
                                    )
                                )
                            },
                            onAddTaskClick = {
                                activeSheet = ActiveSheet.TaskEditor(
                                    TaskEditorInitial(
                                        initialDate = state.selectedDate,
                                        initialStartMinute = 9 * 60,
                                        initialEndMinute = 10 * 60,
                                        initialCategoryId = state.data.categories.firstOrNull()?.id ?: "study"
                                    )
                                )
                            }
                        )

                        DoinTab.PLANNER -> PlannerScreen(
                            calendarEvents = calendar?.events.orEmpty(),
                            targetTask = plannerTarget,
                            onTargetShown = onTargetShown,
                            state = state,
                            use24Hour = use24Hour,
                            onSelectDate = onSelectDate,
                            onSelectMode = onSelectPlannerMode,
                            onOpenCopyDay = { activeSheet = ActiveSheet.CopyDay },
                            onOpenTemplates = { activeSheet = ActiveSheet.Templates },
                            onEditTask = { task ->
                                activeSheet = ActiveSheet.TaskEditor(
                                    TaskEditorInitial(
                                        existingTask = task,
                                        initialDate = DoinDate.fromIsoString(task.dateIso) ?: state.selectedDate
                                    )
                                )
                            },
                            onAddTaskAtSlot = { startMin, endMin ->
                                activeSheet = ActiveSheet.TaskEditor(
                                    TaskEditorInitial(
                                        initialDate = state.selectedDate,
                                        initialStartMinute = startMin,
                                        initialEndMinute = endMin,
                                        initialCategoryId = state.data.categories.firstOrNull()?.id ?: "study"
                                    )
                                )
                            },
                            onRescheduleTaskByMinutes = onRescheduleTaskByMinutes,
                            onToggleSubtaskCompleted = onToggleSubtaskCompleted,
                            onToggleTaskCompleted = onToggleTaskCompleted,
                            onSetTaskSortMode = onSetTaskSortMode,
                            onSetPriorityFilter = onSetPriorityFilter,
                            onOpenRescheduleSheet = { task ->
                                activeSheet = ActiveSheet.RescheduleBlock(task.id)
                            }
                        )

                        DoinTab.FOCUS -> FocusScreen(
                            state = state,
                            nowWallMsFlow = nowWallMsFlow,
                            onOpenTaskPicker = { activeSheet = ActiveSheet.TaskPicker },
                            onOpenRainUnavailableInfo = { activeDialog = ActiveDialog.RainUnavailable },
                            onSelectMode = onSelectFocusMode,
                            onSetCustomDuration = onSetCustomDuration,
                            onTogglePlayPause = onTogglePlayPause,
                            onResetTimer = onResetTimer,
                            onFinishFocusSession = onFinishFocusSession,
                            onMarkLinkedTaskComplete = onToggleTaskCompleted
                        )

                        DoinTab.INSIGHTS -> InsightsScreen(
                            screenTime = screenTime,
                            state = state,
                            onSelectPeriod = onSelectInsightsPeriod,
                            onOpenScoreInfo = { activeDialog = ActiveDialog.ScoreFormulaInfo }
                        )

                        DoinTab.PROFILE -> ProfileScreen(
                            calendar = calendar,
                            screenTime = screenTime,
                            onAccountAction = onAccountAction,
                            sync = sync,
                            deviceSummary = deviceSummary,
                            configureSync = configureSync,
                            state = state,
                            use24Hour = use24Hour,
                            notificationRefresh = notificationRefresh,
                            taskReminders = taskReminders,
                            onTaskReminders = onTaskReminders,
                            onEditIdentity = { activeSheet = ActiveSheet.EditIdentity },
                            onEditGoalsSchedule = { activeSheet = ActiveSheet.EditGoalsSchedule },
                            onTogglePersonalGoal = onTogglePersonalGoal,
                            onOpenManageCategories = { activeSheet = ActiveSheet.ManageCategories },
                            onOpenRoutineTemplates = { activeSheet = ActiveSheet.Templates },
                            onToggleNotifications = onSetNotificationsEnabled,
                            onToggleDarkMode = onSetDarkModeEnabled
                        )
                    }
                }
            }
        }
    }

    // ---- Modal Sheets ----
    when (val sheet = activeSheet) {
        is ActiveSheet.TaskEditor -> {
            TaskEditorSheet(
                initial = sheet.initial,
                categories = state.data.categories,
                use24Hour = use24Hour,
                onDismiss = { activeSheet = null },
                onSaveNew = { title, date, start, end, catId, recurring, recurrence, subtasks, priority ->
                    if (onAddRecurringTask != null) {
                        onAddRecurringTask(title, date, start, end, catId, recurring, recurrence, subtasks, priority)
                    } else {
                        onAddTask(title, date, start, end, catId, recurring)
                    }
                },
                onSaveEdit = { block, scope ->
                    if (onUpdateTaskWithScope != null) {
                        onUpdateTaskWithScope(block, scope)
                    } else {
                        onUpdateTask(block)
                    }
                },
                onToggleComplete = onToggleTaskCompleted,
                onSkipOccurrence = onSkipTaskOccurrence,
                onDelete = { taskId, scope ->
                    if (onDeleteTaskWithScope != null) {
                        onDeleteTaskWithScope(taskId, scope)
                    } else {
                        onDeleteTask(taskId)
                    }
                }
            )
        }

        ActiveSheet.Notifications -> {
            NotificationsSheet(
                state = state,
                onMarkAllRead = onMarkAllNotificationsRead,
                onDismiss = { activeSheet = null }
            )
        }

        ActiveSheet.TaskPicker -> {
            FocusTaskPickerSheet(
                state = state,
                use24Hour = use24Hour,
                onSelectTask = { taskId ->
                    onSelectFocusTask(taskId)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null }
            )
        }

        ActiveSheet.CopyDay -> {
            val expandedSelectedDay = remember(state.data.tasks, state.selectedDate) {
                RecurrenceEngine.expandForDate(state.data.tasks, state.selectedDate)
            }
            CopyDaySheet(
                selectedDate = state.selectedDate,
                sourceCount = expandedSelectedDay.size,
                tasks = state.data.tasks,
                onCopy = { targetDate, replaceExisting ->
                    onCopyDayTasks(state.selectedDate, targetDate, replaceExisting)
                    onSelectDate(targetDate)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null }
            )
        }

        ActiveSheet.Templates -> {
            val dayHasBlocks = remember(state.data.tasks, state.selectedDate) {
                RecurrenceEngine.expandForDate(state.data.tasks, state.selectedDate).isNotEmpty()
            }
            TemplatesSheet(
                selectedDate = state.selectedDate,
                templates = state.data.templates,
                dayHasBlocks = dayHasBlocks,
                onApplyTemplate = { templateId, replaceExisting ->
                    onApplyTemplate(templateId, state.selectedDate, replaceExisting)
                    activeSheet = null
                },
                onSaveCurrentDay = { name ->
                    onSaveDayAsTemplate(name, state.selectedDate)
                },
                onDeleteTemplate = onDeleteTemplate,
                onDismiss = { activeSheet = null }
            )
        }

        is ActiveSheet.RescheduleBlock -> {
            val block = RecurrenceEngine.expandForDate(state.data.tasks, state.selectedDate)
                .firstOrNull { it.id == sheet.taskId }
                ?: state.data.tasks.firstOrNull { it.id == sheet.taskId }
            if (block != null) {
                RescheduleBlockSheet(
                    block = block,
                    use24Hour = use24Hour,
                    onShiftMinutes = { delta -> onRescheduleTaskByMinutes(block.id, delta) },
                    onOpenFullEditor = {
                        activeSheet = ActiveSheet.TaskEditor(
                            TaskEditorInitial(
                                existingTask = block,
                                initialDate = DoinDate.fromIsoString(block.dateIso) ?: state.selectedDate
                            )
                        )
                    },
                    onDismiss = { activeSheet = null }
                )
            } else {
                activeSheet = null
            }
        }

        ActiveSheet.EditIdentity -> {
            EditIdentitySheet(
                currentName = state.data.profile.displayName,
                currentSubtitle = state.data.profile.subtitle,
                onSave = { name, sub ->
                    onUpdateProfileIdentity(name, sub)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null }
            )
        }

        ActiveSheet.EditGoalsSchedule -> {
            EditGoalsScheduleSheet(
                focusGoalMinutes = state.data.profile.focusGoalMinutes,
                wakeUpMinute = state.data.profile.wakeUpMinute,
                sleepMinute = state.data.profile.sleepMinute,
                use24Hour = use24Hour,
                onSave = { goalMins, wakeMins, sleepMins ->
                    onUpdateScheduleAndGoal(goalMins, wakeMins, sleepMins)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null }
            )
        }

        ActiveSheet.ManageCategories -> {
            ManageCategoriesSheet(
                categories = state.data.categories,
                onAddCategory = onAddCategory,
                onDeleteCategory = onDeleteCategory,
                onDismiss = { activeSheet = null }
            )
        }

        null -> Unit
    }

    // ---- Dialogs ----
    when (activeDialog) {
        ActiveDialog.RainUnavailable -> {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = colors.surfaceStandard,
                titleContentColor = colors.textPrimary,
                textContentColor = colors.textSecondary,
                title = { Text("Ambient Sound Unavailable") },
                text = {
                    Text("No local audio asset is bundled in this build, so Rain playback is disabled.")
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) {
                        Text("OK", color = colors.limeTextOnSurface)
                    }
                }
            )
        }

        ActiveDialog.ScoreFormulaInfo -> {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                containerColor = colors.surfaceStandard,
                titleContentColor = colors.textPrimary,
                textContentColor = colors.textSecondary,
                title = { Text("How Insights Are Calculated") },
                text = {
                    Text(
                        "• Productivity Score (0–100) blends your Task Completion % (50%) and Focus Goal Attainment % (50%) for the selected period.\n" +
                            "• Planned vs Actual compares scheduled block hours against completed blocks and logged non-break focus sessions.\n" +
                            "• Short breaks and paused intervals are excluded from tracked focus time."
                    )
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) {
                        Text("Got it", color = colors.limeTextOnSurface)
                    }
                }
            )
        }

        null -> Unit
    }

    // Confirmation prompt before replacing an active/paused session
    state.pendingSessionAction?.let { pending ->
        val actionDesc = when (pending) {
            is PendingSessionAction.SwitchMode -> "switch to ${pending.newMode.label}"
            is PendingSessionAction.SwitchTask -> "switch to another task"
        }
        AlertDialog(
            onDismissRequest = onDismissPendingSessionReplacement,
            containerColor = colors.surfaceStandard,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Replace active session?") },
            text = {
                Text("You have an active or paused session in progress. Save elapsed time before you $actionDesc?")
            },
            confirmButton = {
                TextButton(onClick = { onConfirmPendingSessionReplacement(true) }) {
                    Text("Save & Switch", color = colors.limeTextOnSurface, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { onConfirmPendingSessionReplacement(false) }) {
                        Text("Discard & Switch", color = colors.coral)
                    }
                    TextButton(onClick = onDismissPendingSessionReplacement) {
                        Text("Keep Current", color = colors.textPrimary)
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationsSheet(
    state: DoinUiState,
    onMarkAllRead: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = DoinTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceStandard,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text("Notifications", style = MaterialTheme.typography.titleLarge)
                if (state.unreadNotificationCount > 0) {
                    TextButton(onClick = onMarkAllRead) {
                        Text("Mark all read", color = colors.limeTextOnSurface)
                    }
                }
            }

            if (state.notifications.isEmpty()) {
                Text(
                    text = "You're all caught up. Local alerts for schedule conflicts, remaining tasks, and paused focus sessions appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            } else {
                state.notifications.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceActive,
                        border = BorderStroke(
                            1.dp,
                            if (!item.isRead) colors.lime.copy(alpha = 0.5f) else colors.dividerSubtle
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!item.isRead) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(colors.lime)
                                    )
                                }
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = item.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FocusTaskPickerSheet(
    state: DoinUiState,
    use24Hour: Boolean,
    onSelectTask: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = DoinTheme.colors
    val categoriesById = state.data.categories.associateBy { it.id }
    val selectedIso = state.selectedDate.toIsoString()
    val expandedTasks = remember(state.data.tasks, state.selectedDate, state.today) {
        val windowStart = minOf(state.today, state.selectedDate)
        val windowEnd = maxOf(state.today, state.selectedDate).plusDays(7)
        RecurrenceEngine.expandForRange(state.data.tasks, windowStart, windowEnd)
    }
    val dayTasks = expandedTasks
        .filter { it.dateIso == selectedIso && !it.isCompleted }
        .sortedBy { it.startMinute }
    val otherTasks = expandedTasks
        .filter { it.dateIso != selectedIso && !it.isCompleted }
        .sortedWith(compareBy<TaskBlock> { it.dateIso }.thenBy { it.startMinute })

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceStandard,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Choose Focus Task", style = MaterialTheme.typography.titleLarge)

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceActive,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectTask(null) }
            ) {
                Text(
                    text = "Standalone Focus (No linked task)",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(14.dp)
                )
            }

            if (dayTasks.isEmpty() && otherTasks.isEmpty()) {
                Text(
                    text = "No incomplete tasks scheduled yet. You can still run a standalone focus session.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            } else {
                (dayTasks + otherTasks).forEach { task ->
                    val cat = categoriesById[task.categoryId]
                    val isCurrent = state.data.activeTimer.taskId == task.id
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isCurrent) colors.surfaceActive else colors.canvas,
                        border = BorderStroke(1.dp, if (isCurrent) colors.lime else colors.dividerSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectTask(task.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(cat?.let { Color(it.colorHex) } ?: colors.lime)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(task.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${task.dateIso} · ${DoinFormatters.formatTimeRange(task.startMinute, task.endMinute, use24Hour)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CopyDaySheet(
    selectedDate: DoinDate,
    sourceCount: Int,
    tasks: List<TaskBlock>,
    onCopy: (targetDate: DoinDate, replaceExisting: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = DoinTheme.colors
    var targetDate by remember { mutableStateOf(selectedDate.plusDays(1)) }
    var replaceExisting by remember { mutableStateOf(false) }

    val targetExistingCount = tasks.count { it.dateIso == targetDate.toIsoString() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceStandard,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Copy Day Schedule", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Copy $sourceCount block(s) from ${DoinFormatters.formatDayHeaderDate(selectedDate)} to:",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { targetDate = targetDate.minusDays(1) },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.dividerSubtle)
                ) {
                    Text("Prev day", color = colors.textPrimary)
                }
                Text(
                    text = DoinFormatters.formatDayHeaderDate(targetDate),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.limeTextOnSurface
                )
                OutlinedButton(
                    onClick = { targetDate = targetDate.plusDays(1) },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.dividerSubtle)
                ) {
                    Text("Next day", color = colors.textPrimary)
                }
            }

            if (targetExistingCount > 0) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceActive,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Replace $targetExistingCount existing block(s)",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "Off skips identical blocks to avoid duplicates",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                        Switch(
                            checked = replaceExisting,
                            onCheckedChange = { replaceExisting = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onLime,
                                checkedTrackColor = colors.lime
                            )
                        )
                    }
                }
            }

            Button(
                onClick = { onCopy(targetDate, replaceExisting) },
                enabled = sourceCount > 0 && targetDate != selectedDate,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.lime,
                    contentColor = colors.onLime
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Confirm Copy", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplatesSheet(
    selectedDate: DoinDate,
    templates: List<RoutineTemplate>,
    dayHasBlocks: Boolean,
    onApplyTemplate: (templateId: String, replaceExisting: Boolean) -> Unit,
    onSaveCurrentDay: (String) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = DoinTheme.colors
    var replaceExisting by remember { mutableStateOf(false) }
    var pendingApplyTemplate by remember { mutableStateOf<RoutineTemplate?>(null) }
    var newTemplateName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceStandard,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Routine Templates", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Apply a reusable routine to ${DoinFormatters.formatDayHeaderDate(selectedDate)}.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            templates.forEach { tpl ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.surfaceActive,
                    border = BorderStroke(1.dp, colors.dividerSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(tpl.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${tpl.blocks.size} block(s)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (templates.size > 1) {
                                TextButton(onClick = { onDeleteTemplate(tpl.id) }) {
                                    Text("Remove", color = colors.coral)
                                }
                            }
                            Button(
                                onClick = { pendingApplyTemplate = tpl },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.lime,
                                    contentColor = colors.onLime
                                )
                            ) {
                                Text("Apply", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if (dayHasBlocks) {
                HorizontalDivider(thickness = 1.dp, color = colors.dividerSubtle)
                Text("Save current day as template", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newTemplateName,
                        onValueChange = { newTemplateName = it },
                        placeholder = { Text("Template name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.lime,
                            unfocusedBorderColor = colors.dividerSubtle,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        )
                    )
                    Button(
                        onClick = {
                            if (newTemplateName.isNotBlank()) {
                                onSaveCurrentDay(newTemplateName)
                                newTemplateName = ""
                            }
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.lime,
                            contentColor = colors.onLime
                        )
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }

    pendingApplyTemplate?.let { tpl ->
        AlertDialog(
            onDismissRequest = { pendingApplyTemplate = null },
            containerColor = colors.surfaceStandard,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Apply \"${tpl.name}\"?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (dayHasBlocks) {
                            "This day already has scheduled blocks. Choose whether to merge without duplicates or replace the day's blocks."
                        } else {
                            "Add ${tpl.blocks.size} block(s) to ${DoinFormatters.formatDayHeaderDate(selectedDate)}?"
                        }
                    )
                    if (dayHasBlocks) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Replace existing blocks", color = colors.textPrimary)
                            Switch(
                                checked = replaceExisting,
                                onCheckedChange = { replaceExisting = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.onLime,
                                    checkedTrackColor = colors.lime
                                )
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingApplyTemplate = null
                        onApplyTemplate(tpl.id, replaceExisting)
                    }
                ) {
                    Text("Apply", color = colors.limeTextOnSurface, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingApplyTemplate = null }) {
                    Text("Cancel", color = colors.textPrimary)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RescheduleBlockSheet(
    block: TaskBlock,
    use24Hour: Boolean,
    onShiftMinutes: (Int) -> Unit,
    onOpenFullEditor: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = DoinTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceStandard,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Move Time Block", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "${block.title} · ${DoinFormatters.formatTimeRange(block.startMinute, block.endMinute, use24Hour)}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf(-30 to "-30m", -15 to "-15m", 15 to "+15m", 30 to "+30m").forEach { (delta, label) ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.surfaceActive,
                        border = BorderStroke(1.dp, colors.dividerSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { onShiftMinutes(delta) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (delta > 0) colors.limeTextOnSurface else colors.textPrimary
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onOpenFullEditor,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.lime,
                    contentColor = colors.onLime
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Edit Full Details", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditIdentitySheet(
    currentName: String,
    currentSubtitle: String,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = DoinTheme.colors
    var name by remember { mutableStateOf(currentName) }
    var subtitle by remember { mutableStateOf(currentSubtitle) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceStandard,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Edit Local Profile", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Display name") },
                placeholder = { Text("Optional first or full name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.lime,
                    unfocusedBorderColor = colors.dividerSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
            OutlinedTextField(
                value = subtitle,
                onValueChange = { subtitle = it },
                label = { Text("Subtitle") },
                placeholder = { Text("e.g., CS Prep · Local workspace") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.lime,
                    unfocusedBorderColor = colors.dividerSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
            Button(
                onClick = { onSave(name, subtitle) },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.lime,
                    contentColor = colors.onLime
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Save Profile", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditGoalsScheduleSheet(
    focusGoalMinutes: Int,
    wakeUpMinute: Int,
    sleepMinute: Int,
    use24Hour: Boolean,
    onSave: (Int, Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = DoinTheme.colors
    var goalMins by remember { mutableIntStateOf(focusGoalMinutes) }
    var wakeMins by remember { mutableIntStateOf(wakeUpMinute) }
    var sleepMins by remember { mutableIntStateOf(sleepMinute) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceStandard,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Daily Goal & Schedule", style = MaterialTheme.typography.titleLarge)

            StepperRow(
                label = "Daily Focus Goal",
                valueText = DoinFormatters.formatDurationShort(goalMins),
                onMinus = { goalMins = (goalMins - 30).coerceAtLeast(30) },
                onPlus = { goalMins = (goalMins + 30).coerceAtMost(12 * 60) }
            )
            StepperRow(
                label = "Wake Up",
                valueText = DoinFormatters.formatClockTime(wakeMins, use24Hour),
                onMinus = { wakeMins = (wakeMins - 15).coerceAtLeast(0) },
                onPlus = { wakeMins = (wakeMins + 15).coerceAtMost(23 * 60 + 45) }
            )
            StepperRow(
                label = "Sleep",
                valueText = DoinFormatters.formatClockTime(sleepMins, use24Hour),
                onMinus = { sleepMins = (sleepMins - 15).coerceAtLeast(0) },
                onPlus = { sleepMins = (sleepMins + 15).coerceAtMost(23 * 60 + 45) }
            )

            Button(
                onClick = { onSave(goalMins, wakeMins, sleepMins) },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.lime,
                    contentColor = colors.onLime
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Save Schedule", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    val colors = DoinTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceActive,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = colors.textPrimary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onMinus,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.dividerSubtle)
                ) {
                    Text("-", color = colors.textPrimary)
                }
                OutlinedButton(
                    onClick = onPlus,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, colors.dividerSubtle)
                ) {
                    Text("+", color = colors.limeTextOnSurface)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ManageCategoriesSheet(
    categories: List<TaskCategory>,
    onAddCategory: (String, Long) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = DoinTheme.colors
    val paletteChoices = listOf(0xFFB5A2FFL, 0xFF83E8BCL, 0xFF83C9FFL, 0xFFFFAC69L, 0xFFC7F431L, 0xFFFF6868L)
    var newName by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf(paletteChoices.first()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceStandard,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Manage Categories", style = MaterialTheme.typography.titleLarge)

            categories.forEach { cat ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceActive,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(cat.colorHex))
                            )
                            Text(cat.name, style = MaterialTheme.typography.titleMedium)
                        }
                        if (categories.size > 1) {
                            TextButton(onClick = { onDeleteCategory(cat.id) }) {
                                Text("Remove", color = colors.coral)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.dividerSubtle)
            Text("Add category", style = MaterialTheme.typography.titleMedium)

            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                placeholder = { Text("Category name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.lime,
                    unfocusedBorderColor = colors.dividerSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                paletteChoices.forEach { hex ->
                    val isSel = hex == selectedHex
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .clickable { selectedHex = hex }
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSel) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(colors.canvas)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (newName.isNotBlank()) {
                        onAddCategory(newName, selectedHex)
                        newName = ""
                    }
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.lime,
                    contentColor = colors.onLime
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Add Category", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
