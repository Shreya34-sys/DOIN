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
import com.doin.app.model.RecurrenceEditScope
import com.doin.app.model.RecurrenceEndType
import com.doin.app.model.RecurrenceFrequency
import com.doin.app.model.RecurrenceRule
import com.doin.app.model.SubtaskItem
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskCategory
import com.doin.app.model.TaskPriority
import com.doin.app.ui.icons.DoinIcons
import com.doin.app.ui.theme.DoinTheme
import java.util.UUID
import kotlin.math.roundToInt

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
    onSaveNew: (title: String, date: DoinDate, startMinute: Int, endMinute: Int, categoryId: String, isRecurring: Boolean, recurrence: RecurrenceRule, subtasks: List<SubtaskItem>, priority: TaskPriority) -> Unit,
    onSaveEdit: (TaskBlock, RecurrenceEditScope) -> Unit,
    onToggleComplete: (String) -> Unit,
    onSkipOccurrence: (String) -> Unit = {},
    onDelete: (String, RecurrenceEditScope) -> Unit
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
    var recurrence by remember(initial) { mutableStateOf(existing?.recurrence ?: RecurrenceRule()) }
    var subtasks by remember(initial) { mutableStateOf(existing?.subtasks ?: emptyList()) }
    var priority by remember(initial) { mutableStateOf(existing?.priority ?: TaskPriority.NONE) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showIncompleteSubtaskConfirm by remember { mutableStateOf(false) }
    var showEditScopeDialog by remember { mutableStateOf(false) }
    var pendingEditedBlock by remember { mutableStateOf<TaskBlock?>(null) }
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
                            if (!existing.isCompleted && subtasks.any { !it.isCompleted }) {
                                showIncompleteSubtaskConfirm = true
                            } else {
                                onToggleComplete(existing.id)
                                onDismiss()
                            }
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

            // Priority selector
            PrioritySelectorSection(
                selectedPriority = priority,
                onPrioritySelected = { priority = it }
            )

            // Subtasks & Checklist
            SubtasksEditorSection(
                subtasks = subtasks,
                onSubtasksChange = { subtasks = it }
            )

            // Repeat & Recurrence settings
            RecurrenceSection(
                anchorDate = date,
                recurrence = recurrence,
                onRecurrenceChange = { nextRule ->
                    recurrence = nextRule
                    isRecurring = nextRule.isRepeating
                }
            )

            if (existing != null && existing.isRecurringInstance) {
                OutlinedButton(
                    onClick = {
                        onSkipOccurrence(existing.id)
                        onDismiss()
                    },
                    border = BorderStroke(1.dp, colors.dividerSubtle),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Text(
                        text = "Skip this occurrence",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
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
                            onSaveNew(
                                title,
                                date,
                                startMinute,
                                endMinute,
                                categoryId,
                                isRecurring || recurrence.isRepeating,
                                recurrence,
                                subtasks,
                                priority
                            )
                            onDismiss()
                        } else {
                            val edited = existing.copy(
                                title = title,
                                dateIso = date.toIsoString(),
                                startMinute = startMinute,
                                endMinute = endMinute,
                                categoryId = categoryId,
                                isRecurring = isRecurring || recurrence.isRepeating || existing.seriesId != null,
                                recurrence = recurrence,
                                subtasks = subtasks,
                                priority = priority
                            )
                            if (existing.isRecurringInstance) {
                                pendingEditedBlock = edited
                                showEditScopeDialog = true
                            } else {
                                onSaveEdit(edited, RecurrenceEditScope.THIS_OCCURRENCE)
                                onDismiss()
                            }
                        }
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

    if (showIncompleteSubtaskConfirm && existing != null) {
        val remainingCount = subtasks.count { !it.isCompleted }
        AlertDialog(
            onDismissRequest = { showIncompleteSubtaskConfirm = false },
            containerColor = colors.surfaceStandard,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Complete parent task?") },
            text = {
                Text("$remainingCount subtask${if (remainingCount == 1) "" else "s"} still incomplete. Mark \"${existing.title}\" complete anyway?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showIncompleteSubtaskConfirm = false
                        onToggleComplete(existing.id)
                        onDismiss()
                    }
                ) {
                    Text("Complete Anyway", color = colors.limeTextOnSurface, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showIncompleteSubtaskConfirm = false }) {
                    Text("Keep Open", color = colors.textPrimary)
                }
            }
        )
    }

    if (showEditScopeDialog && pendingEditedBlock != null) {
        val edited = pendingEditedBlock!!
        AlertDialog(
            onDismissRequest = { showEditScopeDialog = false },
            containerColor = colors.surfaceStandard,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Save recurring task") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Choose which occurrences should receive these changes:")
                    ScopeChoiceButton("Only this occurrence") {
                        showEditScopeDialog = false
                        onSaveEdit(edited, RecurrenceEditScope.THIS_OCCURRENCE)
                        onDismiss()
                    }
                    ScopeChoiceButton("This and future occurrences") {
                        showEditScopeDialog = false
                        onSaveEdit(edited, RecurrenceEditScope.THIS_AND_FUTURE)
                        onDismiss()
                    }
                    ScopeChoiceButton("Entire recurring series") {
                        showEditScopeDialog = false
                        onSaveEdit(edited, RecurrenceEditScope.ENTIRE_SERIES)
                        onDismiss()
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showEditScopeDialog = false }) {
                    Text("Cancel", color = colors.textPrimary)
                }
            }
        )
    }

    if (showDeleteConfirm && existing != null) {
        if (existing.isRecurringInstance) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                containerColor = colors.surfaceStandard,
                titleContentColor = colors.textPrimary,
                textContentColor = colors.textSecondary,
                title = { Text("Delete recurring task?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Remove \"${existing.title}\" from your schedule:")
                        ScopeChoiceButton("Only this occurrence", destructive = true) {
                            showDeleteConfirm = false
                            onDelete(existing.id, RecurrenceEditScope.THIS_OCCURRENCE)
                            onDismiss()
                        }
                        ScopeChoiceButton("This and future occurrences", destructive = true) {
                            showDeleteConfirm = false
                            onDelete(existing.id, RecurrenceEditScope.THIS_AND_FUTURE)
                            onDismiss()
                        }
                        ScopeChoiceButton("Entire recurring series", destructive = true) {
                            showDeleteConfirm = false
                            onDelete(existing.id, RecurrenceEditScope.ENTIRE_SERIES)
                            onDismiss()
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showDeleteConfirm = false }) {
                        Text("Cancel", color = colors.textPrimary)
                    }
                }
            )
        } else {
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
                            onDelete(existing.id, RecurrenceEditScope.THIS_OCCURRENCE)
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
}

@Composable
private fun ScopeChoiceButton(
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = DoinTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceActive,
        border = BorderStroke(1.dp, if (destructive) colors.coral.copy(alpha = 0.45f) else colors.dividerSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (destructive) colors.coral else colors.limeTextOnSurface,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecurrenceSection(
    anchorDate: DoinDate,
    recurrence: RecurrenceRule,
    onRecurrenceChange: (RecurrenceRule) -> Unit
) {
    val colors = DoinTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "REPEAT",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RecurrenceFrequency.entries.forEach { freq ->
                val isSel = recurrence.frequency == freq
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isSel) colors.lime else colors.surfaceActive,
                    border = BorderStroke(1.dp, if (isSel) colors.lime else colors.dividerSubtle),
                    modifier = Modifier.clickable {
                        val defaultDays = if (freq == RecurrenceFrequency.CUSTOM && recurrence.daysOfWeek.isEmpty()) {
                            setOf(anchorDate.dayOfWeekIso())
                        } else {
                            recurrence.daysOfWeek
                        }
                        onRecurrenceChange(
                            recurrence.copy(
                                frequency = freq,
                                daysOfWeek = defaultDays
                            )
                        )
                    }
                ) {
                    Text(
                        text = freq.label,
                        color = if (isSel) colors.onLime else colors.textPrimary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (recurrence.frequency == RecurrenceFrequency.CUSTOM) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceActive,
                border = BorderStroke(1.dp, colors.dividerSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val unit = if (recurrence.daysOfWeek.isEmpty()) {
                            if (recurrence.interval == 1) "day" else "days"
                        } else {
                            if (recurrence.interval == 1) "week" else "weeks"
                        }
                        Text(
                            text = "Every ${recurrence.interval} $unit",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.surfaceStandard,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        onRecurrenceChange(
                                            recurrence.copy(interval = (recurrence.interval - 1).coerceAtLeast(1))
                                        )
                                    }
                            ) {
                                Text(
                                    "-",
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = colors.surfaceStandard,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        onRecurrenceChange(
                                            recurrence.copy(interval = (recurrence.interval + 1).coerceAtMost(52))
                                        )
                                    }
                            ) {
                                Text(
                                    "+",
                                    color = colors.limeTextOnSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    val dayLetters = listOf(1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S", 7 to "S")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        dayLetters.forEach { (iso, letter) ->
                            val selectedDay = iso in recurrence.daysOfWeek
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (selectedDay) colors.lime else colors.surfaceStandard)
                                    .clickable {
                                        val nextDays = if (selectedDay) {
                                            recurrence.daysOfWeek - iso
                                        } else {
                                            recurrence.daysOfWeek + iso
                                        }
                                        onRecurrenceChange(recurrence.copy(daysOfWeek = nextDays))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = letter,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selectedDay) colors.onLime else colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (recurrence.isRepeating) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceActive,
                border = BorderStroke(1.dp, colors.dividerSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "ENDS",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecurrenceEndType.entries.forEach { endType ->
                            val isSel = recurrence.endType == endType
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isSel) colors.lime else colors.surfaceStandard,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        val defaultEndDate = recurrence.endDateIso ?: anchorDate.plusDays(30).toIsoString()
                                        val defaultCount = recurrence.endCount ?: 10
                                        onRecurrenceChange(
                                            recurrence.copy(
                                                endType = endType,
                                                endDateIso = if (endType == RecurrenceEndType.ON_DATE) defaultEndDate else recurrence.endDateIso,
                                                endCount = if (endType == RecurrenceEndType.AFTER_COUNT) defaultCount else recurrence.endCount
                                            )
                                        )
                                    }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = endType.label,
                                        color = if (isSel) colors.onLime else colors.textPrimary,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    if (recurrence.endType == RecurrenceEndType.ON_DATE) {
                        val endDate = recurrence.endDateIso?.let { DoinDate.fromIsoString(it) } ?: anchorDate.plusDays(30)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = DoinFormatters.formatDayHeaderDate(endDate),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(-7 to "-7d", -1 to "-1d", 1 to "+1d", 7 to "+7d").forEach { (delta, label) ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = colors.surfaceStandard,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .clickable {
                                                val next = endDate.plusDays(delta)
                                                val clamped = if (next < anchorDate) anchorDate else next
                                                onRecurrenceChange(recurrence.copy(endDateIso = clamped.toIsoString()))
                                            }
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (delta > 0) colors.limeTextOnSurface else colors.textSecondary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else if (recurrence.endType == RecurrenceEndType.AFTER_COUNT) {
                        val count = (recurrence.endCount ?: 10).coerceAtLeast(1)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "After $count occurrence${if (count == 1) "" else "s"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = colors.surfaceStandard,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            onRecurrenceChange(recurrence.copy(endCount = (count - 1).coerceAtLeast(1)))
                                        }
                                ) {
                                    Text(
                                        "-",
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = colors.surfaceStandard,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            onRecurrenceChange(recurrence.copy(endCount = (count + 1).coerceAtMost(365)))
                                        }
                                ) {
                                    Text(
                                        "+",
                                        color = colors.limeTextOnSurface,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = recurrence.summaryLabel(anchorDate),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.limeTextOnSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun SubtasksEditorSection(
    subtasks: List<SubtaskItem>,
    onSubtasksChange: (List<SubtaskItem>) -> Unit
) {
    val colors = DoinTheme.colors
    var draftTitle by remember { mutableStateOf("") }
    val completedCount = subtasks.count { it.isCompleted }
    val progressPct = if (subtasks.isEmpty()) 0 else {
        ((completedCount.toDouble() / subtasks.size.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SUBTASKS",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            if (subtasks.isNotEmpty()) {
                Text(
                    text = "$completedCount/${subtasks.size} · $progressPct%",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = colors.limeTextOnSurface
                )
            }
        }

        if (subtasks.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colors.dividerSubtle)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((progressPct / 100f).coerceIn(0f, 1f))
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.lime)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draftTitle,
                onValueChange = { draftTitle = it },
                placeholder = { Text("Add a subtask…") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.lime,
                    unfocusedBorderColor = colors.dividerSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.lime
                )
            )
            Surface(
                shape = CircleShape,
                color = colors.lime,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .clickable {
                        val clean = draftTitle.trim()
                        if (clean.isNotEmpty()) {
                            onSubtasksChange(
                                subtasks + SubtaskItem(
                                    id = "sub_${UUID.randomUUID()}",
                                    title = clean,
                                    isCompleted = false
                                )
                            )
                            draftTitle = ""
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = DoinIcons.PlusIcon,
                        contentDescription = "Add subtask",
                        tint = colors.onLime,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        subtasks.forEachIndexed { index, sub ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceActive,
                border = BorderStroke(1.dp, colors.dividerSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable {
                                onSubtasksChange(
                                    subtasks.mapIndexed { idx, item ->
                                        if (idx == index) item.copy(isCompleted = !item.isCompleted) else item
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = DoinIcons.CheckCircleOutline,
                            contentDescription = if (sub.isCompleted) "Uncheck ${sub.title}" else "Check ${sub.title}",
                            tint = if (sub.isCompleted) colors.limeTextOnSurface else colors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    androidx.compose.foundation.text.BasicTextField(
                        value = sub.title,
                        onValueChange = { updatedText ->
                            onSubtasksChange(
                                subtasks.mapIndexed { idx, item ->
                                    if (idx == index) item.copy(title = updatedText) else item
                                }
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = if (sub.isCompleted) colors.textSecondary else colors.textPrimary,
                            textDecoration = if (sub.isCompleted) androidx.compose.ui.text.style.TextDecoration.LineThrough else androidx.compose.ui.text.style.TextDecoration.None
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.lime),
                        modifier = Modifier.weight(1f)
                    )

                    if (subtasks.size > 1) {
                        Text(
                            text = "↑",
                            color = if (index > 0) colors.textSecondary else colors.dividerSubtle,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = index > 0) {
                                    val mutable = subtasks.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index - 1, moved)
                                    onSubtasksChange(mutable)
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        Text(
                            text = "↓",
                            color = if (index < subtasks.lastIndex) colors.textSecondary else colors.dividerSubtle,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = index < subtasks.lastIndex) {
                                    val mutable = subtasks.toMutableList()
                                    val moved = mutable.removeAt(index)
                                    mutable.add(index + 1, moved)
                                    onSubtasksChange(mutable)
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .clickable {
                                onSubtasksChange(subtasks.filterIndexed { idx, _ -> idx != index })
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = DoinIcons.TrashOutline,
                            contentDescription = "Delete ${sub.title}",
                            tint = colors.coral,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrioritySelectorSection(
    selectedPriority: TaskPriority,
    onPrioritySelected: (TaskPriority) -> Unit
) {
    val colors = DoinTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "PRIORITY",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                TaskPriority.NONE,
                TaskPriority.LOW,
                TaskPriority.MEDIUM,
                TaskPriority.HIGH
            ).forEach { level ->
                val isSel = level == selectedPriority
                val levelColor = priorityColor(level, colors)
                val containerColor = if (isSel) {
                    if (level == TaskPriority.NONE) colors.lime else levelColor.copy(alpha = 0.20f)
                } else {
                    colors.surfaceActive
                }
                val borderColor = if (isSel) {
                    if (level == TaskPriority.NONE) colors.lime else levelColor
                } else {
                    colors.dividerSubtle
                }
                val contentColor = if (isSel) {
                    if (level == TaskPriority.NONE) colors.onLime else levelColor
                } else {
                    colors.textPrimary
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = containerColor,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.clickable { onPrioritySelected(level) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = DoinIcons.FlagOutline,
                            contentDescription = null,
                            tint = if (isSel) contentColor else levelColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = priorityLabel(level),
                            color = contentColor,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}
