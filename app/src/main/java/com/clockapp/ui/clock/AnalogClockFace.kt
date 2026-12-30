package com.clockapp.ui.clock

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.clockapp.ui.format.NumeralFormatter
import com.clockapp.ui.format.NumeralScript
import com.clockapp.ui.theme.ClockPalette
import com.clockapp.ui.theme.LocalClockPalette
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Decoupled Islamic-inspired dark OLED Analog Clock Face.
 * Renders 12 dial numerals in the active Numeral Script with selectable sweeping or ticking second hand.
 */
@Composable
fun AnalogClockFace(
    time: LocalTime,
    numeralScript: NumeralScript,
    showSeconds: Boolean,
    sweepSeconds: Boolean,
    modifier: Modifier = Modifier,
    palette: ClockPalette = LocalClockPalette.current
) {
    val numeralLabels = remember(numeralScript) {
        (1..12).map { NumeralFormatter.formatInt(it, numeralScript) }
    }

    val textPaint = remember(palette.onBackground) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onBackground.toArgb()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
    }

    Canvas(modifier = modifier.aspectRatio(1f)) {
        val diameter = size.minDimension
        val radius = diameter / 2f
        val center = Offset(size.width / 2f, size.height / 2f)

        // Subtle radial dial depth
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.surfaceElevated, palette.surface, palette.background),
                center = center,
                radius = radius
            ),
            radius = radius * 0.96f,
            center = center
        )

        // Outer gold/accent bezel rings
        drawCircle(
            color = palette.accent.copy(alpha = 0.72f),
            radius = radius * 0.96f,
            center = center,
            style = Stroke(width = radius * 0.018f)
        )
        drawCircle(
            color = palette.border.copy(alpha = 0.65f),
            radius = radius * 0.91f,
            center = center,
            style = Stroke(width = radius * 0.008f)
        )

        // Subtle 8-point Islamic geometric star ornament in dial center
        drawOctagramWatermark(
            center = center,
            outerRadius = radius * 0.34f,
            innerRadius = radius * 0.24f,
            color = palette.accent.copy(alpha = 0.09f),
            strokeWidth = radius * 0.008f
        )

        // 60 minute / 12 hour tick marks
        for (i in 0 until 60) {
            val isHour = i % 5 == 0
            val angleRad = Math.toRadians(i * 6.0 - 90.0)
            val outer = radius * 0.89f
            val inner = if (isHour) radius * 0.81f else radius * 0.855f
            val start = Offset(
                center.x + (inner * cos(angleRad)).toFloat(),
                center.y + (inner * sin(angleRad)).toFloat()
            )
            val end = Offset(
                center.x + (outer * cos(angleRad)).toFloat(),
                center.y + (outer * sin(angleRad)).toFloat()
            )
            drawLine(
                color = if (isHour) palette.accent else palette.onSurfaceMuted.copy(alpha = 0.45f),
                start = start,
                end = end,
                strokeWidth = if (isHour) radius * 0.020f else radius * 0.009f,
                cap = StrokeCap.Round
            )
        }

        // 12 numerals in chosen Numeral Script
        textPaint.textSize = radius * 0.145f
        val fontMetrics = textPaint.fontMetrics
        val baselineShift = -(fontMetrics.ascent + fontMetrics.descent) / 2f
        val numeralRadius = radius * 0.69f

        for (hour in 1..12) {
            val angleRad = Math.toRadians(hour * 30.0 - 90.0)
            val x = center.x + (numeralRadius * cos(angleRad)).toFloat()
            val y = center.y + (numeralRadius * sin(angleRad)).toFloat() + baselineShift
            drawContext.canvas.nativeCanvas.drawText(numeralLabels[hour - 1], x, y, textPaint)
        }

        // Hand angles
        val secFloat = if (sweepSeconds) {
            time.second + (time.nano / 1_000_000_000f)
        } else {
            time.second.toFloat()
        }
        val minFloat = time.minute + (secFloat / 60f)
        val hourFloat = (time.hour % 12) + (minFloat / 60f)

        val hourAngleRad = Math.toRadians(hourFloat * 30.0 - 90.0)
        val minuteAngleRad = Math.toRadians(minFloat * 6.0 - 90.0)
        val secondAngleRad = Math.toRadians(secFloat * 6.0 - 90.0)

        // Hour hand
        drawHand(
            center = center,
            angleRad = hourAngleRad,
            length = radius * 0.48f,
            tail = radius * 0.09f,
            strokeWidth = radius * 0.044f,
            color = palette.onBackground
        )

        // Minute hand
        drawHand(
            center = center,
            angleRad = minuteAngleRad,
            length = radius * 0.72f,
            tail = radius * 0.12f,
            strokeWidth = radius * 0.028f,
            color = palette.onBackground.copy(alpha = 0.94f)
        )

        // Second hand
        if (showSeconds) {
            drawHand(
                center = center,
                angleRad = secondAngleRad,
                length = radius * 0.78f,
                tail = radius * 0.18f,
                strokeWidth = radius * 0.012f,
                color = palette.accent
            )
        }

        // Center hub cap
        drawCircle(
            color = palette.accent,
            radius = radius * 0.042f,
            center = center
        )
        drawCircle(
            color = palette.background,
            radius = radius * 0.018f,
            center = center
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHand(
    center: Offset,
    angleRad: Double,
    length: Float,
    tail: Float,
    strokeWidth: Float,
    color: Color
) {
    val cosA = cos(angleRad).toFloat()
    val sinA = sin(angleRad).toFloat()
    val start = Offset(center.x - tail * cosA, center.y - tail * sinA)
    val end = Offset(center.x + length * cosA, center.y + length * sinA)
    drawLine(
        color = color,
        start = start,
        end = end,
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOctagramWatermark(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color,
    strokeWidth: Float
) {
    val path = Path()
    val points = 16
    for (i in 0 until points) {
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val angle = (i * 2.0 * PI / points) - (PI / 2.0)
        val x = center.x + (r * cos(angle)).toFloat()
        val y = center.y + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color, style = Stroke(width = strokeWidth))
}
