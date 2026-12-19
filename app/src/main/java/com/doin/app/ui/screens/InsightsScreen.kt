package com.doin.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.unit.sp
import com.doin.app.domain.CategoryBreakdownSlice
import com.doin.app.domain.ConsistencyCell
import com.doin.app.domain.DoinCalculators
import com.doin.app.domain.InsightsReport
import com.doin.app.domain.PeriodBarPoint
import com.doin.app.model.InsightsPeriod
import com.doin.app.screentime.ScreenTimeControl
import com.doin.app.ui.components.DoinFormatters
import com.doin.app.ui.icons.DoinIcons
import com.doin.app.ui.theme.DoinTheme
import com.doin.app.viewmodel.DoinUiState

@Composable
fun InsightsScreen(
    state: DoinUiState,
    contentBottomPadding: Dp,
    onSelectPeriod: (InsightsPeriod) -> Unit,
    onOpenScoreInfo: () -> Unit,
    modifier: Modifier = Modifier,
    screenTime: ScreenTimeControl? = null
) {
    val colors = DoinTheme.colors
    val report = remember(
        state.insightsPeriod,
        state.selectedDate,
        state.today,
        state.currentMinuteOfDay,
        state.data.profile.wakeUpMinute,
        state.data.tasks,
        state.data.sessions,
        state.data.categories,
        state.data.profile.focusGoalMinutes
    ) {
        DoinCalculators.computeInsightsReport(
            period = state.insightsPeriod,
            anchorDate = state.selectedDate,
            today = state.today,
            nowMinuteOfDay = state.currentMinuteOfDay,
            wakeUpMinute = state.data.profile.wakeUpMinute,
            tasks = state.data.tasks,
            sessions = state.data.sessions,
            categories = state.data.categories,
            dailyGoalMinutes = state.data.profile.focusGoalMinutes
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = contentBottomPadding + 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Header + Period Segmented Selector
        item(key = "insights_header") {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Insights",
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.textPrimary
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onOpenScoreInfo)
                            .semantics { contentDescription = "Explain productivity score formula" },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = colors.surfaceStandard,
                            border = BorderStroke(1.dp, colors.dividerSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = DoinIcons.InfoOutline,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                InsightsPeriodSegmentedControl(
                    selectedPeriod = state.insightsPeriod,
                    onSelectPeriod = onSelectPeriod
                )
            }
        }

        // Productivity Score Card
        item(key = "insights_score") {
            ProductivityScoreCard(report = report)
        }

        if (screenTime != null) {
            item(key = "insights_screen_time") {
                ScreenTimeCard(screenTime, state.data.sessions)
            }
        }

        // Planned vs Actual
        item(key = "insights_planned_vs_actual") {
            PlannedVsActualSection(report = report)
        }

        // Period Focus Bar Chart
        item(key = "insights_period_bars") {
            PeriodFocusChartSection(report = report)
        }

        // Time by Category
        item(key = "insights_category_donut") {
            TimeByCategoryCard(slices = report.categorySlices)
        }

        // Consistency 3 x 10 grid
        item(key = "insights_consistency") {
            ConsistencySection(
                cells = report.consistencyCells,
                bestStreakDays = report.bestStreakDays
            )
        }
    }
}

@Composable
private fun InsightsPeriodSegmentedControl(
    selectedPeriod: InsightsPeriod,
    onSelectPeriod: (InsightsPeriod) -> Unit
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
            InsightsPeriod.entries.forEach { period ->
                val isSelected = period == selectedPeriod
                val bg by animateColorAsState(
                    targetValue = if (isSelected) colors.lime else Color.Transparent,
                    animationSpec = tween(durationMillis = 180),
                    label = "insightsSegBg"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .clickable(role = Role.Tab, onClick = { onSelectPeriod(period) }),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = period.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) colors.onLime else colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductivityScoreCard(report: InsightsReport) {
    val colors = DoinTheme.colors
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
                Text(
                    text = "Productivity Score",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (report.hasEnoughData) colors.lime.copy(alpha = 0.14f) else colors.surfaceActive
                ) {
                    Text(
                        text = report.comparisonLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (report.hasEnoughData) colors.limeTextOnSurface else colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = report.productivityScore?.toString() ?: "—",
                    style = MaterialTheme.typography.displayMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "/ 100",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }

            if (!report.hasEnoughData) {
                Text(
                    text = "No completed tasks or logged focus sessions in this period yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }

            HorizontalDivider(thickness = 1.dp, color = colors.dividerSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ScoreStatCol(
                    value = "${report.tasksDonePercent}%",
                    label = "Tasks Done",
                    color = colors.textPrimary
                )
                ScoreStatCol(
                    value = DoinFormatters.formatDurationPadded(report.focusMinutes),
                    label = "Focus Time",
                    color = colors.lavender
                )
                ScoreStatCol(
                    value = "${report.streakDays} day${if (report.streakDays == 1) "" else "s"}",
                    label = "Streak",
                    color = colors.limeTextOnSurface
                )
            }
        }
    }
}

@Composable
private fun ScoreStatCol(
    value: String,
    label: String,
    color: Color
) {
    val colors = DoinTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary
        )
    }
}

@Composable
private fun PlannedVsActualSection(report: InsightsReport) {
    val colors = DoinTheme.colors
    val scaleMax = maxOf(report.plannedMinutes, report.actualMinutes, 1)
    val plannedFraction by animateFloatAsState(
        targetValue = (report.plannedMinutes.toFloat() / scaleMax.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "plannedBar"
    )
    val actualFraction by animateFloatAsState(
        targetValue = (report.actualMinutes.toFloat() / scaleMax.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "actualBar"
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Planned vs Actual",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
            Text(
                text = "${report.alignmentPercent}% alignment",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }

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
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Planned Schedule",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Text(
                            text = DoinFormatters.formatDurationPadded(report.plannedMinutes),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = colors.textPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(colors.dividerSubtle)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(plannedFraction)
                                .height(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(colors.lavender)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Actual Accomplished",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                        Text(
                            text = DoinFormatters.formatDurationPadded(report.actualMinutes),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = colors.limeTextOnSurface
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(colors.dividerSubtle)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(actualFraction)
                                .height(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(colors.lime)
                        )
                    }
                }

                val peakSuffix = report.peakWindowLabel?.let { " · Peak window: $it" } ?: ""
                Text(
                    text = "${report.periodSummaryNote}$peakSuffix",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun PeriodFocusChartSection(report: InsightsReport) {
    val colors = DoinTheme.colors
    val heading = when (report.period) {
        InsightsPeriod.DAILY -> "Daily Focus"
        InsightsPeriod.WEEKLY -> "Weekly Focus"
        InsightsPeriod.MONTHLY -> "Monthly Focus"
    }
    val bars = report.periodBars
    val maxMinutes = remember(bars) { bars.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: 1 }
    val chartDesc = remember(bars) {
        bars.joinToString(", ") { "${it.fullLabel}: ${DoinFormatters.formatDurationShort(it.minutes)}" }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = heading,
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "$heading chart: $chartDesc" },
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceStandard,
            border = BorderStroke(1.dp, colors.dividerSubtle)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                ) {
                    val count = bars.size.coerceAtLeast(1)
                    val slotWidth = size.width / count
                    val barWidth = (slotWidth * 0.56f).coerceAtMost(34.dp.toPx())
                    val corner = CornerRadius(8.dp.toPx(), 8.dp.toPx())

                    bars.forEachIndexed { index, point ->
                        val left = index * slotWidth + (slotWidth - barWidth) / 2f
                        // Subdued background track
                        drawRoundRect(
                            color = colors.surfaceActive,
                            topLeft = Offset(left, 0f),
                            size = Size(barWidth, size.height),
                            cornerRadius = corner
                        )
                        if (point.minutes > 0) {
                            val ratio = (point.minutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.08f, 1f)
                            val barHeight = size.height * ratio
                            val top = size.height - barHeight
                            val barColor = when {
                                point.isPrimaryAccent -> colors.lime
                                point.isHighlighted -> colors.lavender
                                else -> colors.dividerSubtle
                            }
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barHeight),
                                cornerRadius = corner
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    bars.forEach { point ->
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = point.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (point.isPrimaryAccent) colors.limeTextOnSurface else colors.textSecondary
                            )
                            Text(
                                text = if (point.minutes > 0) DoinFormatters.formatDurationShort(point.minutes) else "0m",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    letterSpacing = 0.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = colors.textMuted,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeByCategoryCard(slices: List<CategoryBreakdownSlice>) {
    val colors = DoinTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceStandard,
        border = BorderStroke(1.dp, colors.dividerSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Box(
                modifier = Modifier.size(100.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 15.dp.toPx()
                    if (slices.isEmpty()) {
                        drawArc(
                            color = colors.dividerSubtle,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    } else {
                        val totalMinutes = slices.sumOf { it.minutes }.coerceAtLeast(1)
                        var startAngle = -90f
                        val gapDegrees = if (slices.size > 1) 4f else 0f
                        slices.forEach { slice ->
                            val sweep = (slice.minutes.toFloat() / totalMinutes.toFloat()) * 360f - gapDegrees
                            if (sweep > 0f) {
                                drawArc(
                                    color = Color(slice.category.colorHex),
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                                )
                            }
                            startAngle += sweep + gapDegrees
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Time by Category",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                if (slices.isEmpty()) {
                    Text(
                        text = "No tracked or completed time in this period yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                } else {
                    slices.take(4).forEach { slice ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(slice.category.colorHex))
                                )
                                Text(
                                    text = slice.category.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${slice.percentage}%",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsistencySection(
    cells: List<ConsistencyCell>,
    bestStreakDays: Int
) {
    val colors = DoinTheme.colors
    val rows = remember(cells) { cells.chunked(10) }
    val activeDaysCount = remember(cells) { cells.count { it.intensity > 0f } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Consistency",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
            Text(
                text = "Best: ${bestStreakDays}d",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = "30-day consistency grid, $activeDaysCount active days, best streak $bestStreakDays days"
                },
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceStandard,
            border = BorderStroke(1.dp, colors.dividerSubtle)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rows.forEach { rowCells ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowCells.forEach { cell ->
                            val cellColor = when {
                                cell.intensity <= 0f -> colors.surfaceActive
                                cell.isAlternateHighlight -> colors.lavender.copy(alpha = (0.45f + cell.intensity * 0.55f).coerceIn(0.45f, 1f))
                                else -> colors.lime.copy(alpha = (0.35f + cell.intensity * 0.65f).coerceIn(0.35f, 1f))
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(cellColor)
                            )
                        }
                    }
                }
                Text(
                    text = "Last 30 days · $activeDaysCount active day${if (activeDaysCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
            }
        }
    }
}
