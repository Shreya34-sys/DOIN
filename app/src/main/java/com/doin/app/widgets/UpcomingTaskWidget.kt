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
import androidx.glance.text.TextStyle
import com.doin.app.R
import com.doin.app.model.DoinDate
import com.doin.app.model.TaskCategory
import com.doin.app.model.TaskPriority
import com.doin.app.ui.components.DoinFormatters

private val UPCOMING_TASK_ID_KEY = ActionParameters.Key<String>("upcoming_task_id")

class StartUpcomingFocusAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val taskId = parameters[UPCOMING_TASK_ID_KEY] ?: return
        val started = WidgetDataGateway.startTaskFocus(context, taskId)
        if (!started) {
            // Another active/paused session exists; open Focus screen so user can confirm replacement.
            context.startActivity(WidgetRoutes.intentFor(context, WidgetRoutes.ACTION_OPEN_FOCUS))
        }
    }
}

class UpcomingTaskWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UpcomingTaskWidget()
}

class UpcomingTaskWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(250.dp, 110.dp),
            DpSize(310.dp, 150.dp)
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
            UpcomingTaskWidgetContent(
                snapshot = snapshot,
                size = LocalSize.current,
                context = LocalContext.current
            )
        }
    }
}

@Composable
internal fun UpcomingTaskWidgetContent(
    snapshot: WidgetSnapshot,
    size: DpSize,
    context: Context
) {
    when (snapshot) {
        WidgetSnapshot.SignedOut -> WidgetSignedOutCard(
            context = context,
            title = "Upcoming Task",
            compact = false
        )

        is WidgetSnapshot.Ready -> {
            val colors = WidgetThemeColors.fromDarkMode(snapshot.data.preferences.darkMode)
            val upcoming = snapshot.upcomingTask
            val isCompactWidth = size.width < 270.dp

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .appWidgetBackground()
                    .background(ImageProvider(colors.backgroundDrawableRes))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (upcoming == null) {
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .clickable(
                                actionStartActivity(
                                    WidgetRoutes.intentFor(context, WidgetRoutes.ACTION_OPEN_HOME)
                                )
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WidgetBrandHeader(colors = colors, title = "Up Next")
                    }
                    Spacer(GlanceModifier.height(10.dp))
                    Text(
                        text = "No upcoming tasks",
                        style = TextStyle(
                            color = colors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.height(3.dp))
                    Text(
                        text = "Your schedule is clear. Add a task in DOIN.",
                        style = TextStyle(
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        ),
                        maxLines = 1
                    )
                    Spacer(GlanceModifier.height(10.dp))
                    Box(
                        modifier = GlanceModifier
                            .background(ImageProvider(colors.limePillDrawableRes))
                            .clickable(
                                actionStartActivity(
                                    WidgetRoutes.intentFor(context, WidgetRoutes.ACTION_ADD_TASK)
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Add Task",
                            style = TextStyle(
                                color = colors.onLime,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                } else {
                    val (task, isToday) = upcoming
                    val category = snapshot.categoriesById[task.categoryId]
                        ?: TaskCategory.DEFAULT_CATEGORIES.first()
                    val catColor = colors.categoryColor(category.colorHex)
                    val datePrefix = if (isToday) {
                        "UP NEXT"
                    } else {
                        val parsed = DoinDate.fromIsoString(task.dateIso)
                        if (parsed != null) "UPCOMING · ${parsed.shortMonthName().uppercase()} ${parsed.dayOfMonth}"
                        else "UPCOMING"
                    }
                    val startTime = WidgetDataGateway.formatStartClock(task.startMinute, snapshot.use24Hour)
                    val duration = DoinFormatters.formatDurationShort(task.durationMinutes)

                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = GlanceModifier
                                .defaultWeight()
                                .clickable(
                                    actionStartActivity(
                                        WidgetRoutes.intentFor(context, WidgetRoutes.ACTION_OPEN_PLANNER, task.id)
                                    )
                                )
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_dot),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(catColor),
                                    modifier = GlanceModifier.size(8.dp)
                                )
                                Spacer(GlanceModifier.width(6.dp))
                                Text(
                                    text = "$datePrefix · ${category.name.uppercase()}",
                                    style = TextStyle(
                                        color = catColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                                if (task.priority != TaskPriority.NONE) {
                                    val pColor = colors.priorityColor(task.priority)
                                    Spacer(GlanceModifier.width(8.dp))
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
                                }
                            }

                            Spacer(GlanceModifier.height(6.dp))

                            Text(
                                text = task.title,
                                style = TextStyle(
                                    color = colors.textPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )

                            Spacer(GlanceModifier.height(4.dp))

                            val subtaskSuffix = if (task.hasSubtasks) {
                                " · ${task.completedSubtasksCount}/${task.subtasks.size} (${task.subtaskProgressPercent}%)"
                            } else {
                                ""
                            }
                            Text(
                                text = "$startTime · $duration$subtaskSuffix",
                                style = TextStyle(
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }

                        Spacer(GlanceModifier.width(10.dp))

                        Box(
                            modifier = GlanceModifier
                                .background(ImageProvider(colors.limePillDrawableRes))
                                .clickable(
                                    actionRunCallback<StartUpcomingFocusAction>(
                                        actionParametersOf(UPCOMING_TASK_ID_KEY to task.id)
                                    )
                                )
                                .padding(
                                    horizontal = if (isCompactWidth) 12.dp else 14.dp,
                                    vertical = 10.dp
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_play),
                                    contentDescription = "Start Focus on ${task.title}",
                                    colorFilter = ColorFilter.tint(colors.onLime),
                                    modifier = GlanceModifier.size(14.dp)
                                )
                                if (!isCompactWidth) {
                                    Spacer(GlanceModifier.width(6.dp))
                                    Text(
                                        text = "Start Focus",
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
                }
            }
        }
    }
}
