package com.doin.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doin.app.model.TaskPriority
import com.doin.app.model.TaskSortMode
import com.doin.app.ui.icons.DoinIcons
import com.doin.app.ui.theme.DoinPalette
import com.doin.app.ui.theme.DoinTheme

fun priorityColor(priority: TaskPriority, colors: DoinPalette): Color = when (priority) {
    TaskPriority.HIGH -> colors.coral
    TaskPriority.MEDIUM -> colors.orange
    TaskPriority.LOW -> colors.sky
    TaskPriority.NONE -> colors.textSecondary
}

fun priorityLabel(priority: TaskPriority): String = when (priority) {
    TaskPriority.HIGH -> "High Priority"
    TaskPriority.MEDIUM -> "Medium Priority"
    TaskPriority.LOW -> "Low Priority"
    TaskPriority.NONE -> "No Priority"
}

fun priorityShortLabel(priority: TaskPriority): String = when (priority) {
    TaskPriority.HIGH -> "High"
    TaskPriority.MEDIUM -> "Med"
    TaskPriority.LOW -> "Low"
    TaskPriority.NONE -> "None"
}

@Composable
fun PriorityBadge(
    priority: TaskPriority,
    modifier: Modifier = Modifier
) {
    if (priority == TaskPriority.NONE) return
    val colors = DoinTheme.colors
    val tint = priorityColor(priority, colors)
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = priorityLabel(priority)
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = DoinIcons.FlagOutline,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = priorityShortLabel(priority),
                color = tint,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 14.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TaskSortFilterBar(
    sortMode: TaskSortMode,
    priorityFilter: TaskPriority?,
    onSortModeChange: (TaskSortMode) -> Unit,
    onPriorityFilterChange: (TaskPriority?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DoinTheme.colors
    val isPrioritySort = sortMode == TaskSortMode.PRIORITY
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = if (isPrioritySort) colors.lime.copy(alpha = 0.16f) else colors.surfaceStandard,
            border = BorderStroke(
                width = 1.dp,
                color = if (isPrioritySort) colors.lime else colors.dividerSubtle
            ),
            modifier = Modifier
                .defaultMinSize(minHeight = 36.dp)
                .clickable {
                    onSortModeChange(
                        if (isPrioritySort) TaskSortMode.CHRONOLOGICAL else TaskSortMode.PRIORITY
                    )
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = DoinIcons.FlagOutline,
                    contentDescription = null,
                    tint = if (isPrioritySort) colors.lime else colors.textSecondary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (isPrioritySort) "Sort: Priority" else "Sort: Time",
                    color = if (isPrioritySort) colors.lime else colors.textPrimary,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        PriorityFilterChip(
            label = "All",
            priority = null,
            selected = priorityFilter == null,
            onClick = { onPriorityFilterChange(null) }
        )
        listOf(TaskPriority.HIGH, TaskPriority.MEDIUM, TaskPriority.LOW).forEach { level ->
            PriorityFilterChip(
                label = priorityShortLabel(level),
                priority = level,
                selected = priorityFilter == level,
                onClick = {
                    onPriorityFilterChange(if (priorityFilter == level) null else level)
                }
            )
        }
    }
}

@Composable
private fun PriorityFilterChip(
    label: String,
    priority: TaskPriority?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = DoinTheme.colors
    val flagColor = priority?.let { priorityColor(it, colors) } ?: colors.textSecondary
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) colors.lime else colors.surfaceStandard,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) colors.lime else colors.dividerSubtle
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (priority != null) {
                Icon(
                    imageVector = DoinIcons.FlagOutline,
                    contentDescription = null,
                    tint = if (selected) colors.onLime else flagColor,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = label,
                color = if (selected) colors.onLime else colors.textPrimary,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}
