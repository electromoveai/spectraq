package com.spectraq.app.ui.fresh

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spectraq.app.network.DiagnosticFinding
import com.spectraq.app.network.DiagnosticPart
import com.spectraq.app.network.DiagnosticSop
import com.spectraq.app.network.DiagnosticStep
import com.spectraq.app.network.VisitReport
import com.spectraq.app.network.VisitReportAllClear
import com.spectraq.app.network.VisitReportSummary
import com.spectraq.app.theme.FreshDimens
import com.spectraq.app.theme.FreshTheme
import com.spectraq.app.theme.FreshTypography

@Composable
fun ReportScreen(
    report: VisitReport?,
    carModel: String,
    reportDateSource: String,
    saveUi: SaveUi,
    onSignWorkOrder: () -> Unit,
    onRetryPending: () -> Unit,
    onGoToStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    var isSheetOpen by remember { mutableStateOf(false) }

    FreshConfirmSheet(
        isOpen = isSheetOpen,
        onDismiss = { isSheetOpen = false },
        onConfirm = {
            isSheetOpen = false
            onSignWorkOrder()
        }
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(bottom = FreshDimens.bottomContentPadding)
    ) {
        FreshHeader()

        Spacer(modifier = Modifier.height(4.dp))

        if (report == null) {
            Text(
                text = "Visit report",
                color = FreshTheme.colors.ink,
                style = FreshTypography.title
            )
            Spacer(modifier = Modifier.height(FreshDimens.spaceGap))
            FreshCard {
                Text(
                    text = "No report yet. Press Start, drive or idle the engine, then Stop and make report.",
                    color = FreshTheme.colors.ink2,
                    fontSize = 16.sp,
                    lineHeight = 23.sp
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedButton(
                    onClick = onGoToStart,
                    modifier = Modifier.height(FreshDimens.touchMin),
                    shape = RoundedCornerShape(FreshDimens.radiusBtn),
                    border = androidx.compose.foundation.BorderStroke(2.dp, FreshTheme.colors.brand),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = FreshTheme.colors.card,
                        contentColor = FreshTheme.colors.brand
                    )
                ) {
                    Text("Go to Start", fontWeight = FontWeight.W700, fontSize = 16.sp)
                }
            }
            return@Column
        }

        // 1. TITLE & SOURCE LINE
        Text(
            text = "Visit report — $carModel",
            color = FreshTheme.colors.ink,
            style = FreshTypography.title
        )
        Text(
            text = reportDateSource,
            color = FreshTheme.colors.ink2,
            fontSize = 14.sp
        )

        Spacer(modifier = Modifier.height(FreshDimens.spaceGap))

        val finding = report.findings.firstOrNull()
        val isAllClear = report.allClear != null || report.result == "all_clear" || finding == null

        // 2. WHAT WE FOUND CARD
        FreshCard {
            Text(
                text = "WHAT WE FOUND",
                color = FreshTheme.colors.ink2,
                style = FreshTypography.label
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (isAllClear) {
                Text(
                    text = "No problems found",
                    color = FreshTheme.colors.ok,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.W700
                )
            } else {
                Text(
                    text = finding.title,
                    color = FreshTheme.colors.ink,
                    style = FreshTypography.big
                )
                val descriptionText = finding.causes.firstOrNull()?.description
                    ?: finding.note
                    ?: ""
                if (descriptionText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = descriptionText,
                        color = FreshTheme.colors.ink,
                        fontSize = 17.sp,
                        lineHeight = 24.sp
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Code ${finding.code} · stored by the engine computer",
                    color = FreshTheme.colors.ink2,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.W600
                )
            }
        }

        // 3. SAFETY BOXES (Hidden when none)
        if (finding != null && finding.safety.isNotEmpty()) {
            finding.safety.forEach { safetyLine ->
                Spacer(modifier = Modifier.height(FreshDimens.spaceGap))
                FreshSafetyBox(message = safetyLine)
            }
        }

        // 4. WHAT TO DO NEXT CARD (Steps)
        val steps = finding?.sop?.steps ?: emptyList()
        if (steps.isNotEmpty()) {
            val stepTickedState = remember(steps) {
                mutableStateListOf<Boolean>().apply {
                    repeat(steps.size) { add(false) }
                }
            }
            val doneCount = stepTickedState.count { it }
            val isDraft = finding?.sop?.status == "draft" || report.draftBanner != null

            Spacer(modifier = Modifier.height(FreshDimens.spaceGap))
            FreshCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "WHAT TO DO NEXT",
                        color = FreshTheme.colors.ink2,
                        style = FreshTypography.label
                    )
                    Text(
                        text = "$doneCount of ${steps.size} done",
                        color = FreshTheme.colors.ink2,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.W600
                    )
                }

                if (isDraft) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FreshDraftBadge()
                }

                Spacer(modifier = Modifier.height(6.dp))

                steps.forEachIndexed { index, step ->
                    val checkText = if (step.how.isNotBlank()) "${step.check} ${step.how}" else step.check
                    FreshStepCheckboxRow(
                        stepNumber = index + 1,
                        text = checkText,
                        isChecked = stepTickedState.getOrElse(index) { false },
                        onToggle = {
                            if (index in stepTickedState.indices) {
                                stepTickedState[index] = !stepTickedState[index]
                            }
                        }
                    )
                }
            }
        }

        // 5. PARTS THAT MAY BE NEEDED (Hidden when none)
        val parts = finding?.parts ?: emptyList()
        if (parts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(FreshDimens.spaceGap))
            FreshCard {
                Text(
                    text = "PARTS THAT MAY BE NEEDED",
                    color = FreshTheme.colors.ink2,
                    style = FreshTypography.label
                )
                Spacer(modifier = Modifier.height(8.dp))
                parts.forEach { part ->
                    Text(
                        text = "• ${part.name}",
                        color = FreshTheme.colors.ink,
                        fontSize = 17.sp,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Prices not known yet.",
                    color = FreshTheme.colors.ink2,
                    fontSize = 14.sp
                )
            }
        }

        // 6. AI EXPLAINS BOX (Hidden when empty)
        val aiSummary = report.summary?.text
        if (!aiSummary.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(FreshDimens.spaceGap))
            FreshAiBox(summaryText = aiSummary)
        }

        // 8. SEND STATE BOX (if signed)
        if (saveUi.boxText != null) {
            Spacer(modifier = Modifier.height(FreshDimens.spaceGap))
            val boxBg = saveUi.boxBgColor?.toColor() ?: FreshTheme.colors.card
            val boxColor = saveUi.boxColor?.toColor() ?: FreshTheme.colors.ink

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(boxBg)
                    .padding(16.dp)
            ) {
                Column {
                    Text(
                        text = saveUi.boxText,
                        color = boxColor,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.W700
                    )
                    if (saveUi.showRetry) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRetryPending,
                            modifier = Modifier.height(FreshDimens.touchMin),
                            shape = RoundedCornerShape(FreshDimens.radiusBtn),
                            border = androidx.compose.foundation.BorderStroke(2.dp, FreshTheme.colors.brand),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = FreshTheme.colors.card,
                                contentColor = FreshTheme.colors.brand
                            )
                        ) {
                            Text("Retry now", fontWeight = FontWeight.W700, fontSize = 16.sp)
                        }
                    }
                }
            }
        }

        // 7. SIGN WORK ORDER BUTTON (Hidden when already signed / cannot sign)
        if (saveUi.canSign) {
            Spacer(modifier = Modifier.height(18.dp))
            FreshHugeButton(
                text = "Sign work order",
                onClick = { isSheetOpen = true }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // FOOTER
        val footer = saveUi.footerText ?: saveUi.text
        Text(
            text = footer,
            color = FreshTheme.colors.ink2,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// Previews per Rule 8

@Preview(name = "ReportPreview", showBackground = true)
@Composable
fun ReportPreview() {
    FreshTheme {
        ReportScreen(
            report = VisitReport(
                result = "fault_found",
                findings = listOf(
                    DiagnosticFinding(
                        code = "P0217",
                        title = "Engine too hot",
                        safety = listOf("Do not open the radiator cap while the engine is hot."),
                        causes = emptyList(),
                        sop = DiagnosticSop(
                            status = "draft",
                            steps = listOf(
                                DiagnosticStep(
                                    check = "Engine cold: check the coolant level in the see-through tank.",
                                    how = ""
                                ),
                                DiagnosticStep(
                                    check = "Idle the engine. Feel the upper and lower radiator hoses.",
                                    how = "The upper one should warm first (thermostat)."
                                ),
                                DiagnosticStep(
                                    check = "When hot, check that the radiator fan runs.",
                                    how = ""
                                ),
                                DiagnosticStep(
                                    check = "Look at the water pump weep hole for leaks.",
                                    how = ""
                                )
                            )
                        ),
                        parts = listOf(
                            DiagnosticPart(name = "Thermostat"),
                            DiagnosticPart(name = "Coolant"),
                            DiagnosticPart(name = "Water pump")
                        ),
                        note = "Coolant reached 112 °C at 1726 rpm while standing still."
                    )
                ),
                summary = VisitReportSummary(
                    text = "The engine got hotter than normal while the car stood still. That often means coolant is not flowing well: low coolant, a thermostat that stays shut, a fan that does not run, or a weak water pump. The steps above check these from easiest to hardest."
                )
            ),
            carModel = "XL6",
            reportDateSource = "Today · made on this phone from today's recording",
            saveUi = SaveUi(
                text = "Saved on this phone · not sent yet",
                color = FreshColorToken.INK2,
                footerText = "Saved on this phone · not sent yet",
                canSign = true
            ),
            onSignWorkOrder = {},
            onRetryPending = {},
            onGoToStart = {}
        )
    }
}

@Preview(name = "ReportNotSent", showBackground = true)
@Composable
fun ReportNotSentPreview() {
    FreshTheme {
        ReportScreen(
            report = VisitReport(
                result = "fault_found",
                findings = listOf(
                    DiagnosticFinding(
                        code = "P0217",
                        title = "Engine too hot",
                        safety = listOf("Do not open the radiator cap while the engine is hot."),
                        causes = emptyList(),
                        sop = null,
                        parts = emptyList(),
                        note = "Coolant reached 112 °C at 1726 rpm while standing still."
                    )
                ),
                summary = VisitReportSummary(text = "The engine got hotter than normal.")
            ),
            carModel = "XL6",
            reportDateSource = "Today · made on this phone from today's recording",
            saveUi = SaveUi(
                text = "Not sent — no internet. It stays on this phone; we retry automatically.",
                color = FreshColorToken.WARN,
                boxText = "Not sent — no internet. It stays on this phone; we retry automatically.",
                boxColor = FreshColorToken.WARN,
                boxBgColor = FreshColorToken.WARN_BG,
                showRetry = true,
                footerText = "Signed · waiting for internet",
                canSign = false
            ),
            onSignWorkOrder = {},
            onRetryPending = {},
            onGoToStart = {}
        )
    }
}
