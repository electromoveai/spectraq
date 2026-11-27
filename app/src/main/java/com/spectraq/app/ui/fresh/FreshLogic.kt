package com.spectraq.app.ui.fresh

import com.spectraq.app.coach.DriveComment
import com.spectraq.app.ui.dashboard.ConnectionStatus
import kotlin.math.roundToInt

enum class FreshTab(val title: String) {
    START("Start"),
    LIVE("Live"),
    DRIVES("Drives"),
    REPORT("Report");

    companion object {
        val DEFAULT = START
    }
}

enum class FreshColorToken {
    BG,
    CARD,
    INK,
    INK2,
    LINE,
    BRAND,
    BRAND_INK,
    OK,
    OK_BG,
    WARN,
    WARN_BG,
    BAD,
    BAD_BG,
    MUTED,
    TRACK,
    GREEN,
    AMBER,
    RED
}

enum class AdapterState {
    READY,
    LOOKING,
    BUSY,
    NO_ANSWER,
    BT_OFF,
    LOST,
    NONE,
    DEMO
}

data class AdapterUi(
    val state: AdapterState,
    val dotColor: FreshColorToken,
    val message: String,
    val hint: String,
    val actionText: String? = null,
    val startEnabled: Boolean,
    val startReason: String? = null
)

fun adapterStatus(
    connectionStatus: ConnectionStatus,
    bluetoothOn: Boolean,
    lastError: String? = null,
    isRecording: Boolean = false,
    isDemo: Boolean = false,
    deviceName: String? = null
): AdapterUi {
    return when {
        !bluetoothOn -> AdapterUi(
            state = AdapterState.BT_OFF,
            dotColor = FreshColorToken.RED,
            message = "Bluetooth is off",
            hint = "Turn Bluetooth on to reach the adapter.",
            actionText = "Turn Bluetooth on",
            startEnabled = false,
            startReason = "Turn Bluetooth on first."
        )
        isDemo -> AdapterUi(
            state = AdapterState.DEMO,
            dotColor = FreshColorToken.AMBER,
            message = "DEMO — simulated data",
            hint = "Nothing is recorded or sent.",
            actionText = "Stop demo",
            startEnabled = true,
            startReason = null
        )
        isRecording && connectionStatus != ConnectionStatus.CONNECTED -> AdapterUi(
            state = AdapterState.LOST,
            dotColor = FreshColorToken.AMBER,
            message = "Adapter lost — reconnecting",
            hint = "Recording is paused, nothing is lost.",
            actionText = null,
            startEnabled = false,
            startReason = null
        )
        connectionStatus == ConnectionStatus.CONNECTED -> AdapterUi(
            state = AdapterState.READY,
            dotColor = FreshColorToken.GREEN,
            message = "Adapter ready — ${deviceName ?: "OBD-II"}",
            hint = "Plugged in and talking to the car.",
            actionText = null,
            startEnabled = true,
            startReason = null
        )
        connectionStatus == ConnectionStatus.CONNECTING -> AdapterUi(
            state = AdapterState.LOOKING,
            dotColor = FreshColorToken.AMBER,
            message = "Looking for adapter…",
            hint = "Turn the key to ON. Keep the phone near the car.",
            actionText = null,
            startEnabled = false,
            startReason = "Wait for the adapter to be found."
        )
        else -> {
            // DISCONNECTED
            val err = lastError ?: ""
            when {
                err.contains("RFCOMM", ignoreCase = true) ||
                    err.contains("read ret: -1", ignoreCase = true) ||
                    err.contains("socket", ignoreCase = true) -> AdapterUi(
                    state = AdapterState.BUSY,
                    dotColor = FreshColorToken.RED,
                    message = "Adapter busy",
                    hint = "Another app may be using it. Close other OBD apps, then tap Retry.",
                    actionText = "Retry",
                    startEnabled = false,
                    startReason = "Start works when the adapter is ready."
                )
                err.contains("AT commands", ignoreCase = true) ||
                    err.contains("AT command", ignoreCase = true) -> AdapterUi(
                    state = AdapterState.NO_ANSWER,
                    dotColor = FreshColorToken.RED,
                    message = "Adapter not answering",
                    hint = "Turn the key to ON, unplug and replug the adapter, then tap Retry.",
                    actionText = "Retry",
                    startEnabled = false,
                    startReason = "Start works when the adapter is ready."
                )
                err.isNotBlank() -> AdapterUi(
                    state = AdapterState.BUSY,
                    dotColor = FreshColorToken.RED,
                    message = "Adapter busy",
                    hint = "Another app may be using it. Close other OBD apps, then tap Retry.",
                    actionText = "Retry",
                    startEnabled = false,
                    startReason = "Start works when the adapter is ready."
                )
                else -> AdapterUi(
                    state = AdapterState.NONE,
                    dotColor = FreshColorToken.INK2,
                    message = "No adapter chosen",
                    hint = "Plug the adapter into the car, then choose it.",
                    actionText = "Choose adapter",
                    startEnabled = true,
                    startReason = null
                )
            }
        }
    }
}

enum class SignState {
    NOT_SIGNED,
    SIGNING,
    SIGNED_ALL_UPLOADED,
    SIGNED_FAILED,
    NOTHING_RECORDED
}

data class SaveUi(
    val text: String,
    val color: FreshColorToken,
    val boxText: String? = null,
    val boxColor: FreshColorToken? = null,
    val boxBgColor: FreshColorToken? = null,
    val footerText: String? = null,
    val showRetry: Boolean = false,
    val canSign: Boolean = true
)

fun saveStatus(
    liveUpload: Boolean,
    pendingCount: Int,
    lastLiveSendOk: Boolean?,
    signState: SignState
): SaveUi {
    return when (signState) {
        SignState.NOTHING_RECORDED -> SaveUi(
            text = "Nothing recorded yet for this car.",
            color = FreshColorToken.INK2,
            footerText = "Nothing recorded yet for this car.",
            canSign = false
        )
        SignState.SIGNING -> SaveUi(
            text = "Sending to the workshop…",
            color = FreshColorToken.INK2,
            footerText = "Sending to the workshop…",
            canSign = false
        )
        SignState.SIGNED_ALL_UPLOADED -> SaveUi(
            text = "Sent to workshop ✓ · removed from this phone",
            color = FreshColorToken.OK,
            boxText = "Sent to workshop ✓ · removed from this phone",
            boxColor = FreshColorToken.OK,
            boxBgColor = FreshColorToken.OK_BG,
            footerText = "Signed today. Copy kept at the workshop.",
            canSign = false
        )
        SignState.SIGNED_FAILED -> SaveUi(
            text = "Not sent — no internet. It stays on this phone; we retry automatically.",
            color = FreshColorToken.WARN,
            boxText = "Not sent — no internet. It stays on this phone; we retry automatically.",
            boxColor = FreshColorToken.WARN,
            boxBgColor = FreshColorToken.WARN_BG,
            showRetry = true,
            footerText = "Signed · waiting for internet",
            canSign = false
        )
        SignState.NOT_SIGNED -> {
            if (!liveUpload) {
                SaveUi(
                    text = "Saved on this phone · not sent yet",
                    color = FreshColorToken.INK2,
                    footerText = "Saved on this phone · not sent yet",
                    canSign = true
                )
            } else {
                if (lastLiveSendOk == true && pendingCount == 0) {
                    SaveUi(
                        text = "Sent live to the workshop · all caught up",
                        color = FreshColorToken.OK,
                        footerText = "Sent live to the workshop · all caught up",
                        canSign = true
                    )
                } else {
                    SaveUi(
                        text = "Saved on this phone · $pendingCount waiting to send",
                        color = FreshColorToken.WARN,
                        footerText = "Saved on this phone · $pendingCount waiting to send",
                        canSign = true
                    )
                }
            }
        }
    }
}

enum class LiveStatusStyle {
    OK,
    WARN,
    BAD,
    MUTED
}

data class LiveStatusUi(
    val message: String,
    val style: LiveStatusStyle
)

fun liveStatusLine(
    adapterLost: Boolean,
    coolant: Double?,
    rpm: Double?,
    speed: Double? = null
): LiveStatusUi {
    return when {
        adapterLost -> LiveStatusUi(
            message = "Adapter lost — reconnecting. Recording is paused, nothing is lost.",
            style = LiveStatusStyle.WARN
        )
        coolant != null && coolant >= 105.0 -> LiveStatusUi(
            message = "Engine too hot — ${coolant.roundToInt()} °C. Pull over safely and let it idle.",
            style = LiveStatusStyle.BAD
        )
        coolant != null && coolant >= 100.0 -> LiveStatusUi(
            message = "Engine getting warm — ${coolant.roundToInt()} °C. Watch it.",
            style = LiveStatusStyle.WARN
        )
        rpm != null && rpm >= 5000.0 -> LiveStatusUi(
            message = "High revs — ${rpm.roundToInt()} rpm. Shift up sooner.",
            style = LiveStatusStyle.WARN
        )
        coolant == null && rpm == null && speed == null -> LiveStatusUi(
            message = "Waiting for the first numbers from the car…",
            style = LiveStatusStyle.MUTED
        )
        else -> LiveStatusUi(
            message = "All normal",
            style = LiveStatusStyle.OK
        )
    }
}

enum class RecordingKind {
    OK,
    WARN,
    NEUTRAL
}

data class RecordingLine(
    val text: String,
    val kind: RecordingKind,
    val isRecording: Boolean = (kind == RecordingKind.OK)
) {
    val showDot: Boolean get() = isRecording
    val colorToken: FreshColorToken get() = when (kind) {
        RecordingKind.OK -> FreshColorToken.OK
        RecordingKind.WARN -> FreshColorToken.WARN
        RecordingKind.NEUTRAL -> FreshColorToken.INK2
    }
}

fun recordingLine(
    isDriveActive: Boolean,
    connectionStatus: ConnectionStatus,
    isDemoMode: Boolean,
    timeStr: String = "00:00"
): RecordingLine {
    return when {
        isDemoMode -> RecordingLine(
            text = "DEMO — simulated data · not recorded",
            kind = RecordingKind.WARN,
            isRecording = false
        )
        isDriveActive && connectionStatus == ConnectionStatus.CONNECTED -> RecordingLine(
            text = "● Recording · $timeStr",
            kind = RecordingKind.OK,
            isRecording = true
        )
        else -> RecordingLine(
            text = "Not recording",
            kind = RecordingKind.NEUTRAL,
            isRecording = false
        )
    }
}

fun carLines(regNo: String?, complaint: String? = null): Pair<String, String?> {
    val cleanReg = regNo?.trim().orEmpty()
    val cleanComplaint = complaint?.trim()?.takeIf { it.isNotBlank() }
    return Pair(cleanReg, cleanComplaint)
}

fun gaugeText(value: Double?): String {
    return if (value == null) "–" else value.roundToInt().toString()
}

fun ruleWords(rawRule: String): String {
    return when (rawRule.lowercase()) {
        "harsh_brake", "harsh_braking" -> "Hard brake"
        "harsh_accel", "harsh_acceleration" -> "Quick start"
        "over_rev", "over_revving" -> "High revs"
        "praise", "smooth_driving" -> "Good driving"
        "stop_summary" -> "Drive summary"
        "urgent_coolant" -> "Engine hot"
        "urgent_battery" -> "Battery low"
        "urgent_fault" -> "Fault code"
        else -> rawRule.replace('_', ' ').replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}

fun driveTag(maxSpeed: Double?, minutes: Double): String? {
    return when {
        maxSpeed == null || maxSpeed < 5.0 -> "standing"
        minutes < 2.0 -> "short"
        else -> null
    }
}

fun commentCountText(count: Int): String {
    return if (count == 1) "1 comment" else "$count comments"
}

fun driveRowSubtitle(maxSpeed: Double?, maxRpm: Double?, commentCount: Int): String {
    val speedPart = if (maxSpeed != null) "Top speed ${maxSpeed.roundToInt()} km/h" else "Top speed –"
    val rpmPart = if (maxRpm != null) "top ${maxRpm.roundToInt()} rpm" else "top rpm –"
    val commentPart = commentCountText(commentCount)
    return "$speedPart · $rpmPart · $commentPart"
}

fun cleanCoachText(text: String): String {
    return text.replace("kmh", "km/h")
}

const val FRESH_HEADER_TITLE: String = "SpectraQ"

fun freshHeaderTitle(): String = FRESH_HEADER_TITLE

fun startFooterVersionText(versionName: String): String = "Version $versionName"

fun startFooterText(isDriveMode: Boolean): String = if (isDriveMode) {
    "Data goes live to the workshop while you drive."
} else {
    "Everything stays on this phone until you sign the work order."
}

fun coachErrorMessage(): String = "Can't reach the workshop. Check the phone's internet, then tap Retry."

fun driveDetailMessage(
    loading: Boolean = false,
    failed: Boolean = false,
    commentCount: Int = 0
): String? {
    return when {
        loading -> "Loading coach comments…"
        failed -> coachErrorMessage()
        commentCount <= 0 -> "No coach comments on this drive. Smooth driving, or the coach was off."
        else -> null
    }
}

fun commentMoment(c: DriveComment): Double = c.segT

fun markerFraction(commentT: Double, driveStart: Double, driveEnd: Double): Float {
    val duration = driveEnd - driveStart
    if (duration <= 0.0) return 0f
    val f = (commentT - driveStart) / duration
    return f.coerceIn(0.0, 1.0).toFloat()
}

class SignConfirmState(
    private val onSignAction: () -> Unit
) {
    var isSheetOpen: Boolean = false
        private set
    var signCallCount: Int = 0
        private set

    fun onSignTapped() {
        isSheetOpen = true
    }

    fun onConfirm() {
        isSheetOpen = false
        signCallCount++
        onSignAction()
    }

    fun onNotYet() {
        isSheetOpen = false
    }
}

fun computeLuminance(rgb: Long): Double {
    val r = ((rgb shr 16) and 0xFF) / 255.0
    val g = ((rgb shr 8) and 0xFF) / 255.0
    val b = (rgb and 0xFF) / 255.0

    fun channelLuminance(c: Double): Double =
        if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)

    return 0.2126 * channelLuminance(r) + 0.7152 * channelLuminance(g) + 0.0722 * channelLuminance(b)
}

fun computeContrastRatio(color1: Long, color2: Long): Double {
    val l1 = computeLuminance(color1)
    val l2 = computeLuminance(color2)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}
