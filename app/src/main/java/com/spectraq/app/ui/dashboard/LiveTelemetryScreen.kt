package com.spectraq.app.ui.dashboard

import android.Manifest
import android.app.Activity
import android.os.Build
import android.view.WindowManager
import com.spectraq.app.network.DiagnosticFinding
import com.spectraq.app.network.VisitReport
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.spectraq.app.obd.bluetooth.SharedPreferencesRecentAdapterStore
import com.spectraq.app.obd.bluetooth.orderAdapters
import com.spectraq.app.obd.bluetooth.toAdapterEntry
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spectraq.app.obd.bluetooth.BluetoothScannerManager
import com.spectraq.app.theme.AmberLight
import com.spectraq.app.theme.AmberWarning
import com.spectraq.app.theme.BrandBlue
import com.spectraq.app.theme.CardBgMuted
import com.spectraq.app.theme.CardBorder
import com.spectraq.app.theme.CardBorderActive
import com.spectraq.app.theme.CrimsonAlert
import com.spectraq.app.theme.CrimsonLight
import com.spectraq.app.theme.ElectricBlue
import com.spectraq.app.theme.EmeraldHealthy
import com.spectraq.app.theme.EmeraldLight
import com.spectraq.app.theme.TextMuted
import com.spectraq.app.theme.TextPrimary
import com.spectraq.app.theme.TextSecondary
import com.spectraq.app.theme.WhiteCanvas
import com.spectraq.app.theme.WhiteSurface
import com.spectraq.app.session.UploadedSession
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.spectraq.app.ui.bluetooth.BluetoothScanDialog
import com.spectraq.app.ui.components.GaugeArc
import com.spectraq.app.ui.components.LiveOscillogramChart
import com.spectraq.app.ui.components.SensorMetricTile

@Composable
fun LiveTelemetryScreen(
    modifier: Modifier = Modifier,
    technicianName: String? = null,
    shopName: String? = null,
    onLogout: (() -> Unit)? = null,
    viewModel: LiveTelemetryViewModel = viewModel(factory = LiveTelemetryViewModel.Factory)
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val recentStore = remember(context) { SharedPreferencesRecentAdapterStore(context) }

    LaunchedEffect(recentStore) {
        if (viewModel.recentStore == null) {
            viewModel.recentStore = recentStore
        }
    }

    LaunchedEffect(context) {
        if (viewModel.sessionRoot == null) {
            viewModel.sessionRoot = File(context.filesDir, "sessions")
        }
        if (viewModel.knowledgeSource == null) {
            viewModel.knowledgeSource = com.spectraq.app.report.AssetKnowledgeSource(context.assets)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.retryPending()
        viewModel.fetchActiveJob()
    }

    // Screen Wake Lock: Keeps display awake during live diagnostics
    DisposableEffect(Unit) {
        val activity = context as? Activity
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Bluetooth Scanner Discovery state & Permission launcher
    var showBluetoothDialog by remember { mutableStateOf(false) }
    var showJobPickerDialog by remember { mutableStateOf(false) }
    var showPastDrives by remember { mutableStateOf(false) }
    val scannerManager = remember { BluetoothScannerManager(context) }
    val discoveredDevices by scannerManager.devices.collectAsStateWithLifecycle()
    val isScanning by scannerManager.isScanning.collectAsStateWithLifecycle()
    val scanError by scannerManager.scanError.collectAsStateWithLifecycle()

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.gpsProvider?.start()
        }
    }

    LaunchedEffect(state.isDriveMode) {
        if (state.isDriveMode) {
            if (viewModel.gpsProvider == null) {
                viewModel.gpsProvider = com.spectraq.app.location.LocationManagerGpsProvider(context.applicationContext)
            }
            if (viewModel.voiceCoach == null) {
                viewModel.voiceCoach = com.spectraq.app.coach.DriveVoiceCoach(context.applicationContext)
            }
            if (androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            } else {
                viewModel.gpsProvider?.start()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            scannerManager.startScan()
        }
    }

    val requestPermissionsAction = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT
                )
            )
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    DisposableEffect(scannerManager) {
        onDispose {
            scannerManager.cleanup()
        }
    }

    if (showBluetoothDialog) {
        val connectedAddress = if (state.connectionStatus == ConnectionStatus.CONNECTED && !state.isDemoMode) {
            state.connectedDeviceAddress
        } else {
            null
        }
        val recentAdapters = remember(showBluetoothDialog) {
            recentStore.getRecentAdapters()
        }
        val plainEntries = remember(discoveredDevices) {
            discoveredDevices.map { it.toAdapterEntry() }
        }
        val sections = remember(plainEntries, connectedAddress, recentAdapters) {
            orderAdapters(
                entries = plainEntries,
                connectedAddress = connectedAddress,
                recentList = recentAdapters
            )
        }

        BluetoothScanDialog(
            devices = discoveredDevices,
            isScanning = isScanning,
            scanError = scanError,
            connectedAddress = connectedAddress,
            recentAdapters = recentAdapters,
            sections = sections,
            onRequestPermissions = requestPermissionsAction,
            onSelectDevice = { device ->
                scannerManager.stopScan()
                showBluetoothDialog = false
                viewModel.connectBluetooth(device)
            },
            onUseDemoMode = {
                scannerManager.stopScan()
                showBluetoothDialog = false
                viewModel.connectDemo()
            },
            onDismiss = {
                scannerManager.stopScan()
                showBluetoothDialog = false
            }
        )
    }

    if (showJobPickerDialog) {
        JobPickerDialog(
            openJobs = state.openJobs,
            activeJobId = state.activeJobId,
            onSelectJob = { job ->
                viewModel.selectJob(job.id)
                showJobPickerDialog = false
            },
            onRefresh = {
                viewModel.fetchActiveJob()
            },
            onDismiss = {
                showJobPickerDialog = false
            }
        )
    }

    if (state.isDriveMode && showPastDrives) {
        PastDrivesScreen(
            voiceCoach = viewModel.voiceCoach,
            onBack = { showPastDrives = false },
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WhiteCanvas)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(scrollState)
    ) {
        // --- 1. Top Navigation & Workshop Header ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "SPECTRAQ",
                    color = BrandBlue,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp
                )
                if (state.isDriveMode) {
                    Text(
                        text = "DRIVE MODE – live · v${com.spectraq.app.BuildConfig.VERSION_NAME}",
                        color = CrimsonAlert,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Voice coach: on/off toggle (default on)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (state.voiceCoachEnabled) EmeraldLight else CardBgMuted)
                                .border(
                                    0.5.dp,
                                    if (state.voiceCoachEnabled) EmeraldHealthy else CardBorder,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    viewModel.toggleVoiceCoach(!state.voiceCoachEnabled)
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (state.voiceCoachEnabled) "Voice coach: on" else "Voice coach: off",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (state.voiceCoachEnabled) EmeraldHealthy else TextMuted
                            )
                        }

                        // Test voice button
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(WhiteSurface)
                                .border(0.5.dp, BrandBlue, RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.testVoiceCoach()
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Test voice",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BrandBlue
                            )
                        }

                        // Past drives button
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(WhiteSurface)
                                .border(0.5.dp, BrandBlue, RoundedCornerShape(8.dp))
                                .clickable {
                                    showPastDrives = true
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Past drives",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = BrandBlue
                            )
                        }
                    }
                    if (!state.lastSpokenLine.isNullOrBlank()) {
                        Text(
                            text = "“${state.lastSpokenLine}”",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
                if (state.isDemoMode) {
                    Text(
                        text = "DEMO — simulated data",
                        color = AmberWarning,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Text(
                        text = state.connectedDeviceName,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Connection Badge Chip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(WhiteSurface)
                    .border(1.dp, CardBorder, RoundedCornerShape(20.dp))
                    .clickable {
                        showBluetoothDialog = true
                        if (scannerManager.hasRequiredPermissions()) {
                            scannerManager.startScan()
                        } else {
                            requestPermissionsAction()
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                val dotColor = when (state.connectionStatus) {
                    ConnectionStatus.CONNECTED -> EmeraldHealthy
                    ConnectionStatus.CONNECTING -> AmberWarning
                    ConnectionStatus.DISCONNECTED -> CrimsonAlert
                }
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (state.isDemoMode) "DEMO MODE" else state.connectionStatus.name,
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "▼",
                    color = TextMuted,
                    fontSize = 8.sp
                )
            }
        }

        // Technician Session Bar
        if (technicianName != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(WhiteSurface)
                    .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("👤", fontSize = 11.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "$technicianName · ${shopName ?: "Shop #1042"}",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (onLogout != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sign Out",
                        color = BrandBlue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clickable { onLogout() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Car / Job Selection Bar
        val currentJob = state.openJobs.firstOrNull { it.id == state.activeJobId }
        val makeModel = currentJob?.let { "${it.make} ${it.model}".trim() } ?: ""
        val carText = if (currentJob == null) {
            "Car: none"
        } else if (makeModel.isNotBlank()) {
            "Car: $makeModel · ${currentJob.regNo}"
        } else {
            "Car: ${currentJob.regNo}"
        }
        val isRealConnected = state.connectionStatus == ConnectionStatus.CONNECTED && !state.isDemoMode

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(WhiteSurface)
                .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = carText,
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (isRealConnected) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Disconnect to change car",
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Button(
                onClick = { showJobPickerDialog = true },
                enabled = !isRealConnected,
                modifier = Modifier.height(32.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandBlue,
                    disabledContainerColor = CardBgMuted,
                    disabledContentColor = TextMuted
                ),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "Change",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Connection Error Notice
        if (state.errorMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(CrimsonLight)
                    .border(1.dp, CrimsonAlert.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = state.errorMessage!!,
                    color = CrimsonAlert,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // --- 2. Multi-Tab Navigation (Inspired by Car Scanner) ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(CardBgMuted)
                .padding(4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CockpitTab.values().forEach { tab ->
                val isSelected = state.selectedTab == tab
                val count = when (tab) {
                    CockpitTab.ALL_SENSORS -> if (state.allSensors.isNotEmpty()) state.allSensors.size else null
                    CockpitTab.DTC_HEALTH -> if (state.dtcs.isNotEmpty()) state.dtcs.size else null
                    else -> null
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) WhiteSurface else Color.Transparent)
                        .border(
                            width = if (isSelected) 1.dp else 0.dp,
                            color = if (isSelected) CardBorderActive else Color.Transparent,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { viewModel.selectTab(tab) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    ) {
                        Text(
                            text = tab.title,
                            color = if (isSelected) BrandBlue else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (count != null) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) BrandBlue.copy(alpha = 0.12f) else CardBorder)
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$count",
                                    color = if (isSelected) BrandBlue else TextSecondary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // --- 3. Tab Contents ---
        when (state.selectedTab) {
            CockpitTab.DASHBOARD -> {
                // View 1: 4 Primary Radial Gauges
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                    shape = RoundedCornerShape(14.dp),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Row 1: Engine RPM & Speed
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            GaugeArc(
                                value = state.rpm,
                                minValue = 0.0,
                                maxValue = 8000.0,
                                title = "Engine RPM",
                                unit = "r/min",
                                activeColor = BrandBlue,
                                warningColor = CrimsonAlert,
                                warningThreshold = 6000.0,
                                size = 150.dp
                            )

                            GaugeArc(
                                value = state.speed,
                                minValue = 0.0,
                                maxValue = 200.0,
                                title = "Speed",
                                unit = "km/h",
                                activeColor = ElectricBlue,
                                size = 150.dp
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Row 2: Coolant Temp & Engine Load
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            GaugeArc(
                                value = state.coolant,
                                minValue = -40.0,
                                maxValue = 130.0,
                                title = "Coolant",
                                unit = "°C",
                                activeColor = EmeraldHealthy,
                                warningColor = CrimsonAlert,
                                warningThreshold = 105.0,
                                size = 150.dp
                            )

                            GaugeArc(
                                value = state.load,
                                minValue = 0.0,
                                maxValue = 100.0,
                                title = "Engine Load",
                                unit = "%",
                                activeColor = AmberWarning,
                                size = 150.dp
                            )
                        }
                    }
                }
            }

            CockpitTab.ALL_SENSORS -> {
                // View 2: All Sensors Stream (Car Scanner Style)
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Category Filter Scroll Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SensorCategory.values().forEach { category ->
                            val isSelected = state.selectedSensorCategory == category
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (isSelected) BrandBlue else WhiteSurface)
                                    .border(1.dp, if (isSelected) BrandBlue else CardBorder, RoundedCornerShape(20.dp))
                                    .clickable { viewModel.selectSensorCategory(category) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = category.displayName,
                                    color = if (isSelected) Color.White else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Sensor Search Bar
                    OutlinedTextField(
                        value = state.sensorSearchQuery,
                        onValueChange = { viewModel.setSensorSearchQuery(it) },
                        placeholder = { Text("Search by sensor name or PID…", fontSize = 12.sp, color = TextMuted) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = WhiteSurface,
                            unfocusedContainerColor = WhiteSurface,
                            focusedBorderColor = BrandBlue,
                            unfocusedBorderColor = CardBorder
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Sensor Tiles List
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        state.filteredSensors.forEach { sensor ->
                            SensorMetricTile(sensor = sensor)
                        }
                    }
                }
            }

            CockpitTab.LIVE_GRAPH -> {
                // View 3: Real-Time Oscillogram Line Charts
                LiveOscillogramChart(points = state.chartHistory)
            }

            CockpitTab.DTC_HEALTH -> {
                // View 4: Diagnostics & Faults
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                    shape = RoundedCornerShape(14.dp),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CHECK ENGINE (MIL)",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )

                            val milActive = state.milStatus?.milOn == true
                            val milBg = if (milActive) CrimsonLight else EmeraldLight
                            val milFg = if (milActive) CrimsonAlert else EmeraldHealthy
                            Text(
                                text = if (milActive) "MIL: ACTIVE ON" else "MIL: CLEAR",
                                color = milFg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(milBg)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (state.dtcs.isEmpty()) {
                            Text(
                                text = "✓ Zero active Diagnostic Trouble Codes detected.",
                                color = EmeraldHealthy,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            state.dtcs.forEach { dtc ->
                                val title = STANDARD_OBD_TITLES[dtc.trim().uppercase()]
                                    ?: "Unknown code — look it up"
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CardBgMuted)
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = dtc,
                                        color = CrimsonAlert,
                                        fontSize = 14.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = title,
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        if (state.isDemoMode) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Demo: snapshot not sent",
                                color = TextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Action button: "What's wrong?"
                Button(
                    onClick = { viewModel.analyseLog() },
                    enabled = !state.isLoadingReport,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandBlue,
                        disabledContainerColor = CardBgMuted
                    )
                ) {
                    Text(
                        text = if (state.isLoadingReport) "Checking the recording…" else "What's wrong?",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (!state.isLoadingReport) Color.White else TextMuted
                    )
                }

                if (state.isDemoMode && !state.isLoadingReport && state.visitReport == null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Demo mode: this report uses sample data",
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (state.reportError != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(CrimsonLight)
                            .border(1.dp, CrimsonAlert.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = state.reportError!!,
                            color = CrimsonAlert,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (state.visitReport != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    DiagnosticReportCard(report = state.visitReport!!)
                    if (!state.localReportNote.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.localReportNote!!,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Sessions on this phone
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                    shape = RoundedCornerShape(14.dp),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sessions on this phone",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )

                            if (state.lowSpace) {
                                Text(
                                    text = "Phone storage low",
                                    color = CrimsonAlert,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(CrimsonLight)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        val activeJobUploadedSessions = state.uploadedSessions
                            .filter { it.job == state.activeJobId }
                            .sortedByDescending { it.uploadedAt }
                            .take(5)

                        if (state.sessions.isEmpty() && activeJobUploadedSessions.isEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No sessions recorded yet.",
                                color = TextMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            val timeFormat = remember { SimpleDateFormat("d MMM, HH:mm", Locale.US) }
                            Spacer(modifier = Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.sessions.forEach { session ->
                                    val formattedTime = timeFormat.format(Date(session.startedAt))
                                    val sizeStr = if (session.sizeBytes < 1024) "${session.sizeBytes} B" else "${session.sizeBytes / 1024} KB"
                                    val uploadStatus = state.uploadStatus[session.sessionId] ?: session.uploadStatus
                                    val statusColor = when {
                                        uploadStatus == "uploaded" -> EmeraldHealthy
                                        uploadStatus.startsWith("needs attention") -> CrimsonAlert
                                        uploadStatus == "uploading" -> BrandBlue
                                        uploadStatus == "waiting to upload" -> BrandBlue
                                        else -> TextMuted
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(CardBgMuted)
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = formatSessionRowTitle(session.jobId, state.openJobs),
                                                color = TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "$formattedTime • ${session.durationS}s • $sizeStr",
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = uploadStatus,
                                            color = statusColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                activeJobUploadedSessions.forEach { uploaded ->
                                    val formattedTime = timeFormat.format(Date(uploaded.uploadedAt))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(CardBgMuted)
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Uploaded to the workshop server · $formattedTime · ${uploaded.lines} lines",
                                            color = EmeraldHealthy,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // --- 4. Workshop Sync Status ---
        val syncStatusText = when {
            state.isDemoMode -> "Offline — saved on phone"
            state.outboxPendingCount > 0 -> "Saving… (${state.outboxPendingCount} waiting)"
            else -> "✓ Saved to workshop server"
        }
        val syncStatusColor = when {
            state.isDemoMode -> TextMuted
            state.outboxPendingCount > 0 -> AmberWarning
            else -> EmeraldHealthy
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = syncStatusText,
                color = syncStatusColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // --- 5. Gated Mode 04 Repair Sign-off Section ---
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = WhiteSurface),
            shape = RoundedCornerShape(12.dp),
            border = CardDefaults.outlinedCardBorder()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "REPAIR WORK ORDER SIGN-OFF",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                PrerequisiteItem(title = "1. Recording stopped", isMet = !state.isDriveActive)
                PrerequisiteItem(title = "2. Report made on this phone", isMet = state.hasPhoneReport)
                PrerequisiteItem(title = "3. Work order signed off", isMet = state.isWorkOrderCompleted)

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.stopRecording() },
                        modifier = Modifier.weight(1f),
                        enabled = state.isDriveActive,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandBlue)
                    ) {
                        Text("Stop recording", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = { viewModel.signWorkOrder() },
                        modifier = Modifier.weight(1f),
                        enabled = !state.isWorkOrderCompleted,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BrandBlue)
                    ) {
                        Text("Sign Work Order", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun PrerequisiteItem(title: String, isMet: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Text(
            text = if (isMet) "✓" else "✕",
            color = if (isMet) EmeraldHealthy else TextMuted,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            color = if (isMet) TextPrimary else TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (isMet) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
fun DiagnosticReportCard(
    report: VisitReport,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Report header / title
        if (report.result.contains("demo", ignoreCase = true)) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = AmberLight),
                shape = RoundedCornerShape(12.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = report.result,
                        color = AmberWarning,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 1. Draft banner (if any) in amber
        if (!report.draftBanner.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(AmberLight)
                    .border(1.dp, AmberWarning.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = report.draftBanner,
                    color = AmberWarning,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // 2. Per finding:
        report.findings.forEach { finding ->
            FindingCard(finding = finding)
        }

        // 3. Summary
        if (report.summary != null && report.summary.text.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    val summaryLabel = if (report.summary.source.equals("gemma", ignoreCase = true)) {
                        "Summary (Gemma)"
                    } else {
                        "Summary"
                    }
                    Text(
                        text = summaryLabel,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = report.summary.text,
                        color = TextPrimary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // 4. For all_clear: green "All clear" + all_clear.note
        if (report.result == "all_clear" || report.allClear != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "All clear",
                        color = EmeraldHealthy,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    report.allClear?.note?.let { note ->
                        if (note.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = note,
                                color = TextPrimary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        // 5. For manual_check: each light + its note
        if (report.result == "manual_check" || report.manualCheck.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    report.manualCheck.forEachIndexed { idx, item ->
                        if (idx > 0) Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = item.light,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        item.note?.let { note ->
                            if (note.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = note,
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FindingCard(finding: DiagnosticFinding) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(12.dp),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Severity chip ("STOP NOW" red for stop_now, "SOON" amber, "INFO" grey) + code + title
            val (chipText, chipBg, chipFg) = when (finding.severity.lowercase()) {
                "stop_now" -> Triple("STOP NOW", CrimsonLight, CrimsonAlert)
                "soon" -> Triple("SOON", AmberLight, AmberWarning)
                else -> Triple("INFO", CardBgMuted, TextSecondary)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(chipBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = chipText,
                        color = chipFg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = finding.code,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = finding.title,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Safety lines (red text, first)
            if (finding.safety.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    finding.safety.forEach { safetyLine ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                text = "⚠ ",
                                color = CrimsonAlert,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = safetyLine,
                                color = CrimsonAlert,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // "Likely causes" numbered, each with "Seen:" evidence_used lines and "Still to check:" evidence_missing lines
            if (finding.causes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Likely causes",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                finding.causes.forEachIndexed { index, cause ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${index + 1}. ",
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = cause.title,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!cause.description.isNullOrBlank()) {
                            Text(
                                text = cause.description,
                                color = TextSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(start = 16.dp, top = 2.dp)
                            )
                        }
                        if (cause.evidenceUsed.isNotEmpty()) {
                            Column(modifier = Modifier.padding(start = 16.dp, top = 4.dp)) {
                                Text(
                                    text = "Seen:",
                                    color = TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                cause.evidenceUsed.forEach { ev ->
                                    Text(
                                        text = "• $ev",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                        if (cause.evidenceMissing.isNotEmpty()) {
                            Column(modifier = Modifier.padding(start = 16.dp, top = 4.dp)) {
                                Text(
                                    text = "Still to check:",
                                    color = TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                cause.evidenceMissing.forEach { em ->
                                    Text(
                                        text = "• $em",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // "Steps" from sop.steps (check in bold, how below)
            if (finding.sop != null && finding.sop.steps.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Steps",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                finding.sop.steps.forEachIndexed { sIdx, step ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = "${sIdx + 1}. ${step.check}",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = step.how,
                            color = TextSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 16.dp, top = 2.dp)
                        )
                    }
                }
            }

            // "Parts" with name + qty and the price or "price not yet sourced"
            if (finding.parts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Parts",
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                finding.parts.forEach { part ->
                    val priceText = when {
                        part.priceInrMin != null && part.priceInrMax != null -> {
                            if (part.priceInrMin == part.priceInrMax) "₹${part.priceInrMin.toInt()}"
                            else "₹${part.priceInrMin.toInt()} – ₹${part.priceInrMax.toInt()}"
                        }
                        part.priceInrMin != null -> "₹${part.priceInrMin.toInt()}"
                        part.priceInrMax != null -> "₹${part.priceInrMax.toInt()}"
                        !part.priceSource.isNullOrBlank() && part.priceSource != "not yet sourced" -> part.priceSource
                        else -> "price not yet sourced"
                    }
                    Text(
                        text = "• ${part.name} (x${part.qty}) · $priceText",
                        color = TextPrimary,
                        fontSize = 12.sp
                    )
                }
            }

            // the finding note when sop is null
            if (finding.sop == null && !finding.note.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = finding.note,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                )
            }
        }
    }
}

private val STANDARD_OBD_TITLES = mapOf(
    "P0300" to "Random/Multiple Cylinder Misfire Detected",
    "P0301" to "Cylinder 1 Misfire Detected",
    "P0171" to "System Too Lean (Bank 1)",
    "P0420" to "Catalyst System Efficiency Below Threshold (Bank 1)",
    "P0115" to "Engine Coolant Temperature Circuit Malfunction",
    "P0217" to "Engine Coolant Over Temperature Condition",
    "P0101" to "Mass or Volume Air Flow Circuit Range/Performance",
    "P0500" to "Vehicle Speed Sensor Malfunction"
)


