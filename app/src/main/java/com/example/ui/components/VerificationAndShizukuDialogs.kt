package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.engine.VerificationFixAction
import com.example.domain.engine.VerificationItem
import com.example.domain.engine.VerificationReport
import com.example.domain.engine.VerificationStatus
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.gfxString
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerificationResultSheet(
    report: VerificationReport,
    onFixAction: (VerificationFixAction) -> Unit,
    onLaunchAnyway: () -> Unit,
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
            Text(
                text = gfxString(R.string.verifier_sheet_title),
                style = GfxTextStyles.SectionTitle,
                color = GfxColors.TextPrimary
            )

            report.items.forEach { item ->
                VerificationItemCard(
                    item = item,
                    onFixAction = onFixAction
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("verifier_close_button"),
                    shape = RoundedCornerShape(GfxRadii.Button),
                    border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GfxColors.TextPrimary)
                ) {
                    Text(text = gfxString(R.string.verifier_action_close))
                }

                if (report.isLaunchFlow) {
                    Button(
                        onClick = onLaunchAnyway,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("verifier_launch_anyway_button"),
                        shape = RoundedCornerShape(GfxRadii.Button),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GfxColors.AccentSky,
                            contentColor = GfxColors.OnAccentDark
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = gfxString(R.string.verifier_action_launch_anyway),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun VerificationItemCard(
    item: VerificationItem,
    onFixAction: (VerificationFixAction) -> Unit
) {
    val (statusText, statusColor, icon) = when (item.status) {
        VerificationStatus.APPLIED -> Triple(
            gfxString(R.string.status_applied),
            GfxColors.StatusVerified,
            Icons.Rounded.CheckCircle
        )
        VerificationStatus.PARTIAL -> Triple(
            gfxString(R.string.status_partial),
            GfxColors.StatusPartial,
            Icons.Rounded.Warning
        )
        VerificationStatus.FAILED -> Triple(
            gfxString(R.string.status_failed),
            GfxColors.StatusFailed,
            Icons.Rounded.Error
        )
        VerificationStatus.UNSUPPORTED -> Triple(
            gfxString(R.string.status_unsupported),
            GfxColors.StatusPartial,
            Icons.Rounded.Warning
        )
        VerificationStatus.NOT_VERIFIED -> Triple(
            gfxString(R.string.status_not_verified),
            GfxColors.TextSecondary,
            Icons.Rounded.HelpOutline
        )
    }

    val featureTitle = when (item.featureKey) {
        "light_mode" -> gfxString(R.string.verifier_feature_light)
        "texture" -> gfxString(R.string.verifier_feature_texture)
        "shizuku" -> gfxString(R.string.verifier_feature_shizuku)
        else -> item.featureKey
    }

    Surface(
        shape = RoundedCornerShape(GfxRadii.Card),
        color = GfxColors.SurfaceSecondary,
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = featureTitle,
                    style = GfxTextStyles.CardTitle,
                    color = GfxColors.TextPrimary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = statusText,
                        tint = statusColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = statusText,
                        style = GfxTextStyles.Helper,
                        color = statusColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = item.reason,
                style = GfxTextStyles.Helper,
                color = GfxColors.TextSecondary
            )

            if (!item.detail.isNullOrBlank()) {
                Text(
                    text = item.detail,
                    style = GfxTextStyles.Helper,
                    fontSize = 11.sp,
                    color = GfxColors.TextDisabled
                )
            }

            val primaryActionLabel = when (item.fixAction) {
                VerificationFixAction.INSTALL_OR_OPEN_SHIZUKU -> gfxString(R.string.verifier_action_install_shizuku)
                VerificationFixAction.OPEN_SHIZUKU_APP -> gfxString(R.string.verifier_action_open_shizuku)
                VerificationFixAction.REQUEST_SHIZUKU_PERMISSION -> gfxString(R.string.verifier_action_grant_shizuku)
                VerificationFixAction.WIRELESS_DEBUGGING_HELP -> gfxString(R.string.verifier_action_wireless_help)
                VerificationFixAction.RECHECK_SHIZUKU -> gfxString(R.string.verifier_action_recheck)
                VerificationFixAction.OFFER_WM_SIZE_FALLBACK -> gfxString(R.string.verifier_action_wm_fallback)
                VerificationFixAction.OPEN_TEXTURE_CONSENT -> gfxString(R.string.verifier_action_texture_consent)
                VerificationFixAction.NONE_RETRY -> gfxString(R.string.verifier_action_retry)
                VerificationFixAction.NONE -> null
            }

            val secondaryAction: Pair<String, VerificationFixAction>? = when (item.fixAction) {
                VerificationFixAction.OPEN_SHIZUKU_APP ->
                    gfxString(R.string.verifier_action_recheck) to VerificationFixAction.RECHECK_SHIZUKU
                VerificationFixAction.RECHECK_SHIZUKU ->
                    gfxString(R.string.verifier_action_open_shizuku) to VerificationFixAction.OPEN_SHIZUKU_APP
                else -> null
            }

            if (primaryActionLabel != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { onFixAction(item.fixAction) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("verifier_fix_${item.fixAction.name.lowercase()}")
                    ) {
                        Text(
                            text = primaryActionLabel,
                            color = GfxColors.AccentSky,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (secondaryAction != null) {
                        TextButton(
                            onClick = { onFixAction(secondaryAction.second) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("verifier_fix_${secondaryAction.second.name.lowercase()}")
                        ) {
                            Text(
                                text = secondaryAction.first,
                                color = GfxColors.TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WirelessDebuggingGuideDialog(
    onOpenShizuku: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GfxColors.SurfacePrimary,
        titleContentColor = GfxColors.TextPrimary,
        textContentColor = GfxColors.TextSecondary,
        title = {
            Text(
                text = gfxString(R.string.shizuku_wireless_title),
                style = GfxTextStyles.SectionTitle
            )
        },
        text = {
            Text(
                text = gfxString(R.string.shizuku_wireless_steps),
                style = GfxTextStyles.Helper
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onOpenShizuku()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = GfxColors.AccentSky,
                    contentColor = GfxColors.OnAccentDark
                )
            ) {
                Text(
                    text = gfxString(R.string.verifier_action_open_shizuku),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = gfxString(R.string.verifier_action_close), color = GfxColors.TextSecondary)
            }
        }
    )
}

@Composable
fun WmSizeFallbackDialog(
    resolutionPercent: Int,
    onStartWmSizeTest: suspend () -> Boolean,
    onConfirmWmSize: () -> Unit,
    onRevertWmSize: suspend () -> Unit,
    onDismiss: () -> Unit
) {
    var testRunning by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(15) }

    LaunchedEffect(testRunning) {
        if (!testRunning) return@LaunchedEffect
        secondsLeft = 15
        while (secondsLeft > 0) {
            delay(1_000L)
            secondsLeft -= 1
        }
        onRevertWmSize()
        testRunning = false
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = {
            if (!testRunning) onDismiss()
        },
        containerColor = GfxColors.SurfacePrimary,
        titleContentColor = GfxColors.PremiumGold,
        textContentColor = GfxColors.TextSecondary,
        title = {
            Text(
                text = gfxString(R.string.wm_warning_title),
                style = GfxTextStyles.SectionTitle,
                color = GfxColors.PremiumGold
            )
        },
        text = {
            Text(
                text = "${gfxString(R.string.wm_warning_body)} ($resolutionPercent%)",
                style = GfxTextStyles.Helper
            )
        },
        confirmButton = {
            if (!testRunning) {
                var triggerStart by remember { mutableStateOf(false) }
                LaunchedEffect(triggerStart) {
                    if (triggerStart) {
                        val ok = onStartWmSizeTest()
                        if (ok) testRunning = true else triggerStart = false
                    }
                }
                Button(
                    onClick = { triggerStart = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GfxColors.PremiumGold,
                        contentColor = GfxColors.OnAccentDark
                    )
                ) {
                    Text(
                        text = gfxString(R.string.wm_start_test),
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = {
                        testRunning = false
                        onConfirmWmSize()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GfxColors.AccentSky,
                        contentColor = GfxColors.OnAccentDark
                    )
                ) {
                    Text(
                        text = gfxString(R.string.wm_confirm_countdown, secondsLeft),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        dismissButton = {
            var triggerRevert by remember { mutableStateOf(false) }
            LaunchedEffect(triggerRevert) {
                if (triggerRevert) {
                    onRevertWmSize()
                    testRunning = false
                    onDismiss()
                }
            }
            TextButton(
                onClick = {
                    if (testRunning) {
                        triggerRevert = true
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text(
                    text = if (testRunning) gfxString(R.string.wm_revert_now) else gfxString(R.string.verifier_action_close),
                    color = Color.White
                )
            }
        }
    )
}

@Composable
fun TextureConsentDialog(
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDecline,
        containerColor = GfxColors.SurfacePrimary,
        titleContentColor = GfxColors.PremiumGold,
        textContentColor = GfxColors.TextSecondary,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = GfxColors.PremiumGold,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = gfxString(R.string.consent_texture_title),
                style = GfxTextStyles.SectionTitle,
                color = GfxColors.PremiumGold
            )
        },
        text = {
            Text(
                text = gfxString(R.string.consent_texture_warning),
                style = GfxTextStyles.Helper,
                color = GfxColors.TextPrimary
            )
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("texture_consent_accept"),
                shape = RoundedCornerShape(GfxRadii.Button),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GfxColors.AccentSky,
                    contentColor = GfxColors.OnAccentDark
                )
            ) {
                Text(
                    text = gfxString(R.string.consent_texture_accept),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDecline,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("texture_consent_decline")
            ) {
                Text(
                    text = gfxString(R.string.consent_texture_decline),
                    color = GfxColors.TextSecondary
                )
            }
        }
    )
}
