package com.doin.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doin.app.calendar.PlannerEvent
import com.doin.app.domain.DayConflictReport
import com.doin.app.domain.DoinCalculators
import com.doin.app.domain.FreeTimeSlot
import com.doin.app.domain.RecurrenceEngine
import com.doin.app.model.DoinDate
import com.doin.app.model.FocusTimerStatus
import com.doin.app.model.PlannerViewMode
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.model.TaskPriority
import com.doin.app.model.TaskSortMode
import com.doin.app.ui.components.DoinFormatters
import com.doin.app.ui.components.ExpandableSubtaskList
import com.doin.app.ui.components.PriorityBadge
import com.doin.app.ui.components.SubtaskProgressPill
import com.doin.app.ui.components.TaskSortFilterBar
import com.doin.app.ui.components.WeekDayStrip
import com.doin.app.ui.components.WeekStripStyle
import com.doin.app.ui.components.priorityLabel
import com.doin.app.ui.icons.DoinIcons
import com.doin.app.ui.theme.DoinTheme
import com.doin.app.viewmodel.DoinUiState

private sealed interface PlannerTimelineEntry {
    val sortMinute: Int

    data class CurrentTimeMarker(val minuteOfDay: Int) : PlannerTimelineEntry {
        override val sortMinute: Int get() = minuteOfDay
    }

    data class BlockEntry(val block: TaskBlock) : PlannerTimelineEntry {
        override val sortMinute: Int get() = block.startMinute
    }

    data class EventEntry(val event: PlannerEvent, override val sortMinute: Int) : PlannerTimelineEntry

    data class FreeGapEntry(val slot: FreeTimeSlot) : PlannerTimelineEntry {
        override val sortMinute: Int get() = slot.startMinute
    }
}

@Composable
fun PlannerScreen(
    state: DoinUiState,
    use24Hour: Boolean,
    onSelectDate: (DoinDate) -> Unit,
    onSelectMode: (PlannerViewMode) -> Unit,
    onOpenCopyDay: () -> Unit,
    onOpenTemplates: () -> Unit,
    onEditTask: (TaskBlock) -> Unit,
    onAddTaskAtSlot: (startMinute: Int, endMinute: Int) -> Unit,
    onRescheduleTaskByMinutes: (taskId: String, deltaMinutes: Int) -> Unit,
    onOpenRescheduleSheet: (TaskBlock) -> Unit,
    onToggleSubtaskCompleted: (String, String) -> Unit = { _, _ -> },
    onToggleTaskCompleted: (String) -> Unit = {},
    onSetTaskSortMode: (TaskSortMode) -> Unit = {},
    onSetPriorityFilter: (TaskPriority?) -> Unit = {},
    calendarEvents: Map<DoinDate, List<PlannerEvent>> = emptyMap(),
    targetTask: String? = null,
    onTargetShown: () -> Unit = {},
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
    val conflicts = remember(dayBlocks) {
        DoinCalculators.analyzeDayConflicts(dayBlocks)
    }
    val dayEvents = calendarEvents[state.selectedDate].orEmpty()
    val busyIntervals = remember(dayEvents, state.selectedDate) {
        dayEvents.filterNot { it.allDay }.map {
            it.startOn(state.selectedDate) to it.endOn(state.selectedDate)
        }
    }
    val freeGaps = remember(dayBlocks, busyIntervals) {
        DoinCalculators.computeFreeGaps(dayBlocks, busyIntervals = busyIntervals)
    }

    val weekDotColors = remember(weekDates, weekExpanded, categoriesById, calendarEvents, colors.sky) {
        weekDates.mapNotNull { d ->
            val iso = d.toIsoString()
            val blocks = weekExpanded.filter { it.dateIso == iso }
            if (blocks.isEmpty()) {
                if (d in calendarEvents) iso to colors.sky else null
            } else {
                val hasConflict = DoinCalculators.analyzeDayConflicts(blocks).conflictPairCount > 0
                val firstCat = categoriesById[blocks.first().categoryId]?.colorHex
                iso to if (hasConflict) colors.coral else (firstCat?.let { Color(it) } ?: colors.lime)
            }
        }.toMap()
    }

    val timelineEntries = remember(
        dayBlocks,
        visibleBlocks,
        state.taskSortMode,
        state.priorityFilter,
        dayEvents,
        freeGaps,
        state.selectedDate,
        state.today,
        state.currentMinuteOfDay
    ) {
        if (state.taskSortMode == TaskSortMode.PRIORITY || state.priorityFilter != null) {
            visibleBlocks.map { PlannerTimelineEntry.BlockEntry(it) }
        } else {
            val list = mutableListOf<PlannerTimelineEntry>()
            dayEvents.forEach { event ->
                list.add(PlannerTimelineEntry.EventEntry(event, if (event.allDay) -1 else event.startOn(state.selectedDate)))
            }
            dayBlocks.forEach { list.add(PlannerTimelineEntry.BlockEntry(it)) }
            freeGaps.forEach { list.add(PlannerTimelineEntry.FreeGapEntry(it)) }
            if (state.selectedDate == state.today && dayBlocks.isNotEmpty()) {
                list.add(PlannerTimelineEntry.CurrentTimeMarker(state.currentMinuteOfDay))
            }
            list.sortedWith(
                compareBy<PlannerTimelineEntry> { it.sortMinute }
                    .thenBy {
                        when (it) {
                            is PlannerTimelineEntry.CurrentTimeMarker -> 0
                            is PlannerTimelineEntry.EventEntry -> 1
                            is PlannerTimelineEntry.BlockEntry -> 1
                            is PlannerTimelineEntry.FreeGapEntry -> 2
                        }
                    }
            )
        }
    }

    val routineTitle = state.data.appliedDayRoutines[selectedIso]
        ?: if (state.selectedDate == state.today) "Today's Schedule" else "Day Schedule"

    var showConflictDetails by remember { mutableStateOf(false) }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(targetTask, state.plannerViewMode, timelineEntries) {
        if (targetTask != null && state.plannerViewMode == PlannerViewMode.DAY) {
            val index = timelineEntries.indexOfFirst {
                it is PlannerTimelineEntry.BlockEntry && it.block.id == targetTask
            }
            // Header and day strip precede the timeline.
            if (index >= 0) {
                listState.scrollToItem(index + 2)
                onTargetShown()
            } else if (state.data.tasks.none { it.id == targetTask }) {
                onTargetShown()
            }
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header + Mode Switcher
        item(key = "planner_header") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = DoinFormatters.formatMonthYear(state.selectedDate),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "Planner",
                            style = MaterialTheme.typography.headlineLarge,
                            color = colors.textPrimary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.Button,
                                    onClick = onOpenCopyDay
                                )
                                .semantics { contentDescription = "Copy day schedule" },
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
                                        imageVector = DoinIcons.CopyOutline,
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = colors.surfaceStandard,
                            border = BorderStroke(1.dp, colors.dividerSubtle),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable(role = Role.Button, onClick = onOpenTemplates)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = DoinIcons.BookmarkOutline,
                                    contentDescription = null,
                                    tint = colors.limeTextOnSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Templates",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }

                // Day / Week / Month Segmented Pill
                PlannerModeSegmentedControl(
                    selectedMode = state.plannerViewMode,
                    onSelectMode = onSelectMode
                )
            }
        }

        when (state.plannerViewMode) {
            PlannerViewMode.DAY -> {
                item(key = "planner_day_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        WeekDayStrip(
                            selectedDate = state.selectedDate,
                            dotColorsByDateIso = weekDotColors,
                            onSelectDate = onSelectDate,
                            style = WeekStripStyle.CIRCLE
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (dayEvents.isEmpty()) {
                                    "$routineTitle · ${dayBlocks.size} block${if (dayBlocks.size == 1) "" else "s"}"
                                } else {
                                    "${dayBlocks.size} tasks · ${dayEvents.size} calendar event${if (dayEvents.size == 1) "" else "s"}"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary
                            )

                            if (conflicts.conflictPairCount > 0) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = colors.coral.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, colors.coral),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { showConflictDetails = !showConflictDetails }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = DoinIcons.WarningTriangle,
                                            contentDescription = null,
                                            tint = colors.coral,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${conflicts.conflictPairCount} Conflict${if (conflicts.conflictPairCount == 1) "" else "s"}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.coral
                                        )
                                    }
                                }
                            }
                        }

                        if (showConflictDetails && conflicts.conflictPairCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.coral.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, colors.coral.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Overlapping blocks share scheduled minutes. Tap a block or use its move handle to adjust start/end times.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        if (dayBlocks.isNotEmpty() || state.priorityFilter != null) {
                            TaskSortFilterBar(
                                sortMode = state.taskSortMode,
                                priorityFilter = state.priorityFilter,
                                onSortModeChange = onSetTaskSortMode,
                                onPriorityFilterChange = onSetPriorityFilter
                            )
                        }
                    }
                }

                if (dayBlocks.isEmpty() && dayEvents.isEmpty()) {
                    item(key = "planner_day_empty") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (state.selectedDate == state.today) {
                                CurrentTimeIndicatorRow(
                                    minuteOfDay = state.currentMinuteOfDay,
                                    use24Hour = use24Hour
                                )
                            }
                            FreeGapCapsuleRow(
                                label = "No blocks scheduled yet",
                                actionText = "+ Block",
                                timeLabel = "",
                                onClick = { onAddTaskAtSlot(9 * 60, 10 * 60) }
                            )
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = colors.surfaceStandard,
                                border = BorderStroke(1.dp, colors.dividerSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "Start faster with Templates",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "Apply a reusable routine or copy another day.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    OutlinedButton(
                                        onClick = onOpenTemplates,
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, colors.dividerSubtle)
                                    ) {
                                        Text("Browse", color = colors.limeTextOnSurface)
                                    }
                                }
                            }
                        }
                    }
                } else if (timelineEntries.isEmpty()) {
                    item(key = "planner_filtered_empty") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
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
                                        "No ${priorityLabel(activeFilter)} blocks"
                                    } else {
                                        "No matching blocks"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                OutlinedButton(
                                    onClick = { onSetPriorityFilter(null) },
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, colors.dividerSubtle)
                                ) {
                                    Text("Show all blocks", color = colors.limeTextOnSurface)
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = timelineEntries,
                        key = { entry ->
                            when (entry) {
                                is PlannerTimelineEntry.EventEntry -> "cal_${entry.event.key}"
                                is PlannerTimelineEntry.BlockEntry -> "blk_${entry.block.id}"
                                is PlannerTimelineEntry.FreeGapEntry -> "gap_${entry.slot.startMinute}_${entry.slot.endMinute}"
                                is PlannerTimelineEntry.CurrentTimeMarker -> "now_marker"
                            }
                        }
                    ) { entry ->
                        when (entry) {
                            is PlannerTimelineEntry.EventEntry -> CalendarEventRow(entry.event, use24Hour)
                            is PlannerTimelineEntry.CurrentTimeMarker -> {
                                CurrentTimeIndicatorRow(
                                    minuteOfDay = entry.minuteOfDay,
                                    use24Hour = use24Hour
                                )
                            }
                            is PlannerTimelineEntry.FreeGapEntry -> {
                                val slot = entry.slot
                                FreeGapCapsuleRow(
                                    timeLabel = DoinFormatters.formatClockTime(slot.startMinute, use24Hour),
                                    label = "${DoinFormatters.formatDurationPadded(slot.durationMinutes)} Free",
                                    actionText = "+ Block",
                                    onClick = { onAddTaskAtSlot(slot.startMinute, slot.endMinute) }
                                )
                            }
                            is PlannerTimelineEntry.BlockEntry -> {
                                val block = entry.block
                                val cat = categoriesById[block.categoryId] ?: TaskCategory.DEFAULT_CATEGORIES.first()
                                val overlapMins = conflicts.overlapMinutesByBlockId[block.id] ?: 0
                                val isActive = state.data.activeTimer.taskId == block.id &&
                                    state.data.activeTimer.status != FocusTimerStatus.IDLE
                                PlannerBlockRow(
                                    block = block,
                                    category = cat,
                                    use24Hour = use24Hour,
                                    overlapMinutes = overlapMins,
                                    isActiveBlock = isActive,
                                    isRunning = isActive && state.data.activeTimer.status == FocusTimerStatus.RUNNING,
                                    onClick = { onEditTask(block) },
                                    onDragShiftMinutes = { delta -> onRescheduleTaskByMinutes(block.id, delta) },
                                    onToggleSubtask = { subId -> onToggleSubtaskCompleted(block.id, subId) },
                                    onOpenMoveSheet = { onOpenRescheduleSheet(block) }
                                )
                            }
                        }
                    }

                    item(key = "planner_add_bottom") {
                        val lastEnd = maxOf(dayBlocks.maxOfOrNull { it.endMinute } ?: 0,
                            busyIntervals.maxOfOrNull { it.second } ?: 0).takeIf { it > 0 } ?: (9 * 60)
                        val suggestedStart = lastEnd.coerceAtMost(23 * 60)
                        val suggestedEnd = (suggestedStart + 60).coerceAtMost(24 * 60)
                        FreeGapCapsuleRow(
                            timeLabel = DoinFormatters.formatClockTime(suggestedStart, use24Hour),
                            label = "Add another time block",
                            actionText = "+ Block",
                            onClick = { onAddTaskAtSlot(suggestedStart, suggestedEnd) }
                        )
                    }
                }
            }

            PlannerViewMode.WEEK -> {
                item(key = "planner_week_nav") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val weekDates = state.selectedDate.weekDates()
                        Text(
                            text = "${weekDates.first().shortMonthName()} ${weekDates.first().dayOfMonth} – ${weekDates.last().shortMonthName()} ${weekDates.last().dayOfMonth}",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = colors.surfaceStandard,
                                border = BorderStroke(1.dp, colors.dividerSubtle),
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { onSelectDate(state.selectedDate.minusDays(7)) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = DoinIcons.ChevronLeft,
                                        contentDescription = "Previous week",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = colors.surfaceStandard,
                                border = BorderStroke(1.dp, colors.dividerSubtle),
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { onSelectDate(state.selectedDate.plusDays(7)) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = DoinIcons.ChevronRight,
                                        contentDescription = "Next week",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                items(
                    items = weekDates,
                    key = { it.toIsoString() }
                ) { day ->
                    val iso = day.toIsoString()
                    val blocks = weekExpanded.filter { it.dateIso == iso }
                    val events = calendarEvents[day].orEmpty()
                    val dayConflicts = DoinCalculators.analyzeDayConflicts(blocks)
                    val totalMins = blocks.sumOf { it.durationMinutes }
                    val isSelected = day == state.selectedDate

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                onSelectDate(day)
                                onSelectMode(PlannerViewMode.DAY)
                            },
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSelected) colors.surfaceActive else colors.surfaceStandard,
                        border = BorderStroke(
                            width = 1.dp,
                            color = when {
                                dayConflicts.conflictPairCount > 0 -> colors.coral
                                isSelected -> colors.lime
                                else -> colors.dividerSubtle
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "${day.fullDayName()}, ${day.shortMonthName()} ${day.dayOfMonth}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (blocks.isEmpty()) {
                                        if (events.isEmpty()) "No blocks scheduled" else "Calendar only"
                                    } else {
                                        "${blocks.size} block(s) · ${DoinFormatters.formatDurationPadded(totalMins)}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                                events.forEach { CalendarEventRow(it, use24Hour) }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (dayConflicts.conflictPairCount > 0) {
                                    Text(
                                        text = "${dayConflicts.conflictPairCount} conflict",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.coral
                                    )
                                }
                                Icon(
                                    imageVector = DoinIcons.ChevronRight,
                                    contentDescription = "Open day",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            PlannerViewMode.MONTH -> {
                item(key = "planner_month_grid") {
                    PlannerMonthGrid(
                        eventDays = calendarEvents.keys,
                        selectedDate = state.selectedDate,
                        today = state.today,
                        tasks = state.data.tasks,
                        onNavigateMonth = { delta -> onSelectDate(state.selectedDate.plusMonths(delta)) },
                        onSelectDay = { date ->
                            onSelectDate(date)
                            onSelectMode(PlannerViewMode.DAY)
                        }
                    )
                }
                val monthEvents = calendarEvents.entries
                    .filter { it.key.month == state.selectedDate.month && it.key.year == state.selectedDate.year }
                    .sortedBy { it.key }
                    .flatMap { it.value }.distinctBy { it.key }
                items(monthEvents, key = { "month_event_${it.key}" }) { CalendarEventRow(it, use24Hour, true) }
            }
        }
    }
}

@Composable
private fun CalendarEventRow(event: PlannerEvent, use24Hour: Boolean, showDate: Boolean = false) {
    val colors = DoinTheme.colors
    fun DoinDate.short() = "${shortMonthName()} $dayOfMonth"
    val range = if (event.firstDay == event.lastDay) event.firstDay.short()
        else "${event.firstDay.short()} – ${event.lastDay.short()}"
    val time = when {
        event.allDay -> if (showDate || event.firstDay != event.lastDay) "$range · All day" else "All day"
        event.firstDay != event.lastDay ->
            "${event.firstDay.short()} ${DoinFormatters.formatClockTime(event.startMinute, use24Hour)} – " +
                "${event.lastDay.short()} ${DoinFormatters.formatClockTime(event.endMinute, use24Hour)}"
        else -> (if (showDate) "$range · " else "") +
            DoinFormatters.formatTimeRange(event.startMinute, event.endMinute, use24Hour)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        color = colors.sky.copy(alpha = 0.10f), border = BorderStroke(1.dp, colors.sky.copy(alpha = 0.35f))
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(DoinIcons.CalendarOutline, "Google Calendar", tint = colors.sky, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(event.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(time, style = MaterialTheme.typography.labelLarge, color = colors.sky)
                if (event.location.isNotBlank()) {
                    Text(event.location, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun PlannerModeSegmentedControl(
    selectedMode: PlannerViewMode,
    onSelectMode: (PlannerViewMode) -> Unit
) {
    val colors = DoinTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = colors.surfaceStandard,
        border = BorderStroke(1.dp, colors.dividerSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            PlannerViewMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                val bg by animateColorAsState(
                    targetValue = if (isSelected) colors.lime else Color.Transparent,
                    animationSpec = tween(durationMillis = 180),
                    label = "plannerSegBg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .clickable(role = Role.Tab, onClick = { onSelectMode(mode) }),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) colors.onLime else colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentTimeIndicatorRow(
    minuteOfDay: Int,
    use24Hour: Boolean
) {
    val colors = DoinTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = DoinFormatters.formatClockTime(minuteOfDay, use24Hour),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = colors.limeTextOnSurface,
            modifier = Modifier.width(68.dp)
        )
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(colors.lime)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(2.dp)
                .background(colors.lime)
        )
    }
}

@Composable
private fun PlannerBlockRow(
    block: TaskBlock,
    category: TaskCategory,
    use24Hour: Boolean,
    overlapMinutes: Int,
    isActiveBlock: Boolean,
    isRunning: Boolean,
    onClick: () -> Unit,
    onDragShiftMinutes: (Int) -> Unit,
    onToggleSubtask: (String) -> Unit,
    onOpenMoveSheet: () -> Unit
) {
    val colors = DoinTheme.colors
    val hasConflict = overlapMinutes > 0
    val catColor = Color(category.colorHex)

    val cardColor = when {
        isActiveBlock -> colors.surfaceActive
        else -> colors.surfaceStandard
    }
    val borderColor = when {
        hasConflict -> colors.coral
        isActiveBlock -> colors.lime
        else -> colors.dividerSubtle
    }
    val borderWidth = if (hasConflict || isActiveBlock) 1.5.dp else 1.dp

    val statusSubtitle = when {
        isRunning -> "In progress"
        isActiveBlock -> "Paused"
        block.isCalendarImported -> "Google Calendar"
        block.isRecurring -> "Recurring"
        else -> category.name
    }

    var accumulatedDragPx by remember(block.id) { mutableFloatStateOf(0f) }
    var expanded by remember(block.id) { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = DoinFormatters.formatClockTime(block.startMinute, use24Hour),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = if (isActiveBlock) colors.limeTextOnSurface else colors.textSecondary,
            modifier = Modifier
                .width(68.dp)
                .padding(top = 14.dp)
        )

        Surface(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .clickable(onClick = onClick),
            shape = RoundedCornerShape(20.dp),
            color = cardColor,
            border = BorderStroke(borderWidth, borderColor)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (isActiveBlock) colors.lime else catColor)
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = block.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                textDecoration = if (block.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            color = if (block.isCompleted) colors.textSecondary else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (hasConflict) {
                            Text(
                                text = "${overlapMinutes}m overlap",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.coral
                            )
                        }
                    }

                    Text(
                        text = "${DoinFormatters.formatTimeRange(block.startMinute, block.endMinute, use24Hour)} · $statusSubtitle",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isActiveBlock) colors.limeTextOnSurface else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (block.priority != TaskPriority.NONE || block.hasSubtasks) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PriorityBadge(priority = block.priority)
                            if (block.hasSubtasks) {
                                SubtaskProgressPill(
                                    completedCount = block.completedSubtasksCount,
                                    totalCount = block.subtasks.size,
                                    percent = block.subtaskProgressPercent,
                                    expanded = expanded,
                                    onToggleExpand = { expanded = !expanded }
                                )
                            }
                        }
                        if (block.hasSubtasks) {
                            ExpandableSubtaskList(
                                expanded = expanded,
                                subtasks = block.subtasks,
                                progressPercent = block.subtaskProgressPercent,
                                onToggleSubtask = onToggleSubtask
                            )
                        }
                    }
                }

                // Trailing contextual icon (supports vertical drag OR tap to reschedule)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .pointerInput(block.id) {
                            detectVerticalDragGestures(
                                onDragEnd = { accumulatedDragPx = 0f },
                                onDragCancel = { accumulatedDragPx = 0f }
                            ) { _, dragAmount ->
                                accumulatedDragPx += dragAmount
                                val stepPx = 36f
                                if (accumulatedDragPx >= stepPx) {
                                    accumulatedDragPx -= stepPx
                                    onDragShiftMinutes(15)
                                } else if (accumulatedDragPx <= -stepPx) {
                                    accumulatedDragPx += stepPx
                                    onDragShiftMinutes(-15)
                                }
                            }
                        }
                        .clickable(
                            role = Role.Button,
                            onClick = onOpenMoveSheet
                        )
                        .semantics {
                            contentDescription = "Reschedule ${block.title}"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val trailingIcon = when {
                        block.isCalendarImported -> DoinIcons.CalendarOutline
                        block.isRecurring -> DoinIcons.RepeatIcon
                        else -> DoinIcons.DragHandle
                    }
                    val trailingTint = when {
                        block.isCalendarImported -> colors.sky
                        else -> colors.textSecondary
                    }
                    Icon(
                        imageVector = trailingIcon,
                        contentDescription = null,
                        tint = trailingTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FreeGapCapsuleRow(
    timeLabel: String,
    label: String,
    actionText: String,
    onClick: () -> Unit
) {
    val colors = DoinTheme.colors
    val dashColor = colors.dividerSubtle
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = timeLabel,
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = colors.textSecondary,
            modifier = Modifier.width(68.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(50))
                .drawBehind {
                    drawRoundRect(
                        color = dashColor,
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        style = Stroke(
                            width = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                        )
                    )
                }
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.limeTextOnSurface
                )
            }
        }
    }
}

@Composable
private fun PlannerMonthGrid(
    eventDays: Set<DoinDate>,
    selectedDate: DoinDate,
    today: DoinDate,
    tasks: List<TaskBlock>,
    onNavigateMonth: (Int) -> Unit,
    onSelectDay: (DoinDate) -> Unit
) {
    val colors = DoinTheme.colors
    val gridDates = remember(selectedDate.year, selectedDate.month) {
        selectedDate.monthGridDates()
    }
    val expandedGridTasks = remember(tasks, gridDates) {
        RecurrenceEngine.expandForRange(tasks, gridDates.first(), gridDates.last())
    }
    val weeks = remember(gridDates) { gridDates.chunked(7) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceStandard,
        border = BorderStroke(1.dp, colors.dividerSubtle)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = DoinFormatters.formatMonthYear(selectedDate),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceActive,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { onNavigateMonth(-1) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DoinIcons.ChevronLeft,
                                contentDescription = "Previous month",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceActive,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { onNavigateMonth(1) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DoinIcons.ChevronRight,
                                contentDescription = "Next month",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { letter ->
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            weeks.forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    week.forEach { date ->
                        val inMonth = date.month == selectedDate.month
                        val isSelected = date == selectedDate
                        val isToday = date == today
                        val iso = date.toIsoString()
                        val dayTasks = expandedGridTasks.filter { it.dateIso == iso }
                        val hasConflict = DoinCalculators.analyzeDayConflicts(dayTasks).conflictPairCount > 0

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        isSelected -> colors.lime
                                        isToday -> colors.surfaceActive
                                        else -> Color.Transparent
                                    }
                                )
                                .clickable { onSelectDay(date) }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = when {
                                    isSelected -> colors.onLime
                                    inMonth -> colors.textPrimary
                                    else -> colors.textMuted
                                }
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                modifier = Modifier.height(if (eventDays.isEmpty()) 5.dp else 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (date in eventDays) {
                                    Icon(DoinIcons.CalendarOutline, "Calendar events", modifier = Modifier.size(13.dp)
                                        .background(colors.canvas, RoundedCornerShape(3.dp)), tint = colors.sky)
                                }
                                if (dayTasks.isNotEmpty()) {
                                    val dot = when {
                                        isSelected -> colors.onLime
                                        hasConflict -> colors.coral
                                        else -> colors.lime
                                    }
                                    Box(Modifier.size(5.dp).clip(CircleShape).background(dot))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
