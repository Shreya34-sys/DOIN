package com.doin.app.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.toArgb
import com.doin.app.ui.theme.DoinPalette

internal object WidgetProgressRing {

    fun createBitmap(
        percent: Int,
        palette: DoinPalette,
        sizePx: Int = 216,
        strokePx: Float = 22f
    ): Bitmap {
        val clamped = percent.coerceIn(0, 100)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val inset = strokePx / 2f + 2f
        val rect = RectF(inset, inset, sizePx - inset, sizePx - inset)

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            strokeCap = Paint.Cap.ROUND
            color = palette.dividerSubtle.toArgb()
        }
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)

        if (clamped > 0) {
            val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                strokeCap = Paint.Cap.ROUND
                color = palette.lime.toArgb()
            }
            val sweep = 360f * (clamped / 100f)
            canvas.drawArc(rect, -90f, sweep, false, arcPaint)
        }
        return bitmap
    }
}
