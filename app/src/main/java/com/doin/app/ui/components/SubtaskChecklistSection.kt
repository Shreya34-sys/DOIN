package com.doin.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.doin.app.model.SubtaskItem
import com.doin.app.model.TaskBlock
import com.doin.app.ui.icons.DoinIcons
import com.doin.app.ui.theme.DoinTheme

@Composable
fun SubtaskProgressPill(
    completedCount: Int,
    totalCount: Int,
    percent: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DoinTheme.colors
    Surface(
        shape = RoundedCornerShape(50),
        color = colors.surfaceStandard,
        border = BorderStroke(1.dp, colors.dividerSubtle),
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onToggleExpand)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "$completedCount/$totalCount · $percent%",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = if (completedCount == totalCount) colors.limeTextOnSurface else colors.textSecondary
            )
            Icon(
                imageVector = DoinIcons.ChevronDown,
                contentDescription = if (expanded) "Collapse subtasks" else "Expand subtasks",
                tint = colors.textSecondary,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
fun ExpandableSubtaskList(
    expanded: Boolean,
    subtasks: List<SubtaskItem>,
    progressPercent: Int,
    onToggleSubtask: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DoinTheme.colors
    AnimatedVisibility(visible = expanded && subtasks.isNotEmpty(), modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colors.dividerSubtle)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((progressPercent / 100f).coerceIn(0f, 1f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.lime)
                )
            }

            subtasks.forEach { sub ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Checkbox) { onToggleSubtask(sub.id) }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = DoinIcons.CheckCircleOutline,
                        contentDescription = if (sub.isCompleted) "Uncheck ${sub.title}" else "Check ${sub.title}",
                        tint = if (sub.isCompleted) colors.limeTextOnSurface else colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = sub.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDecoration = if (sub.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (sub.isCompleted) colors.textSecondary else colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun IncompleteSubtasksConfirmDialog(
    task: TaskBlock,
    onConfirmComplete: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = DoinTheme.colors
    val remaining = task.subtasks.count { !it.isCompleted }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceStandard,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = { Text("Complete parent task?") },
        text = {
            Text("$remaining subtask${if (remaining == 1) "" else "s"} still incomplete. Mark \"${task.title}\" complete anyway?")
        },
        confirmButton = {
            TextButton(onClick = onConfirmComplete) {
                Text("Complete Anyway", color = colors.limeTextOnSurface, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Keep Open", color = colors.textPrimary)
            }
        }
    )
}
