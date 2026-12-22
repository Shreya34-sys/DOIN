package com.doin.app.widgets

import android.content.Context
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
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
import com.doin.app.domain.TimerEngine
import com.doin.app.model.ActiveTimerState
import com.doin.app.model.FocusMode
import com.doin.app.model.FocusTimerStatus
import com.doin.app.model.TaskCategory
import com.doin.app.ui.components.DoinFormatters

class FocusStartResumeAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        WidgetDataGateway.toggleTimerPlayPause(context)
    }
}

class FocusPauseAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        WidgetDataGateway.toggleTimerPlayPause(context)
    }
}

class FocusStopAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        WidgetDataGateway.stopFocusSession(context)
    }
}

class FocusTimerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FocusTimerWidget()
}

class FocusTimerWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(110.dp, 110.dp),
            DpSize(180.dp, 140.dp),
            DpSize(250.dp, 140.dp)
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
            FocusTimerWidgetContent(
                snapshot = snapshot,
                size = LocalSize.current,
                context = LocalContext.current
            )
        }
    }
}

@Composable
internal fun FocusTimerWidgetContent(
    snapshot: WidgetSnapshot,
    size: DpSize,
    context: Context
) {
    when (snapshot) {
        WidgetSnapshot.SignedOut -> WidgetSignedOutCard(
            context = context,
            title = "Focus Timer",
            compact = true
        )

        is WidgetSnapshot.Ready -> {
            val colors = WidgetThemeColors.fromDarkMode(snapshot.data.preferences.darkMode)
            val timer = snapshot.data.activeTimer
            val linkedTask = timer.taskId?.let { id ->
                snapshot.todaysTasks.firstOrNull { it.id == id }
                    ?: snapshot.data.tasks.firstOrNull { it.id == id }
            }
            val nextTask = snapshot.todaysTasks.firstOrNull { !it.isCompleted }
            val activeTask = linkedTask ?: nextTask
            val category = activeTask?.categoryId?.let { snapshot.categoriesById[it] }
                ?: TaskCategory.DEFAULT_CATEGORIES.first()
            val catColor = colors.categoryColor(category.colorHex)

            val displayTaskName = activeTask?.title
                ?: "${WidgetDataGateway.formatModeLabel(timer.mode)} Session"
            val rightLabel = if (timer.mode.isBreak) "Break" else category.name

            val timeSubtitle = when {
                timer.status == FocusTimerStatus.PAUSED -> "Paused"
                timer.mode == FocusMode.STOPWATCH -> if (timer.status == FocusTimerStatus.RUNNING) "Elapsed" else "Stopwatch"
                timer.status == FocusTimerStatus.RUNNING -> "Remaining"
                else -> timer.mode.label
            }

            val isCompactHeight = size.height < 130.dp
            val openFocus = actionStartActivity(
                WidgetRoutes.intentFor(context, WidgetRoutes.ACTION_OPEN_FOCUS)
            )

            Column(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .appWidgetBackground()
                    .background(ImageProvider(colors.backgroundDrawableRes))
                    .padding(horizontal = 14.dp, vertical = if (isCompactHeight) 10.dp else 14.dp)
            ) {
                // Top row: dot + task name on left, category on right
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .clickable(openFocus),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_dot),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(
                            if (timer.status == FocusTimerStatus.RUNNING) colors.limeText else catColor
                        ),
                        modifier = GlanceModifier.size(7.dp)
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        text = displayTaskName,
                        style = TextStyle(
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        text = rightLabel,
                        style = TextStyle(
                            color = catColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }

                Spacer(GlanceModifier.defaultWeight())

                // Timer readout + Remaining/Elapsed/Paused label
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .clickable(openFocus),
                    horizontalAlignment = Alignment.Start
                ) {
                    val displaySecs = TimerEngine.displaySeconds(timer, snapshot.nowWallMs)
                    val formatted = DoinFormatters.formatTimerClock(displaySecs)
                    val textSizeSp = when {
                        formatted.length > 5 && size.width < 170.dp -> 20f
                        formatted.length > 5 -> 24f
                        isCompactHeight -> 24f
                        else -> 28f
                    }
                    if (timer.status == FocusTimerStatus.RUNNING) {
                        val chronometerViews = buildChronometerRemoteViews(
                            context = context,
                            timer = timer,
                            textColorArgb = colors.palette.textPrimary.toArgb(),
                            textSizeSp = textSizeSp
                        )
                        AndroidRemoteViews(remoteViews = chronometerViews)
                    } else {
                        Text(
                            text = formatted,
                            style = TextStyle(
                                color = colors.textPrimary,
                                fontSize = textSizeSp.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                    Text(
                        text = timeSubtitle,
                        style = TextStyle(
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }

                Spacer(GlanceModifier.defaultWeight())

                // Controls: Start, Pause, Resume, Stop
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (timer.status) {
                        FocusTimerStatus.IDLE -> {
                            val canStart = timer.canStart
                            Box(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .background(
                                        ImageProvider(
                                            if (canStart) colors.limePillDrawableRes else colors.pillDrawableRes
                                        )
                                    )
                                    .clickable(
                                        if (canStart) actionRunCallback<FocusStartResumeAction>() else openFocus
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_widget_play),
                                        contentDescription = if (canStart) "Start focus timer" else "Set duration in Focus",
                                        colorFilter = ColorFilter.tint(
                                            if (canStart) colors.onLime else colors.textMuted
                                        ),
                                        modifier = GlanceModifier.size(14.dp)
                                    )
                                    Spacer(GlanceModifier.width(6.dp))
                                    Text(
                                        text = if (canStart) "Start" else "Set time",
                                        style = TextStyle(
                                            color = if (canStart) colors.onLime else colors.textMuted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        FocusTimerStatus.RUNNING -> {
                            Box(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .height(34.dp)
                                    .background(ImageProvider(colors.limePillDrawableRes))
                                    .clickable(actionRunCallback<FocusPauseAction>()),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_pause),
                                    contentDescription = "Pause focus timer",
                                    colorFilter = ColorFilter.tint(colors.onLime),
                                    modifier = GlanceModifier.size(16.dp)
                                )
                            }
                            Spacer(GlanceModifier.width(8.dp))
                            Box(
                                modifier = GlanceModifier
                                    .size(34.dp)
                                    .background(ImageProvider(colors.pillDrawableRes))
                                    .clickable(actionRunCallback<FocusStopAction>()),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_stop),
                                    contentDescription = "Stop focus session",
                                    colorFilter = ColorFilter.tint(colors.textPrimary),
                                    modifier = GlanceModifier.size(14.dp)
                                )
                            }
                        }

                        FocusTimerStatus.PAUSED -> {
                            Box(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .height(34.dp)
                                    .background(ImageProvider(colors.limePillDrawableRes))
                                    .clickable(actionRunCallback<FocusStartResumeAction>()),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        provider = ImageProvider(R.drawable.ic_widget_play),
                                        contentDescription = "Resume focus timer",
                                        colorFilter = ColorFilter.tint(colors.onLime),
                                        modifier = GlanceModifier.size(14.dp)
                                    )
                                    Spacer(GlanceModifier.width(4.dp))
                                    Text(
                                        text = "Resume",
                                        style = TextStyle(
                                            color = colors.onLime,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(GlanceModifier.width(8.dp))
                            Box(
                                modifier = GlanceModifier
                                    .size(34.dp)
                                    .background(ImageProvider(colors.pillDrawableRes))
                                    .clickable(actionRunCallback<FocusStopAction>()),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_stop),
                                    contentDescription = "Stop focus session",
                                    colorFilter = ColorFilter.tint(colors.textPrimary),
                                    modifier = GlanceModifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildChronometerRemoteViews(
    context: Context,
    timer: ActiveTimerState,
    textColorArgb: Int,
    textSizeSp: Float
): RemoteViews {
    val nowWall = System.currentTimeMillis()
    val nowElapsed = SystemClock.elapsedRealtime()
    val isCountDown = timer.mode != FocusMode.STOPWATCH
    val base = if (isCountDown) {
        val remMs = TimerEngine.remainingMs(timer, nowWall)
        nowElapsed + remMs
    } else {
        val elapsedMs = TimerEngine.elapsedActiveMs(timer, nowWall)
        nowElapsed - elapsedMs
    }
    return RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
        setTextColor(R.id.widget_chronometer, textColorArgb)
        setTextViewTextSize(R.id.widget_chronometer, TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        setChronometerCountDown(R.id.widget_chronometer, isCountDown)
        setChronometer(R.id.widget_chronometer, base, null, true)
    }
}
