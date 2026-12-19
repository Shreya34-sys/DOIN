package com.doin.app.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Vector DOIN emblem: broken circular lime outline framing a crisp D + checkmark motif.
 */
@Composable
fun DoinLogoMark(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val strokePx = this.size.minDimension * 0.11f
        val inset = strokePx * 0.7f
        val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)

        // Broken circular outer ring (gap at top-right like reference emblem)
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 295f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )

        // Inner D spine & bowl
        val w = this.size.width
        val h = this.size.height
        val dPath = Path().apply {
            moveTo(w * 0.36f, h * 0.31f)
            lineTo(w * 0.36f, h * 0.69f)
            lineTo(w * 0.50f, h * 0.69f)
            cubicTo(
                w * 0.69f, h * 0.69f,
                w * 0.69f, h * 0.31f,
                w * 0.50f, h * 0.31f
            )
            close()
        }
        drawPath(
            path = dPath,
            color = color,
            style = Stroke(width = strokePx * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Subtle inner checkmark accent inside D
        val checkPath = Path().apply {
            moveTo(w * 0.43f, h * 0.51f)
            lineTo(w * 0.49f, h * 0.57f)
            lineTo(w * 0.59f, h * 0.44f)
        }
        drawPath(
            path = checkPath,
            color = color,
            style = Stroke(width = strokePx * 0.78f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

object DoinIcons {

    private fun outlinedIcon(
        name: String,
        strokeWidth: Float = 1.8f,
        block: androidx.compose.ui.graphics.vector.ImageVector.Builder.() -> Unit
    ): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            block()
        }.build()
    }

    val HomeOutline: ImageVector by lazy {
        outlinedIcon("HomeOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 10.5f)
                lineTo(12f, 4f)
                lineTo(20f, 10.5f)
                verticalLineTo(19f)
                arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 20.5f)
                horizontalLineTo(14.5f)
                verticalLineTo(14.5f)
                horizontalLineTo(9.5f)
                verticalLineTo(20.5f)
                horizontalLineTo(5.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 4f, 19f)
                close()
            }
        }
    }

    val CalendarOutline: ImageVector by lazy {
        outlinedIcon("CalendarOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 5.5f)
                horizontalLineTo(19f)
                arcTo(1.5f, 1.5f, 0f, false, true, 20.5f, 7f)
                verticalLineTo(19f)
                arcTo(1.5f, 1.5f, 0f, false, true, 19f, 20.5f)
                horizontalLineTo(5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 3.5f, 19f)
                verticalLineTo(7f)
                arcTo(1.5f, 1.5f, 0f, false, true, 5f, 5.5f)
                close()
                moveTo(8f, 3.5f)
                verticalLineTo(6.5f)
                moveTo(16f, 3.5f)
                verticalLineTo(6.5f)
                moveTo(3.5f, 10f)
                horizontalLineTo(20.5f)
            }
        }
    }

    val StopwatchOutline: ImageVector by lazy {
        outlinedIcon("StopwatchOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10f, 3f)
                horizontalLineTo(14f)
                moveTo(12f, 3f)
                verticalLineTo(5.5f)
                moveTo(17.5f, 7.5f)
                lineTo(19f, 6f)
                moveTo(12f, 13.5f)
                lineTo(15f, 10.5f)
                moveTo(19.5f, 13.5f)
                arcTo(7.5f, 7.5f, 0f, true, true, 4.5f, 13.5f)
                arcTo(7.5f, 7.5f, 0f, true, true, 19.5f, 13.5f)
            }
        }
    }

    val InsightsSparkles: ImageVector by lazy {
        outlinedIcon("InsightsSparkles") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.5f, 17f)
                lineTo(8.5f, 12f)
                lineTo(12.5f, 15.5f)
                lineTo(19.5f, 8.5f)
                moveTo(16f, 8.5f)
                horizontalLineTo(19.5f)
                verticalLineTo(12f)
            }
            path(
                fill = SolidColor(Color.Black)
            ) {
                moveTo(7f, 5f)
                lineTo(7.6f, 6.4f)
                lineTo(9f, 7f)
                lineTo(7.6f, 7.6f)
                lineTo(7f, 9f)
                lineTo(6.4f, 7.6f)
                lineTo(5f, 7f)
                lineTo(6.4f, 6.4f)
                close()
            }
        }
    }

    val PersonOutline: ImageVector by lazy {
        outlinedIcon("PersonOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15.5f, 8f)
                arcTo(3.5f, 3.5f, 0f, true, true, 8.5f, 8f)
                arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 8f)
                moveTo(5f, 20f)
                curveTo(5f, 16.5f, 8f, 14.5f, 12f, 14.5f)
                curveTo(16f, 14.5f, 19f, 16.5f, 19f, 20f)
            }
        }
    }

    val BellOutline: ImageVector by lazy {
        outlinedIcon("BellOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(18f, 15.5f)
                verticalLineTo(10.5f)
                curveTo(18f, 7.2f, 15.5f, 4.8f, 12f, 4.8f)
                curveTo(8.5f, 4.8f, 6f, 7.2f, 6f, 10.5f)
                verticalLineTo(15.5f)
                lineTo(4.2f, 17.5f)
                horizontalLineTo(19.8f)
                close()
                moveTo(10f, 19.5f)
                curveTo(10.4f, 20.4f, 11.1f, 20.8f, 12f, 20.8f)
                curveTo(12.9f, 20.8f, 13.6f, 20.4f, 14f, 19.5f)
            }
        }
    }

    val BoltOutline: ImageVector by lazy {
        outlinedIcon("BoltOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13.5f, 3f)
                lineTo(6.5f, 13f)
                horizontalLineTo(12f)
                lineTo(10.5f, 21f)
                lineTo(17.5f, 11f)
                horizontalLineTo(12f)
                close()
            }
        }
    }

    val PauseIcon: ImageVector by lazy {
        outlinedIcon("PauseIcon") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(9f, 6.5f)
                verticalLineTo(17.5f)
                moveTo(15f, 6.5f)
                verticalLineTo(17.5f)
            }
        }
    }

    val PlayOutline: ImageVector by lazy {
        outlinedIcon("PlayOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8f, 6f)
                lineTo(18f, 12f)
                lineTo(8f, 18f)
                close()
            }
        }
    }

    val CheckCircleOutline: ImageVector by lazy {
        outlinedIcon("CheckCircleOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 3f, 12f)
                arcTo(9f, 9f, 0f, true, true, 21f, 12f)
                moveTo(8.5f, 12.2f)
                lineTo(11f, 14.7f)
                lineTo(15.8f, 9.6f)
            }
        }
    }

    val CheckIcon: ImageVector by lazy {
        outlinedIcon("CheckIcon") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.5f, 12.5f)
                lineTo(10f, 17f)
                lineTo(18.5f, 7.5f)
            }
        }
    }

    val PlusIcon: ImageVector by lazy {
        outlinedIcon("PlusIcon") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 5.5f)
                verticalLineTo(18.5f)
                moveTo(5.5f, 12f)
                horizontalLineTo(18.5f)
            }
        }
    }

    val CopyOutline: ImageVector by lazy {
        outlinedIcon("CopyOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 8f)
                horizontalLineTo(18f)
                arcTo(1.5f, 1.5f, 0f, false, true, 19.5f, 9.5f)
                verticalLineTo(19f)
                arcTo(1.5f, 1.5f, 0f, false, true, 18f, 20.5f)
                horizontalLineTo(9f)
                arcTo(1.5f, 1.5f, 0f, false, true, 7.5f, 19f)
                verticalLineTo(9.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 9f, 8f)
                close()
                moveTo(15f, 5f)
                horizontalLineTo(6f)
                arcTo(1.5f, 1.5f, 0f, false, false, 4.5f, 6.5f)
                verticalLineTo(16f)
            }
        }
    }

    val BookmarkOutline: ImageVector by lazy {
        outlinedIcon("BookmarkOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 4.5f)
                horizontalLineTo(17f)
                arcTo(1.5f, 1.5f, 0f, false, true, 18.5f, 6f)
                verticalLineTo(20f)
                lineTo(12f, 15.8f)
                lineTo(5.5f, 20f)
                verticalLineTo(6f)
                arcTo(1.5f, 1.5f, 0f, false, true, 7f, 4.5f)
                close()
            }
        }
    }

    val WarningTriangle: ImageVector by lazy {
        outlinedIcon("WarningTriangle") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4f)
                lineTo(20.5f, 19f)
                horizontalLineTo(3.5f)
                close()
                moveTo(12f, 9.8f)
                verticalLineTo(13.8f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 16.8f)
                arcTo(0.9f, 0.9f, 0f, true, true, 11.99f, 16.8f)
                close()
            }
        }
    }

    val DragHandle: ImageVector by lazy {
        outlinedIcon("DragHandle") {
            val xs = listOf(9f, 15f)
            val ys = listOf(6.5f, 12f, 17.5f)
            for (x in xs) {
                for (y in ys) {
                    path(fill = SolidColor(Color.Black)) {
                        moveTo(x + 1.3f, y)
                        arcTo(1.3f, 1.3f, 0f, true, true, x - 1.3f, y)
                        arcTo(1.3f, 1.3f, 0f, true, true, x + 1.3f, y)
                        close()
                    }
                }
            }
        }
    }

    val RepeatIcon: ImageVector by lazy {
        outlinedIcon("RepeatIcon") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(17f, 4.5f)
                lineTo(19.5f, 7f)
                lineTo(17f, 9.5f)
                moveTo(5f, 11f)
                verticalLineTo(9f)
                arcTo(2f, 2f, 0f, false, true, 7f, 7f)
                horizontalLineTo(19f)
                moveTo(7f, 19.5f)
                lineTo(4.5f, 17f)
                lineTo(7f, 14.5f)
                moveTo(19f, 13f)
                verticalLineTo(15f)
                arcTo(2f, 2f, 0f, false, true, 17f, 17f)
                horizontalLineTo(5f)
            }
        }
    }

    val WaveformIcon: ImageVector by lazy {
        outlinedIcon("WaveformIcon") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 10f)
                verticalLineTo(14f)
                moveTo(8f, 7f)
                verticalLineTo(17f)
                moveTo(12f, 4.5f)
                verticalLineTo(19.5f)
                moveTo(16f, 7.5f)
                verticalLineTo(16.5f)
                moveTo(20f, 10f)
                verticalLineTo(14f)
            }
        }
    }

    val ResetIcon: ImageVector by lazy {
        outlinedIcon("ResetIcon") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 12f)
                arcTo(7.5f, 7.5f, 0f, true, true, 7.2f, 17.8f)
                moveTo(4.5f, 7.5f)
                verticalLineTo(12f)
                horizontalLineTo(9f)
            }
        }
    }

    val InfoOutline: ImageVector by lazy {
        outlinedIcon("InfoOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(20.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, true, true, 3.5f, 12f)
                arcTo(8.5f, 8.5f, 0f, true, true, 20.5f, 12f)
                moveTo(12f, 11f)
                verticalLineTo(16f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(12.9f, 8f)
                arcTo(0.9f, 0.9f, 0f, true, true, 11.1f, 8f)
                arcTo(0.9f, 0.9f, 0f, true, true, 12.9f, 8f)
                close()
            }
        }
    }

    val MailOutline: ImageVector by lazy {
        outlinedIcon("MailOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 6.5f)
                horizontalLineTo(19.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 21f, 8f)
                verticalLineTo(16f)
                arcTo(1.5f, 1.5f, 0f, false, true, 19.5f, 17.5f)
                horizontalLineTo(4.5f)
                arcTo(1.5f, 1.5f, 0f, false, true, 3f, 16f)
                verticalLineTo(8f)
                arcTo(1.5f, 1.5f, 0f, false, true, 4.5f, 6.5f)
                close()
                moveTo(4f, 7.5f)
                lineTo(12f, 13f)
                lineTo(20f, 7.5f)
            }
        }
    }

    val HourglassOutline: ImageVector by lazy {
        outlinedIcon("HourglassOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 4.5f)
                horizontalLineTo(17.5f)
                moveTo(6.5f, 19.5f)
                horizontalLineTo(17.5f)
                moveTo(8f, 4.5f)
                verticalLineTo(7.5f)
                lineTo(12f, 12f)
                lineTo(16f, 7.5f)
                verticalLineTo(4.5f)
                moveTo(8f, 19.5f)
                verticalLineTo(16.5f)
                lineTo(12f, 12f)
                lineTo(16f, 16.5f)
                verticalLineTo(19.5f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        outlinedIcon("ChevronRight") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.5f, 6.5f)
                lineTo(15f, 12f)
                lineTo(9.5f, 17.5f)
            }
        }
    }

    val ChevronLeft: ImageVector by lazy {
        outlinedIcon("ChevronLeft") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14.5f, 6.5f)
                lineTo(9f, 12f)
                lineTo(14.5f, 17.5f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        outlinedIcon("ChevronDown") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 9.5f)
                lineTo(12f, 15f)
                lineTo(17.5f, 9.5f)
            }
        }
    }

    val TrashOutline: ImageVector by lazy {
        outlinedIcon("TrashOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 7f)
                horizontalLineTo(19.5f)
                moveTo(9.5f, 4.5f)
                horizontalLineTo(14.5f)
                moveTo(6.5f, 7f)
                verticalLineTo(19f)
                arcTo(1.5f, 1.5f, 0f, false, false, 8f, 20.5f)
                horizontalLineTo(16f)
                arcTo(1.5f, 1.5f, 0f, false, false, 17.5f, 19f)
                verticalLineTo(7f)
                moveTo(10f, 10.5f)
                verticalLineTo(16.5f)
                moveTo(14f, 10.5f)
                verticalLineTo(16.5f)
            }
        }
    }

    val LogoutOutline: ImageVector by lazy {
        outlinedIcon("LogoutOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(14f, 5.5f)
                horizontalLineTo(6.5f)
                arcTo(1.5f, 1.5f, 0f, false, false, 5f, 7f)
                verticalLineTo(17f)
                arcTo(1.5f, 1.5f, 0f, false, false, 6.5f, 18.5f)
                horizontalLineTo(14f)
                moveTo(10.5f, 12f)
                horizontalLineTo(20f)
                moveTo(17f, 9f)
                lineTo(20f, 12f)
                lineTo(17f, 15f)
            }
        }
    }
}
