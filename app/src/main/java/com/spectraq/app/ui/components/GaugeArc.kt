package com.spectraq.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectraq.app.theme.BorderSubtle
import com.spectraq.app.theme.DarkCard
import com.spectraq.app.theme.NeonCyan
import com.spectraq.app.theme.TextMuted
import com.spectraq.app.theme.TextPrimary
import com.spectraq.app.theme.TextSecondary
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-performance 240-degree radial gauge built with Compose Canvas.
 * Supports fluid micro-animations, redline thresholds, and strict absence handling ("--").
 */
@Composable
fun GaugeArc(
    value: Double?,
    minValue: Double = 0.0,
    maxValue: Double = 8000.0,
    title: String,
    unit: String,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp,
    activeColor: Color = NeonCyan,
    warningColor: Color? = null,
    warningThreshold: Double? = null,
    strokeWidth: Float = 22f
) {
    val normalizedValue = if (value != null) {
        ((value - minValue) / (maxValue - minValue)).coerceIn(0.0, 1.0).toFloat()
    } else {
        0.0f
    }

    val animatedProgress by animateFloatAsState(
        targetValue = normalizedValue,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "gauge_arc_anim"
    )

    val isWarning = warningThreshold != null && value != null && value >= warningThreshold
    val currentColor = if (isWarning && warningColor != null) warningColor else activeColor

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val canvasSize = size.toPx()
            val padding = strokeWidth + 8f
            val arcSize = canvasSize - (padding * 2)
            val topLeft = Offset(padding, padding)

            val startAngle = 150f
            val totalSweep = 240f

            // 1. Background Inactive Track
            drawArc(
                color = BorderSubtle,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = Size(arcSize, arcSize),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // 2. Active Telemetry Arc (if value is present)
            if (value != null && animatedProgress > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(currentColor.copy(alpha = 0.6f), currentColor)
                    ),
                    startAngle = startAngle,
                    sweepAngle = totalSweep * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = Size(arcSize, arcSize),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }

            // 3. Indicator Needle Tip
            val needleAngleRad = Math.toRadians((startAngle + (totalSweep * animatedProgress)).toDouble())
            val radius = arcSize / 2f
            val center = Offset(canvasSize / 2f, canvasSize / 2f)
            val needleTip = Offset(
                x = (center.x + (radius * cos(needleAngleRad))).toFloat(),
                y = (center.y + (radius * sin(needleAngleRad))).toFloat()
            )

            drawCircle(
                color = if (value != null) currentColor else TextMuted,
                radius = strokeWidth * 0.45f,
                center = needleTip
            )
        }

        // Center Digital Readout & Unit
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title.uppercase(),
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Absence Invariant: Render "--" if null, never fabricate "0"
            val displayValue = if (value != null) {
                if (value >= 1000) String.format("%.0f", value) else String.format("%.1f", value)
            } else {
                "--"
            }

            Text(
                text = displayValue,
                color = if (value != null) TextPrimary else TextMuted,
                fontSize = 28.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = unit,
                color = if (value != null) currentColor else TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
