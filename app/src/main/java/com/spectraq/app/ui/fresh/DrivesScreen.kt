package com.spectraq.app.ui.fresh

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectraq.app.coach.DriveComment
import com.spectraq.app.coach.DriveSummary
import com.spectraq.app.coach.DriveVoiceCoach
import com.spectraq.app.theme.FreshDimens
import com.spectraq.app.theme.FreshTheme
import com.spectraq.app.theme.FreshTypography
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

fun formatDriveDate(epochSeconds: Double): String {
    val date = Date((epochSeconds * 1000).toLong())
    return SimpleDateFormat("d MMM · HH:mm", Locale.ENGLISH).format(date)
}

fun formatCommentTime(epochSeconds: Double): String {
    val date = Date((epochSeconds * 1000).toLong())
    return SimpleDateFormat("HH:mm", Locale.ENGLISH).format(date)
}

@Composable
fun DrivesScreen(
    drives: List<DriveSummary>?,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
    voiceCoach: DriveVoiceCoach? = null,
    fetchDetail: suspend (String) -> Pair<DriveSummary?, List<DriveComment>>? = { null },
    modifier: Modifier = Modifier
) {
    var selectedDriveId by remember { mutableStateOf<String?>(null) }
    var selectedSummary by remember { mutableStateOf<DriveSummary?>(null) }
    var detailComments by remember { mutableStateOf<List<DriveComment>>(emptyList()) }
    var isDetailLoading by remember { mutableStateOf(false) }
    var isDetailFailed by remember { mutableStateOf(false) }
    var detailRetryTrigger by remember { mutableIntStateOf(0) }

    if (selectedDriveId != null) {
        BackHandler {
            selectedDriveId = null
            detailComments = emptyList()
            isDetailFailed = false
            isDetailLoading = false
        }

        LaunchedEffect(selectedDriveId, detailRetryTrigger) {
            val id = selectedDriveId ?: return@LaunchedEffect
            isDetailLoading = true
            isDetailFailed = false
            val res = fetchDetail(id)
            if (res != null) {
                if (res.first != null) selectedSummary = res.first
                detailComments = res.second
                isDetailFailed = false
            } else {
                detailComments = emptyList()
                isDetailFailed = true
            }
            isDetailLoading = false
        }

        DriveDetailScreen(
            summary = selectedSummary,
            comments = detailComments,
            isLoading = isDetailLoading,
            isFailed = isDetailFailed,
            onRetry = {
                isDetailLoading = true
                isDetailFailed = false
                detailRetryTrigger++
            },
            voiceCoach = voiceCoach,
            onBack = {
                selectedDriveId = null
                detailComments = emptyList()
                isDetailFailed = false
                isDetailLoading = false
            },
            modifier = modifier
        )
    } else {
        DrivesListScreen(
            drives = drives,
            isLoading = isLoading,
            errorMessage = errorMessage,
            onRetry = onRetry,
            onSelectDrive = { drive ->
                detailComments = emptyList()
                isDetailFailed = false
                isDetailLoading = true
                selectedDriveId = drive.logId
                selectedSummary = drive
            },
            modifier = modifier
        )
    }
}

@Composable
fun DrivesListScreen(
    drives: List<DriveSummary>?,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
    onSelectDrive: (DriveSummary) -> Unit,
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

        Text(
            text = "Past drives",
            color = FreshTheme.colors.ink,
            style = FreshTypography.title
        )
        Text(
            text = "Test drives with the voice coach. Newest first.",
            color = FreshTheme.colors.ink2,
            fontSize = 14.sp
        )

        Spacer(modifier = Modifier.height(FreshDimens.spaceGap))

        when {
            isLoading -> {
                FreshCard {
                    Text(
                        text = "Loading past drives…",
                        color = FreshTheme.colors.ink2,
                        fontSize = 16.sp
                    )
                }
            }
            errorMessage != null -> {
                FreshCard {
                    Text(
                        text = errorMessage,
                        color = FreshTheme.colors.warn,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.height(FreshDimens.touchMin),
                        shape = RoundedCornerShape(FreshDimens.radiusBtn),
                        border = androidx.compose.foundation.BorderStroke(2.dp, FreshTheme.colors.brand),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = FreshTheme.colors.card,
                            contentColor = FreshTheme.colors.brand
                        )
                    ) {
                        Text("Retry", fontWeight = FontWeight.W700, fontSize = 16.sp)
                    }
                }
            }
            drives.isNullOrEmpty() -> {
                FreshCard {
                    Text(
                        text = "No drives yet. Start a drive with Drive mode on.",
                        color = FreshTheme.colors.ink2,
                        fontSize = 16.sp
                    )
                }
            }
            else -> {
                drives.forEach { drive ->
                    val tag = driveTag(drive.maxSpeed, drive.minutes)
                    val dateStr = formatDriveDate(drive.start)
                    val subtitle = driveRowSubtitle(drive.maxSpeed, drive.maxRpm, drive.commentCount)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(FreshDimens.radiusCard))
                            .background(FreshTheme.colors.card)
                            .border(1.dp, FreshTheme.colors.line, RoundedCornerShape(FreshDimens.radiusCard))
                            .clickable(role = Role.Button) { onSelectDrive(drive) }
                            .padding(16.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f, fill = false)
                                ) {
                                    Text(
                                        text = dateStr,
                                        color = FreshTheme.colors.ink,
                                        style = FreshTypography.status
                                    )
                                    if (tag != null) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(FreshTheme.colors.muted)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = tag,
                                                color = FreshTheme.colors.ink2,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.W700
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "${drive.minutes} min",
                                    color = FreshTheme.colors.ink2,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.W600
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = subtitle,
                                color = FreshTheme.colors.ink2,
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
fun DriveDetailScreen(
    summary: DriveSummary?,
    comments: List<DriveComment>,
    isLoading: Boolean,
    isFailed: Boolean = false,
    onRetry: () -> Unit = {},
    voiceCoach: DriveVoiceCoach? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    var isPlaying by remember { mutableStateOf(false) }
    var playheadPosition by remember { mutableFloatStateOf(0f) }
    var highlightedCommentIndex by remember { mutableIntStateOf(-1) }

    // Replay player loop
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        val sortedComments = comments.sortedBy { commentMoment(it) }
        while (isPlaying && playheadPosition < 1f) {
            delay(50L)
            playheadPosition = (playheadPosition + 0.005f).coerceAtMost(1f)
            if (summary != null) {
                val currentMin = playheadPosition * summary.minutes
                val driveDuration = (summary.end - summary.start).coerceAtLeast(1.0)
                val currentEpoch = summary.start + (playheadPosition * driveDuration)

                // Find nearest comment within proximity
                val matchIdx = sortedComments.indexOfFirst {
                    val dt = kotlin.math.abs(commentMoment(it) - currentEpoch)
                    dt <= driveDuration * 0.04
                }
                if (matchIdx != -1 && matchIdx != highlightedCommentIndex) {
                    highlightedCommentIndex = matchIdx
                    val c = sortedComments[matchIdx]
                    voiceCoach?.speak(c.text, c.urgent)
                }
            }
            if (playheadPosition >= 1f) {
                isPlaying = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(bottom = FreshDimens.bottomContentPadding)
    ) {
        FreshHeader()

        Spacer(modifier = Modifier.height(4.dp))

        // Back button
        OutlinedButton(
            onClick = {
                isPlaying = false
                onBack()
            },
            modifier = Modifier.height(FreshDimens.touchMin),
            shape = RoundedCornerShape(FreshDimens.radiusBtn),
            border = androidx.compose.foundation.BorderStroke(1.dp, FreshTheme.colors.line),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = FreshTheme.colors.card,
                contentColor = FreshTheme.colors.ink
            )
        ) {
            Text("← Past drives", fontWeight = FontWeight.W700, fontSize = 16.sp)
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (summary != null) {
            val titleStr = formatDriveDate(summary.start)
            val speedPart = if (summary.maxSpeed != null) "top speed ${summary.maxSpeed.roundToInt()} km/h" else "top speed –"
            val rpmPart = if (summary.maxRpm != null) "top ${summary.maxRpm.roundToInt()} rpm" else "top rpm –"
            val metaStr = "${summary.minutes} min · $speedPart · $rpmPart · ${commentCountText(summary.commentCount)}"

            Text(
                text = titleStr,
                color = FreshTheme.colors.ink,
                style = FreshTypography.title
            )
            Text(
                text = metaStr,
                color = FreshTheme.colors.ink2,
                fontSize = 15.sp
            )

            Spacer(modifier = Modifier.height(FreshDimens.spaceGap))

            // REPLAY STRIP CARD
            FreshCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "REPLAY",
                        color = FreshTheme.colors.ink2,
                        style = FreshTypography.label
                    )
                    Button(
                        onClick = {
                            if (isPlaying) {
                                isPlaying = false
                            } else {
                                if (playheadPosition >= 1f) {
                                    playheadPosition = 0f
                                    highlightedCommentIndex = -1
                                }
                                isPlaying = true
                            }
                        },
                        modifier = Modifier.height(FreshDimens.touchMin),
                        shape = RoundedCornerShape(FreshDimens.radiusBtn),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FreshTheme.colors.brand,
                            contentColor = FreshTheme.colors.brandInk
                        )
                    ) {
                        Text(
                            text = if (isPlaying) "❚❚ Pause" else "▶ Play",
                            fontWeight = FontWeight.W700,
                            fontSize = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Timeline Strip
                val lineColor = FreshTheme.colors.line
                val inkColor = FreshTheme.colors.ink
                val greenColor = FreshTheme.colors.green
                val amberColor = FreshTheme.colors.amber
                val cardColor = FreshTheme.colors.card

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxWidth().height(36.dp)) {
                        val centerY = size.height / 2f
                        val paddingX = 12.dp.toPx()
                        val trackWidth = size.width - 2 * paddingX

                        // Base horizontal timeline line
                        drawLine(
                            color = lineColor,
                            start = Offset(paddingX, centerY),
                            end = Offset(size.width - paddingX, centerY),
                            strokeWidth = 3.dp.toPx()
                        )

                        // Comment markers
                        comments.forEach { comment ->
                            val fraction = markerFraction(commentMoment(comment), summary.start, summary.end)
                            val markerX = paddingX + fraction * trackWidth
                            val isGoodDriving = comment.rule.equals("praise", ignoreCase = true) ||
                                comment.rule.equals("smooth_driving", ignoreCase = true)
                            val dotCol = if (isGoodDriving) greenColor else amberColor

                            drawCircle(
                                color = dotCol,
                                radius = 7.dp.toPx(),
                                center = Offset(markerX, centerY)
                            )
                            drawCircle(
                                color = cardColor,
                                radius = 7.dp.toPx(),
                                center = Offset(markerX, centerY),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                            )
                        }

                        // Playhead line
                        val playheadX = paddingX + (playheadPosition * trackWidth)
                        drawLine(
                            color = inkColor,
                            start = Offset(playheadX, 2.dp.toPx()),
                            end = Offset(playheadX, size.height - 2.dp.toPx()),
                            strokeWidth = 2.5.dp.toPx()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // "now" line under strip
                val currentMin = playheadPosition * summary.minutes
                val activeComment = if (highlightedCommentIndex in comments.indices) {
                    ruleWords(comments[highlightedCommentIndex].rule)
                } else {
                    null
                }
                val nowText = if (activeComment != null) {
                    String.format("%.1f min · %s", currentMin, activeComment)
                } else {
                    String.format("%.1f min", currentMin)
                }

                Text(
                    text = nowText,
                    color = FreshTheme.colors.ink2,
                    fontSize = 15.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Coach comments",
                color = FreshTheme.colors.ink,
                style = FreshTypography.big
            )
            Spacer(modifier = Modifier.height(8.dp))

            val message = driveDetailMessage(
                loading = isLoading,
                failed = isFailed,
                commentCount = comments.size
            )
            if (message != null) {
                FreshCard {
                    Text(
                        text = message,
                        color = if (isFailed) FreshTheme.colors.warn else FreshTheme.colors.ink2,
                        fontSize = 16.sp
                    )
                    if (isFailed) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onRetry,
                            modifier = Modifier.height(FreshDimens.touchMin),
                            shape = RoundedCornerShape(FreshDimens.radiusBtn),
                            border = androidx.compose.foundation.BorderStroke(2.dp, FreshTheme.colors.brand),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = FreshTheme.colors.card,
                                contentColor = FreshTheme.colors.brand
                            )
                        ) {
                            Text("Retry", fontWeight = FontWeight.W700, fontSize = 16.sp)
                        }
                    }
                }
            } else {
                comments.forEachIndexed { index, comment ->
                    val isHighlighted = index == highlightedCommentIndex
                    val cardBg by animateColorAsState(
                        targetValue = if (isHighlighted) FreshTheme.colors.warnBg else FreshTheme.colors.card,
                        animationSpec = tween(200),
                        label = "cardBg"
                    )
                    val cardBorder = if (isHighlighted) FreshTheme.colors.amber else FreshTheme.colors.line
                    val ruleTitle = ruleWords(comment.rule)
                    val timeText = formatCommentTime(commentMoment(comment))
                    val spokenText = if (comment.spoken) "spoken" else "not spoken"
                    val commentText = cleanCoachText(comment.text)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                            .clickable {
                                highlightedCommentIndex = index
                                voiceCoach?.speak(comment.text, comment.urgent)
                            }
                            .padding(14.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "$ruleTitle · $timeText",
                                    color = FreshTheme.colors.ink,
                                    fontWeight = FontWeight.W700,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = spokenText,
                                    color = FreshTheme.colors.ink2,
                                    fontSize = 14.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = commentText,
                                color = FreshTheme.colors.ink,
                                fontSize = 18.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

// Previews per Rule 8

@Preview(name = "DrivesList", showBackground = true)
@Composable
fun DrivesListPreview() {
    FreshTheme {
        DrivesListScreen(
            drives = listOf(
                DriveSummary(
                    logId = "drive-1",
                    start = 1792315183.1,
                    end = 1792317806.9,
                    minutes = 43.7,
                    maxSpeed = 66.0,
                    maxRpm = 5070.0,
                    commentCount = 5
                ),
                DriveSummary(
                    logId = "drive-2",
                    start = 1792297440.0,
                    end = 1792297530.0,
                    minutes = 1.5,
                    maxSpeed = 18.0,
                    maxRpm = 1659.0,
                    commentCount = 1
                ),
                DriveSummary(
                    logId = "drive-3",
                    start = 1792241580.0,
                    end = 1792243668.0,
                    minutes = 34.8,
                    maxSpeed = 65.0,
                    maxRpm = 3187.0,
                    commentCount = 0
                ),
                DriveSummary(
                    logId = "drive-4",
                    start = 1792233960.0,
                    end = 1792234734.0,
                    minutes = 12.9,
                    maxSpeed = 4.0,
                    maxRpm = 1290.0,
                    commentCount = 0
                )
            ),
            isLoading = false,
            errorMessage = null,
            onRetry = {},
            onSelectDrive = {}
        )
    }
}

@Preview(name = "DriveDetail", showBackground = true)
@Composable
fun DriveDetailPreview() {
    FreshTheme {
        DriveDetailScreen(
            summary = DriveSummary(
                logId = "drive-1",
                start = 1792315183.1,
                end = 1792317806.9,
                minutes = 43.7,
                maxSpeed = 66.0,
                maxRpm = 5070.0,
                commentCount = 5
            ),
            comments = listOf(
                DriveComment(
                    id = "c1",
                    t = 1792315243.1,
                    segT = 1792315243.1,
                    rule = "praise",
                    text = "You handled those 10 minutes well.",
                    urgent = false,
                    spoken = true,
                    backfill = false
                ),
                DriveComment(
                    id = "c2",
                    t = 1792315423.1,
                    segT = 1792315423.1,
                    rule = "harsh_brake",
                    text = "Hard brake. Ease off earlier next time.",
                    urgent = false,
                    spoken = false,
                    backfill = false
                ),
                DriveComment(
                    id = "c3",
                    t = 1792315543.1,
                    segT = 1792315543.1,
                    rule = "harsh_accel",
                    text = "Quick start. Press the pedal more gently.",
                    urgent = false,
                    spoken = false,
                    backfill = false
                ),
                DriveComment(
                    id = "c4",
                    t = 1792317703.1,
                    segT = 1792317703.1,
                    rule = "over_rev",
                    text = "High revs (5070 rpm). Shift up sooner.",
                    urgent = false,
                    spoken = false,
                    backfill = false
                )
            ),
            isLoading = false,
            voiceCoach = null,
            onBack = {}
        )
    }
}

@Preview(name = "DriveDetailFailed", showBackground = true)
@Composable
fun DriveDetailFailedPreview() {
    FreshTheme {
        DriveDetailScreen(
            summary = DriveSummary(
                logId = "drive-1",
                start = 1792315183.1,
                end = 1792317806.9,
                minutes = 43.7,
                maxSpeed = 66.0,
                maxRpm = 5070.0,
                commentCount = 5
            ),
            comments = emptyList(),
            isLoading = false,
            isFailed = true,
            onRetry = {},
            voiceCoach = null,
            onBack = {}
        )
    }
}

