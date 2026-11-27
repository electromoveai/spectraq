package com.spectraq.app.ui.fresh

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectraq.app.BuildConfig
import com.spectraq.app.theme.FreshDimens
import com.spectraq.app.theme.FreshTheme
import com.spectraq.app.theme.FreshTypography

data class CarDisplayInfo(
    val name: String,
    val regNo: String,
    val complaint: String? = null
)

@Composable
fun StartScreen(
    carInfo: CarDisplayInfo?,
    adapterUi: AdapterUi,
    isDriveMode: Boolean,
    voiceCoachEnabled: Boolean,
    onToggleVoiceCoach: (Boolean) -> Unit,
    onChangeCar: () -> Unit,
    onAdapterAction: (String) -> Unit,
    onStartTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(bottom = FreshDimens.bottomContentPadding)
    ) {
        FreshHeader()

        Spacer(modifier = Modifier.height(4.dp))

        // 1. CAR CARD
        FreshCard {
            Text(
                text = "CAR",
                color = FreshTheme.colors.ink2,
                style = FreshTypography.label
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = carInfo?.name ?: "No car chosen",
                        color = FreshTheme.colors.ink,
                        style = FreshTypography.big,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = carInfo?.regNo ?: "Choose a car to start diagnostics",
                        color = FreshTheme.colors.ink2,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.W400
                    )
                    if (!carInfo?.complaint.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = carInfo.complaint,
                            color = FreshTheme.colors.ink2,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.W400,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.padding(horizontal = 6.dp))
                OutlinedButton(
                    onClick = onChangeCar,
                    modifier = Modifier.height(FreshDimens.touchMin),
                    shape = RoundedCornerShape(FreshDimens.radiusBtn),
                    border = androidx.compose.foundation.BorderStroke(2.dp, FreshTheme.colors.brand),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = FreshTheme.colors.card,
                        contentColor = FreshTheme.colors.brand
                    )
                ) {
                    Text(
                        text = if (carInfo != null) "Change" else "Choose car",
                        fontWeight = FontWeight.W700,
                        fontSize = 16.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(FreshDimens.spaceGap))

        // 2. ADAPTER CARD
        FreshCard(
            modifier = Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
            }
        ) {
            Text(
                text = "ADAPTER",
                color = FreshTheme.colors.ink2,
                style = FreshTypography.label
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                FreshDot(
                    colorToken = adapterUi.dotColor,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = adapterUi.message,
                        color = FreshTheme.colors.ink,
                        style = FreshTypography.status
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = adapterUi.hint,
                        color = FreshTheme.colors.ink2,
                        style = FreshTypography.hint
                    )
                    if (adapterUi.actionText != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { onAdapterAction(adapterUi.actionText) },
                            modifier = Modifier.height(FreshDimens.touchMin),
                            shape = RoundedCornerShape(FreshDimens.radiusBtn),
                            border = androidx.compose.foundation.BorderStroke(2.dp, FreshTheme.colors.brand),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = FreshTheme.colors.card,
                                contentColor = FreshTheme.colors.brand
                            )
                        ) {
                            Text(
                                text = adapterUi.actionText,
                                fontWeight = FontWeight.W700,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
        }

        // 3. DRIVE MODE CARD (Drive build only)
        if (isDriveMode) {
            Spacer(modifier = Modifier.height(FreshDimens.spaceGap))
            FreshCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Drive mode",
                            color = FreshTheme.colors.ink,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.W700
                        )
                        Text(
                            text = "Voice coach speaks during test drives",
                            color = FreshTheme.colors.ink2,
                            fontSize = 14.sp
                        )
                    }
                    Switch(
                        checked = voiceCoachEnabled,
                        onCheckedChange = onToggleVoiceCoach,
                        modifier = Modifier.semantics { role = Role.Switch },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = FreshTheme.colors.brandInk,
                            checkedTrackColor = FreshTheme.colors.brand,
                            uncheckedThumbColor = FreshTheme.colors.ink2,
                            uncheckedTrackColor = FreshTheme.colors.muted,
                            uncheckedBorderColor = FreshTheme.colors.line
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // 4. START BUTTON
        FreshHugeButton(
            text = "Start",
            onClick = onStartTap,
            enabled = adapterUi.startEnabled
        )

        if (adapterUi.startReason != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = adapterUi.startReason,
                color = FreshTheme.colors.ink2,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 5. FOOTER
        Text(
            text = startFooterText(isDriveMode),
            color = FreshTheme.colors.ink2,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = startFooterVersionText(BuildConfig.VERSION_NAME),
            color = FreshTheme.colors.ink2,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// Previews per Rule 8

@Preview(name = "StartReady - Light", showBackground = true)
@Composable
fun StartReadyPreview() {
    FreshTheme(darkTheme = false) {
        StartScreen(
            carInfo = CarDisplayInfo("Maruti Suzuki XL6 Zeta", "MH12 XX 0000", "AC cooling slow"),
            adapterUi = AdapterUi(
                state = AdapterState.READY,
                dotColor = FreshColorToken.GREEN,
                message = "Adapter ready — MODAXE OBDII",
                hint = "Plugged in and talking to the car.",
                actionText = null,
                startEnabled = true
            ),
            isDriveMode = true,
            voiceCoachEnabled = true,
            onToggleVoiceCoach = {},
            onChangeCar = {},
            onAdapterAction = {},
            onStartTap = {}
        )
    }
}

@Preview(name = "StartReady - Dark", showBackground = true)
@Composable
fun StartReadyDarkPreview() {
    FreshTheme(darkTheme = true) {
        StartScreen(
            carInfo = CarDisplayInfo("Maruti Suzuki XL6 Zeta", "MH12 XX 0000"),
            adapterUi = AdapterUi(
                state = AdapterState.READY,
                dotColor = FreshColorToken.GREEN,
                message = "Adapter ready — MODAXE OBDII",
                hint = "Plugged in and talking to the car.",
                actionText = null,
                startEnabled = true
            ),
            isDriveMode = true,
            voiceCoachEnabled = true,
            onToggleVoiceCoach = {},
            onChangeCar = {},
            onAdapterAction = {},
            onStartTap = {}
        )
    }
}

@Preview(name = "StartBusy", showBackground = true)
@Composable
fun StartBusyPreview() {
    FreshTheme {
        StartScreen(
            carInfo = CarDisplayInfo("Maruti Suzuki XL6 Zeta", "MH12 XX 0000"),
            adapterUi = AdapterUi(
                state = AdapterState.BUSY,
                dotColor = FreshColorToken.RED,
                message = "Adapter busy",
                hint = "Another app may be using it. Close other OBD apps, then tap Retry.",
                actionText = "Retry",
                startEnabled = false,
                startReason = "Start works when the adapter is ready."
            ),
            isDriveMode = true,
            voiceCoachEnabled = true,
            onToggleVoiceCoach = {},
            onChangeCar = {},
            onAdapterAction = {},
            onStartTap = {}
        )
    }
}

@Preview(name = "StartBluetoothOff", showBackground = true)
@Composable
fun StartBluetoothOffPreview() {
    FreshTheme {
        StartScreen(
            carInfo = CarDisplayInfo("Maruti Suzuki XL6 Zeta", "MH12 XX 0000"),
            adapterUi = AdapterUi(
                state = AdapterState.BT_OFF,
                dotColor = FreshColorToken.RED,
                message = "Bluetooth is off",
                hint = "Turn Bluetooth on to reach the adapter.",
                actionText = "Turn Bluetooth on",
                startEnabled = false,
                startReason = "Turn Bluetooth on first."
            ),
            isDriveMode = true,
            voiceCoachEnabled = true,
            onToggleVoiceCoach = {},
            onChangeCar = {},
            onAdapterAction = {},
            onStartTap = {}
        )
    }
}
