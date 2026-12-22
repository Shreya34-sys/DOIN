package com.doin.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doin.app.domain.DailyProgressSummary
import com.doin.app.domain.DoinCalculators
import com.doin.app.domain.RecurrenceEngine
import com.doin.app.domain.TimerEngine
import com.doin.app.model.ActiveTimerState
import com.doin.app.model.DoinDate
import com.doin.app.model.FocusTimerStatus
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.model.TaskPriority
import com.doin.app.model.TaskSortMode
import com.doin.app.ui.components.DoinFormatters
import com.doin.app.ui.components.ExpandableSubtaskList
import com.doin.app.ui.components.IncompleteSubtasksConfirmDialog
import com.doin.app.ui.components.PriorityBadge
import com.doin.app.ui.components.SubtaskProgressPill
import com.doin.app.ui.components.TaskSortFilterBar
import com.doin.app.ui.components.WeekDayStrip
import com.doin.app.ui.components.WeekStripStyle
import com.doin.app.ui.components.priorityLabel
import com.doin.app.ui.icons.DoinIcons
import com.doin.app.ui.icons.DoinLogoMark
import com.doin.app.ui.theme.DoinTheme
import com.doin.app.viewmodel.DoinUiState
import kotlinx.coroutines.flow.StateFlow

@Composable
fun HomeScreen(
    state: DoinUiState,
    nowWallMsFlow: StateFlow<Long>,
    use24Hour: Boolean,
    onSelectDate: (DoinDate) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenFullPlanner: () -> Unit,
    onOpenFocus: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onCompleteActiveTask: () -> Unit,
    onStartTaskFocus: (String) -> Unit,
    onToggleTaskCompleted: (String) -> Unit,
    onToggleSubtaskCompleted: (String, String) -> Unit = { _, _ -> },
    onSetTaskSortMode: (TaskSortMode) -> Unit = {},
    onSetPriorityFilter: (TaskPriority?) -> Unit = {},
    onEditTask: (TaskBlock) -> Unit,
    onAddTaskClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DoinTheme.colors
    val selectedIso = state.selectedDate.toIsoString()
    val categoriesById = remember(state.data.categories) {
        state.data.categories.associateBy { it.id }
    }
    val weekDates = remember(state.selectedDate) { state.selectedDate.weekDates() }
    val weekExpanded = remember(state.data.tasks, weekDates) {
        RecurrenceEngine.expandForRange(state.data.tasks, weekDates.first(), weekDates.last())
    }
    val dayBlocks = remember(weekExpanded, selectedIso) {
        weekExpanded
            .filter { it.dateIso == selectedIso }
            .sortedWith(compareBy<TaskBlock> { it.startMinute }.thenBy { it.endMinute })
    }
    val visibleBlocks = remember(dayBlocks, state.priorityFilter, state.taskSortMode) {
        val filtered = if (state.priorityFilter == null) {
            dayBlocks
        } else {
            dayBlocks.filter { it.priority == state.priorityFilter }
        }
        when (state.taskSortMode) {
            TaskSortMode.CHRONOLOGICAL -> filtered.sortedWith(
                compareBy<TaskBlock> { it.startMinute }.thenBy { it.endMinute }
            )
            TaskSortMode.PRIORITY -> filtered.sortedWith(
                compareBy<TaskBlock> { it.priority.sortRank }
                    .thenBy { it.startMinute }
                    .thenBy { it.endMinute }
            )
        }
    }
    val daySessions = remember(state.data.sessions, selectedIso) {
        state.data.sessions.filter { it.dateIso == selectedIso }
    }
    val progress = remember(state.selectedDate, state.today, dayBlocks, daySessions) {
        DoinCalculators.computeDailyProgress(
            date = state.selectedDate,
            today = state.today,
            blocksForDate = dayBlocks,
            sessionsForDate = daySessions
        )
    }

    val weekDotColors = remember(weekDates, weekExpanded, categoriesById) {
        weekDates.mapNotNull { d ->
            val iso = d.toIsoString()
            val firstTask = weekExpanded.firstOrNull { it.dateIso == iso }
            if (firstTask != null) {
                val catColor = categoriesById[firstTask.categoryId]?.colorHex
                iso to (catColor?.let { Color(it) } ?: colors.lime)
            } else {
                null
            }
        }.toMap()
    }

    val activeTimer = state.data.activeTimer
    val activeLinkedTask = activeTimer.taskId?.let { id ->
        weekExpanded.firstOrNull { it.id == id } ?: state.data.tasks.firstOrNull { it.id == id }
    }
    var pendingCompleteTask by remember { mutableStateOf<TaskBlock?>(null) }
    val upNextTask = remember(dayBlocks) {
        dayBlocks.firstOrNull { !it.isCompleted }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = 88.dp // Leave the last task above the floating Add task button.
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Top Brand + Notification + Avatar Bar
        item(key = "home_header") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DoinLogoMark(color = colors.lime, size = 26.dp)
                        Text(
                            text = "DOIN",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.4.sp
                            ),
                            color = colors.textPrimary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.Button,
                                    onClick = onOpenNotifications
                                )
                                .semantics {
                                    contentDescription = if (state.unreadNotificationCount > 0) {
                                        "Notifications, ${state.unreadNotificationCount} unread"
                                    } else {
                                        "Notifications"
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier.size(42.dp),
                                shape = CircleShape,
                                color = colors.surfaceStandard,
                                border = BorderStroke(1.dp, colors.dividerSubtle)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = DoinIcons.BellOutline,
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            if (state.unreadNotificationCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 6.dp, end = 6.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(colors.lime)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.Button,
                                    onClick = onOpenProfile
                                )
                                .semantics { contentDescription = "Open Profile" },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier.size(42.dp),
                                shape = CircleShape,
                                color = colors.surfaceActive,
                                border = BorderStroke(1.dp, colors.dividerSubtle)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = state.data.profile.initials,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = DoinFormatters.formatDayHeaderDate(state.selectedDate),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Text(
                        text = DoinFormatters.timeOfDayGreeting(
                            hourOfDay = state.currentHourOfDay,
                            firstName = state.data.profile.firstNameOrNull
                        ),
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.textPrimary
                    )
                }

                WeekDayStrip(
                    selectedDate = state.selectedDate,
                    dotColorsByDateIso = weekDotColors,
                    onSelectDate = onSelectDate,
                    style = WeekStripStyle.CAPSULE
                )
            }
        }

        // Daily Progress Card
        item(key = "daily_progress") {
            DailyProgressCard(summary = progress)
        }

        // Now Doing / Up Next Card
        item(key = "now_doing") {
            NowDoingCard(
                activeTimer = activeTimer,
                activeTask = activeLinkedTask,
                upNextTask = upNextTask,
                categoriesById = categoriesById,
                nowWallMsFlow = nowWallMsFlow,
                use24Hour = use24Hour,
                onOpenFocus = onOpenFocus,
                onTogglePlayPause = onTogglePlayPause,
                onCompleteActiveTask = {
                    if (activeLinkedTask != null && !activeLinkedTask.isCompleted && activeLinkedTask.hasIncompleteSubtasks) {
                        pendingCompleteTask = activeLinkedTask
                    } else {
                        onCompleteActiveTask()
                    }
                },
                onStartTaskFocus = onStartTaskFocus,
                onAddTaskClick = onAddTaskClick
            )
        }

        // Today's Timeline Header
        item(key = "timeline_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.selectedDate == state.today) {
                        "Today's Timeline"
                    } else {
                        "${state.selectedDate.shortMonthName()} ${state.selectedDate.dayOfMonth} Timeline"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenFullPlanner)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Full Planner",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.limeTextOnSurface
                    )
                }
            }
        }

        if (dayBlocks.isNotEmpty() || state.priorityFilter != null) {
            item(key = "timeline_sort_filter") {
                TaskSortFilterBar(
                    sortMode = state.taskSortMode,
                    priorityFilter = state.priorityFilter,
                    onSortModeChange = onSetTaskSortMode,
                    onPriorityFilterChange = onSetPriorityFilter
                )
            }
        }

        if (dayBlocks.isEmpty()) {
            item(key = "timeline_empty") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceStandard,
                    border = BorderStroke(1.dp, colors.dividerSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No tasks scheduled",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Tap the + button to add a task block for ${state.selectedDate.shortMonthName()} ${state.selectedDate.dayOfMonth}, or open Full Planner to apply a routine template.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
            }
        } else if (visibleBlocks.isEmpty()) {
            item(key = "timeline_filtered_empty") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surfaceStandard,
                    border = BorderStroke(1.dp, colors.dividerSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val activeFilter = state.priorityFilter
                        Text(
                            text = if (activeFilter != null) {
                                "No ${priorityLabel(activeFilter)} tasks"
                            } else {
                                "No matching tasks"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Try clearing the priority filter to view all ${dayBlocks.size} scheduled tasks.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        OutlinedButton(
                            onClick = { onSetPriorityFilter(null) },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, colors.dividerSubtle)
                        ) {
                            Text("Show all tasks", color = colors.limeTextOnSurface)
                        }
                    }
                }
            }
        } else {
            itemsIndexed(
                items = visibleBlocks,
                key = { _, item -> item.id }
            ) { index, task ->
                val category = categoriesById[task.categoryId] ?: TaskCategory.DEFAULT_CATEGORIES.first()
                TimelineRow(
                    task = task,
                    category = category,
                    use24Hour = use24Hour,
                    isActiveTask = activeTimer.taskId == task.id && activeTimer.status == FocusTimerStatus.RUNNING,
                    showDivider = index < visibleBlocks.lastIndex,
                    onClickRow = { onEditTask(task) },
                    onToggleComplete = {
                        if (!task.isCompleted && task.hasIncompleteSubtasks) {
                            pendingCompleteTask = task
                        } else {
                            onToggleTaskCompleted(task.id)
                        }
                    },
                    onToggleSubtask = { subId -> onToggleSubtaskCompleted(task.id, subId) },
                    onStartFocus = { onStartTaskFocus(task.id) }
                )
            }
        }
    }

    pendingCompleteTask?.let { taskToConfirm ->
        IncompleteSubtasksConfirmDialog(
            task = taskToConfirm,
            onConfirmComplete = {
                val isActive = activeLinkedTask?.id == taskToConfirm.id
                pendingCompleteTask = null
                if (isActive) onCompleteActiveTask() else onToggleTaskCompleted(taskToConfirm.id)
            },
            onDismiss = { pendingCompleteTask = null }
        )
    }
}

@Composable
private fun DailyProgressCard(summary: DailyProgressSummary) {
    val colors = DoinTheme.colors
    val animatedFraction by animateFloatAsState(
        targetValue = (summary.completionPercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "dailyProgressArc"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceStandard,
        border = BorderStroke(1.dp, colors.dividerSubtle)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Daily Progress",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${summary.completionPercent}%",
                            style = MaterialTheme.typography.displayMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = summary.statusLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (summary.totalCount > 0) colors.limeTextOnSurface else colors.textSecondary,
                            modifier = Modifier.padding(bottom = 5.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier.size(56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokePx = 6.dp.toPx()
                            drawArc(
                                color = colors.dividerSubtle,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                            if (animatedFraction > 0f) {
                                drawArc(
                                    color = colors.lime,
                                    startAngle = -90f,
                                    sweepAngle = 360f * animatedFraction,
                                    useCenter = false,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                            }
                        }
                    }
                    Icon(
                        imageVector = DoinIcons.BoltOutline,
                        contentDescription = null,
                        tint = colors.limeTextOnSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.dividerSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ProgressMetricColumn(
                    value = summary.completedCount.toString(),
                    label = "Done",
                    valueColor = colors.textPrimary
                )
                ProgressMetricColumn(
                    value = summary.remainingCount.toString(),
                    label = "Left",
                    valueColor = colors.textPrimary
                )
                ProgressMetricColumn(
                    value = DoinFormatters.formatDurationPadded(summary.trackedMinutes),
                    label = "Tracked",
                    valueColor = colors.limeTextOnSurface
                )
            }
        }
    }
}

@Composable
private fun ProgressMetricColumn(
    value: String,
    label: String,
    valueColor: Color
) {
    val colors = DoinTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = valueColor
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun NowDoingCard(
    activeTimer: ActiveTimerState,
    activeTask: TaskBlock?,
    upNextTask: TaskBlock?,
    categoriesById: Map<String, TaskCategory>,
    nowWallMsFlow: StateFlow<Long>,
    use24Hour: Boolean,
    onOpenFocus: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onCompleteActiveTask: () -> Unit,
    onStartTaskFocus: (String) -> Unit,
    onAddTaskClick: () -> Unit
) {
    val colors = DoinTheme.colors
    val hasActive = activeTimer.status != FocusTimerStatus.IDLE
    val borderColor by animateColorAsState(
        targetValue = if (activeTimer.status == FocusTimerStatus.RUNNING) {
            colors.lime.copy(alpha = 0.45f)
        } else {
            colors.dividerSubtle
        },
        animationSpec = tween(durationMillis = 200),
        label = "nowDoingBorder"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onOpenFocus),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceActive,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (hasActive) {
                val category = activeTask?.categoryId?.let { categoriesById[it] }
                val badgeText = if (activeTimer.mode.isBreak) {
                    "SHORT BREAK"
                } else {
                    val catName = category?.name?.uppercase() ?: activeTimer.mode.label.uppercase()
                    val statusTag = if (activeTimer.status == FocusTimerStatus.PAUSED) "PAUSED" else "NOW DOING"
                    "$statusTag · $catName"
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(colors.lime)
                            )
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.limeTextOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Text(
                            text = activeTask?.title ?: "${activeTimer.mode.label} Session",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = if (activeTask != null) {
                                DoinFormatters.formatTimeRange(
                                    activeTask.startMinute,
                                    activeTask.endMinute,
                                    use24Hour
                                )
                            } else {
                                "Session ${activeTimer.sessionNumber} of ${activeTimer.totalSessionsInCycle}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }

                    NowDoingTimerReadout(
                        activeTimer = activeTimer,
                        nowWallMsFlow = nowWallMsFlow
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onTogglePlayPause,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.dividerSubtle),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.surfaceStandard,
                            contentColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        val isRunning = activeTimer.status == FocusTimerStatus.RUNNING
                        Icon(
                            imageVector = if (isRunning) DoinIcons.PauseIcon else DoinIcons.PlayOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isRunning) "Pause" else "Resume",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Button(
                        onClick = onCompleteActiveTask,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.lime,
                            contentColor = colors.onLime
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = DoinIcons.CheckCircleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Complete",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            } else if (upNextTask != null) {
                val category = categoriesById[upNextTask.categoryId]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(category?.let { Color(it.colorHex) } ?: colors.lime)
                            )
                            Text(
                                text = "UP NEXT · ${(category?.name ?: "TASK").uppercase()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                        Text(
                            text = upNextTask.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = DoinFormatters.formatTimeRange(
                                upNextTask.startMinute,
                                upNextTask.endMinute,
                                use24Hour
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = { onStartTaskFocus(upNextTask.id) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.lime,
                            contentColor = colors.onLime
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = DoinIcons.PlayOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Start", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onOpenFocus,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, colors.dividerSubtle),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.surfaceStandard,
                            contentColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(text = "Open Focus", style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "READY TO FOCUS",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.limeTextOnSurface
                    )
                    Text(
                        text = "No active task yet",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Add your first task block or start a standalone timer in Focus.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
                Button(
                    onClick = onAddTaskClick,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.lime,
                        contentColor = colors.onLime
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = DoinIcons.PlusIcon,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Add First Task", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun NowDoingTimerReadout(
    activeTimer: ActiveTimerState,
    nowWallMsFlow: StateFlow<Long>
) {
    val colors = DoinTheme.colors
    val nowMs by nowWallMsFlow.collectAsState()
    val seconds = TimerEngine.displaySeconds(activeTimer, nowMs)
    val timerText = DoinFormatters.formatTimerClock(seconds)
    Text(
        text = timerText,
        style = MaterialTheme.typography.headlineMedium.copy(
            fontSize = if (timerText.length > 5) 21.sp else 26.sp,
            fontWeight = FontWeight.Bold,
            fontFeatureSettings = "tnum"
        ),
        color = colors.textPrimary,
        maxLines = 1
    )
}

@Composable
private fun TimelineRow(
    task: TaskBlock,
    category: TaskCategory,
    use24Hour: Boolean,
    isActiveTask: Boolean,
    showDivider: Boolean,
    onClickRow: () -> Unit,
    onToggleComplete: () -> Unit,
    onToggleSubtask: (String) -> Unit,
    onStartFocus: () -> Unit
) {
    val colors = DoinTheme.colors
    val catColor = Color(category.colorHex)
    var expanded by remember(task.id) { mutableStateOf(false) }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onClickRow)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = DoinFormatters.formatClockTime(task.startMinute, use24Hour),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                color = colors.textSecondary,
                modifier = Modifier.width(68.dp)
            )

            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(catColor)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (task.isCompleted) colors.textSecondary else colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${DoinFormatters.formatDurationShort(task.durationMinutes)} · ${category.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (task.priority != TaskPriority.NONE || task.hasSubtasks) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PriorityBadge(priority = task.priority)
                        if (task.hasSubtasks) {
                            SubtaskProgressPill(
                                completedCount = task.completedSubtasksCount,
                                totalCount = task.subtasks.size,
                                percent = task.subtaskProgressPercent,
                                expanded = expanded,
                                onToggleExpand = { expanded = !expanded }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (task.isCompleted) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClick = onToggleComplete
                        )
                        .semantics { contentDescription = "Reopen ${task.title}" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = DoinIcons.CheckCircleOutline,
                        contentDescription = null,
                        tint = colors.limeTextOnSurface,
                        modifier = Modifier.size(26.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Button,
                            onClick = onStartFocus
                        )
                        .semantics { contentDescription = "Start focus on ${task.title}" },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isActiveTask) colors.lime else colors.surfaceStandard)
                            .border(
                                width = 1.dp,
                                color = if (isActiveTask) colors.lime else colors.dividerSubtle,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isActiveTask) DoinIcons.PauseIcon else DoinIcons.PlayOutline,
                            contentDescription = null,
                            tint = if (isActiveTask) colors.onLime else colors.textPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        if (task.hasSubtasks) {
            ExpandableSubtaskList(
                expanded = expanded,
                subtasks = task.subtasks,
                progressPercent = task.subtaskProgressPercent,
                onToggleSubtask = onToggleSubtask,
                modifier = Modifier.padding(start = 88.dp, end = 12.dp)
            )
        }

        if (showDivider) {
            HorizontalDivider(thickness = 1.dp, color = colors.dividerSubtle.copy(alpha = 0.7f))
        }
    }
}
