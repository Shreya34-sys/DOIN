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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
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

class DailyProgressWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DailyProgressWidget()
}

class DailyProgressWidget : GlanceAppWidget() {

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
            DailyProgressWidgetContent(
                snapshot = snapshot,
                size = LocalSize.current,
                context = LocalContext.current
            )
        }
    }
}

@Composable
internal fun DailyProgressWidgetContent(
    snapshot: WidgetSnapshot,
    size: DpSize,
    context: Context
) {
    when (snapshot) {
        WidgetSnapshot.SignedOut -> WidgetSignedOutCard(
            context = context,
            title = "Daily Progress",
            compact = true
        )

        is WidgetSnapshot.Ready -> {
            val colors = WidgetThemeColors.fromDarkMode(snapshot.data.preferences.darkMode)
            val summary = snapshot.dailyProgress
            val isWide = size.width >= 210.dp
            val ringSize = if (size.height < 130.dp) 62.dp else 72.dp
            val ringBitmap = remember(summary.completionPercent, colors.isDark) {
                WidgetProgressRing.createBitmap(
                    percent = summary.completionPercent,
                    palette = colors.palette
                )
            }

            val openInsights = actionStartActivity(
                WidgetRoutes.intentFor(context, WidgetRoutes.ACTION_OPEN_INSIGHTS)
            )

            if (isWide) {
                Row(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .appWidgetBackground()
                        .background(ImageProvider(colors.backgroundDrawableRes))
                        .clickable(openInsights)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = "DOIN",
                            style = TextStyle(
                                color = colors.limeText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Spacer(GlanceModifier.height(6.dp))
                        Text(
                            text = "Done · ${summary.completedCount} / ${summary.totalCount}",
                            style = TextStyle(
                                color = colors.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Spacer(GlanceModifier.height(2.dp))
                        Text(
                            text = summary.statusLabel,
                            style = TextStyle(
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }

                    Spacer(GlanceModifier.width(12.dp))

                    Box(
                        modifier = GlanceModifier.size(ringSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(ringBitmap),
                            contentDescription = "${summary.completionPercent}% complete",
                            modifier = GlanceModifier.fillMaxSize()
                        )
                        Text(
                            text = "${summary.completionPercent}%",
                            style = TextStyle(
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }
            } else {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .appWidgetBackground()
                        .background(ImageProvider(colors.backgroundDrawableRes))
                        .clickable(openInsights)
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Top row: DOIN label + open arrow
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DOIN",
                            style = TextStyle(
                                color = colors.limeText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            modifier = GlanceModifier.defaultWeight(),
                            maxLines = 1
                        )
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_arrow_up_right),
                            contentDescription = "Open Insights",
                            colorFilter = ColorFilter.tint(colors.textSecondary),
                            modifier = GlanceModifier.size(14.dp)
                        )
                    }

                    Spacer(GlanceModifier.defaultWeight())

                    Box(
                        modifier = GlanceModifier.size(ringSize),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            provider = ImageProvider(ringBitmap),
                            contentDescription = "${summary.completionPercent}% complete",
                            modifier = GlanceModifier.fillMaxSize()
                        )
                        Text(
                            text = "${summary.completionPercent}%",
                            style = TextStyle(
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }

                    Spacer(GlanceModifier.defaultWeight())

                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Done",
                            style = TextStyle(
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            modifier = GlanceModifier.defaultWeight(),
                            maxLines = 1
                        )
                        Text(
                            text = "${summary.completedCount} / ${summary.totalCount}",
                            style = TextStyle(
                                color = colors.textPrimary,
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
