package com.spectraq.app.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectraq.app.coach.DriveComment
import com.spectraq.app.coach.DriveSummary
import com.spectraq.app.coach.DriveVoiceCoach
import com.spectraq.app.coach.fetchDriveDetail
import com.spectraq.app.coach.fetchDrives
import com.spectraq.app.theme.BrandBlue
import com.spectraq.app.theme.CardBgMuted
import com.spectraq.app.theme.CardBorder
import com.spectraq.app.theme.CrimsonAlert
import com.spectraq.app.theme.CrimsonLight
import com.spectraq.app.theme.TextMuted
import com.spectraq.app.theme.TextPrimary
import com.spectraq.app.theme.TextSecondary
import com.spectraq.app.theme.WhiteCanvas
import com.spectraq.app.theme.WhiteSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Past drives screen (Drive build only).
 * Displays historical drive sessions from the coach server, with drill-down to coach comments
 * and replay capability via the existing TextToSpeech voice coach.
 */
@Composable
fun PastDrivesScreen(
    voiceCoach: DriveVoiceCoach?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    baseUrl: String = DriveVoiceCoach.getCoachBaseUrl(),
    drivesFetcher: suspend (String) -> List<DriveSummary>? = ::fetchDrives,
    driveDetailFetcher: suspend (String, String) -> Pair<DriveSummary?, List<DriveComment>>? = ::fetchDriveDetail
) {
    var selectedDriveId by remember { mutableStateOf<String?>(null) }
    var selectedDriveSummary by remember { mutableStateOf<DriveSummary?>(null) }

    if (selectedDriveId != null) {
        // Hardware back handler returns from detail to drive list
        BackHandler {
            selectedDriveId = null
        }

        DriveDetailView(
            logId = selectedDriveId!!,
            cachedSummary = selectedDriveSummary,
            voiceCoach = voiceCoach,
            baseUrl = baseUrl,
            driveDetailFetcher = driveDetailFetcher,
            onBackToList = {
                selectedDriveId = null
            },
            modifier = modifier
        )
    } else {
        // Hardware back handler returns from list to dashboard
        BackHandler {
            onBack()
        }

        DrivesListView(
            voiceCoach = voiceCoach,
            baseUrl = baseUrl,
            drivesFetcher = drivesFetcher,
            onSelectDrive = { drive ->
                selectedDriveId = drive.logId
                selectedDriveSummary = drive
            },
            onBackToDashboard = onBack,
            modifier = modifier
        )
    }
}

@Composable
private fun DrivesListView(
    voiceCoach: DriveVoiceCoach?,
    baseUrl: String,
    drivesFetcher: suspend (String) -> List<DriveSummary>?,
    onSelectDrive: (DriveSummary) -> Unit,
    onBackToDashboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    var drives by remember { mutableStateOf<List<DriveSummary>?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var hasError by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(baseUrl, reloadKey) {
        isLoading = true
        hasError = false
        val result = drivesFetcher(baseUrl)
        if (result != null) {
            drives = result
            hasError = false
        } else {
            drives = null
            hasError = true
        }
        isLoading = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WhiteCanvas)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(WhiteSurface)
                        .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                        .clickable { onBackToDashboard() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "← Dashboard",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandBlue
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "PAST DRIVES",
                        color = BrandBlue,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Drive Coach History",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = BrandBlue,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Loading past drives…",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            hasError -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CrimsonLight)
                            .border(1.dp, CrimsonAlert.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .padding(20.dp)
                    ) {
                        Text(
                            text = "Coach server not reachable",
                            color = CrimsonAlert,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Could not fetch drives from $baseUrl",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = { reloadKey++ },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Retry",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            drives.isNullOrEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No past drives recorded.",
                        color = TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(drives!!) { drive ->
                        DriveSummaryCard(
                            summary = drive,
                            onClick = { onSelectDrive(drive) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DriveSummaryCard(
    summary: DriveSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateText = formatLocalStart(summary.start)
    val minutesText = String.format(Locale.US, "%.1f min", summary.minutes)
    val speedText = if (summary.maxSpeed != null) String.format(Locale.US, "%.0f km/h", summary.maxSpeed) else "–"
    val rpmText = if (summary.maxRpm != null) String.format(Locale.US, "%.0f rpm", summary.maxRpm) else "–"
    val commentCountText = "${summary.commentCount} comments"

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(12.dp),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Row 1: Start date/time & Duration
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = minutesText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Row 2: Max speed, max rpm, comment count
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Max: $speedText",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                    Text(
                        text = "RPM: $rpmText",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(BrandBlue.copy(alpha = 0.08f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = commentCountText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandBlue
                    )
                }
            }
        }
    }
}

@Composable
private fun DriveDetailView(
    logId: String,
    cachedSummary: DriveSummary?,
    voiceCoach: DriveVoiceCoach?,
    baseUrl: String,
    driveDetailFetcher: suspend (String, String) -> Pair<DriveSummary?, List<DriveComment>>?,
    onBackToList: () -> Unit,
    modifier: Modifier = Modifier
) {
    var detail by remember(logId) { mutableStateOf<Pair<DriveSummary?, List<DriveComment>>?>(null) }
    var isLoading by remember(logId) { mutableStateOf(true) }
    var hasError by remember(logId) { mutableStateOf(false) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(logId, baseUrl, reloadKey) {
        isLoading = true
        hasError = false
        val result = driveDetailFetcher(baseUrl, logId)
        if (result != null) {
            detail = result
            hasError = false
        } else {
            detail = null
            hasError = true
        }
        isLoading = false
    }

    val summary = detail?.first ?: cachedSummary

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(WhiteCanvas)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Navigation Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(WhiteSurface)
                    .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                    .clickable { onBackToList() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "← Past drives",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BrandBlue
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "DRIVE DETAIL",
                color = BrandBlue,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Summary Header Card
        if (summary != null) {
            val dateText = formatLocalStart(summary.start)
            val minutesText = String.format(Locale.US, "%.1f min", summary.minutes)
            val speedText = if (summary.maxSpeed != null) String.format(Locale.US, "%.0f km/h", summary.maxSpeed) else "–"
            val rpmText = if (summary.maxRpm != null) String.format(Locale.US, "%.0f rpm", summary.maxRpm) else "–"
            val commentCountText = "${summary.commentCount} comments"

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = dateText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = minutesText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(
                                text = "Max Speed: $speedText",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                            Text(
                                text = "Max RPM: $rpmText",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = commentCountText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandBlue
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // Comments Section Header
        Text(
            text = "COACH COMMENTS",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = TextSecondary,
            letterSpacing = 0.5.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = BrandBlue,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Loading comments…",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            hasError -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CrimsonLight)
                            .border(1.dp, CrimsonAlert.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .padding(16.dp)
                    ) {
                        Text(
                            text = "Coach server not reachable",
                            color = CrimsonAlert,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { reloadKey++ },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Retry",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            detail?.second.isNullOrEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No coach comments recorded for this drive.",
                        color = TextMuted,
                        fontSize = 13.sp
                    )
                }
            }

            else -> {
                val comments = detail!!.second
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(comments) { comment ->
                        CoachCommentCard(
                            comment = comment,
                            onPlay = {
                                voiceCoach?.speak(comment.text, urgent = comment.urgent)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoachCommentCard(
    comment: DriveComment,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeText = formatLocalTime(comment.segT)

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(10.dp),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header: time, rule, silent tag (if spoken==false), play button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = timeText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    if (comment.rule.isNotBlank()) {
                        Text(
                            text = comment.rule,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextSecondary
                        )
                    }
                    if (!comment.spoken) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(CardBgMuted)
                                .border(0.5.dp, CardBorder, RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "silent",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextMuted
                            )
                        }
                    }
                }

                // Play button
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(WhiteSurface)
                        .border(1.dp, BrandBlue, RoundedCornerShape(6.dp))
                        .clickable { onPlay() }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "▶",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandBlue
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Comment text
            Text(
                text = comment.text,
                fontSize = 13.sp,
                color = TextPrimary,
                fontWeight = FontWeight.Normal
            )
        }
    }
}

private fun formatLocalStart(startSeconds: Double): String {
    val date = Date((startSeconds * 1000.0).toLong())
    val formatter = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())
    return formatter.format(date)
}

private fun formatLocalTime(seconds: Double): String {
    val date = Date((seconds * 1000.0).toLong())
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return formatter.format(date)
}
