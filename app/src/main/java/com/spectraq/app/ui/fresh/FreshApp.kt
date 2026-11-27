package com.spectraq.app.ui.fresh

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spectraq.app.coach.DriveVoiceCoach
import com.spectraq.app.coach.fetchDriveDetail
import com.spectraq.app.coach.fetchDrives
import com.spectraq.app.coach.DriveSummary
import com.spectraq.app.location.LocationManagerGpsProvider
import com.spectraq.app.obd.bluetooth.BluetoothScannerManager
import com.spectraq.app.obd.bluetooth.RecentAdapterStore
import com.spectraq.app.obd.bluetooth.SharedPreferencesRecentAdapterStore
import com.spectraq.app.obd.bluetooth.orderAdapters
import com.spectraq.app.obd.bluetooth.toAdapterEntry
import com.spectraq.app.report.AssetKnowledgeSource
import com.spectraq.app.theme.FreshDimens
import com.spectraq.app.theme.FreshTheme
import com.spectraq.app.ui.bluetooth.BluetoothScanDialog
import com.spectraq.app.ui.dashboard.ConnectionStatus
import com.spectraq.app.ui.dashboard.JobPickerDialog
import com.spectraq.app.ui.dashboard.LiveTelemetryViewModel
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun FreshApp(
    modifier: Modifier = Modifier,
    technicianName: String? = null,
    shopName: String? = null,
    onLogout: (() -> Unit)? = null,
    viewModel: LiveTelemetryViewModel = viewModel(factory = LiveTelemetryViewModel.Factory)
) {
    FreshTheme {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val coroutineScope = rememberCoroutineScope()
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
                viewModel.knowledgeSource = AssetKnowledgeSource(context.assets)
            }
        }

        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            viewModel.retryPending()
            viewModel.fetchActiveJob()
        }

        // Screen Wake Lock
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
                    viewModel.gpsProvider = LocationManagerGpsProvider(context.applicationContext)
                }
                if (viewModel.voiceCoach == null) {
                    viewModel.voiceCoach = DriveVoiceCoach(context.applicationContext)
                }
                if (ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) != PackageManager.PERMISSION_GRANTED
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

        val enableBtLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {}

        DisposableEffect(scannerManager) {
            onDispose {
                scannerManager.cleanup()
            }
        }

        // Active tab state
        var currentTab by remember { mutableStateOf(FreshTab.DEFAULT) }

        // Recording timer
        var recordingDurationSeconds by remember { mutableStateOf(0L) }
        LaunchedEffect(state.isDriveActive, state.connectionStatus) {
            if (state.isDriveActive && state.connectionStatus == ConnectionStatus.CONNECTED) {
                val startTime = System.currentTimeMillis()
                while (true) {
                    recordingDurationSeconds = (System.currentTimeMillis() - startTime) / 1000L
                    delay(1000L)
                }
            } else {
                recordingDurationSeconds = 0L
            }
        }

        // Auto-switch to Live tab upon successful connection
        LaunchedEffect(state.connectionStatus) {
            if (state.connectionStatus == ConnectionStatus.CONNECTED && currentTab == FreshTab.START) {
                currentTab = FreshTab.LIVE
            }
        }

        // Drives list data
        var drivesList by remember { mutableStateOf<List<DriveSummary>?>(null) }
        var isDrivesLoading by remember { mutableStateOf(false) }
        var drivesError by remember { mutableStateOf<String?>(null) }

        val loadDrives: suspend () -> Unit = {
            isDrivesLoading = true
            drivesError = null
            val res = fetchDrives()
            if (res != null) {
                drivesList = res
            } else {
                drivesError = coachErrorMessage()
            }
            isDrivesLoading = false
        }

        LaunchedEffect(currentTab) {
            if (currentTab == FreshTab.DRIVES && drivesList == null) {
                loadDrives()
            }
        }

        // Adapter state evaluation
        val adapterUi = adapterStatus(
            connectionStatus = state.connectionStatus,
            bluetoothOn = scannerManager.isBluetoothEnabled,
            lastError = state.errorMessage,
            isRecording = state.isDriveActive && state.connectionStatus != ConnectionStatus.DISCONNECTED,
            isDemo = state.isDemoMode,
            deviceName = if (state.connectionStatus == ConnectionStatus.CONNECTED) state.connectedDeviceName else null
        )

        // Save status evaluation
        val activeSessions = state.sessions.filter { it.jobId == state.activeJobId }
        val hasRecordedSessions = activeSessions.isNotEmpty() || state.isDriveActive || state.uploadedSessions.isNotEmpty()
        val allSessionsUploaded = activeSessions.isNotEmpty() && activeSessions.all {
            it.uploaded || state.uploadStatus[it.sessionId] == "uploaded"
        }

        val signState = when {
            !hasRecordedSessions -> SignState.NOTHING_RECORDED
            state.isWorkOrderCompleted -> {
                if (allSessionsUploaded) SignState.SIGNED_ALL_UPLOADED else SignState.SIGNED_FAILED
            }
            else -> SignState.NOT_SIGNED
        }

        val saveUi = saveStatus(
            liveUpload = viewModel.liveUpload,
            pendingCount = state.outboxPendingCount,
            lastLiveSendOk = viewModel.lastLiveSendOk,
            signState = signState
        )

        // Car display info
        val activeJob = state.openJobs.find { it.id == state.activeJobId }
        val carInfo = if (activeJob != null) {
            val makeModel = "${activeJob.make} ${activeJob.model}".trim()
            val name = if (makeModel.isNotBlank()) makeModel else "Maruti Suzuki XL6 Zeta"
            val (reg, complaint) = carLines(activeJob.regNo, activeJob.complaint)
            CarDisplayInfo(name = name, regNo = reg, complaint = complaint)
        } else {
            val (reg, complaint) = carLines("MH12 XX 0000", null)
            CarDisplayInfo(name = "Maruti Suzuki XL6 Zeta", regNo = reg, complaint = complaint)
        }

        // Bluetooth scan dialog
        if (showBluetoothDialog) {
            val connectedAddress = if (state.connectionStatus == ConnectionStatus.CONNECTED && !state.isDemoMode) {
                state.connectedDeviceAddress
            } else null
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

        // Job picker dialog
        if (showJobPickerDialog) {
            JobPickerDialog(
                openJobs = state.openJobs,
                activeJobId = state.activeJobId,
                onSelectJob = { job ->
                    viewModel.selectJob(job.id)
                    showJobPickerDialog = false
                },
                onRefresh = { viewModel.fetchActiveJob() },
                onDismiss = { showJobPickerDialog = false }
            )
        }

        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = FreshTheme.colors.bg,
            bottomBar = {
                FreshTabBar(
                    selectedTab = currentTab,
                    onSelectTab = { currentTab = it },
                    isRecording = recordingLine(
                        isDriveActive = state.isDriveActive,
                        connectionStatus = state.connectionStatus,
                        isDemoMode = state.isDemoMode
                    ).isRecording
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(FreshTheme.colors.bg),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = FreshDimens.maxContentWidth)
                        .padding(horizontal = FreshDimens.spaceGutter)
                ) {
                    when (currentTab) {
                        FreshTab.START -> {
                            StartScreen(
                                carInfo = carInfo,
                                adapterUi = adapterUi,
                                isDriveMode = state.isDriveMode,
                                voiceCoachEnabled = state.voiceCoachEnabled,
                                onToggleVoiceCoach = { viewModel.toggleVoiceCoach(it) },
                                onChangeCar = { showJobPickerDialog = true },
                                onAdapterAction = { action ->
                                    when (action) {
                                        "Retry" -> viewModel.retryLastAdapter()
                                        "Choose adapter" -> showBluetoothDialog = true
                                        "Turn Bluetooth on" -> enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                        "Stop demo" -> viewModel.disconnect()
                                    }
                                },
                                onStartTap = {
                                    if (adapterUi.state == AdapterState.NONE) {
                                        showBluetoothDialog = true
                                    } else if (adapterUi.state == AdapterState.READY || adapterUi.state == AdapterState.DEMO) {
                                        currentTab = FreshTab.LIVE
                                    }
                                }
                            )
                        }
                        FreshTab.LIVE -> {
                            LiveScreen(
                                data = LiveTelemetryData(
                                    speed = state.speed,
                                    rpm = state.rpm,
                                    coolant = state.coolant,
                                    adapterLost = adapterUi.state == AdapterState.LOST,
                                    isRecording = state.isDriveActive,
                                    isDemoMode = state.isDemoMode,
                                    connectionStatus = state.connectionStatus,
                                    recordingDurationSeconds = recordingDurationSeconds,
                                    adapterName = state.connectedDeviceName,
                                    coachEnabled = state.isDriveMode && state.voiceCoachEnabled,
                                    lastSpokenLine = state.lastSpokenLine
                                ),
                                saveUi = saveUi,
                                onStopAndReport = {
                                    viewModel.stopRecording()
                                    viewModel.analyseLog()
                                    currentTab = FreshTab.REPORT
                                }
                            )
                        }
                        FreshTab.DRIVES -> {
                            DrivesScreen(
                                drives = drivesList,
                                isLoading = isDrivesLoading,
                                errorMessage = drivesError,
                                onRetry = {
                                    coroutineScope.launch { loadDrives() }
                                },
                                voiceCoach = viewModel.voiceCoach,
                                fetchDetail = { logId -> fetchDriveDetail(logId = logId) }
                            )
                        }
                        FreshTab.REPORT -> {
                            ReportScreen(
                                report = state.visitReport,
                                carModel = activeJob?.model?.ifBlank { "XL6" } ?: "XL6",
                                reportDateSource = "Today · made on this phone from today's recording",
                                saveUi = saveUi,
                                onSignWorkOrder = { viewModel.signWorkOrder() },
                                onRetryPending = { viewModel.retryPending() },
                                onGoToStart = { currentTab = FreshTab.START }
                            )
                        }
                    }
                }
            }
        }
    }
}
