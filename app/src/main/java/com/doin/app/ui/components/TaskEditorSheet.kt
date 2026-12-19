package com.doin.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.doin.app.model.DoinDate
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.ui.icons.DoinIcons
import com.doin.app.ui.theme.DoinTheme

data class TaskEditorInitial(
    val existingTask: TaskBlock? = null,
    val initialDate: DoinDate,
    val initialStartMinute: Int = 9 * 60,
    val initialEndMinute: Int = 10 * 60,
    val initialCategoryId: String = "study"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    initial: TaskEditorInitial,
    categories: List<TaskCategory>,
    use24Hour: Boolean,
    onDismiss: () -> Unit,
    onSaveNew: (title: String, date: DoinDate, startMinute: Int, endMinute: Int, categoryId: String, isRecurring: Boolean) -> Unit,
    onSaveEdit: (TaskBlock) -> Unit,
    onToggleComplete: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val colors = DoinTheme.colors
    val existing = initial.existingTask
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember(initial) { mutableStateOf(existing?.title ?: "") }
    var date by remember(initial) {
        mutableStateOf(
            existing?.dateIso?.let { DoinDate.fromIsoString(it) } ?: initial.initialDate
        )
    }
    var startMinute by remember(initial) {
        mutableIntStateOf(existing?.startMinute ?: initial.initialStartMinute)
    }
    var endMinute by remember(initial) {
        mutableIntStateOf(existing?.endMinute ?: initial.initialEndMinute)
    }
    var categoryId by remember(initial) {
        mutableStateOf(
            existing?.categoryId
                ?: categories.firstOrNull { it.id == initial.initialCategoryId }?.id
                ?: categories.firstOrNull()?.id
                ?: "study"
        )
    }
    var isRecurring by remember(initial) { mutableStateOf(existing?.isRecurring ?: false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var titleError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceStandard,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existing == null) "New Task Block" else "Edit Task Block",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                if (existing != null) {
                    TextButton(
                        onClick = {
                            onToggleComplete(existing.id)
                            onDismiss()
                        }
                    ) {
                        Text(
                            text = if (existing.isCompleted) "Reopen" else "Mark Complete",
                            color = colors.limeTextOnSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    if (titleError && it.isNotBlank()) titleError = false
                },
                label = { Text("Task title") },
                placeholder = { Text("e.g., DBMS Revision") },
                singleLine = true,
                isError = titleError,
                supportingText = if (titleError) {
                    { Text("Please enter a task title", color = colors.coral) }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.lime,
                    unfocusedBorderColor = colors.dividerSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedLabelColor = colors.limeTextOnSurface,
                    unfocusedLabelColor = colors.textSecondary,
                    cursorColor = colors.lime
                )
            )

            // Date selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "DATE",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                val weekDates = date.weekDates()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.surfaceActive,
                        border = BorderStroke(1.dp, colors.dividerSubtle),
                        modifier = Modifier.clickable { date = date.minusDays(7) }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = DoinIcons.ChevronLeft,
                                contentDescription = "Previous week",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    weekDates.forEach { d ->
                        val isSel = d == date
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSel) colors.lime else colors.surfaceActive,
                            modifier = Modifier.clickable { date = d }
                        ) {
                            Text(
                                text = "${d.dayOfWeekLetter()} ${d.dayOfMonth}",
                                color = if (isSel) colors.onLime else colors.textPrimary,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.surfaceActive,
                        border = BorderStroke(1.dp, colors.dividerSubtle),
                        modifier = Modifier.clickable { date = date.plusDays(7) }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = DoinIcons.ChevronRight,
                                contentDescription = "Next week",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Text(
                    text = DoinFormatters.formatDayHeaderDate(date),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }

            // Start & End Time Steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TimeStepperCard(
                    label = "START",
                    timeText = DoinFormatters.formatClockTime(startMinute, use24Hour),
                    onMinus = {
                        val next = (startMinute - 15).coerceAtLeast(0)
                        startMinute = next
                        if (endMinute <= startMinute) {
                            endMinute = (startMinute + 15).coerceAtMost(24 * 60)
                        }
                    },
                    onPlus = {
                        val next = (startMinute + 15).coerceAtMost(23 * 60 + 45)
                        startMinute = next
                        if (endMinute <= startMinute) {
                            endMinute = (startMinute + 15).coerceAtMost(24 * 60)
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                TimeStepperCard(
                    label = "END",
                    timeText = DoinFormatters.formatClockTime(endMinute, use24Hour),
                    onMinus = {
                        endMinute = (endMinute - 15).coerceAtLeast(startMinute + 15)
                    },
                    onPlus = {
                        endMinute = (endMinute + 15).coerceAtMost(24 * 60)
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Category chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "CATEGORY",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        val isSel = cat.id == categoryId
                        val catColor = Color(cat.colorHex)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSel) colors.lime else colors.surfaceActive,
                            border = BorderStroke(1.dp, if (isSel) colors.lime else colors.dividerSubtle),
                            modifier = Modifier.clickable { categoryId = cat.id }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isSel) colors.onLime else catColor)
                                )
                                Text(
                                    text = cat.name,
                                    color = if (isSel) colors.onLime else colors.textPrimary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }

            // Recurring toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceActive)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Recurring routine block",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Mark as part of your daily routine",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
                Switch(
                    checked = isRecurring,
                    onCheckedChange = { isRecurring = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onLime,
                        checkedTrackColor = colors.lime,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.surfaceStandard
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (existing != null) {
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        border = BorderStroke(1.dp, colors.coral),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .height(50.dp)
                    ) {
                        Icon(
                            imageVector = DoinIcons.TrashOutline,
                            contentDescription = "Delete task",
                            tint = colors.coral,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete", color = colors.coral)
                    }
                }

                Button(
                    onClick = {
                        if (title.isBlank()) {
                            titleError = true
                            return@Button
                        }
                        if (existing == null) {
                            onSaveNew(title, date, startMinute, endMinute, categoryId, isRecurring)
                        } else {
                            onSaveEdit(
                                existing.copy(
                                    title = title,
                                    dateIso = date.toIsoString(),
                                    startMinute = startMinute,
                                    endMinute = endMinute,
                                    categoryId = categoryId,
                                    isRecurring = isRecurring
                                )
                            )
                        }
                        onDismiss()
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.lime,
                        contentColor = colors.onLime
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(
                        text = if (existing == null) "Save Task" else "Save Changes",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }

    if (showDeleteConfirm && existing != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.surfaceStandard,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Delete task?") },
            text = { Text("Remove \"${existing.title}\" from your schedule?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existing.id)
                        onDismiss()
                    }
                ) {
                    Text("Delete", color = colors.coral, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = colors.textPrimary)
                }
            }
        )
    }
}

@Composable
private fun TimeStepperCard(
    label: String,
    timeText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = DoinTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceActive,
        border = BorderStroke(1.dp, colors.dividerSubtle)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            Text(
                text = timeText,
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = colors.textPrimary
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.surfaceStandard,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clickable(onClick = onMinus)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("-15m", color = colors.textPrimary, style = MaterialTheme.typography.labelMedium)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.surfaceStandard,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clickable(onClick = onPlus)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("+15m", color = colors.limeTextOnSurface, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
