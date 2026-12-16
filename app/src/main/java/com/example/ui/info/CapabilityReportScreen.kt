package com.example.ui.info

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.shizuku.ShizukuStatus
import com.example.domain.engine.VerificationStatus
import com.example.ui.components.GfxBackButton
import com.example.ui.components.GfxSurfaceCard
import com.example.ui.theme.GfxBackground
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.gfxString

@Composable
fun CapabilityReportScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CapabilitiesViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    BackHandler(onBack = onBack)

    GfxBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GfxBackButton(onClick = onBack, testTag = "capabilities_back_button")
                    Text(
                        text = gfxString(R.string.nav_capabilities),
                        style = GfxTextStyles.SectionTitle,
                        color = GfxColors.TextPrimary
                    )
                }

                OutlinedButton(
                    onClick = viewModel::refresh,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("capabilities_refresh_button"),
                    shape = RoundedCornerShape(GfxRadii.Button),
                    border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GfxColors.AccentSky)
                ) {
                    Text(text = gfxString(R.string.cap_refresh_btn))
                }
            }

            if (uiState.isScanning) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = GfxColors.AccentSky)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        GfxSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = gfxString(R.string.cap_section_display),
                                style = GfxTextStyles.CardTitle,
                                color = GfxColors.AccentSky
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            CapabilityKeyValueRow(
                                key = gfxString(R.string.cap_refresh_rates),
                                value = uiState.supportedRefreshRatesHz.joinToString(", ") { "${it}Hz" }
                                    .ifBlank { "60Hz" }
                            )
                            CapabilityKeyValueRow(
                                key = gfxString(R.string.cap_active_rate),
                                value = "${uiState.activeRefreshHz}Hz"
                            )
                        }
                    }

                    item {
                        GfxSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = gfxString(R.string.cap_section_gpu),
                                style = GfxTextStyles.CardTitle,
                                color = GfxColors.AccentSky
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            CapabilityKeyValueRow(
                                key = gfxString(R.string.cap_gles_version),
                                value = uiState.glEsVersion
                            )
                            CapabilityKeyValueRow(
                                key = gfxString(R.string.cap_gpu_renderer),
                                value = uiState.gpuRenderer
                            )
                            CapabilityKeyValueRow(
                                key = gfxString(R.string.cap_vulkan_support),
                                value = if (uiState.vulkanSupported) {
                                    "${gfxString(R.string.cap_supported)} (${uiState.vulkanVersionLabel})"
                                } else {
                                    gfxString(R.string.cap_unsupported_label)
                                }
                            )
                        }
                    }

                    item {
                        val shizukuText = when (uiState.shizukuStatus) {
                            ShizukuStatus.READY -> gfxString(R.string.shizuku_ready)
                            ShizukuStatus.NO_PERMISSION -> gfxString(R.string.shizuku_no_permission)
                            ShizukuStatus.NOT_RUNNING -> gfxString(R.string.shizuku_not_running)
                            ShizukuStatus.NOT_INSTALLED -> gfxString(R.string.shizuku_not_installed)
                        }
                        GfxSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = gfxString(R.string.cap_section_engine),
                                style = GfxTextStyles.CardTitle,
                                color = GfxColors.AccentSky
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            CapabilityKeyValueRow(
                                key = gfxString(R.string.cap_shizuku_state),
                                value = shizukuText
                            )
                            CapabilityKeyValueRow(
                                key = gfxString(R.string.cap_cmd_game_support),
                                value = if (uiState.shizukuStatus != ShizukuStatus.READY) {
                                    gfxString(R.string.status_not_verified)
                                } else if (uiState.cmdGameCapabilities.supportsGameCommand) {
                                    gfxString(R.string.cap_supported)
                                } else {
                                    gfxString(R.string.cap_unsupported_label)
                                }
                            )
                            CapabilityKeyValueRow(
                                key = gfxString(R.string.cap_downscale_support),
                                value = if (uiState.shizukuStatus != ShizukuStatus.READY) {
                                    gfxString(R.string.status_not_verified)
                                } else if (uiState.cmdGameCapabilities.supportsDownscale) {
                                    gfxString(R.string.cap_supported)
                                } else {
                                    gfxString(R.string.cap_unsupported_label)
                                }
                            )
                            CapabilityKeyValueRow(
                                key = gfxString(R.string.cap_fps_support),
                                value = if (uiState.shizukuStatus != ShizukuStatus.READY) {
                                    gfxString(R.string.status_not_verified)
                                } else if (uiState.cmdGameCapabilities.supportsFps) {
                                    gfxString(R.string.cap_supported)
                                } else {
                                    gfxString(R.string.cap_unsupported_label)
                                }
                            )
                        }
                    }

                    item {
                        Text(
                            text = gfxString(R.string.cap_section_matrix),
                            style = GfxTextStyles.SectionTitle,
                            color = GfxColors.TextPrimary
                        )
                    }

                    items(uiState.featureMatrix, key = { it.featureKey }) { entry ->
                        val title = when (entry.featureKey) {
                            "light_mode" -> gfxString(R.string.cap_feature_light)
                            "texture" -> gfxString(R.string.cap_feature_texture)
                            "booster" -> gfxString(R.string.cap_feature_booster)
                            "framestats" -> gfxString(R.string.cap_feature_framestats)
                            "playtime" -> gfxString(R.string.cap_feature_playtime)
                            "cpufreq" -> gfxString(R.string.cap_feature_cpufreq)
                            else -> entry.featureKey
                        }
                        val (statusLabel, statusColor) = when (entry.status) {
                            VerificationStatus.APPLIED -> gfxString(R.string.status_verified) to GfxColors.StatusVerified
                            VerificationStatus.UNSUPPORTED -> gfxString(R.string.status_unsupported) to GfxColors.StatusPartial
                            else -> gfxString(R.string.status_not_verified) to GfxColors.TextSecondary
                        }
                        Surface(
                            shape = RoundedCornerShape(GfxRadii.Card),
                            color = GfxColors.SurfacePrimary,
                            border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = GfxTextStyles.CardTitle,
                                        color = GfxColors.TextPrimary
                                    )
                                    Text(
                                        text = entry.detail,
                                        style = GfxTextStyles.Helper,
                                        fontSize = 11.sp,
                                        color = GfxColors.TextDisabled
                                    )
                                }
                                Text(
                                    text = statusLabel,
                                    style = GfxTextStyles.Helper,
                                    color = statusColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        }
    }
}

@Composable
private fun CapabilityKeyValueRow(
    key: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = key,
            style = GfxTextStyles.Helper,
            color = GfxColors.TextSecondary
        )
        Text(
            text = value,
            style = GfxTextStyles.Helper,
            color = GfxColors.TextPrimary,
            fontWeight = FontWeight.SemiBold
        )
    }
}
