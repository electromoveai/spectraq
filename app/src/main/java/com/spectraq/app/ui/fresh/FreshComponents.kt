package com.spectraq.app.ui.fresh

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.spectraq.app.theme.FreshDimens
import com.spectraq.app.theme.FreshTheme
import com.spectraq.app.theme.FreshTypography
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun FreshColorToken.toColor(): Color {
    val colors = FreshTheme.colors
    return when (this) {
        FreshColorToken.BG -> colors.bg
        FreshColorToken.CARD -> colors.card
        FreshColorToken.INK -> colors.ink
        FreshColorToken.INK2 -> colors.ink2
        FreshColorToken.LINE -> colors.line
        FreshColorToken.BRAND -> colors.brand
        FreshColorToken.BRAND_INK -> colors.brandInk
        FreshColorToken.OK -> colors.ok
        FreshColorToken.OK_BG -> colors.okBg
        FreshColorToken.WARN -> colors.warn
        FreshColorToken.WARN_BG -> colors.warnBg
        FreshColorToken.BAD -> colors.bad
        FreshColorToken.BAD_BG -> colors.badBg
        FreshColorToken.MUTED -> colors.muted
        FreshColorToken.TRACK -> colors.track
        FreshColorToken.GREEN -> colors.green
        FreshColorToken.AMBER -> colors.amber
        FreshColorToken.RED -> colors.red
    }
}

@Composable
fun FreshHeader(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 8.dp)
    ) {
        Text(
            text = freshHeaderTitle(),
            color = FreshTheme.colors.brand,
            fontWeight = FontWeight.W800,
            fontSize = 22.sp,
            letterSpacing = 0.02.sp
        )
    }
}

@Composable
fun FreshCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FreshDimens.radiusCard))
            .background(FreshTheme.colors.card)
            .border(1.dp, FreshTheme.colors.line, RoundedCornerShape(FreshDimens.radiusCard))
            .padding(FreshDimens.spaceCard),
        content = content
    )
}

@Composable
fun FreshHugeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isDanger: Boolean = false
) {
    if (isDanger) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(FreshDimens.radiusBtnHuge),
            border = androidx.compose.foundation.BorderStroke(2.dp, FreshTheme.colors.red),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.Transparent,
                contentColor = FreshTheme.colors.red,
                disabledContentColor = FreshTheme.colors.red.copy(alpha = 0.45f)
            ),
            modifier = modifier
                .fillMaxWidth()
                .height(FreshDimens.btnHuge)
        ) {
            Text(
                text = text,
                fontSize = 24.sp,
                fontWeight = FontWeight.W700
            )
        }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(FreshDimens.radiusBtnHuge),
            colors = ButtonDefaults.buttonColors(
                containerColor = FreshTheme.colors.brand,
                contentColor = FreshTheme.colors.brandInk,
                disabledContainerColor = FreshTheme.colors.brand.copy(alpha = 0.45f),
                disabledContentColor = FreshTheme.colors.brandInk.copy(alpha = 0.6f)
            ),
            modifier = modifier
                .fillMaxWidth()
                .height(FreshDimens.btnHuge)
        ) {
            Text(
                text = text,
                fontSize = 24.sp,
                fontWeight = FontWeight.W700
            )
        }
    }
}

@Composable
fun FreshDot(
    colorToken: FreshColorToken,
    modifier: Modifier = Modifier
) {
    val color = colorToken.toColor()
    Box(
        modifier = modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(color)
            .semantics { contentDescription = "" }
    )
}

@Composable
fun FreshStatusLine(
    status: LiveStatusUi,
    modifier: Modifier = Modifier
) {
    val (bg, textColor) = when (status.style) {
        LiveStatusStyle.OK -> Pair(FreshTheme.colors.okBg, FreshTheme.colors.ok)
        LiveStatusStyle.WARN -> Pair(FreshTheme.colors.warnBg, FreshTheme.colors.warn)
        LiveStatusStyle.BAD -> Pair(FreshTheme.colors.badBg, FreshTheme.colors.bad)
        LiveStatusStyle.MUTED -> Pair(FreshTheme.colors.muted, FreshTheme.colors.ink2)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
            }
    ) {
        Text(
            text = status.message,
            color = textColor,
            fontSize = 20.sp,
            fontWeight = FontWeight.W700
        )
    }
}

@Composable
fun FreshSafetyBox(
    message: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FreshTheme.colors.badBg)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics {
                role = Role.Image
            }
    ) {
        Text(
            text = "⚠ $message",
            color = FreshTheme.colors.bad,
            fontSize = 18.sp,
            fontWeight = FontWeight.W700
        )
    }
}

@Composable
fun FreshDraftBadge(
    modifier: Modifier = Modifier,
    text: String = "Steps from SOP v0 — draft, waiting for master-mechanic review"
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(FreshTheme.colors.warnBg)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            color = FreshTheme.colors.warn,
            fontSize = 15.sp,
            fontWeight = FontWeight.W700
        )
    }
}

@Composable
fun FreshStepCheckboxRow(
    stepNumber: Int,
    text: String,
    isChecked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(FreshDimens.checkBox)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isChecked) FreshTheme.colors.ok else FreshTheme.colors.card)
                .border(2.dp, if (isChecked) FreshTheme.colors.ok else FreshTheme.colors.ink2, RoundedCornerShape(12.dp))
                .clickable(role = Role.Checkbox, onClick = onToggle)
                .semantics {
                    contentDescription = "Step $stepNumber ${if (isChecked) "done" else "not done"}"
                },
            contentAlignment = Alignment.Center
        ) {
            if (isChecked) {
                Text(
                    text = "✓",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.W800,
                    lineHeight = 26.sp
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "$stepNumber. $text",
            color = FreshTheme.colors.ink,
            fontSize = 18.sp,
            lineHeight = 25.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
fun FreshAiBox(
    summaryText: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FreshTheme.colors.muted)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = "AI EXPLAINS (DOES NOT DECIDE)",
            color = FreshTheme.colors.ink2,
            style = FreshTypography.label
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = summaryText,
            color = FreshTheme.colors.ink,
            fontSize = 17.sp,
            lineHeight = 24.sp
        )
    }
}

@Composable
fun FreshConfirmSheet(
    isOpen: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    if (!isOpen) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.5f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = FreshTheme.colors.card
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Text(
                        text = "Sign and send this report?",
                        color = FreshTheme.colors.ink,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.W700
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "The report and the recording go to the workshop. After that they leave this phone.",
                        color = FreshTheme.colors.ink,
                        fontSize = 17.sp,
                        lineHeight = 24.sp
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(FreshDimens.touchMin),
                            shape = RoundedCornerShape(FreshDimens.radiusBtn),
                            border = androidx.compose.foundation.BorderStroke(1.dp, FreshTheme.colors.line),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = FreshTheme.colors.card,
                                contentColor = FreshTheme.colors.ink
                            )
                        ) {
                            Text(
                                text = "Not yet",
                                fontWeight = FontWeight.W700,
                                fontSize = 16.sp
                            )
                        }
                        Button(
                            onClick = onConfirm,
                            modifier = Modifier
                                .weight(1f)
                                .height(FreshDimens.touchMin),
                            shape = RoundedCornerShape(FreshDimens.radiusBtn),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FreshTheme.colors.brand,
                                contentColor = FreshTheme.colors.brandInk
                            )
                        ) {
                            Text(
                                text = "Sign and send",
                                fontWeight = FontWeight.W700,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FreshGaugeArc(
    value: Double?,
    name: String,
    unit: String,
    min: Double,
    max: Double,
    warnThreshold: Double,
    badThreshold: Double,
    isWide: Boolean,
    modifier: Modifier = Modifier
) {
    val trackColor = FreshTheme.colors.track
    val greenColor = FreshTheme.colors.green
    val amberColor = FreshTheme.colors.amber
    val redColor = FreshTheme.colors.red
    val inkColor = FreshTheme.colors.ink
    val ink2Color = FreshTheme.colors.ink2

    val targetFraction = if (value == null) {
        0f
    } else {
        ((value - min) / (max - min)).toFloat().coerceIn(0f, 1f)
    }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "gaugeArc"
    )

    val fillColor = when {
        value == null -> trackColor
        value >= badThreshold -> redColor
        value >= warnThreshold -> amberColor
        else -> greenColor
    }

    val valueText = gaugeText(value)
    val valueColor = if (value != null && value >= badThreshold) redColor else inkColor

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(FreshDimens.radiusCard))
            .background(FreshTheme.colors.card)
            .border(1.dp, FreshTheme.colors.line, RoundedCornerShape(FreshDimens.radiusCard))
            .padding(
                horizontal = if (isWide) 16.dp else 8.dp,
                vertical = if (isWide) 16.dp else 12.dp
            )
            .semantics {
                contentDescription = "$name $valueText $unit"
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isWide) 150.dp else 110.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(if (isWide) 220.dp else 170.dp, if (isWide) 140.dp else 110.dp)
            ) {
                val strokeWidthPx = 16.dp.toPx()
                val radius = (size.width - strokeWidthPx) / 2f
                val center = Offset(size.width / 2f, size.height - 20.dp.toPx())
                val startAngle = 150f
                val sweepAngle = 240f

                // Track arc
                drawArc(
                    color = trackColor,
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2, radius * 2),
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                )

                // Fill arc
                if (value != null && animatedFraction > 0.005f) {
                    drawArc(
                        color = fillColor,
                        startAngle = startAngle,
                        sweepAngle = sweepAngle * animatedFraction,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2, radius * 2),
                        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = if (isWide) 28.dp else 18.dp)
            ) {
                Text(
                    text = valueText,
                    color = valueColor,
                    style = if (isWide) FreshTypography.gaugeXl else FreshTypography.gauge
                )
                Text(
                    text = unit,
                    color = ink2Color,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.W600
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = name,
            color = ink2Color,
            style = FreshTypography.label,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun FreshTabBar(
    selectedTab: FreshTab,
    onSelectTab: (FreshTab) -> Unit,
    isRecording: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = FreshTheme.colors.card,
        border = androidx.compose.foundation.BorderStroke(1.dp, FreshTheme.colors.line)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(FreshDimens.tabHeight),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            val brandColor = FreshTheme.colors.brand
            val ink2Color = FreshTheme.colors.ink2
            val redColor = FreshTheme.colors.red

            FreshTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val tabColor = if (isSelected) brandColor else ink2Color
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(FreshDimens.tabHeight)
                        .clickable(role = Role.Tab) { onSelectTab(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    // Top 4dp selected indicator line
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .background(brandColor)
                                .align(Alignment.TopCenter)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        Box {
                            Canvas(modifier = Modifier.size(26.dp)) {
                                drawTabIcon(
                                    tab = tab,
                                    color = tabColor
                                )
                            }
                            if (tab == FreshTab.LIVE && isRecording) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(redColor)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.title,
                            color = tabColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.W600
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawTabIcon(tab: FreshTab, color: Color) {
    val strokeWidth = 2.dp.toPx()
    when (tab) {
        FreshTab.START -> {
            // Circle with play triangle inside
            val radius = size.width * 0.42f
            drawCircle(
                color = color,
                radius = radius,
                center = center,
                style = Stroke(width = strokeWidth)
            )
            val path = Path().apply {
                val cx = center.x
                val cy = center.y
                moveTo(cx - 3.5.dp.toPx(), cy - 5.dp.toPx())
                lineTo(cx + 6.dp.toPx(), cy)
                lineTo(cx - 3.5.dp.toPx(), cy + 5.dp.toPx())
                close()
            }
            drawPath(path, color)
        }
        FreshTab.LIVE -> {
            // Gauge arc with needle
            val radius = size.width * 0.38f
            drawArc(
                color = color,
                startAngle = 160f,
                sweepAngle = 220f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius + 2.dp.toPx()),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawLine(
                color = color,
                start = Offset(center.x, center.y + 2.dp.toPx()),
                end = Offset(center.x + 5.dp.toPx(), center.y - 4.dp.toPx()),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
        FreshTab.DRIVES -> {
            // Simple car shape + wheels
            val groundY = size.height * 0.72f
            drawLine(
                color = color,
                start = Offset(3.dp.toPx(), groundY),
                end = Offset(size.width - 3.dp.toPx(), groundY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
            val carBody = Path().apply {
                moveTo(5.dp.toPx(), groundY)
                lineTo(7.dp.toPx(), groundY - 6.dp.toPx())
                lineTo(10.dp.toPx(), groundY - 10.dp.toPx())
                lineTo(size.width - 8.dp.toPx(), groundY - 10.dp.toPx())
                lineTo(size.width - 5.dp.toPx(), groundY - 5.dp.toPx())
                lineTo(size.width - 4.dp.toPx(), groundY)
            }
            drawPath(carBody, color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
            drawCircle(
                color = color,
                radius = 2.2.dp.toPx(),
                center = Offset(8.dp.toPx(), groundY + 2.dp.toPx())
            )
            drawCircle(
                color = color,
                radius = 2.2.dp.toPx(),
                center = Offset(size.width - 8.dp.toPx(), groundY + 2.dp.toPx())
            )
        }
        FreshTab.REPORT -> {
            // Clipboard with check/lines
            val rx = size.width * 0.22f
            val ry = size.height * 0.16f
            val rw = size.width * 0.56f
            val rh = size.height * 0.68f
            drawRoundRect(
                color = color,
                topLeft = Offset(rx, ry),
                size = Size(rw, rh),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                style = Stroke(width = strokeWidth)
            )
            drawLine(
                color = color,
                start = Offset(rx + 4.dp.toPx(), ry + 5.dp.toPx()),
                end = Offset(rx + rw - 4.dp.toPx(), ry + 5.dp.toPx()),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(rx + 4.dp.toPx(), ry + 9.5.dp.toPx()),
                end = Offset(rx + rw - 4.dp.toPx(), ry + 9.5.dp.toPx()),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(rx + 4.dp.toPx(), ry + 14.dp.toPx()),
                end = Offset(rx + rw - 7.dp.toPx(), ry + 14.dp.toPx()),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
