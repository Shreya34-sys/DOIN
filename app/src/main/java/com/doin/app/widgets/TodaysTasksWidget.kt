package com.doin.app.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.itemsIndexed
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import com.doin.app.R
import com.doin.app.model.TaskBlock
import com.doin.app.model.TaskPriority

private val TASK_ID_KEY = ActionParameters.Key<String>("task_id")

class ToggleTaskAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val taskId = parameters[TASK_ID_KEY] ?: return
        WidgetDataGateway.toggleTaskCompleted(context, taskId)
    }
}

class TodaysTasksWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodaysTasksWidget()
}

class TodaysTasksWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(250.dp, 110.dp),
            DpSize(310.dp, 180.dp),
            DpSize(310.dp, 260.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetDataGateway.loadSnapshot(context)
        provideContent {
            val rev by DoinWidgets.revision.collectAsState()
            var snapshot by remember { mutableStateOf(initial) }
            LaunchedEffect(rev) {
                snapshot = WidgetDataGateway.loadSnapshot(context)
            }
            TodaysTasksWidgetContent(
                snapshot = snapshot,
                size = LocalSize.current,
                context = LocalContext.current
            )
        }
    }
}

@Composable
internal fun TodaysTasksWidgetContent(
    snapshot: WidgetSnapshot,
    size: DpSize,
    context: Context
) {
    when (snapshot) {
        WidgetSnapshot.SignedOut -> WidgetSignedOutCard(
            context = context,
            title = "Today's Tasks",
            compact = false
        )

        is WidgetSnapshot.Ready -> {
            val colors = WidgetThemeColors.fromDarkMode(snapshot.data.preferences.darkMode)
            val tasks = snapshot.todaysTasks
            val summary = snapshot.dailyProgress
            val categoriesById = snapshot.categoriesById
            val nextIncompleteId = tasks.firstOrNull { !it.isCompleted }?.id
            val isShort = size.height < 145.dp
            val isCompactWidth = size.width < 250.dp

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .appWidgetBackground()
                    .background(ImageProvider(colors.backgroundDrawableRes))
                    .padding(horizontal = 16.dp, vertical = if (isShort) 12.dp else 14.dp)
            ) {
                // Header: DOIN Today 2/4  +  Lime "+ Add" pill
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(
                                actionStartActivity(
                                    WidgetRoutes.intentFor(context, WidgetRoutes.ACTION_OPEN_HOME)
                                )
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DOIN",
                            style = TextStyle(
                                color = colors.limeText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Spacer(GlanceModifier.width(8.dp))
                        Text(
                            text = "Today",
                            style = TextStyle(
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Spacer(GlanceModifier.width(8.dp))
                        Text(
                            text = if (tasks.isEmpty()) "0/0" else "${summary.completedCount}/${summary.totalCount}",
                            style = TextStyle(
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }

                    Spacer(GlanceModifier.width(8.dp))

                    Box(
                        modifier = GlanceModifier
                            .background(ImageProvider(colors.limePillDrawableRes))
                            .clickable(
                                actionStartActivity(
                                    WidgetRoutes.intentFor(context, WidgetRoutes.ACTION_ADD_TASK)
                                )
                            )
                            .padding(horizontal = if (isCompactWidth) 10.dp else 12.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_plus),
                                contentDescription = "Quick Add Task",
                                colorFilter = ColorFilter.tint(colors.onLime),
                                modifier = GlanceModifier.size(14.dp)
                            )
                            if (!isCompactWidth) {
                                Spacer(GlanceModifier.width(4.dp))
                                Text(
                                    text = "Add",
                                    style = TextStyle(
                                        color = colors.onLime,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(GlanceModifier.height(if (isShort) 6.dp else 10.dp))

                if (tasks.isEmpty()) {
                    Column(
                        modifier = GlanceModifier
                            .fillMaxSize()
                            .background(ImageProvider(colors.innerCardDrawableRes))
                            .clickable(
                                actionStartActivity(
                                    WidgetRoutes.intentFor(context, WidgetRoutes.ACTION_ADD_TASK)
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = "No tasks scheduled today",
                            style = TextStyle(
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Spacer(GlanceModifier.height(2.dp))
                        Text(
                            text = "Tap + Add to create your first block",
                            style = TextStyle(
                                color = colors.limeText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                } else {
                    LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                        itemsIndexed(items = tasks, itemId = { _, item -> item.id.hashCode().toLong() }) { idx, task ->
                            TodaysTaskWidgetRow(
                                task = task,
                                categoryHex = categoriesById[task.categoryId]?.colorHex ?: 0xFFB5A2FFL,
                                highlightTime = task.id == nextIncompleteId,
                                showDivider = idx < tasks.lastIndex,
                                use24Hour = snapshot.use24Hour,
                                colors = colors,
                                context = context
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodaysTaskWidgetRow(
    task: TaskBlock,
    categoryHex: Long,
    highlightTime: Boolean,
    showDivider: Boolean,
    use24Hour: Boolean,
    colors: WidgetThemeColors,
    context: Context
) {
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Circular completion checkbox (lime filled + checkmark when done, category-tinted ring when open)
            Box(
                modifier = GlanceModifier
                    .size(20.dp)
                    .clickable(
                        actionRunCallback<ToggleTaskAction>(
                            actionParametersOf(TASK_ID_KEY to task.id)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (task.isCompleted) {
                    Image(
                        provider = ImageProvider(colors.checkboxCheckedRes),
                        contentDescription = "Mark ${task.title} incomplete",
                        modifier = GlanceModifier.fillMaxSize()
                    )
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_check),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(colors.onLime),
                        modifier = GlanceModifier.size(12.dp)
                    )
                } else {
                    Image(
                        provider = ImageProvider(colors.checkboxUncheckedRes),
                        contentDescription = "Mark ${task.title} complete",
                        colorFilter = ColorFilter.tint(colors.categoryColor(categoryHex)),
                        modifier = GlanceModifier.fillMaxSize()
                    )
                }
            }

            Spacer(GlanceModifier.width(10.dp))

            Text(
                text = task.title,
                style = TextStyle(
                    color = if (task.isCompleted) colors.textSecondary else colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                ),
                maxLines = 1,
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(
                        actionStartActivity(
                            WidgetRoutes.intentFor(context, WidgetRoutes.ACTION_OPEN_PLANNER, task.id)
                        )
                    )
            )

            Spacer(GlanceModifier.width(8.dp))

            if (task.priority != TaskPriority.NONE) {
                val pColor = colors.priorityColor(task.priority)
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_flag),
                    contentDescription = "${colors.priorityShortLabel(task.priority)} priority",
                    colorFilter = ColorFilter.tint(pColor),
                    modifier = GlanceModifier.size(10.dp)
                )
                Spacer(GlanceModifier.width(3.dp))
                Text(
                    text = colors.priorityShortLabel(task.priority),
                    style = TextStyle(
                        color = pColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(GlanceModifier.width(6.dp))
            }

            if (task.hasSubtasks) {
                Text(
                    text = "${task.completedSubtasksCount}/${task.subtasks.size}",
                    style = TextStyle(
                        color = if (task.completedSubtasksCount == task.subtasks.size) colors.limeText else colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
                Spacer(GlanceModifier.width(6.dp))
            }

            Text(
                text = WidgetDataGateway.formatStartClock(task.startMinute, use24Hour),
                style = TextStyle(
                    color = if (highlightTime) colors.limeText else colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (highlightTime) FontWeight.Bold else FontWeight.Medium
                ),
                maxLines = 1
            )
        }

        if (showDivider) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.dividerSubtle)
            ) {}
        }
    }
}
