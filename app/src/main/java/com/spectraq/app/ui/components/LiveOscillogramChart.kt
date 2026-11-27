package com.spectraq.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectraq.app.theme.AmberWarning
import com.spectraq.app.theme.BrandBlue
import com.spectraq.app.theme.CardBgMuted
import com.spectraq.app.theme.CardBorder
import com.spectraq.app.theme.ElectricBlue
import com.spectraq.app.theme.EmeraldHealthy
import com.spectraq.app.theme.TextMuted
import com.spectraq.app.theme.TextPrimary
import com.spectraq.app.theme.TextSecondary
import com.spectraq.app.theme.WhiteSurface
import com.spectraq.app.ui.dashboard.TelemetryChartPoint

/**
 * 60fps hardware-accelerated Compose Canvas real-time rolling oscillogram chart.
 * Visualizes dynamic driving curves (RPM, Speed, Throttle) side-by-side with crisp gridlines.
 */
@Composable
fun LiveOscillogramChart(
    points: List<TelemetryChartPoint>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CardBorder, RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header & Legends
            Text(
                text = "Live graph · last 12 s",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Legend items
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendItem(color = BrandBlue, label = "RPM")
                Spacer(modifier = Modifier.width(12.dp))
                LegendItem(color = EmeraldHealthy, label = "Speed")
                Spacer(modifier = Modifier.width(12.dp))
                LegendItem(color = AmberWarning, label = "TPS")
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Canvas Plot Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(CardBgMuted)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                ) {
                    val width = size.width
                    val height = size.height

                    // 1. Gridlines
                    val gridLines = 4
                    for (i in 0..gridLines) {
                        val y = height * (i.toFloat() / gridLines)
                        drawLine(
                            color = CardBorder,
                            start = Offset(0f, y),
                            end = Offset(width, y),
                            strokeWidth = 1f
                        )
                    }

                    if (points.size < 2) return@Canvas

                    // 2. Plot signals
                    val stepX = width / (points.size - 1).coerceAtLeast(1)

                    val rpmPath = Path()
                    val speedPath = Path()
                    val throttlePath = Path()

                    var rpmStarted = false
                    var speedStarted = false
                    var throttleStarted = false

                    points.forEachIndexed { index, pt ->
                        val x = index * stepX

                        // Normalized RPM (0 - 6000)
                        if (pt.rpm != null) {
                            val normRpm = (pt.rpm / 6000.0).coerceIn(0.0, 1.0).toFloat()
                            val yRpm = height - (normRpm * height)
                            if (!rpmStarted) {
                                rpmPath.moveTo(x, yRpm)
                                rpmStarted = true
                            } else {
                                rpmPath.lineTo(x, yRpm)
                            }
                        }

                        // Normalized Speed (0 - 150 km/h)
                        if (pt.speed != null) {
                            val normSpeed = (pt.speed / 150.0).coerceIn(0.0, 1.0).toFloat()
                            val ySpeed = height - (normSpeed * height)
                            if (!speedStarted) {
                                speedPath.moveTo(x, ySpeed)
                                speedStarted = true
                            } else {
                                speedPath.lineTo(x, ySpeed)
                            }
                        }

                        // Normalized Throttle (0 - 100 %)
                        if (pt.throttle != null) {
                            val normThrottle = (pt.throttle / 100.0).coerceIn(0.0, 1.0).toFloat()
                            val yThrottle = height - (normThrottle * height)
                            if (!throttleStarted) {
                                throttlePath.moveTo(x, yThrottle)
                                throttleStarted = true
                            } else {
                                throttlePath.lineTo(x, yThrottle)
                            }
                        }
                    }

                    // Stroke paths with anti-aliasing
                    if (rpmStarted) {
                        drawPath(
                            path = rpmPath,
                            color = BrandBlue,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    if (speedStarted) {
                        drawPath(
                            path = speedPath,
                            color = EmeraldHealthy,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    if (throttleStarted) {
                        drawPath(
                            path = throttlePath,
                            color = AmberWarning,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }

                // RPM scale min/max value labels on the left edge
                Text(
                    text = "6000 rpm",
                    color = BrandBlue,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 6.dp, top = 4.dp)
                )
                Text(
                    text = "0 rpm",
                    color = BrandBlue,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, bottom = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("-12s", color = TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text("-6s", color = TextMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text("NOW (5Hz)", color = BrandBlue, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}
