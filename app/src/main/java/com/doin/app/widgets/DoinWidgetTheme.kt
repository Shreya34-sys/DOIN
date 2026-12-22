package com.doin.app.widgets

import androidx.compose.ui.graphics.Color
import androidx.glance.unit.ColorProvider
import com.doin.app.R
import com.doin.app.model.TaskPriority
import com.doin.app.ui.theme.DarkDoinPalette
import com.doin.app.ui.theme.DoinPalette
import com.doin.app.ui.theme.LightDoinPalette

internal data class WidgetThemeColors(
    val palette: DoinPalette,
    val backgroundDrawableRes: Int,
    val innerCardDrawableRes: Int,
    val pillDrawableRes: Int,
    val limePillDrawableRes: Int = R.drawable.widget_pill_lime,
    val checkboxCheckedRes: Int = R.drawable.widget_checkbox_checked,
    val checkboxUncheckedRes: Int = R.drawable.widget_checkbox_unchecked
) {
    val isDark: Boolean get() = palette.isDark
    val canvas: ColorProvider get() = ColorProvider(palette.canvas)
    val surfaceStandard: ColorProvider get() = ColorProvider(palette.surfaceStandard)
    val surfaceActive: ColorProvider get() = ColorProvider(palette.surfaceActive)
    val dividerSubtle: ColorProvider get() = ColorProvider(palette.dividerSubtle)
    val textPrimary: ColorProvider get() = ColorProvider(palette.textPrimary)
    val textSecondary: ColorProvider get() = ColorProvider(palette.textSecondary)
    val textMuted: ColorProvider get() = ColorProvider(palette.textMuted)
    val lime: ColorProvider get() = ColorProvider(palette.lime)
    val limeText: ColorProvider get() = ColorProvider(palette.limeTextOnSurface)
    val onLime: ColorProvider get() = ColorProvider(palette.onLime)
    val coral: ColorProvider get() = ColorProvider(palette.coral)

    fun priorityColor(priority: TaskPriority): ColorProvider = ColorProvider(
        when (priority) {
            TaskPriority.HIGH -> palette.coral
            TaskPriority.MEDIUM -> palette.orange
            TaskPriority.LOW -> palette.sky
            TaskPriority.NONE -> palette.textSecondary
        }
    )

    fun priorityShortLabel(priority: TaskPriority): String = when (priority) {
        TaskPriority.HIGH -> "High"
        TaskPriority.MEDIUM -> "Med"
        TaskPriority.LOW -> "Low"
        TaskPriority.NONE -> ""
    }

    fun categoryColor(colorHex: Long): ColorProvider {
        val color = Color(colorHex)
        return ColorProvider(
            when (colorHex) {
                0xFFB5A2FFL -> palette.lavender
                0xFF83E8BCL -> palette.mint
                0xFF83C9FFL -> palette.sky
                0xFFFFAC69L -> palette.orange
                0xFFC7F431L -> palette.limeTextOnSurface
                0xFFFF6868L -> palette.coral
                else -> color
            }
        )
    }

    companion object {
        fun fromDarkMode(darkMode: Boolean): WidgetThemeColors {
            return if (darkMode) {
                WidgetThemeColors(
                    palette = DarkDoinPalette,
                    backgroundDrawableRes = R.drawable.widget_bg_dark,
                    innerCardDrawableRes = R.drawable.widget_card_inner_dark,
                    pillDrawableRes = R.drawable.widget_pill_dark
                )
            } else {
                WidgetThemeColors(
                    palette = LightDoinPalette,
                    backgroundDrawableRes = R.drawable.widget_bg_light,
                    innerCardDrawableRes = R.drawable.widget_card_inner_light,
                    pillDrawableRes = R.drawable.widget_pill_light
                )
            }
        }
    }
}
