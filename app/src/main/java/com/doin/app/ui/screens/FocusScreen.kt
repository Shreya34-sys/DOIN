package com.doin.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.doin.app.domain.TimerEngine
import com.doin.app.domain.RecurrenceEngine
import com.doin.app.model.ActiveTimerState
import com.doin.app.model.FocusMode
import com.doin.app.model.FocusTimerStatus
import com.doin.app.model.TaskCategory
import com.doin.app.ui.components.DoinFormatters
import com.doin.app.ui.components.DurationWheelPicker
import com.doin.app.ui.icons.DoinIcons
import com.doin.app.ui.theme.DoinTheme
import com.doin.app.viewmodel.DoinUiState
import kotlinx.coroutines.flow.StateFlow

@Composable
fun FocusScreen(
    state: DoinUiState,
    nowWallMsFlow: StateFlow<Long>,
    onOpenTaskPicker: () -> Unit,
    onOpenRainUnavailableInfo: () -> Unit,
    onSelectMode: (FocusMode) -> Unit,
    onSetCustomDuration: (hours: Int, minutes: Int, seconds: Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onResetTimer: () -> Unit,
    onFinishFocusSession: () -> Unit,
    onMarkLinkedTaskComplete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DoinTheme.colors
    val activeTimer = state.data.activeTimer
    val linkedTask = activeTimer.taskId?.let { id ->
        RecurrenceEngine.expandForDate(state.data.tasks, state.selectedDate).firstOrNull { it.id == id }
            ?: state.data.tasks.firstOrNull { it.id == id }
    }
    val linkedCategory = linkedTask?.let { t ->
        state.data.categories.firstOrNull { it.id == t.categoryId }
    } ?: TaskCategory.DEFAULT_CATEGORIES.first()

    val todayIso = state.today.toIsoString()
    val todayWorkSessions = remember(state.data.sessions, todayIso) {
        state.data.sessions.filter { it.dateIso == todayIso && it.isCountedWork }
    }
    val todayFocusMinutes = remember(todayWorkSessions) {
        (todayWorkSessions.sumOf { it.durationMs } / 60_000L).toInt()
    }
    val goalMinutes = state.data.profile.focusGoalMinutes.coerceAtLeast(30)
    val goalProgress by animateFloatAsState(
        targetValue = (todayFocusMinutes.toFloat() / goalMinutes.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "focusGoalBar"
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Top task picker + disabled Rain audio chip
        item(key = "focus_top_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.surfaceStandard,
                    border = BorderStroke(1.dp, colors.dividerSubtle),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(role = Role.Button, onClick = onOpenTaskPicker)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (linkedTask != null) Color(linkedCategory.colorHex) else colors.textMuted
                                )
                        )
                        Text(
                            text = linkedTask?.title ?: "Select task",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = DoinIcons.ChevronDown,
                            contentDescription = "Choose task",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Disabled local sound chip (honest limitation when no audio asset is bundled)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.surfaceStandard.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, colors.dividerSubtle),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            role = Role.Button,
                            onClick = onOpenRainUnavailableInfo
                        )
                        .semantics { contentDescription = "Rain sound unavailable" }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = DoinIcons.WaveformIcon,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Rain",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textMuted
                        )
                    }
                }
            }
        }

        // Focus mode chips
        item(key = "focus_mode_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FocusMode.entries.forEach { mode ->
                    val isSelected = activeTimer.mode == mode
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) colors.lime else colors.surfaceStandard,
                        animationSpec = tween(durationMillis = 180),
                        label = "focusModeBg"
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = bg,
                        border = BorderStroke(1.dp, if (isSelected) colors.lime else colors.dividerSubtle),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Tab, onClick = { onSelectMode(mode) })
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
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

        // Centered wheel duration picker (Custom IDLE) or 246 dp circular dial
        item(key = "focus_dial") {
            val showDurationWheel = activeTimer.mode == FocusMode.CUSTOM &&
                activeTimer.status == FocusTimerStatus.IDLE &&
                !activeTimer.hasUnfinishedProgress

            Crossfade(
                targetState = showDurationWheel,
                animationSpec = tween(durationMillis = 180),
                label = "focusPickerOrDial"
            ) { showWheel ->
                if (showWheel) {
                    DurationWheelPicker(
                        hours = activeTimer.customHoursPart,
                        minutes = activeTimer.customMinutesPart,
                        seconds = activeTimer.customSecondsPart,
                        enabled = !activeTimer.hasUnfinishedProgress,
                        onDurationChange = onSetCustomDuration,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val dialSize = min(246.dp, maxWidth * 0.68f)
                        FocusTimerDial(
                            activeTimer = activeTimer,
                            nowWallMsFlow = nowWallMsFlow,
                            dialSize = dialSize
                        )
                    }
                }
            }
        }

        // Reset, Play/Pause, Finish controls
        item(key = "focus_controls") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Reset
                    Surface(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onResetTimer)
                            .semantics { contentDescription = "Reset timer" },
                        shape = CircleShape,
                        color = colors.surfaceStandard,
                        border = BorderStroke(1.dp, colors.dividerSubtle)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DoinIcons.ResetIcon,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Play / Pause 72 dp (disabled when Custom duration is 00:00:00)
                    val isRunning = activeTimer.status == FocusTimerStatus.RUNNING
                    val canPlayOrPause = isRunning ||
                        activeTimer.status == FocusTimerStatus.PAUSED ||
                        activeTimer.canStart
                    Surface(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = canPlayOrPause,
                                role = Role.Button,
                                onClick = onTogglePlayPause
                            )
                            .semantics {
                                contentDescription = when {
                                    isRunning -> "Pause focus timer"
                                    !canPlayOrPause -> "Start focus timer disabled"
                                    else -> "Start focus timer"
                                }
                            },
                        shape = CircleShape,
                        color = if (canPlayOrPause) colors.lime else colors.surfaceStandard,
                        border = if (canPlayOrPause) null else BorderStroke(1.dp, colors.dividerSubtle)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isRunning) DoinIcons.PauseIcon else DoinIcons.PlayOutline,
                                contentDescription = null,
                                tint = if (canPlayOrPause) colors.onLime else colors.textMuted,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // Finish focus session (separate from completing task)
                    val canFinish = activeTimer.hasUnfinishedProgress
                    Surface(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = canFinish,
                                role = Role.Button,
                                onClick = onFinishFocusSession
                            )
                            .semantics { contentDescription = "Finish focus session" },
                        shape = CircleShape,
                        color = colors.surfaceStandard,
                        border = BorderStroke(1.dp, colors.dividerSubtle)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = DoinIcons.CheckIcon,
                                contentDescription = null,
                                tint = if (canFinish) colors.textPrimary else colors.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (linkedTask != null && !linkedTask.isCompleted && activeTimer.status == FocusTimerStatus.IDLE && todayWorkSessions.any { it.taskId == linkedTask.id }) {
                    TextButton(onClick = { onMarkLinkedTaskComplete(linkedTask.id) }) {
                        Text(
                            text = "Mark \"${linkedTask.title}\" complete",
                            color = colors.limeTextOnSurface,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Today's Focus summary card
        item(key = "focus_today_summary") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceStandard,
                border = BorderStroke(1.dp, colors.dividerSubtle)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Today's Focus",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = DoinFormatters.formatDurationPadded(todayFocusMinutes),
                                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                color = colors.textPrimary
                            )
                            Text(
                                text = "/ ${DoinFormatters.formatDurationShort(goalMinutes)} goal",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                        Text(
                            text = "${todayWorkSessions.size} session${if (todayWorkSessions.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.limeTextOnSurface
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(colors.dividerSubtle)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(goalProgress)
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(colors.lime)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusTimerDial(
    activeTimer: ActiveTimerState,
    nowWallMsFlow: StateFlow<Long>,
    dialSize: Dp
) {
    val colors = DoinTheme.colors
    val nowMs by nowWallMsFlow.collectAsState()
    val displaySecs = TimerEngine.displaySeconds(activeTimer, nowMs)
    val rawProgress = TimerEngine.progressFraction(activeTimer, nowMs)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 180),
        label = "focusDialArc"
    )

    val displayText = DoinFormatters.formatTimerClock(displaySecs)
    val subtitle = when (activeTimer.mode) {
        FocusMode.POMODORO -> "Session ${activeTimer.sessionNumber} of ${activeTimer.totalSessionsInCycle}"
        FocusMode.STOPWATCH -> if (activeTimer.status == FocusTimerStatus.PAUSED) "Paused" else "Stopwatch"
        FocusMode.CUSTOM -> "Custom · ${DoinFormatters.formatHmsCompact(activeTimer.customTotalSeconds)}"
        FocusMode.SHORT_BREAK -> "Break · Not counted in focus"
    }

    Box(
        modifier = Modifier.size(dialSize),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 10.dp.toPx()
            drawArc(
                color = colors.surfaceStandard,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animatedProgress > 0f) {
                drawArc(
                    color = colors.lime,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val digitSize = when {
                displayText.length > 5 && dialSize < 235.dp -> 32.sp
                displayText.length > 5 -> 38.sp
                dialSize < 235.dp -> 44.sp
                else -> 50.sp
            }
            Text(
                text = displayText,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = digitSize,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = colors.textPrimary,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
