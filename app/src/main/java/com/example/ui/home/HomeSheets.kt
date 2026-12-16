package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.LauncherAppEntry
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.gfxString
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PerformanceExplainBottomSheet(
    telemetry: DeviceTelemetry,
    isRunningBenchmark: Boolean,
    onRecalibrate: () -> Unit,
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
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = GfxColors.AccentSky,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = gfxString(R.string.home_perf_sheet_title),
                    style = GfxTextStyles.SectionTitle,
                    color = GfxColors.TextPrimary
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = telemetry.performanceIndexPercent?.let { "$it%" } ?: "—",
                    style = GfxTextStyles.HeroGameTitle,
                    color = GfxColors.AccentSky
                )
            }

            Text(
                text = gfxString(R.string.home_perf_sheet_formula),
                style = GfxTextStyles.Helper,
                color = GfxColors.TextSecondary
            )

            Surface(
                shape = RoundedCornerShape(GfxRadii.Card),
                color = GfxColors.SurfaceSecondary,
                border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = gfxString(R.string.home_perf_current),
                            style = GfxTextStyles.Helper,
                            color = GfxColors.TextSecondary
                        )
                        Text(
                            text = telemetry.currentBenchmarkScore?.let {
                                String.format(Locale.US, "%.0f ops/ms", it)
                            } ?: "—",
                            style = GfxTextStyles.StatsValue,
                            color = GfxColors.TextPrimary
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = gfxString(R.string.home_perf_baseline),
                            style = GfxTextStyles.Helper,
                            color = GfxColors.TextSecondary
                        )
                        Text(
                            text = telemetry.baselineBenchmarkScore?.let {
                                String.format(Locale.US, "%.0f ops/ms", it)
                            } ?: "—",
                            style = GfxTextStyles.StatsValue,
                            color = GfxColors.TextPrimary
                        )
                    }
                }
            }

            Button(
                onClick = onRecalibrate,
                enabled = !isRunningBenchmark,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("perf_recalibrate_button"),
                shape = RoundedCornerShape(GfxRadii.Button),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GfxColors.AccentSky,
                    contentColor = GfxColors.OnAccentDark
                )
            ) {
                if (isRunningBenchmark) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = GfxColors.OnAccentDark,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = gfxString(R.string.home_perf_recalibrate),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddInstalledGameBottomSheet(
    apps: List<LauncherAppEntry>,
    isLoading: Boolean,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSelectApp: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val filtered = remember(apps, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) apps
        else apps.filter {
            it.displayName.contains(q, ignoreCase = true) ||
                it.packageName.contains(q, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GfxColors.SurfacePrimary,
        contentColor = GfxColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = gfxString(R.string.home_picker_title),
                style = GfxTextStyles.SectionTitle,
                color = GfxColors.TextPrimary
            )
            Text(
                text = gfxString(R.string.home_picker_note),
                style = GfxTextStyles.Helper,
                color = GfxColors.TextSecondary
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        text = gfxString(R.string.home_picker_search),
                        style = GfxTextStyles.Helper
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = GfxColors.TextSecondary
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(GfxRadii.Card),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = GfxColors.AccentSky,
                    unfocusedBorderColor = GfxColors.BorderSubtle,
                    focusedTextColor = GfxColors.TextPrimary,
                    unfocusedTextColor = GfxColors.TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("game_picker_search_input")
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 360.dp)
            ) {
                when {
                    isLoading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            color = GfxColors.AccentSky
                        )
                    }

                    filtered.isEmpty() -> {
                        Text(
                            text = gfxString(R.string.home_picker_empty),
                            style = GfxTextStyles.Helper,
                            color = GfxColors.TextSecondary,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    else -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filtered, key = { it.packageName }) { app ->
                                LauncherAppRow(
                                    app = app,
                                    onClick = { onSelectApp(app.packageName) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun LauncherAppRow(
    app: LauncherAppEntry,
    onClick: () -> Unit
) {
    val bmp = remember(app.iconBitmap) { app.iconBitmap?.asImageBitmap() }
    Surface(
        shape = RoundedCornerShape(GfxRadii.SegmentedChip),
        color = GfxColors.SurfaceSecondary,
        border = BorderStroke(1.dp, GfxColors.BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GfxRadii.SegmentedChip))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("picker_app_${app.packageName}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = app.displayName,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.displayName,
                    style = GfxTextStyles.CardTitle,
                    color = GfxColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = GfxTextStyles.Helper,
                    color = GfxColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
