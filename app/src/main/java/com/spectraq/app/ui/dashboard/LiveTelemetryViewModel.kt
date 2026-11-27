package com.spectraq.app.ui.dashboard

import android.bluetooth.BluetoothDevice
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.spectraq.app.network.ApiClient
import com.spectraq.app.network.ApiResult
import com.spectraq.app.network.DiagnosticSnapshotPayload
import com.spectraq.app.network.FreezeFrameData
import com.spectraq.app.network.RemoteJobSummary
import com.spectraq.app.network.VisitReport
import com.spectraq.app.obd.AmbientAirTempCommand
import com.spectraq.app.obd.ControlModuleVoltageCommand
import com.spectraq.app.obd.CoolantCommand
import com.spectraq.app.obd.EngineLoadCommand
import com.spectraq.app.obd.EngineRunTimeCommand
import com.spectraq.app.obd.FreezeFrameCommand
import com.spectraq.app.obd.FuelLevelCommand
import com.spectraq.app.obd.FuelSystemStatusCommand
import com.spectraq.app.obd.IntakeAirTempCommand
import com.spectraq.app.obd.IntakeManifoldPressureCommand
import com.spectraq.app.obd.LongTermFuelTrimCommand
import com.spectraq.app.obd.MassAirFlowCommand
import com.spectraq.app.obd.MilCommand
import com.spectraq.app.obd.MilStatus
import com.spectraq.app.obd.ObdDeviceConnection
import com.spectraq.app.obd.ObdTransport
import com.spectraq.app.obd.PendingCodesCommand
import com.spectraq.app.obd.PermanentCodesCommand
import com.spectraq.app.obd.RPMCommand
import com.spectraq.app.obd.ShortTermFuelTrimCommand
import com.spectraq.app.obd.SpeedCommand
import com.spectraq.app.obd.ThrottlePositionCommand
import com.spectraq.app.obd.TimingAdvanceCommand
import com.spectraq.app.obd.TroubleCodesCommand
import com.spectraq.app.obd.bluetooth.BluetoothRfcommTransport
import com.spectraq.app.obd.bluetooth.RecentAdapterStore
import com.spectraq.app.obd.fake.FakeAdapter
import com.spectraq.app.telemetry.OutboxEntryType
import com.spectraq.app.telemetry.OutboxManager
import com.spectraq.app.telemetry.SegmentAggregator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.spectraq.app.session.SessionLog
import com.spectraq.app.session.SessionStore
import com.spectraq.app.session.SessionSummary
import com.spectraq.app.session.SignOffUploader
import com.spectraq.app.session.UploadedSession
import com.spectraq.app.report.FileKnowledgeSource
import com.spectraq.app.report.KnowledgeSource
import com.spectraq.app.report.ReportCore
import com.spectraq.app.report.SessionAnalyzer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import com.spectraq.app.BuildConfig
import com.spectraq.app.location.GpsProvider
import com.spectraq.app.location.GpsReading
import com.spectraq.app.coach.DriveVoiceCoach
import com.spectraq.app.network.IngestResponse

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED
}

enum class CockpitTab(val title: String) {
    DASHBOARD("Gauges"),
    ALL_SENSORS("All Sensors"),
    LIVE_GRAPH("Live Graph"),
    DTC_HEALTH("Diagnostics")
}

enum class SensorCategory(val displayName: String) {
    ALL("All Sensors"),
    ENGINE("Engine"),
    AIR_FUEL("Air & Fuel"),
    TEMPERATURES("Temperatures"),
    ELECTRICAL("Electrical")
}

data class TelemetryChartPoint(
    val timestampMs: Long,
    val rpm: Double?,
    val speed: Double?,
    val throttle: Double?
)

data class SensorData(
    val id: String,
    val name: String,
    val value: Double?,
    val unit: String,
    val category: SensorCategory,
    val minBound: Double,
    val maxBound: Double
)

data class DashboardUiState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val isDemoMode: Boolean = true,
    val isDriveMode: Boolean = false,
    val connectedDeviceName: String = "Maruti XL6 Simulator",
    val connectedDeviceAddress: String? = null,
    val selectedTab: CockpitTab = CockpitTab.DASHBOARD,
    val selectedSensorCategory: SensorCategory = SensorCategory.ALL,
    val sensorSearchQuery: String = "",

    // Core driving telemetry (Tier 1 - 5Hz)
    val rpm: Double? = null,
    val speed: Double? = null,
    val throttle: Double? = null,

    // Secondary dynamics & load (Tier 2 - 1Hz)
    val load: Double? = null,
    val map: Double? = null,
    val maf: Double? = null,
    val coolant: Double? = null,
    val timingAdvance: Double? = null,

    // Auxiliary & diagnostics (Tier 3 - 0.2Hz)
    val iat: Double? = null,
    val ambientTemp: Double? = null,
    val stft: Double? = null,
    val ltft: Double? = null,
    val fuelLevel: Double? = null,
    val batteryVoltage: Double? = null,
    val engineRunTime: Double? = null,

    // DTCs & Health
    val milStatus: MilStatus? = null,
    val dtcs: List<String> = emptyList(),

    // Live Oscillogram chart history
    val chartHistory: List<TelemetryChartPoint> = emptyList(),

    // Session & Outbox
    val activeSessionId: String = UUID.randomUUID().toString(),
    val activeJobId: String = "job-001",
    val openJobs: List<RemoteJobSummary> = emptyList(),
    val outboxPendingCount: Int = 0,
    val segmentCount: Int = 0,
    val isWorkOrderCompleted: Boolean = false,
    val isDriveActive: Boolean = true,
    val clearDtcResultNote: String? = null,
    val errorMessage: String? = null,
    val snapshotSent: Boolean = false,
    val isLoadingReport: Boolean = false,
    val reportError: String? = null,
    val visitReport: VisitReport? = null,
    val sessions: List<SessionSummary> = emptyList(),
    val lowSpace: Boolean = false,
    val localReportNote: String? = null,
    val uploadStatus: Map<String, String> = emptyMap(),
    val uploadedSessions: List<UploadedSession> = emptyList(),
    val hasPhoneReport: Boolean = false,
    val isDemoReport: Boolean = false,
    val voiceCoachEnabled: Boolean = true,
    val lastSpokenLine: String? = null,
    val lastLiveSendOk: Boolean? = null
) {
    val hasReportForActiveSession: Boolean get() = hasPhoneReport
    val canClearDtc: Boolean
        get() = !isDriveActive && outboxPendingCount == 0 && isWorkOrderCompleted

    val allSensors: List<SensorData>
        get() = listOf(
            SensorData("rpm", "Engine RPM", rpm, "rpm", SensorCategory.ENGINE, 0.0, 8000.0),
            SensorData("speed", "Vehicle Speed", speed, "km/h", SensorCategory.ENGINE, 0.0, 220.0),
            SensorData("load", "Calculated Engine Load", load, "%", SensorCategory.ENGINE, 0.0, 100.0),
            SensorData("throttle", "Throttle Position (TPS)", throttle, "%", SensorCategory.ENGINE, 0.0, 100.0),
            SensorData("timing", "Ignition Timing Advance", timingAdvance, "°", SensorCategory.ENGINE, -64.0, 64.0),
            SensorData("run_time", "Engine Run Time", engineRunTime, "s", SensorCategory.ENGINE, 0.0, 86400.0),
            SensorData("coolant", "Coolant Temp (ECT)", coolant, "°C", SensorCategory.TEMPERATURES, -40.0, 130.0),
            SensorData("iat", "Intake Air Temp (IAT)", iat, "°C", SensorCategory.TEMPERATURES, -40.0, 120.0),
            SensorData("ambient", "Ambient Air Temp", ambientTemp, "°C", SensorCategory.TEMPERATURES, -40.0, 60.0),
            SensorData("map", "Intake Manifold Pressure", map, "kPa", SensorCategory.AIR_FUEL, 10.0, 255.0),
            SensorData("maf", "Mass Air Flow Rate", maf, "g/s", SensorCategory.AIR_FUEL, 0.0, 250.0),
            SensorData("stft", "Short Term Fuel Trim 1", stft, "%", SensorCategory.AIR_FUEL, -100.0, 100.0),
            SensorData("ltft", "Long Term Fuel Trim 1", ltft, "%", SensorCategory.AIR_FUEL, -100.0, 100.0),
            SensorData("fuel_level", "Fuel Tank Level", fuelLevel, "%", SensorCategory.AIR_FUEL, 0.0, 100.0),
            SensorData("voltage", "Battery / Module Voltage", batteryVoltage, "V", SensorCategory.ELECTRICAL, 8.0, 16.0)
        )

    val filteredSensors: List<SensorData>
        get() {
            return allSensors.filter { sensor ->
                val matchesCategory = selectedSensorCategory == SensorCategory.ALL || sensor.category == selectedSensorCategory
                val matchesSearch = sensorSearchQuery.isBlank() || sensor.name.contains(sensorSearchQuery, ignoreCase = true) || sensor.id.contains(sensorSearchQuery, ignoreCase = true)
                matchesCategory && matchesSearch
            }
        }
}

class LiveTelemetryViewModel @JvmOverloads constructor(
    private val fakeAdapter: FakeAdapter = FakeAdapter(simulateLatencyMs = 15L, initialHasFaults = true),
    val outbox: OutboxManager = OutboxManager(),
    private val autoStartDemo: Boolean = true,
    private val autoFetchJob: Boolean = true,
    private val autoSyncOutbox: Boolean = true,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val segmentDurationMs: Long = 10_000L,
    private val reportFetcher: suspend (String) -> ApiResult<VisitReport> = { ApiClient.fetchReport(it) },
    var recentStore: RecentAdapterStore? = null,
    private val jobsFetcher: suspend () -> ApiResult<List<RemoteJobSummary>> = { ApiClient.fetchJobs() },
    var knowledgeSource: KnowledgeSource? = null,
    var signOffUploader: SignOffUploader? = null,
    val liveUpload: Boolean = true,
    val isDriveMode: Boolean = BuildConfig.DRIVE_MODE,
    var gpsProvider: GpsProvider? = null,
    var voiceCoach: DriveVoiceCoach? = null,
    var segmentUploader: (suspend (jobId: String, jsonPayload: String) -> ApiResult<IngestResponse>)? = null,
    var snapshotUploader: (suspend (jobId: String, jsonPayload: String) -> ApiResult<IngestResponse>)? = null
) : ViewModel() {

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LiveTelemetryViewModel(
                    autoStartDemo = false,
                    autoFetchJob = false,
                    liveUpload = BuildConfig.DRIVE_MODE,
                    isDriveMode = BuildConfig.DRIVE_MODE
                ) as T
            }
        }

        fun createAppViewModel(
            liveUpload: Boolean = BuildConfig.DRIVE_MODE,
            isDriveMode: Boolean = BuildConfig.DRIVE_MODE,
            gpsProvider: GpsProvider? = null,
            voiceCoach: DriveVoiceCoach? = null
        ): LiveTelemetryViewModel {
            return LiveTelemetryViewModel(
                autoStartDemo = false,
                autoFetchJob = false,
                liveUpload = liveUpload,
                isDriveMode = isDriveMode,
                gpsProvider = gpsProvider,
                voiceCoach = voiceCoach
            )
        }
    }

    private val _uiState = MutableStateFlow(
        DashboardUiState(
            isDemoMode = autoStartDemo,
            isDriveMode = isDriveMode,
            connectedDeviceName = if (autoStartDemo) "Maruti XL6 Simulator" else "Disconnected"
        )
    )
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private var connection = ObdDeviceConnection(fakeAdapter)
    private var aggregator = SegmentAggregator(
        sessionId = _uiState.value.activeSessionId,
        segmentDurationMs = segmentDurationMs,
        initialStartEpochMs = clock()
    )

    private var pollingJob: Job? = null
    private var reconnectJob: Job? = null
    private var lastTransport: ObdTransport? = null
    private var lastDeviceName: String? = null
    private var lastDeviceAddress: String? = null
    private var snapshotTakenInSession = false
    private var hasUserSelectedJob = false

    var lastLiveSendOk: Boolean?
        get() = _uiState.value.lastLiveSendOk
        set(value) {
            _uiState.update { it.copy(lastLiveSendOk = value) }
        }

    fun retryLastAdapter() {
        val transport = lastTransport ?: return
        val name = lastDeviceName ?: _uiState.value.connectedDeviceName.takeIf { it.isNotBlank() && it != "Disconnected" } ?: "OBD-II Bluetooth"
        val addr = lastDeviceAddress ?: _uiState.value.connectedDeviceAddress
        connectRealAdapter(transport, name, deviceAddress = addr)
    }

    var sessionRoot: File? = null
        set(value) {
            field = value
            if (value != null) {
                if (signOffUploader == null) {
                    signOffUploader = SignOffUploader(value, clock = clock)
                }
                refreshSessionsList()
                if (!_uiState.value.isDemoMode) {
                    retryPending()
                }
            } else {
                refreshSessionsList()
            }
        }
    private var activeSessionLog: SessionLog? = null

    fun computeHasPhoneReport(): Boolean {
        val root = sessionRoot ?: return false
        val activeJob = _uiState.value.activeJobId
        val currentLog = activeSessionLog
        val dir = if (currentLog != null && currentLog.jobId == activeJob) {
            currentLog.sessionDir
        } else {
            val store = SessionStore(root)
            val newest = store.list().firstOrNull { it.jobId == activeJob } ?: return false
            File(File(root, activeJob), newest.sessionId)
        }
        if (!dir.exists() || !dir.isDirectory) return false
        val files = dir.listFiles { _, name -> name.matches(Regex("""^report-.*\.json$""")) }
        return !files.isNullOrEmpty()
    }

    fun hasReportForActiveCar(): Boolean = computeHasPhoneReport()

    fun refreshSessionsList() {
        val root = sessionRoot
        val hasReport = computeHasPhoneReport()
        if (root != null) {
            val store = SessionStore(root)
            val sessionList = store.list()
            val isLowSpace = store.lowSpace()
            val activeJob = _uiState.value.activeJobId
            val uploadedList = store.listUploaded(jobId = activeJob, limit = 5)
            val uploader = signOffUploader
            val statusMap = _uiState.value.uploadStatus.toMutableMap()
            val updatedSessions = sessionList.map { session ->
                val status = uploader?.getStatus(session.jobId, session.sessionId)
                    ?: session.uploadStatus
                statusMap[session.sessionId] = status
                session.copy(uploadStatus = status)
            }
            _uiState.update {
                it.copy(
                    sessions = updatedSessions,
                    lowSpace = isLowSpace,
                    uploadStatus = statusMap,
                    uploadedSessions = uploadedList,
                    hasPhoneReport = hasReport
                )
            }
        } else {
            _uiState.update {
                it.copy(hasPhoneReport = hasReport)
            }
        }
    }

    init {
        voiceCoach?.onSpoken = { spoken ->
            _uiState.update { it.copy(lastSpokenLine = spoken) }
        }
        if (autoStartDemo) {
            connectDemo()
        }
        if (autoFetchJob) {
            fetchActiveJob()
        }
    }

    fun toggleVoiceCoach(enabled: Boolean) {
        _uiState.update { it.copy(voiceCoachEnabled = enabled) }
        voiceCoach?.enabled = enabled
    }

    fun testVoiceCoach() {
        voiceCoach?.testVoice()
        _uiState.update { it.copy(lastSpokenLine = "Voice coach ready") }
    }

    fun fetchActiveJob() {
        viewModelScope.launch {
            when (val res = jobsFetcher()) {
                is ApiResult.Success -> {
                    val openList = res.data.filter { it.status == "open" }
                    val newest = openList.firstOrNull()
                    _uiState.update { current ->
                        val shouldUpdateActive = !hasUserSelectedJob && newest != null && newest.id.isNotBlank()
                        val nextActiveJobId = if (shouldUpdateActive) newest!!.id else current.activeJobId
                        val activeJobChanged = nextActiveJobId != current.activeJobId
                        current.copy(
                            openJobs = openList,
                            activeJobId = nextActiveJobId,
                            visitReport = if (activeJobChanged) null else current.visitReport,
                            reportError = if (activeJobChanged) null else current.reportError,
                            snapshotSent = if (activeJobChanged) false else current.snapshotSent,
                            localReportNote = if (activeJobChanged) null else current.localReportNote
                        )
                    }
                    refreshSessionsList()
                }
                is ApiResult.Error -> {
                    // Retain default "job-001"
                }
            }
        }
    }

    fun selectJob(jobId: String): Boolean {
        if (_uiState.value.connectionStatus == ConnectionStatus.CONNECTED && !_uiState.value.isDemoMode) {
            return false
        }
        val changed = _uiState.value.activeJobId != jobId
        hasUserSelectedJob = true
        _uiState.update {
            if (changed) {
                it.copy(
                    activeJobId = jobId,
                    visitReport = null,
                    reportError = null,
                    snapshotSent = false,
                    localReportNote = null
                )
            } else {
                it.copy(activeJobId = jobId)
            }
        }
        if (changed) {
            refreshSessionsList()
        }
        return true
    }

    fun selectJob(job: RemoteJobSummary): Boolean = selectJob(job.id)

    fun requestWhatWrong() {
        if (_uiState.value.isDemoMode) {
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingReport = true, reportError = null, localReportNote = null) }
            val jobId = _uiState.value.activeJobId
            when (val res = reportFetcher(jobId)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoadingReport = false,
                            visitReport = res.data,
                            reportError = null,
                            localReportNote = null
                        )
                    }
                }
                is ApiResult.Error -> {
                    val errorMsg = if (res.statusCode == 409 || res.message.contains("No scan for this job yet")) {
                        "No scan for this job yet. Connect to the car first."
                    } else {
                        res.message
                    }
                    _uiState.update {
                        it.copy(
                            isLoadingReport = false,
                            reportError = errorMsg,
                            localReportNote = null
                        )
                    }
                }
            }
        }
    }

    fun analyseLog() {
        if (_uiState.value.isDemoMode) {
            viewModelScope.launch {
                _uiState.update { it.copy(isLoadingReport = true) }
                val demoReport = buildDemoReport()
                _uiState.update {
                    it.copy(
                        isLoadingReport = false,
                        visitReport = demoReport,
                        reportError = null,
                        localReportNote = "Demo mode: this report uses sample data",
                        hasPhoneReport = true,
                        isDemoReport = true
                    )
                }
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingReport = true, reportError = null, localReportNote = null) }

            val (sessionDir, logFile) = if (activeSessionLog != null) {
                activeSessionLog!!.flush()
                Pair(activeSessionLog!!.sessionDir, activeSessionLog!!.logFile)
            } else {
                val root = sessionRoot
                if (root == null) {
                    _uiState.update { it.copy(isLoadingReport = false, reportError = "No scan in this session yet") }
                    return@launch
                }
                val store = SessionStore(root)
                val activeJobSessions = store.list().filter { it.jobId == _uiState.value.activeJobId }
                val newestSession = activeJobSessions.firstOrNull()
                if (newestSession == null) {
                    _uiState.update { it.copy(isLoadingReport = false, reportError = "No scan in this session yet") }
                    return@launch
                }
                val dir = File(File(root, _uiState.value.activeJobId), newestSession.sessionId)
                Pair(dir, File(dir, "log.jsonl"))
            }

            if (!logFile.exists() || !logFile.isFile) {
                _uiState.update { it.copy(isLoadingReport = false, reportError = "No scan in this session yet") }
                return@launch
            }

            val currentJob = _uiState.value.openJobs.find { it.id == _uiState.value.activeJobId }
            val vehicleObj = JSONObject().apply {
                put("make", currentJob?.make ?: JSONObject.NULL)
                put("model", currentJob?.model ?: JSONObject.NULL)
            }
            val today = java.time.LocalDate.now().toString()

            val inputJson = try {
                SessionAnalyzer.inputFrom(logFile, vehicleObj, today)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingReport = false,
                        reportError = e.message ?: "No scan in this session yet"
                    )
                }
                return@launch
            }

            val kSource = knowledgeSource ?: run {
                val contractsDir = File("../../contracts/knowledge")
                if (contractsDir.exists()) FileKnowledgeSource(contractsDir) else null
            }

            if (kSource == null) {
                _uiState.update {
                    it.copy(
                        isLoadingReport = false,
                        reportError = "Reports need the knowledge pack, which is not in this build."
                    )
                }
                return@launch
            }

            val reportCoreJson = try {
                ReportCore.build(inputJson, kSource)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingReport = false,
                        reportError = e.message ?: "Report generation failed"
                    )
                }
                return@launch
            }

            var n = 1
            while (File(sessionDir, "report-$n.json").exists()) {
                n++
            }
            val reportFile = File(sessionDir, "report-$n.json")
            val savedJson = JSONObject().apply {
                put("created_at", java.time.Instant.ofEpochMilli(clock()).toString())
                put("source", "phone")
                put("input", inputJson)
                put("report", reportCoreJson)
            }
            try {
                reportFile.writeText(savedJson.toString(2), Charsets.UTF_8)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingReport = false,
                        reportError = "Failed to save report: ${e.message}"
                    )
                }
                return@launch
            }

            val snapshotObj = inputJson.optJSONObject("snapshot") ?: JSONObject()
            val serverReportJson = JSONObject().apply {
                put("result", reportCoreJson.optString("result"))
                put("findings", reportCoreJson.optJSONArray("findings") ?: JSONArray())
                if (reportCoreJson.has("lights")) {
                    put("lights", reportCoreJson.optJSONArray("lights"))
                }
                put("manual_check", reportCoreJson.opt("manual_check") ?: JSONObject.NULL)
                put("all_clear", reportCoreJson.opt("all_clear") ?: JSONObject.NULL)
                put("draft_banner", reportCoreJson.opt("draft_banner") ?: JSONObject.NULL)
                put("summary", JSONObject().apply {
                    put("text", reportCoreJson.optString("template_summary"))
                    put("source", "template")
                })
                put("header", JSONObject().apply {
                    put("vehicle", vehicleObj)
                    put("data", snapshotObj)
                })
            }

            val visitReport = VisitReport.fromJsonObject(serverReportJson)

            _uiState.update {
                it.copy(
                    isLoadingReport = false,
                    visitReport = visitReport,
                    reportError = null,
                    localReportNote = "Built on this phone from the session log · saved as report-$n",
                    hasPhoneReport = true
                )
            }
            refreshSessionsList()
        }
    }

    fun selectTab(tab: CockpitTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectSensorCategory(category: SensorCategory) {
        _uiState.update { it.copy(selectedSensorCategory = category) }
    }

    fun setSensorSearchQuery(query: String) {
        _uiState.update { it.copy(sensorSearchQuery = query) }
    }

    fun connectDemo() {
        disconnect()
        snapshotTakenInSession = false
        val demoSessionId = UUID.randomUUID().toString()
        _uiState.update {
            it.copy(
                connectionStatus = ConnectionStatus.CONNECTING,
                isDemoMode = true,
                connectedDeviceName = "Maruti XL6 Simulator",
                connectedDeviceAddress = null,
                activeSessionId = demoSessionId,
                segmentCount = 0,
                errorMessage = null
            )
        }
        aggregator = SegmentAggregator(
            sessionId = demoSessionId,
            segmentDurationMs = segmentDurationMs,
            initialStartEpochMs = clock()
        )
        viewModelScope.launch {
            connection = ObdDeviceConnection(fakeAdapter)
            val initialized = connection.initialize()
            if (initialized) {
                _uiState.update { it.copy(connectionStatus = ConnectionStatus.CONNECTED, isDriveActive = true) }
                startTelemetryPolling()
            } else {
                _uiState.update { it.copy(connectionStatus = ConnectionStatus.DISCONNECTED, errorMessage = "Failed to initialize demo simulator") }
            }
        }
    }

    fun connectBluetooth(device: BluetoothDevice) {
        val deviceName = try { device.name ?: device.address } catch (_: Exception) { device.address ?: "OBD-II Bluetooth" }
        val deviceAddress = try { device.address } catch (_: Exception) { null }
        connectRealAdapter(BluetoothRfcommTransport(device), deviceName, deviceAddress = deviceAddress)
    }

    fun connectBluetooth(transport: ObdTransport, deviceName: String = "OBD-II Bluetooth", deviceAddress: String? = null) {
        connectRealAdapter(transport, deviceName, deviceAddress = deviceAddress)
    }

    fun connectRealAdapter(
        transport: ObdTransport,
        deviceName: String = "OBD-II Bluetooth",
        recordingId: String = UUID.randomUUID().toString(),
        deviceAddress: String? = null
    ) {
        disconnect()
        lastTransport = transport
        lastDeviceName = deviceName
        lastDeviceAddress = deviceAddress
        reconnectJob?.cancel()
        reconnectJob = null
        snapshotTakenInSession = false
        _uiState.update {
            it.copy(
                connectionStatus = ConnectionStatus.CONNECTING,
                isDemoMode = false,
                connectedDeviceName = deviceName,
                connectedDeviceAddress = deviceAddress,
                activeSessionId = recordingId,
                segmentCount = 0,
                errorMessage = null
            )
        }
        aggregator = SegmentAggregator(
            sessionId = recordingId,
            segmentDurationMs = segmentDurationMs,
            initialStartEpochMs = clock()
        )

        viewModelScope.launch {
            try {
                connection = ObdDeviceConnection(transport)
                val initialized = connection.initialize()
                if (initialized) {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.CONNECTED,
                            isDriveActive = true
                        )
                    }
                    val addr = _uiState.value.connectedDeviceAddress
                    val name = _uiState.value.connectedDeviceName
                    if (addr != null) {
                        recentStore?.addRecentAdapter(addr, name, clock())
                    }
                    val root = sessionRoot
                    if (root != null) {
                        val log = SessionLog(
                            rootDir = root,
                            jobId = _uiState.value.activeJobId,
                            sessionId = recordingId,
                            clock = clock,
                            device = name
                        )
                        log.writeConnect(name, addr)
                        activeSessionLog = log
                    }
                    refreshSessionsList()
                    if (isDriveMode) {
                        gpsProvider?.start()
                        voiceCoach?.start(viewModelScope)
                    }
                    startTelemetryPolling()
                } else {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.DISCONNECTED,
                            connectedDeviceAddress = null,
                            errorMessage = "Adapter did not respond to AT commands. Verify ignition is ON."
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        connectionStatus = ConnectionStatus.DISCONNECTED,
                        connectedDeviceAddress = null,
                        errorMessage = "Bluetooth connection failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun handleBluetoothDrop(reason: String) {
        if (_uiState.value.isDemoMode) return
        _uiState.update {
            it.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                errorMessage = "Bluetooth disconnected: $reason. Auto-retrying every 15s..."
            )
        }
        startBluetoothReconnectLoop()
    }

    private fun startBluetoothReconnectLoop() {
        if (reconnectJob?.isActive == true) return
        reconnectJob = viewModelScope.launch {
            while (isActive && _uiState.value.isDriveActive && _uiState.value.connectionStatus != ConnectionStatus.CONNECTED) {
                delay(15_000L) // auto-retry connecting every 15 s while recording
                if (!isActive || !_uiState.value.isDriveActive || _uiState.value.connectionStatus == ConnectionStatus.CONNECTED) {
                    break
                }
                val transport = lastTransport ?: break
                try {
                    _uiState.update { it.copy(connectionStatus = ConnectionStatus.CONNECTING) }
                    val newConnection = ObdDeviceConnection(transport)
                    val ok = newConnection.initialize()
                    if (ok) {
                        connection = newConnection
                        _uiState.update {
                            it.copy(
                                connectionStatus = ConnectionStatus.CONNECTED,
                                errorMessage = null
                            )
                        }
                        break
                    } else {
                        _uiState.update {
                            it.copy(
                                connectionStatus = ConnectionStatus.DISCONNECTED,
                                errorMessage = "Bluetooth reconnect failed. Retrying in 15s..."
                            )
                        }
                    }
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(
                            connectionStatus = ConnectionStatus.DISCONNECTED,
                            errorMessage = "Bluetooth reconnect failed: ${e.message}. Retrying in 15s..."
                        )
                    }
                }
            }
        }
    }

    private fun startTelemetryPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            var step = 0
            while (isActive && ((!_uiState.value.isDemoMode && _uiState.value.isDriveActive) || (_uiState.value.isDemoMode && _uiState.value.connectionStatus == ConnectionStatus.CONNECTED))) {
                step++

                // Realistic driving fluctuations in demo mode
                if (_uiState.value.isDemoMode && _uiState.value.isDriveActive) {
                    // A simulated city drive (idle, gear changes, cruise, braking), not a sine wave.
                    val s = com.spectraq.app.obd.fake.DemoDrive.sample(step)
                    fakeAdapter.dynamicRpm = s.rpm
                    fakeAdapter.dynamicSpeed = s.speedKmh
                    fakeAdapter.dynamicThrottle = s.throttlePct
                    fakeAdapter.dynamicLoad = s.loadPct
                    fakeAdapter.dynamicCoolant = s.coolantC
                    fakeAdapter.dynamicMap = s.mapKpa
                    fakeAdapter.dynamicMaf = s.mafGs
                    fakeAdapter.dynamicTiming = s.timingDeg
                    fakeAdapter.dynamicVoltage = s.voltage
                    fakeAdapter.dynamicRunTime += 0.2
                }

                var rpm: Double? = null
                var speed: Double? = null
                var throttle: Double? = null
                var load = _uiState.value.load
                var map = _uiState.value.map
                var maf = _uiState.value.maf
                var coolant = _uiState.value.coolant
                var timing = _uiState.value.timingAdvance
                var iat = _uiState.value.iat
                var ambient = _uiState.value.ambientTemp
                var stft = _uiState.value.stft
                var ltft = _uiState.value.ltft
                var fuel = _uiState.value.fuelLevel
                var voltage = _uiState.value.batteryVoltage
                var runTime = _uiState.value.engineRunTime
                var mil = _uiState.value.milStatus
                var dtcs = _uiState.value.dtcs

                if (_uiState.value.connectionStatus == ConnectionStatus.CONNECTED) {
                    try {
                        // 1. Tier 1 (5Hz - Every tick): RPM, Speed, Throttle
                        rpm = connection.run(RPMCommand())
                        speed = connection.run(SpeedCommand())
                        throttle = connection.run(ThrottlePositionCommand())

                        if (!_uiState.value.isDemoMode) {
                            activeSessionLog?.let { log ->
                                if (rpm != null) log.writeReading("rpm", rpm)
                                if (speed != null) log.writeReading("speed", speed)
                                if (throttle != null) log.writeReading("throttle", throttle)
                            }
                        }

                        // 2. Tier 2 (~1Hz - Every 5th tick): Load, MAP, MAF, Coolant, Timing
                        if (step % 5 == 1) {
                            val freshLoad = connection.run(EngineLoadCommand())
                            val freshMap = connection.run(IntakeManifoldPressureCommand())
                            val freshMaf = connection.run(MassAirFlowCommand())
                            val freshCoolant = connection.run(CoolantCommand())
                            val freshTiming = connection.run(TimingAdvanceCommand())

                            if (freshLoad != null) load = freshLoad
                            if (freshMap != null) map = freshMap
                            if (freshMaf != null) maf = freshMaf
                            if (freshCoolant != null) coolant = freshCoolant
                            if (freshTiming != null) timing = freshTiming

                            if (!_uiState.value.isDemoMode) {
                                activeSessionLog?.let { log ->
                                    if (freshLoad != null) log.writeReading("load", freshLoad)
                                    if (freshMap != null) log.writeReading("map", freshMap)
                                    if (freshMaf != null) log.writeReading("maf", freshMaf)
                                    if (freshCoolant != null) log.writeReading("coolant", freshCoolant)
                                    if (freshTiming != null) log.writeReading("timing", freshTiming)
                                }
                            }
                        }

                        // 3. Tier 3 (~0.2Hz - Every 25th tick): Auxiliary, Health, MIL, DTCs
                        if (step % 25 == 1) {
                            val freshIat = connection.run(IntakeAirTempCommand())
                            val freshAmbient = connection.run(AmbientAirTempCommand())
                            val freshStft = connection.run(ShortTermFuelTrimCommand())
                            val freshLtft = connection.run(LongTermFuelTrimCommand())
                            val freshFuel = connection.run(FuelLevelCommand())
                            val freshVoltage = connection.run(ControlModuleVoltageCommand())
                            val freshRunTime = connection.run(EngineRunTimeCommand())
                            val freshMil = connection.run(MilCommand())
                            val readCodes = connection.run(TroubleCodesCommand())

                            if (freshIat != null) iat = freshIat
                            if (freshAmbient != null) ambient = freshAmbient
                            if (freshStft != null) stft = freshStft
                            if (freshLtft != null) ltft = freshLtft
                            if (freshFuel != null) fuel = freshFuel
                            if (freshVoltage != null) voltage = freshVoltage
                            if (freshRunTime != null) runTime = freshRunTime
                            if (freshMil != null) mil = freshMil
                            if (readCodes != null) dtcs = readCodes

                            if (!_uiState.value.isDemoMode) {
                                activeSessionLog?.let { log ->
                                    if (freshIat != null) log.writeReading("iat", freshIat)
                                    if (freshAmbient != null) log.writeReading("ambient", freshAmbient)
                                    if (freshStft != null) log.writeReading("stft", freshStft)
                                    if (freshLtft != null) log.writeReading("ltft", freshLtft)
                                    if (freshFuel != null) log.writeReading("fuel_level", freshFuel)
                                    if (freshVoltage != null) log.writeReading("voltage", freshVoltage)
                                    if (freshRunTime != null) log.writeReading("run_time", freshRunTime)
                                    if (freshMil != null) log.writeMil(freshMil.milOn)
                                    if (readCodes != null) log.writeCodes(readCodes)
                                }
                            }

                            if (readCodes != null) {
                                if (!_uiState.value.isDemoMode && !snapshotTakenInSession) {
                                    snapshotTakenInSession = true
                                    takeSnapshot(
                                        milOn = mil?.milOn ?: false,
                                        storedCodes = readCodes,
                                        recordingId = _uiState.value.activeSessionId
                                    )
                                }
                            }
                        }
                    } catch (e: Exception) {
                        handleBluetoothDrop(e.message ?: "read failed")
                    }
                }

                // Sample GPS on Tier 2 tick (every 5th tick ~1Hz)
                if (isDriveMode && step % 5 == 1) {
                    val gps = gpsProvider?.getCurrentReading()
                    if (gps != null) {
                        aggregator.recordSample("gps.lat", gps.latitude)
                        aggregator.recordSample("gps.lon", gps.longitude)
                        if (gps.speedKmh != null) {
                            aggregator.recordSample("gps.speed", gps.speedKmh)
                        }
                        if (!_uiState.value.isDemoMode) {
                            activeSessionLog?.let { log ->
                                log.writeReading("gps.lat", gps.latitude)
                                log.writeReading("gps.lon", gps.longitude)
                                if (gps.speedKmh != null) {
                                    log.writeReading("gps.speed", gps.speedKmh)
                                }
                            }
                        }
                    }
                }

                // Feed segment aggregator (nulls are strictly ignored per absence invariant)
                aggregator.recordSample("rpm", rpm)
                aggregator.recordSample("speed", speed)
                aggregator.recordSample("throttle", throttle)
                aggregator.recordSample("load", load)
                aggregator.recordSample("map", map)
                aggregator.recordSample("maf", maf)
                aggregator.recordSample("coolant", coolant)
                aggregator.recordSample("timing", timing)
                aggregator.recordSample("iat", iat)
                aggregator.recordSample("ambient", ambient)
                aggregator.recordSample("stft", stft)
                aggregator.recordSample("ltft", ltft)
                aggregator.recordSample("fuel_level", fuel)
                aggregator.recordSample("voltage", voltage)
                if (dtcs.isNotEmpty()) aggregator.recordDtcs(dtcs)

                // Check 10s segment tumbling window
                val nowMs = clock()
                if (aggregator.isWindowElapsed(nowMs)) {
                    val segment = aggregator.flushSegment(nowMs)
                    if (!_uiState.value.isDemoMode && liveUpload) {
                        val segmentIdx = _uiState.value.segmentCount
                        val jsonPayload = segment.toIngestPayloadJson(segmentIdx)
                        outbox.enqueue(segment.segmentId, segment.sessionId, jsonPayload)
                        _uiState.update {
                            it.copy(
                                segmentCount = it.segmentCount + 1,
                                outboxPendingCount = outbox.pendingCount
                            )
                        }
                        if (autoSyncOutbox) {
                            syncOutboxBackground()
                        }
                    }
                } else if (!_uiState.value.isDemoMode && liveUpload && autoSyncOutbox && outbox.pendingCount > 0 && step % 50 == 0) {
                    syncOutboxBackground()
                }

                // Rolling chart history (60 points buffer)
                val newPoint = TelemetryChartPoint(
                    timestampMs = nowMs,
                    rpm = rpm,
                    speed = speed,
                    throttle = throttle
                )
                val currentHistory = _uiState.value.chartHistory
                val updatedHistory = if (currentHistory.size >= 60) {
                    currentHistory.drop(1) + newPoint
                } else {
                    currentHistory + newPoint
                }

                _uiState.update {
                    if (it.connectionStatus == ConnectionStatus.CONNECTED) {
                        it.copy(
                            rpm = rpm,
                            speed = speed,
                            throttle = throttle,
                            load = load,
                            map = map,
                            maf = maf,
                            coolant = coolant,
                            timingAdvance = timing,
                            iat = iat,
                            ambientTemp = ambient,
                            stft = stft,
                            ltft = ltft,
                            fuelLevel = fuel,
                            batteryVoltage = voltage,
                            engineRunTime = runTime,
                            milStatus = mil,
                            dtcs = dtcs,
                            outboxPendingCount = outbox.pendingCount,
                            chartHistory = updatedHistory
                        )
                    } else {
                        it.copy(
                            outboxPendingCount = outbox.pendingCount,
                            chartHistory = updatedHistory
                        )
                    }
                }

                delay(200L) // 5Hz polling loop rate
            }
        }
    }

    private fun round1(v: Double): Double = (Math.round(v * 10.0) / 10.0)

    private suspend fun takeSnapshot(
        milOn: Boolean,
        storedCodes: List<String>,
        recordingId: String?
    ) {
        if (_uiState.value.isDemoMode) {
            return
        }
        try {
            // 1. Pending codes (07)
            val pendingCodes = try {
                connection.run(PendingCodesCommand()) ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }

            // 2. Permanent codes (0A)
            val permanentCodes = try {
                connection.run(PermanentCodesCommand()) ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }

            // 3. Fuel system status (0103)
            val fuelStatus = try {
                connection.run(FuelSystemStatusCommand())
            } catch (_: Exception) {
                null
            }

            // 4. Freeze frame (02PP00)
            val freezeFrameData = try {
                val freezeDtc = connection.run(FreezeFrameCommand("02")) as? String
                if (freezeDtc != null && freezeDtc.isNotBlank() && freezeDtc != "0000") {
                    val ffValues = mutableMapOf<String, Any>()

                    // PID 03: fuel system status
                    (connection.run(FreezeFrameCommand("03")) as? String)?.let {
                        ffValues["obd2.fuel_system_status"] = it
                    }
                    // PID 04: calculated engine load
                    (connection.run(FreezeFrameCommand("04")) as? Double)?.let {
                        ffValues["obd2.engine_load"] = round1(it)
                    }
                    // PID 05: engine coolant temperature
                    (connection.run(FreezeFrameCommand("05")) as? Double)?.let {
                        ffValues["obd2.coolant_temp"] = it.toInt()
                    }
                    // PID 06: short term fuel trim
                    (connection.run(FreezeFrameCommand("06")) as? Double)?.let {
                        ffValues["obd2.short_term_fuel_trim"] = round1(it)
                    }
                    // PID 07: long term fuel trim
                    (connection.run(FreezeFrameCommand("07")) as? Double)?.let {
                        ffValues["obd2.long_term_fuel_trim"] = round1(it)
                    }
                    // PID 0B: intake manifold pressure
                    (connection.run(FreezeFrameCommand("0B")) as? Double)?.let {
                        ffValues["obd2.intake_pressure"] = it.toInt()
                    }
                    // PID 0C: engine speed / RPM
                    (connection.run(FreezeFrameCommand("0C")) as? Double)?.let {
                        ffValues["obd2.rpm"] = it.toInt()
                    }
                    // PID 0D: vehicle speed
                    (connection.run(FreezeFrameCommand("0D")) as? Double)?.let {
                        ffValues["obd2.speed"] = it.toInt()
                    }
                    // PID 10: mass air flow rate
                    (connection.run(FreezeFrameCommand("10")) as? Double)?.let {
                        ffValues["obd2.maf"] = round1(it)
                    }
                    // PID 11: throttle position
                    (connection.run(FreezeFrameCommand("11")) as? Double)?.let {
                        ffValues["obd2.throttle_pos"] = round1(it)
                    }

                    FreezeFrameData(dtc = freezeDtc, values = ffValues)
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }

            val snapshotId = UUID.randomUUID().toString()
            val payload = DiagnosticSnapshotPayload(
                snapshotId = snapshotId,
                takenAtMs = clock(),
                recordingId = recordingId,
                milOn = milOn,
                storedCodes = storedCodes,
                pendingCodes = pendingCodes,
                permanentCodes = permanentCodes,
                fuelSystemStatus = fuelStatus,
                freezeFrame = freezeFrameData
            )

            val jsonPayload = payload.toJson()
            if (liveUpload) {
                outbox.enqueueSnapshot(
                    snapshotId = snapshotId,
                    sessionId = recordingId ?: "",
                    jsonPayload = jsonPayload
                )
            }
            if (!_uiState.value.isDemoMode) {
                activeSessionLog?.writeSnapshot(payload)
            }
            if (liveUpload) {
                _uiState.update { it.copy(outboxPendingCount = outbox.pendingCount) }
                if (autoSyncOutbox) {
                    syncOutboxBackground()
                }
            }
        } catch (_: Exception) {
            // Absence rule: never crash
        }
    }

    fun stopRecording() {
        viewModelScope.launch {
            _uiState.update { it.copy(isDriveActive = false) }
            reconnectJob?.cancel()
            reconnectJob = null
            if (isDriveMode) {
                gpsProvider?.stop()
                voiceCoach?.stop()
            }
            activeSessionLog?.flush()
            if (liveUpload) {
                syncOutboxNow()
            }
        }
    }

    fun stopDriveAndSyncOutbox() {
        stopRecording()
    }

    suspend fun syncOutboxNow(): Int {
        if (_uiState.value.isDemoMode || !liveUpload) return 0
        val jobId = _uiState.value.activeJobId
        var anyFail = false
        var anyUploaded = false
        val syncedCount = outbox.drainAndUpload { entries ->
            val acknowledgedIds = mutableSetOf<String>()
            for (entry in entries) {
                try {
                    val res = if (entry.type == OutboxEntryType.SNAPSHOT) {
                        snapshotUploader?.invoke(jobId, entry.rawJson) ?: ApiClient.ingestSnapshot(
                            jobId = jobId,
                            jsonPayload = entry.rawJson
                        )
                    } else {
                        segmentUploader?.invoke(jobId, entry.rawJson) ?: ApiClient.ingestSegments(
                            jobId = jobId,
                            jsonPayload = entry.rawJson
                        )
                    }
                    if (res is ApiResult.Success) {
                        acknowledgedIds.add(entry.segmentId)
                        anyUploaded = true
                        if (entry.type == OutboxEntryType.SNAPSHOT) {
                            _uiState.update { it.copy(snapshotSent = true) }
                        }
                    } else {
                        anyFail = true
                    }
                } catch (_: Exception) {
                    anyFail = true
                }
            }
            acknowledgedIds
        }
        _uiState.update {
            it.copy(
                outboxPendingCount = outbox.pendingCount,
                lastLiveSendOk = if (anyUploaded && !anyFail) true else if (anyFail) false else it.lastLiveSendOk
            )
        }
        return syncedCount
    }

    private fun syncOutboxBackground() {
        if (_uiState.value.isDemoMode || !liveUpload) return
        viewModelScope.launch {
            val jobId = _uiState.value.activeJobId
            var anyFail = false
            var anyUploaded = false
            outbox.drainAndUpload { entries ->
                val acknowledgedIds = mutableSetOf<String>()
                for (entry in entries) {
                    try {
                        val res = if (entry.type == OutboxEntryType.SNAPSHOT) {
                            snapshotUploader?.invoke(jobId, entry.rawJson) ?: ApiClient.ingestSnapshot(
                                jobId = jobId,
                                jsonPayload = entry.rawJson
                            )
                        } else {
                            segmentUploader?.invoke(jobId, entry.rawJson) ?: ApiClient.ingestSegments(
                                jobId = jobId,
                                jsonPayload = entry.rawJson
                            )
                        }
                        if (res is ApiResult.Success) {
                            acknowledgedIds.add(entry.segmentId)
                            anyUploaded = true
                            if (entry.type == OutboxEntryType.SNAPSHOT) {
                                _uiState.update { it.copy(snapshotSent = true) }
                            }
                        } else {
                            anyFail = true
                        }
                    } catch (_: Exception) {
                        anyFail = true
                    }
                }
                acknowledgedIds
            }
            _uiState.update {
                it.copy(
                    outboxPendingCount = outbox.pendingCount,
                    lastLiveSendOk = if (anyUploaded && !anyFail) true else if (anyFail) false else it.lastLiveSendOk
                )
            }
        }
    }

    fun markWorkOrderCompleted(notes: String? = null) {
        signWorkOrder(notes)
    }

    fun signWorkOrder(notes: String? = null) {
        if (_uiState.value.isDemoMode) {
            _uiState.update { it.copy(errorMessage = "No recorded session for this car") }
            return
        }
        if (activeSessionLog != null || pollingJob != null) {
            disconnect()
        }
        _uiState.update { it.copy(isDriveActive = false) }
        val root = sessionRoot
        val activeJob = _uiState.value.activeJobId
        val store = if (root != null) SessionStore(root) else null
        val activeJobSessions = store?.list()?.filter { it.jobId == activeJob && !it.uploaded && it.uploadStatus != "uploaded" } ?: emptyList()
        val unsentSessions = activeJobSessions.sortedBy { it.startedAt }

        if (unsentSessions.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No recorded session for this car") }
            return
        }

        val initialStatusUpdates = unsentSessions.associate { it.sessionId to "uploading" }
        _uiState.update {
            it.copy(
                isWorkOrderCompleted = true,
                errorMessage = null,
                uploadStatus = it.uploadStatus + initialStatusUpdates
            )
        }
        refreshSessionsList()

        viewModelScope.launch {
            val uploader = signOffUploader ?: if (root != null) {
                SignOffUploader(root, clock = clock).also { signOffUploader = it }
            } else null

            for (session in unsentSessions) {
                val sessionId = session.sessionId
                try {
                    val result = uploader?.signOff(activeJob, sessionId, notes)
                    if (result is ApiResult.Success) {
                        _uiState.update {
                            it.copy(uploadStatus = it.uploadStatus + (sessionId to "uploaded"))
                        }
                    } else if (result is ApiResult.Error) {
                        val st = uploader?.getStatus(activeJob, sessionId) ?: "waiting to upload"
                        _uiState.update {
                            it.copy(uploadStatus = it.uploadStatus + (sessionId to st))
                        }
                    }
                } catch (e: Exception) {
                    val st = uploader?.getStatus(activeJob, sessionId) ?: "waiting to upload"
                    _uiState.update {
                        it.copy(uploadStatus = it.uploadStatus + (sessionId to st))
                    }
                }
                refreshSessionsList()
            }
        }
    }

    fun retryPending() {
        if (_uiState.value.isDemoMode) return
        val root = sessionRoot ?: return
        viewModelScope.launch {
            val uploader = signOffUploader ?: SignOffUploader(root, clock = clock).also { signOffUploader = it }
            uploader.retryPending()
            refreshSessionsList()
        }
    }

    fun disconnect() {
        pollingJob?.cancel()
        pollingJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        if (isDriveMode) {
            gpsProvider?.stop()
            voiceCoach?.stop()
        }
        snapshotTakenInSession = false
        activeSessionLog?.let { log ->
            log.writeDisconnect()
            log.close()
            activeSessionLog = null
        }
        refreshSessionsList()
        viewModelScope.launch {
            connection.close()
        }
        aggregator.clear(clock())
        _uiState.update {
            it.copy(
                connectionStatus = ConnectionStatus.DISCONNECTED,
                connectedDeviceAddress = null,
                connectedDeviceName = "Disconnected",
                isDemoMode = false,
                snapshotSent = false,
                rpm = null,
                speed = null,
                throttle = null,
                load = null,
                map = null,
                maf = null,
                coolant = null,
                timingAdvance = null,
                iat = null,
                ambientTemp = null,
                stft = null,
                ltft = null,
                fuelLevel = null,
                batteryVoltage = null,
                engineRunTime = null
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        disconnect()
    }

    /**
     * Builds a demo VisitReport for use in demo mode when no real vehicle adapter is connected.
     * Uses the demo fault (P0217) and simulated gauge values as the data source.
     */
    private fun buildDemoReport(): VisitReport {
        val demoFindings = listOf(
            com.spectraq.app.network.DiagnosticFinding(
                code = "P0217",
                title = "Engine Coolant Over Temperature Condition",
                severity = "stop_now",
                safety = listOf(
                    "Engine damage from overheating is possible.",
                    "Coolant leaks can cause burns."
                ),
                causes = listOf(
                    com.spectraq.app.network.DiagnosticCause(
                        id = "CAUSE-1",
                        title = "Thermostat stuck closed",
                        description = "Coolant does not circulate through the radiator, causing overheating.",
                        source = "factory-knowledge",
                        evidenceUsed = listOf(
                            "Coolant temperature above normal range in demo",
                            "P0217 stored in demo fault list"
                        ),
                        evidenceMissing = listOf(
                            "Verify thermostat actual temperature response"
                        )
                    ),
                    com.spectraq.app.network.DiagnosticCause(
                        id = "CAUSE-2",
                        title = "Coolant level low / leak",
                        source = "factory-knowledge",
                        evidenceUsed = listOf(
                            "Demo coolant reading elevated"
                        ),
                        evidenceMissing = listOf(
                            "Inspect radiator, hoses, water pump for leaks"
                        )
                    ),
                    com.spectraq.app.network.DiagnosticCause(
                        id = "CAUSE-3",
                        title = "Cooling fan malfunction",
                        source = "factory-knowledge",
                        evidenceUsed = listOf(
                            "Demo fault P0217 present"
                        ),
                        evidenceMissing = listOf(
                            "Run fan test at idle, check fan relay and fuse"
                        )
                    )
                ),
                sop = com.spectraq.app.network.DiagnosticSop(
                    id = "SOP-P0217",
                    title = "Coolant Over-Temperature Diagnosis",
                    steps = listOf(
                        com.spectraq.app.network.DiagnosticStep(
                            id = "STEP-1",
                            check = "Inspect coolant level and condition",
                            how = "Check reservoir and radiator cap (cold engine only)"
                        ),
                        com.spectraq.app.network.DiagnosticStep(
                            id = "STEP-2",
                            check = "Test thermostat operation",
                            how = "Remove and place in hot water, verify opens at 84–90 °C"
                        ),
                        com.spectraq.app.network.DiagnosticStep(
                            id = "STEP-3",
                            check = "Verify cooling fan operation",
                            how = "Run engine to operating temperature, observe fan engagement"
                        )
                    )
                ),
                parts = listOf(
                    com.spectraq.app.network.DiagnosticPart(
                        name = "Thermostat assembly",
                        qty = 1
                    ),
                    com.spectraq.app.network.DiagnosticPart(
                        name = "Coolant (antifreeze)",
                        qty = 5
                    )
                ),
                note = "Demo data — not from a real vehicle scan"
            )
        )

        return VisitReport(
            result = "Demo report – not from a real vehicle",
            findings = demoFindings,
            draftBanner = "Demo report — for display purposes only",
            summary = com.spectraq.app.network.VisitReportSummary(
                text = "Demo diagnostic report based on simulated P0217 fault and gauge data. This is not from a real vehicle.",
                source = "demo"
            )
        )
    }
}

fun formatSessionRowTitle(jobId: String, openJobs: List<RemoteJobSummary>): String {
    val job = openJobs.firstOrNull { it.id == jobId }
    if (job != null) {
        val makeModel = "${job.make} ${job.model}".trim()
        val reg = job.regNo.trim()
        if (makeModel.isNotEmpty() && reg.isNotEmpty()) {
            return "$makeModel · $reg"
        } else if (makeModel.isNotEmpty()) {
            return makeModel
        } else if (reg.isNotEmpty()) {
            return reg
        }
    }
    return "Car ${jobId.take(8)}"
}
