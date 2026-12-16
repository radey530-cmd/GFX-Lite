package com.example.ui.info

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.shizuku.ShizukuStatus
import com.example.ui.components.GfxBackButton
import com.example.ui.components.WirelessDebuggingGuideDialog
import com.example.ui.theme.GfxBackground
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.gfxString

@Composable
fun PermissionsCenterScreen(
    onBack: () -> Unit,
    onOpenShizukuDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: PermissionsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(onBack = onBack)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.lastGrantMessage) {
        val msg = uiState.lastGrantMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refresh()
    }

    fun launchSettings(action: String, withPackageUri: Boolean = false) {
        val intent = if (withPackageUri) {
            Intent(action, Uri.parse("package:${context.packageName}"))
        } else {
            Intent(action)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    GfxBackground(modifier = modifier) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GfxBackButton(onClick = onBack, testTag = "permissions_back_button")
                    Text(
                        text = gfxString(R.string.nav_permissions),
                        style = GfxTextStyles.SectionTitle,
                        color = GfxColors.TextPrimary
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        PermissionItemCard(
                            title = gfxString(R.string.perm_notif_title),
                            reason = gfxString(R.string.perm_notif_reason),
                            badge = uiState.notifBadge,
                            actionLabel = if (uiState.notifBadge == PermissionStateBadge.DENIED) {
                                gfxString(R.string.perm_action_request)
                            } else {
                                gfxString(R.string.perm_action_open_settings)
                            },
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    uiState.notifBadge == PermissionStateBadge.DENIED
                                ) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(intent) }
                                }
                            },
                            testTag = "perm_card_notifications"
                        )
                    }

                    item {
                        val shizukuBadge = when (uiState.shizukuStatus) {
                            ShizukuStatus.READY -> PermissionStateBadge.GRANTED
                            else -> PermissionStateBadge.DENIED
                        }
                        val shizukuAction = when (uiState.shizukuStatus) {
                            ShizukuStatus.NOT_INSTALLED -> gfxString(R.string.verifier_action_install_shizuku)
                            ShizukuStatus.NOT_RUNNING -> gfxString(R.string.verifier_action_wireless_help)
                            ShizukuStatus.NO_PERMISSION -> gfxString(R.string.verifier_action_grant_shizuku)
                            ShizukuStatus.READY -> gfxString(R.string.verifier_action_open_shizuku)
                        }
                        PermissionItemCard(
                            title = gfxString(R.string.perm_shizuku_title),
                            reason = gfxString(R.string.perm_shizuku_reason),
                            badge = shizukuBadge,
                            actionLabel = shizukuAction,
                            onAction = viewModel::handleShizukuAction,
                            onLongClick = onOpenShizukuDiagnostics,
                            testTag = "perm_card_shizuku"
                        )
                    }

                    item {
                        PermissionItemCard(
                            title = gfxString(R.string.perm_dnd_title),
                            reason = gfxString(R.string.perm_dnd_reason),
                            badge = uiState.dndBadge,
                            actionLabel = gfxString(R.string.perm_action_open_settings),
                            onAction = { launchSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) },
                            testTag = "perm_card_dnd"
                        )
                    }

                    item {
                        PermissionItemCard(
                            title = gfxString(R.string.perm_usage_title),
                            reason = gfxString(R.string.perm_usage_reason),
                            badge = uiState.usageBadge,
                            actionLabel = gfxString(R.string.perm_action_open_settings),
                            onAction = { launchSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS) },
                            testTag = "perm_card_usage"
                        )
                    }

                    item {
                        PermissionItemCard(
                            title = gfxString(R.string.perm_exact_alarm_title),
                            reason = gfxString(R.string.perm_exact_alarm_reason),
                            badge = uiState.exactAlarmBadge,
                            actionLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                gfxString(R.string.perm_action_open_settings)
                            } else null,
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    launchSettings(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, withPackageUri = true)
                                }
                            },
                            testTag = "perm_card_exact_alarm"
                        )
                    }

                    item {
                        PermissionItemCard(
                            title = gfxString(R.string.perm_overlay_title),
                            reason = gfxString(R.string.perm_overlay_reason),
                            badge = uiState.overlayBadge,
                            actionLabel = gfxString(R.string.perm_action_open_settings),
                            onAction = { launchSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, withPackageUri = true) },
                            testTag = "perm_card_overlay"
                        )
                    }

                    item {
                        PermissionItemCard(
                            title = gfxString(R.string.perm_write_settings_title),
                            reason = gfxString(R.string.perm_write_settings_reason),
                            badge = uiState.writeSettingsBadge,
                            actionLabel = gfxString(R.string.perm_action_open_settings),
                            onAction = { launchSettings(Settings.ACTION_MANAGE_WRITE_SETTINGS, withPackageUri = true) },
                            testTag = "perm_card_write_settings"
                        )
                    }

                    item {
                        PermissionItemCard(
                            title = gfxString(R.string.perm_battery_opt_title),
                            reason = gfxString(R.string.perm_battery_opt_reason),
                            badge = uiState.batteryOptBadge,
                            actionLabel = gfxString(R.string.perm_action_open_settings),
                            onAction = { launchSettings(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) },
                            testTag = "perm_card_battery_opt"
                        )
                    }

                    item {
                        PermissionItemCard(
                            title = gfxString(R.string.perm_write_secure_title),
                            reason = gfxString(R.string.perm_write_secure_reason),
                            badge = uiState.writeSecureBadge,
                            actionLabel = if (uiState.writeSecureBadge != PermissionStateBadge.GRANTED) {
                                gfxString(R.string.perm_action_grant_shizuku)
                            } else null,
                            onAction = viewModel::grantWriteSecureViaShizuku,
                            testTag = "perm_card_write_secure"
                        )
                    }

                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
            )
        }
    }

    if (uiState.showWirelessGuide) {
        WirelessDebuggingGuideDialog(
            onOpenShizuku = viewModel::openShizukuApp,
            onDismiss = viewModel::dismissWirelessGuide
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PermissionItemCard(
    title: String,
    reason: String,
    badge: PermissionStateBadge,
    actionLabel: String?,
    onAction: () -> Unit,
    testTag: String,
    onLongClick: (() -> Unit)? = null
) {
    val (badgeText, badgeColor) = when (badge) {
        PermissionStateBadge.GRANTED -> gfxString(R.string.perm_status_granted) to GfxColors.StatusVerified
        PermissionStateBadge.DENIED -> gfxString(R.string.perm_status_denied) to GfxColors.StatusPartial
        PermissionStateBadge.NOT_REQUIRED -> gfxString(R.string.perm_status_not_required) to GfxColors.TextSecondary
    }

    val cardModifier = if (onLongClick != null) {
        Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = {}, onLongClick = onLongClick)
            .testTag(testTag)
    } else {
        Modifier
            .fillMaxWidth()
            .testTag(testTag)
    }

    Surface(
        shape = RoundedCornerShape(GfxRadii.Card),
        color = GfxColors.SurfacePrimary,
        border = BorderStroke(1.dp, GfxColors.BorderSubtle),
        modifier = cardModifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = GfxTextStyles.CardTitle,
                    color = GfxColors.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = badgeText,
                    style = GfxTextStyles.Helper,
                    color = badgeColor,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = reason,
                style = GfxTextStyles.Helper,
                color = GfxColors.TextSecondary
            )

            if (actionLabel != null) {
                OutlinedButton(
                    onClick = onAction,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(GfxRadii.Button),
                    border = BorderStroke(1.dp, GfxColors.AccentSky.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GfxColors.AccentSky)
                ) {
                    Text(text = actionLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
