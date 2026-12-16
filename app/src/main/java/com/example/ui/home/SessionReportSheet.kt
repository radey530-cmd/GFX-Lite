package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.SessionReport
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.gfxString
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionReportSheet(
    report: SessionReport,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GfxColors.SurfacePrimary,
        contentColor = GfxColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = gfxString(R.string.report_sheet_title),
                    style = GfxTextStyles.SectionTitle,
                    color = GfxColors.TextPrimary
                )
                Text(
                    text = report.gameDisplayName,
                    style = GfxTextStyles.CardTitle,
                    color = GfxColors.AccentSky
                )
            }

            // Summary metrics row: Duration + Resolution range
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReportStatCard(
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = GfxColors.AccentSky,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = gfxString(R.string.report_duration_label),
                    value = formatDurationBrief(report.durationMs),
                    modifier = Modifier.weight(1f)
                )
                ReportStatCard(
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = GfxColors.AccentSky,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = gfxString(R.string.report_resolution_range),
                    value = "${report.baseResolutionPercent}% → ${report.lowestResolutionPercent}%",
                    modifier = Modifier.weight(1f)
                )
            }

            // FrameStats section (real measurement or honest unmeasurable notice)
            Surface(
                shape = RoundedCornerShape(GfxRadii.Card),
                color = GfxColors.SurfaceSecondary,
                border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = gfxString(R.string.report_fps_section),
                        style = GfxTextStyles.CardTitle,
                        color = GfxColors.TextPrimary
                    )

                    val fps = report.fpsMetrics
                    if (fps.isMeasurable && fps.avgFps != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            FpsMetricCell(
                                label = gfxString(R.string.report_fps_avg),
                                value = String.format(Locale.US, "%.1f", fps.avgFps)
                            )
                            FpsMetricCell(
                                label = gfxString(R.string.report_fps_1_low),
                                value = fps.onePercentLowFps?.let {
                                    String.format(Locale.US, "%.1f", it)
                                } ?: "—"
                            )
                            FpsMetricCell(
                                label = gfxString(R.string.report_fps_jank),
                                value = fps.jankyPercent?.let {
                                    String.format(Locale.US, "%.1f%%", it)
                                } ?: "—"
                            )
                        }
                        if (fps.sourceDetail.isNotBlank()) {
                            Text(
                                text = fps.sourceDetail,
                                style = GfxTextStyles.Helper,
                                fontSize = 11.sp,
                                color = GfxColors.TextDisabled
                            )
                        }
                    } else {
                        Text(
                            text = gfxString(R.string.report_fps_unmeasurable),
                            style = GfxTextStyles.CardTitle,
                            color = GfxColors.StatusPartial
                        )
                        Text(
                            text = fps.unmeasurableReason
                                ?: gfxString(R.string.report_unmeasurable_no_frames),
                            style = GfxTextStyles.Helper,
                            color = GfxColors.TextSecondary
                        )
                    }
                }
            }

            // Thermal timeline section
            Text(
                text = gfxString(R.string.report_timeline_title),
                style = GfxTextStyles.CardTitle,
                color = GfxColors.TextPrimary
            )

            if (report.thermalEvents.isEmpty()) {
                Text(
                    text = gfxString(R.string.report_timeline_empty),
                    style = GfxTextStyles.Helper,
                    color = GfxColors.TextSecondary
                )
            } else {
                val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(report.thermalEvents) { ev ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = GfxColors.SurfaceSecondary,
                            border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Thermostat,
                                    contentDescription = null,
                                    tint = GfxColors.AccentSky,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ev.message,
                                        style = GfxTextStyles.Helper,
                                        color = GfxColors.TextPrimary
                                    )
                                    Text(
                                        text = "${timeFmt.format(Date(ev.timestampMs))} • ${ev.thermalLabel} • ${ev.appliedResolutionPercent}%",
                                        style = GfxTextStyles.Helper,
                                        fontSize = 11.sp,
                                        color = GfxColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("session_report_close_button"),
                shape = RoundedCornerShape(GfxRadii.Button),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GfxColors.AccentSky,
                    contentColor = GfxColors.OnAccentDark
                )
            ) {
                Text(
                    text = gfxString(R.string.verifier_action_close),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ReportStatCard(
    icon: @Composable () -> Unit,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(GfxRadii.Card),
        color = GfxColors.SurfaceSecondary,
        border = BorderStroke(1.dp, GfxColors.BorderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                icon()
                Text(
                    text = label,
                    style = GfxTextStyles.Helper,
                    color = GfxColors.TextSecondary
                )
            }
            Text(
                text = value,
                style = GfxTextStyles.StatsValue,
                color = GfxColors.TextPrimary
            )
        }
    }
}

@Composable
private fun FpsMetricCell(
    label: String,
    value: String
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = GfxTextStyles.Helper,
            fontSize = 11.sp,
            color = GfxColors.TextSecondary
        )
        Text(
            text = value,
            style = GfxTextStyles.StatsValue,
            color = GfxColors.AccentSky
        )
    }
}

private fun formatDurationBrief(durationMs: Long): String {
    val totalSec = (durationMs / 1_000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
