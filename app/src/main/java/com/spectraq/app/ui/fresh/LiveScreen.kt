package com.spectraq.app.ui.fresh

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectraq.app.theme.FreshDimens
import com.spectraq.app.theme.FreshTheme
import com.spectraq.app.theme.FreshTypography
import com.spectraq.app.ui.dashboard.ConnectionStatus

data class LiveTelemetryData(
    val speed: Double?,
    val rpm: Double?,
    val coolant: Double?,
    val adapterLost: Boolean = false,
    val isRecording: Boolean = true,
    val isDemoMode: Boolean = false,
    val connectionStatus: ConnectionStatus = ConnectionStatus.CONNECTED,
    val recordingDurationSeconds: Long = 0L,
    val adapterName: String = "MODAXE OBDII",
    val coachEnabled: Boolean = true,
    val lastSpokenLine: String? = null
)

@Composable
fun LiveScreen(
    data: LiveTelemetryData,
    saveUi: SaveUi,
    onStopAndReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val status = liveStatusLine(
        adapterLost = data.adapterLost,
        coolant = data.coolant,
        rpm = data.rpm,
        speed = data.speed
    )
    val mins = data.recordingDurationSeconds / 60
    val secs = data.recordingDurationSeconds % 60
    val timeStr = String.format("%02d:%02d", mins, secs)
    val recLine = recordingLine(
        isDriveActive = data.isRecording,
        connectionStatus = data.connectionStatus,
        isDemoMode = data.isDemoMode,
        timeStr = timeStr
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(bottom = FreshDimens.bottomContentPadding)
    ) {
        FreshHeader()

        Spacer(modifier = Modifier.height(4.dp))

        // 1. TOP ROW: Recording info + adapter name
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = recLine.text,
                color = recLine.colorToken.toColor(),
                fontSize = 16.sp,
                fontWeight = if (recLine.kind == RecordingKind.NEUTRAL) FontWeight.W600 else FontWeight.W700,
                modifier = Modifier.weight(1f)
            )

            Text(
                text = data.adapterName,
                color = FreshTheme.colors.ink2,
                fontSize = 14.sp,
                fontWeight = FontWeight.W500,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 2. GAUGES
        // Speed full width
        FreshGaugeArc(
            value = data.speed,
            name = "SPEED",
            unit = "km/h",
            min = 0.0,
            max = 120.0,
            warnThreshold = 80.0,
            badThreshold = 100.0,
            isWide = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(FreshDimens.spaceGap))

        // RPM and Coolant side by side
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(FreshDimens.spaceGap)
        ) {
            FreshGaugeArc(
                value = data.rpm,
                name = "ENGINE SPEED",
                unit = "rpm",
                min = 0.0,
                max = 6000.0,
                warnThreshold = 4000.0,
                badThreshold = 5000.0,
                isWide = false,
                modifier = Modifier.weight(1f)
            )
            FreshGaugeArc(
                value = data.coolant,
                name = "COOLANT",
                unit = "°C",
                min = 40.0,
                max = 120.0,
                warnThreshold = 100.0,
                badThreshold = 105.0,
                isWide = false,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(FreshDimens.spaceGap))

        // 3. STATUS LINE
        FreshStatusLine(status = status)

        // 4. COACH CARD (if coach is on)
        if (data.coachEnabled) {
            Spacer(modifier = Modifier.height(FreshDimens.spaceGap))
            FreshCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "🔊",
                        fontSize = 24.sp,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "COACH",
                            color = FreshTheme.colors.ink2,
                            style = FreshTypography.label
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = data.lastSpokenLine ?: "The coach speaks when something happens.",
                            color = FreshTheme.colors.ink,
                            style = FreshTypography.coach
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 5. STOP AND MAKE REPORT
        FreshHugeButton(
            text = "Stop and make report",
            onClick = onStopAndReport,
            isDanger = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        // 6. SAVE LINE
        Text(
            text = saveUi.text,
            color = saveUi.color.toColor(),
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// Previews per Rule 8

@Preview(name = "LiveNormal - Light", showBackground = true)
@Composable
fun LiveNormalPreview() {
    FreshTheme(darkTheme = false) {
        LiveScreen(
            data = LiveTelemetryData(
                speed = 42.0,
                rpm = 1850.0,
                coolant = 91.0,
                adapterLost = false,
                isRecording = true,
                recordingDurationSeconds = 142L,
                adapterName = "MODAXE OBDII",
                coachEnabled = true,
                lastSpokenLine = "Smooth driving. Well done."
            ),
            saveUi = SaveUi(
                text = "Sent live to the workshop · all caught up",
                color = FreshColorToken.OK
            ),
            onStopAndReport = {}
        )
    }
}

@Preview(name = "LiveHot", showBackground = true)
@Composable
fun LiveHotPreview() {
    FreshTheme {
        LiveScreen(
            data = LiveTelemetryData(
                speed = 0.0,
                rpm = 1726.0,
                coolant = 112.0,
                adapterLost = false,
                isRecording = true,
                recordingDurationSeconds = 310L,
                adapterName = "MODAXE OBDII",
                coachEnabled = true,
                lastSpokenLine = "Engine hot. Pull over safely."
            ),
            saveUi = SaveUi(
                text = "Sent live to the workshop · all caught up",
                color = FreshColorToken.OK
            ),
            onStopAndReport = {}
        )
    }
}

@Preview(name = "LiveAdapterLost", showBackground = true)
@Composable
fun LiveAdapterLostPreview() {
    FreshTheme {
        LiveScreen(
            data = LiveTelemetryData(
                speed = null,
                rpm = null,
                coolant = null,
                adapterLost = true,
                isRecording = true,
                recordingDurationSeconds = 412L,
                adapterName = "MODAXE OBDII",
                coachEnabled = true,
                lastSpokenLine = null
            ),
            saveUi = SaveUi(
                text = "Saved on this phone · 2 waiting to send",
                color = FreshColorToken.WARN
            ),
            onStopAndReport = {}
        )
    }
}

@Preview(name = "LiveDemo", showBackground = true)
@Composable
fun LiveDemoPreview() {
    FreshTheme {
        LiveScreen(
            data = LiveTelemetryData(
                speed = 42.0,
                rpm = 1850.0,
                coolant = 91.0,
                adapterLost = false,
                isRecording = true,
                isDemoMode = true,
                recordingDurationSeconds = 12L,
                adapterName = "Maruti XL6 Simulator",
                coachEnabled = true,
                lastSpokenLine = "DEMO: Smooth driving"
            ),
            saveUi = SaveUi(
                text = "Saved on this phone · not sent yet",
                color = FreshColorToken.INK2
            ),
            onStopAndReport = {}
        )
    }
}
