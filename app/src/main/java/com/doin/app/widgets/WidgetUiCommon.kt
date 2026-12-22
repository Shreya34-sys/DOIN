package com.doin.app.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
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

@Composable
internal fun WidgetSignedOutCard(
    context: Context,
    title: String,
    compact: Boolean
) {
    val colors = WidgetThemeColors.fromDarkMode(darkMode = true)
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(colors.backgroundDrawableRes))
            .clickable(actionStartActivity(WidgetRoutes.intentFor(context, WidgetRoutes.ACTION_OPEN_HOME)))
            .padding(if (compact) 14.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.Start
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_doin_logo),
                contentDescription = "DOIN",
                modifier = GlanceModifier.size(20.dp)
            )
            Spacer(GlanceModifier.width(8.dp))
            Text(
                text = "DOIN",
                style = TextStyle(
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        Spacer(GlanceModifier.height(10.dp))
        Text(
            text = title,
            style = TextStyle(
                color = colors.textPrimary,
                fontSize = if (compact) 14.sp else 16.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(GlanceModifier.height(4.dp))
        Text(
            text = "Sign in or continue offline to view your workspace.",
            style = TextStyle(
                color = colors.textSecondary,
                fontSize = 12.sp
            ),
            maxLines = 2
        )
        Spacer(GlanceModifier.height(12.dp))
        Box(
            modifier = GlanceModifier
                .background(ImageProvider(colors.limePillDrawableRes))
                .padding(horizontal = 14.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Open DOIN",
                style = TextStyle(
                    color = colors.onLime,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
internal fun WidgetBrandHeader(
    colors: WidgetThemeColors,
    title: String,
    modifier: GlanceModifier = GlanceModifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_widget_doin_logo),
            contentDescription = "DOIN",
            colorFilter = if (colors.isDark) null else ColorFilter.tint(colors.limeText),
            modifier = GlanceModifier.size(18.dp)
        )
        Spacer(GlanceModifier.width(6.dp))
        Text(
            text = title,
            style = TextStyle(
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}
