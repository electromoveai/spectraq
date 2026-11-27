package com.spectraq.app.ui.bluetooth

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.spectraq.app.obd.bluetooth.AdapterEntry
import com.spectraq.app.obd.bluetooth.AdapterSection
import com.spectraq.app.obd.bluetooth.DiscoveredDevice
import com.spectraq.app.obd.bluetooth.RecentAdapter
import com.spectraq.app.obd.bluetooth.orderAdapters
import com.spectraq.app.obd.bluetooth.toAdapterEntry
import com.spectraq.app.theme.AmberLight
import com.spectraq.app.theme.AmberWarning
import com.spectraq.app.theme.BrandBlue
import com.spectraq.app.theme.CardBgMuted
import com.spectraq.app.theme.CardBorder
import com.spectraq.app.theme.EmeraldHealthy
import com.spectraq.app.theme.EmeraldLight
import com.spectraq.app.theme.TextMuted
import com.spectraq.app.theme.TextPrimary
import com.spectraq.app.theme.TextSecondary
import com.spectraq.app.theme.WhiteSurface

@Composable
fun BluetoothScanDialog(
    devices: List<DiscoveredDevice>,
    isScanning: Boolean,
    scanError: String? = null,
    connectedAddress: String? = null,
    recentAdapters: List<RecentAdapter> = emptyList(),
    sections: List<AdapterSection>? = null,
    onRequestPermissions: (() -> Unit)? = null,
    onSelectDevice: (BluetoothDevice) -> Unit,
    onUseDemoMode: () -> Unit,
    onDismiss: () -> Unit
) {
    var isOtherDevicesExpanded by remember { mutableStateOf(false) }

    val activeSections = sections ?: remember(devices, connectedAddress, recentAdapters) {
        orderAdapters(
            entries = devices.map { it.toAdapterEntry() },
            connectedAddress = connectedAddress,
            recentList = recentAdapters
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, CardBorder, RoundedCornerShape(16.dp)),
            color = WhiteSurface
        ) {
            Column(
                modifier = Modifier.padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "CONNECT OBD-II SCANNER",
                            color = BrandBlue,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            text = "Select a Bluetooth Classic or BLE adapter",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }

                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = BrandBlue,
                            strokeWidth = 2.dp
                        )
                    }
                }

                // Error / Permission Notice Banner
                if (scanError != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(AmberLight)
                            .border(1.dp, AmberWarning.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Column {
                            Text(
                                text = scanError,
                                color = AmberWarning,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (onRequestPermissions != null && scanError.contains("permission", ignoreCase = true)) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Button(
                                    onClick = onRequestPermissions,
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text("Grant Bluetooth Permissions", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Device List
                if (activeSections.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CardBgMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (isScanning) "Searching for OBD adapters..." else "No Bluetooth devices found.",
                                color = TextMuted,
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Make sure your scanner is plugged into car & ignition is ON",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeSections.forEach { section ->
                            val isOtherSection = section.title.startsWith("Other devices")

                            item(key = "header_${section.title}") {
                                if (isOtherSection) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable { isOtherDevicesExpanded = !isOtherDevicesExpanded }
                                            .padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = section.title,
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (isOtherDevicesExpanded) "▲" else "▼",
                                            color = TextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                } else {
                                    Text(
                                        text = section.title,
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }
                            }

                            if (!isOtherSection || isOtherDevicesExpanded) {
                                items(section.items, key = { "${section.title}_${it.address}" }) { item ->
                                    DeviceRow(
                                        item = item,
                                        onClick = {
                                            val targetDevice = devices.firstOrNull { it.address.equals(item.address, ignoreCase = true) }?.device
                                                ?: try {
                                                    BluetoothAdapter.getDefaultAdapter()?.getRemoteDevice(item.address)
                                                } catch (_: Exception) {
                                                    null
                                                }
                                            if (targetDevice != null) {
                                                onSelectDevice(targetDevice)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bottom Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onUseDemoMode
                    ) {
                        Text("Use Virtual Demo", fontSize = 12.sp, color = BrandBlue, fontWeight = FontWeight.SemiBold)
                    }

                    TextButton(onClick = onDismiss) {
                        Text("Cancel", fontSize = 12.sp, color = TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
fun DeviceRow(
    item: AdapterEntry,
    onClick: () -> Unit
) {
    val isConnected = item.badge == "CONNECTED"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(WhiteSurface)
            .border(
                1.dp,
                if (isConnected) EmeraldHealthy.copy(alpha = 0.5f)
                else if (item.isLikelyObd) BrandBlue.copy(alpha = 0.5f)
                else CardBorder,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.name,
                    color = if (isConnected) EmeraldHealthy else if (item.isLikelyObd) BrandBlue else TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                if (item.isLikelyObd) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(EmeraldLight)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "OBD SCANNER",
                            color = EmeraldHealthy,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = item.address,
                color = TextMuted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )

            if (item.subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        item.badge?.let { badge ->
            Text(
                text = badge,
                color = if (badge == "CONNECTED") EmeraldHealthy else TextSecondary,
                fontSize = 10.sp,
                fontWeight = if (badge == "CONNECTED") FontWeight.Bold else FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun DeviceRow(
    item: DiscoveredDevice,
    onClick: () -> Unit
) {
    DeviceRow(item = item.toAdapterEntry(), onClick = onClick)
}
