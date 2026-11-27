package com.spectraq.app.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.spectraq.app.network.NetworkConfig
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spectraq.app.auth.AuthManager
import com.spectraq.app.theme.AmberWarning
import com.spectraq.app.theme.BrandBlue
import com.spectraq.app.theme.CardBgMuted
import com.spectraq.app.theme.CardBorder
import com.spectraq.app.theme.CrimsonAlert
import com.spectraq.app.theme.CrimsonLight
import com.spectraq.app.theme.EmeraldHealthy
import com.spectraq.app.theme.EmeraldLight
import com.spectraq.app.theme.TextMuted
import com.spectraq.app.theme.TextPrimary
import com.spectraq.app.theme.TextSecondary
import com.spectraq.app.theme.WhiteCanvas
import com.spectraq.app.theme.WhiteSurface

@Composable
fun LoginScreen(
    authManager: AuthManager,
    onLoginSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LoginViewModel = viewModel { LoginViewModel(authManager) }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    var showServerDialog by remember { mutableStateOf(false) }
    var configuredUrl by remember { mutableStateOf(NetworkConfig.getBaseUrl()) }

    LaunchedEffect(state.isAuthenticated) {
        if (state.isAuthenticated) {
            onLoginSuccess()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WhiteCanvas)
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // --- 1. Branding & Header Section ---
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Minimalist Modern Logo Box
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(WhiteSurface)
                    .border(2.dp, BrandBlue, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "SQ",
                    color = BrandBlue,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "SPECTRAQ",
                color = TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp
            )

            Text(
                text = "AUTOMOTIVE WORKSHOP COCKPIT",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Workshop Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(WhiteSurface)
                    .border(1.dp, CardBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(EmeraldHealthy)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = state.shopName,
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // --- 2. Technician Selector & PIN Indicator Section ---
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "SELECT TECHNICIAN",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Technician Profiles Chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                state.availableProfiles.forEach { profile ->
                    val isSelected = profile.id == state.selectedProfileId
                    val chipBg by animateColorAsState(
                        targetValue = if (isSelected) BrandBlue else WhiteSurface,
                        animationSpec = tween(200),
                        label = "chipBg"
                    )
                    val chipBorder by animateColorAsState(
                        targetValue = if (isSelected) BrandBlue else CardBorder,
                        animationSpec = tween(200),
                        label = "chipBorder"
                    )

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(chipBg)
                            .border(1.dp, chipBorder, RoundedCornerShape(12.dp))
                            .clickable { viewModel.onSelectProfile(profile.id) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile.name,
                            color = if (isSelected) Color.White else TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "ENTER 6-DIGIT SHOP PIN",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 6 PIN Dots Indicator
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                repeat(6) { index ->
                    val isFilled = index < state.enteredPin.length
                    val isError = state.errorMessage != null && !state.isLocked

                    val dotColor = when {
                        state.isLocked -> CrimsonAlert
                        isError -> CrimsonAlert
                        isFilled -> BrandBlue
                        else -> WhiteSurface
                    }

                    val borderColor = when {
                        state.isLocked -> CrimsonAlert
                        isError -> CrimsonAlert
                        isFilled -> BrandBlue
                        else -> CardBorder
                    }

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .border(1.5.dp, borderColor, CircleShape)
                    )
                }
            }

            // Error Message or Lockout Notice
            Spacer(modifier = Modifier.height(14.dp))
            AnimatedVisibility(visible = state.errorMessage != null || state.isLocked) {
                if (state.isLocked) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CrimsonLight),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CrimsonAlert, RoundedCornerShape(10.dp))
                            .padding(vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "🔒 SECURITY LOCKOUT ACTIVE",
                                color = CrimsonAlert,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val minutes = state.lockoutRemainingSeconds / 60
                            val seconds = state.lockoutRemainingSeconds % 60
                            val formattedTime = String.format("%02d:%02d", minutes, seconds)
                            Text(
                                text = "5 failed attempts exceeded. Unlocks in $formattedTime",
                                color = TextPrimary,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else if (state.errorMessage != null) {
                    Text(
                        text = state.errorMessage ?: "",
                        color = CrimsonAlert,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // --- 3. Glove-Friendly Clean Numeric Keypad ---
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val keypad = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("C", "0", "⌫")
            )

            keypad.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    row.forEach { key ->
                        KeypadButton(
                            text = key,
                            isEnabled = !state.isLocked,
                            onClick = {
                                when (key) {
                                    "C" -> viewModel.onClearClick()
                                    "⌫" -> viewModel.onBackspaceClick()
                                    else -> viewModel.onDigitClick(key)
                                }
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- 4. Bench Testing & Demo Bypass Shortcut ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(WhiteSurface)
                .border(1.dp, CardBorder, RoundedCornerShape(12.dp))
                .clickable(enabled = !state.isLocked) {
                    viewModel.onQuickBenchLogin()
                }
                .padding(vertical = 12.dp, horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "⚡",
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = "Bench demo login",
                    color = BrandBlue,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "For the test bench only",
                    color = TextMuted,
                    fontSize = 10.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        val hostPort = configuredUrl.removePrefix("http://").removePrefix("https://").trimEnd('/')
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { showServerDialog = true }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Server: $hostPort · Change",
                color = TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showServerDialog) {
        var inputUrl by remember { mutableStateOf(NetworkConfig.getBaseUrl()) }
        AlertDialog(
            onDismissRequest = { showServerDialog = false },
            title = {
                Text(
                    text = "Backend Server Address",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Select environment preset or enter custom host URL:",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = inputUrl,
                        onValueChange = { inputUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { inputUrl = NetworkConfig.EMULATOR_URL },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = CardBgMuted, contentColor = TextPrimary)
                        ) {
                            Text("Emulator\n(10.0.2.2:8000)", fontSize = 10.sp, textAlign = TextAlign.Center)
                        }
                        Button(
                            onClick = { inputUrl = NetworkConfig.LOCALHOST_URL },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = CardBgMuted, contentColor = TextPrimary)
                        ) {
                            Text("Localhost\n(127.0.0.1:8000)", fontSize = 10.sp, textAlign = TextAlign.Center)
                        }
                    }
                    Button(
                        onClick = { inputUrl = NetworkConfig.REMOTE_URL },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = CardBgMuted, contentColor = TextPrimary)
                    ) {
                        Text("Remote server", fontSize = 10.sp, textAlign = TextAlign.Center)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        NetworkConfig.setBaseUrl(inputUrl)
                        configuredUrl = NetworkConfig.getBaseUrl()
                        showServerDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                ) {
                    Text("Apply & Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showServerDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun KeypadButton(
    text: String,
    isEnabled: Boolean,
    onClick: () -> Unit
) {
    val isActionKey = text == "C" || text == "⌫"
    val buttonColor = if (isActionKey) CardBgMuted else WhiteSurface
    val textColor = when {
        !isEnabled -> TextMuted
        text == "C" -> AmberWarning
        text == "⌫" -> CrimsonAlert
        else -> TextPrimary
    }

    Box(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .size(width = 86.dp, height = 54.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(buttonColor)
            .border(1.dp, CardBorder, RoundedCornerShape(14.dp))
            .clickable(
                enabled = isEnabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = BrandBlue),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = if (isActionKey) 18.sp else 22.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
