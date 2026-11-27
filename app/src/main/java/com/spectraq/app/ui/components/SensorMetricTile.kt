package com.spectraq.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectraq.app.theme.BrandBlue
import com.spectraq.app.theme.CardBgMuted
import com.spectraq.app.theme.CardBorder
import com.spectraq.app.theme.EmeraldHealthy
import com.spectraq.app.theme.TextMuted
import com.spectraq.app.theme.TextPrimary
import com.spectraq.app.theme.TextSecondary
import com.spectraq.app.theme.WhiteSurface
import com.spectraq.app.ui.dashboard.SensorCategory
import com.spectraq.app.ui.dashboard.SensorData

/**
 * Clean whitish sensor tile inspired by Car Scanner ELM OBD2.
 * Displays metric name, category badge, live value with unit, and a normalized range bar.
 */
@Composable
fun SensorMetricTile(
    sensor: SensorData,
    modifier: Modifier = Modifier
) {
    val progress = if (sensor.value != null) {
        ((sensor.value - sensor.minBound) / (sensor.maxBound - sensor.minBound)).coerceIn(0.0, 1.0).toFloat()
    } else {
        0.0f
    }

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 200),
        label = "sensor_progress"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CardBorder, RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = sensor.name,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )

                val badgeColor = when (sensor.category) {
                    SensorCategory.ENGINE -> BrandBlue
                    SensorCategory.AIR_FUEL -> Color(0xFF0284C7)
                    SensorCategory.TEMPERATURES -> EmeraldHealthy
                    SensorCategory.ELECTRICAL -> Color(0xFFD97706)
                    else -> TextSecondary
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor.copy(alpha = 0.12f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = sensor.category.displayName,
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val isRunTime = sensor.id == "run_time"
                Row(verticalAlignment = Alignment.Bottom) {
                    val displayStr = if (sensor.value != null) {
                        if (isRunTime) {
                            val totalSec = sensor.value.toLong().coerceAtLeast(0)
                            val h = totalSec / 3600
                            val m = (totalSec % 3600) / 60
                            val s = totalSec % 60
                            String.format("%d:%02d:%02d", h, m, s)
                        } else if (sensor.value >= 1000) {
                            String.format("%.0f", sensor.value)
                        } else {
                            String.format("%.1f", sensor.value)
                        }
                    } else {
                        "--"
                    }
                    Text(
                        text = displayStr,
                        color = if (sensor.value != null) TextPrimary else TextMuted,
                        fontSize = 24.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    val displayUnit = if (isRunTime) "" else sensor.unit
                    if (displayUnit.isNotEmpty()) {
                        Spacer(modifier = Modifier.padding(2.dp))
                        Text(
                            text = displayUnit,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }

                if (!isRunTime) {
                    Text(
                        text = "${sensor.minBound.toInt()} … ${sensor.maxBound.toInt()}",
                        color = TextMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            val isRunTime = sensor.id == "run_time"
            if (!isRunTime) {
                Spacer(modifier = Modifier.height(8.dp))

                // Range Progress Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(CardBgMuted)
                ) {
                    if (sensor.value != null && animatedProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(animatedProgress)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(BrandBlue)
                        )
                    }
                }
            }
        }
    }
}
