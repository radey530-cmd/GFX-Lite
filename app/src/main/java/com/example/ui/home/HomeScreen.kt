package com.example.ui.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.example.ui.components.GfxSurfaceCard
import com.example.ui.components.GfxTopBar
import com.example.ui.components.TextureConsentDialog
import com.example.ui.components.VerificationResultSheet
import com.example.ui.components.WirelessDebuggingGuideDialog
import com.example.ui.components.WmSizeFallbackDialog
import com.example.ui.theme.GfxBackground
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.gfxString
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    windowSizeClass: WindowSizeClass,
    onToggleLanguage: () -> Unit,
    onOpenEditor: (String) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenCapabilities: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenShizukuDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val isWideLayout = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact

    // Poll telemetry every 5s ONLY while HomeScreen is resumed & visible
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onScreenVisibleChanged(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.onScreenVisibleChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            viewModel.onScreenVisibleChanged(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val overlayRevokedMsg = gfxString(R.string.overlay_revoked_hint)
    LaunchedEffect(uiState.overlayRevokedNotice) {
        if (uiState.overlayRevokedNotice) {
            snackbarHostState.showSnackbar(overlayRevokedMsg)
            viewModel.consumeOverlayRevokedNotice()
        }
    }

    var askedNotifOnce by remember { mutableStateOf(false) }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun requestNotifPermissionLazilyIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifOnce) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                askedNotifOnce = true
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val launchErrorTemplate = gfxString(R.string.home_launch_error, "%s")
    val wmConfirmedMsg = gfxString(R.string.wm_applied_confirmed)

    GfxBackground(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                GfxTopBar(
                    onToggleLanguage = onToggleLanguage,
                    onOpenPermissions = onOpenPermissions,
                    onOpenCapabilities = onOpenCapabilities,
                    onOpenAbout = onOpenAbout
                )

                // Middle region: Shizuku + Booster strip + Hero Game Cards carousel + banners
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Top)
                ) {
                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShizukuStatusStrip(
                            status = uiState.shizukuStatus,
                            onActionClick = viewModel::onShizukuChipClicked,
                            onRecheckClick = viewModel::recheckShizuku,
                            onLongPressDiagnostics = onOpenShizukuDiagnostics
                        )

                        BoosterQuickChips(
                            dndEnabled = uiState.boosterDndEnabled && uiState.hasDndPolicyAccess,
                            thermalGuardEnabled = uiState.thermalAutoDownscaleEnabled,
                            overlayEnabled = uiState.overlayHudEnabled && uiState.canDrawOverlay,
                            activeSessionRes = if (uiState.boosterSession.isActive) {
                                uiState.boosterSession.currentResolutionPercent
                            } else {
                                null
                            },
                            hasLastReport = uiState.lastSessionReport != null,
                            onToggleDnd = {
                                requestNotifPermissionLazilyIfNeeded()
                                viewModel.toggleBoosterDnd {
                                    val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(intent) }
                                }
                            },
                            onToggleThermal = {
                                requestNotifPermissionLazilyIfNeeded()
                                viewModel.toggleThermalGuard()
                            },
                            onToggleOverlay = {
                                requestNotifPermissionLazilyIfNeeded()
                                viewModel.toggleOverlayHud {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    ).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(intent) }
                                }
                            },
                            onStopBooster = viewModel::stopActiveBooster,
                            onOpenLastReport = viewModel::openLastSessionReport
                        )
                    }

                    when {
                        uiState.isLoading -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = GfxColors.AccentSky)
                            }
                        }

                        uiState.games.isEmpty() -> {
                            EmptyGamesCard(
                                onAddGameClick = viewModel::openAddGameSheet
                            )
                        }

                        else -> {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(uiState.games, key = { it.packageName }) { game ->
                                    HeroGameCard(
                                        game = game,
                                        selected = game.packageName == uiState.selectedGame?.packageName,
                                        onSelect = { viewModel.selectGame(game.packageName) },
                                        onRemoveCustom = if (!game.isPresetTarget) {
                                            { viewModel.removeCustomGame(game.packageName) }
                                        } else {
                                            null
                                        }
                                    )
                                }

                                item(key = "add_game_card") {
                                    AddGameHeroCard(onClick = viewModel::openAddGameSheet)
                                }
                            }
                        }
                    }

                    val selected = uiState.selectedGame
                    if (selected != null && selected.needsReapplyAfterUpdate) {
                        StatusBannerRow(
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.Update,
                                    contentDescription = null,
                                    tint = GfxColors.PremiumGold,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = gfxString(R.string.home_game_updated_banner),
                            actionLabel = gfxString(R.string.home_reapply_action),
                            onAction = { onOpenEditor(selected.packageName) },
                            borderColor = GfxColors.PremiumGold.copy(alpha = 0.5f)
                        )
                    }

                    if (!uiState.hasUsageAccess && uiState.games.isNotEmpty()) {
                        StatusBannerRow(
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = GfxColors.AccentSky,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = gfxString(R.string.home_usage_hint),
                            actionLabel = gfxString(R.string.home_usage_grant),
                            onAction = {
                                val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(intent) }
                            }
                        )
                    }
                }

                // Bottom unified stats bar + Editor/Play buttons
                HomeBottomBar(
                    telemetry = uiState.telemetry,
                    selectedGame = uiState.selectedGame,
                    isWideLayout = isWideLayout,
                    onPerformanceClick = viewModel::openPerformanceSheet,
                    onOpenEditor = {
                        uiState.selectedGame?.let { onOpenEditor(it.packageName) }
                    },
                    onLaunchGame = {
                        requestNotifPermissionLazilyIfNeeded()
                        viewModel.triggerLaunchFlow { result ->
                            result.onFailure { err ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        String.format(launchErrorTemplate, err.message ?: "Unknown")
                                    )
                                }
                            }
                        }
                    }
                )
            }

            if (uiState.isPreparingLaunch) {
                Surface(
                    color = GfxColors.BgPrimary.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = GfxColors.AccentSky)
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 86.dp)
            )
        }
    }

    if (uiState.showPerformanceSheet) {
        PerformanceExplainBottomSheet(
            telemetry = uiState.telemetry,
            isRunningBenchmark = uiState.isRunningBenchmark,
            onRecalibrate = { viewModel.runPerformanceBenchmark(recalibrate = true) },
            onDismiss = viewModel::dismissPerformanceSheet
        )
    }

    if (uiState.showAddGameSheet) {
        AddInstalledGameBottomSheet(
            apps = uiState.launcherApps,
            isLoading = uiState.isLoadingLauncherApps,
            searchQuery = uiState.appSearchQuery,
            onSearchChange = viewModel::updateAppSearchQuery,
            onSelectApp = viewModel::addCustomGame,
            onDismiss = viewModel::dismissAddGameSheet
        )
    }

    uiState.verificationReport?.let { report ->
        VerificationResultSheet(
            report = report,
            onFixAction = viewModel::handleVerificationFixAction,
            onLaunchAnyway = {
                viewModel.launchSelectedGameAnyway { result ->
                    result.onFailure { err ->
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                String.format(launchErrorTemplate, err.message ?: "Unknown")
                            )
                        }
                    }
                }
            },
            onDismiss = viewModel::dismissVerificationSheet
        )
    }

    if (uiState.showWirelessGuide) {
        WirelessDebuggingGuideDialog(
            onOpenShizuku = viewModel::openShizukuApp,
            onDismiss = viewModel::dismissWirelessGuide
        )
    }

    if (uiState.showWmSizeDialog) {
        WmSizeFallbackDialog(
            resolutionPercent = uiState.selectedGame?.settings?.resolutionPercent ?: 70,
            onStartWmSizeTest = viewModel::startWmSizeTest,
            onConfirmWmSize = {
                coroutineScope.launch { snackbarHostState.showSnackbar(wmConfirmedMsg) }
            },
            onRevertWmSize = viewModel::revertWmSize,
            onDismiss = viewModel::dismissWmSizeDialog
        )
    }

    if (uiState.showTextureConsentDialog) {
        TextureConsentDialog(
            onAccept = {
                viewModel.acceptTextureConsent { result ->
                    result.onFailure { err ->
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                String.format(launchErrorTemplate, err.message ?: "Unknown")
                            )
                        }
                    }
                }
            },
            onDecline = viewModel::declineTextureConsent
        )
    }

    val lastReport = uiState.lastSessionReport
    if (uiState.showSessionReportSheet && lastReport != null) {
        SessionReportSheet(
            report = lastReport,
            onDismiss = viewModel::dismissSessionReport
        )
    }
}

@Composable
private fun BoosterQuickChips(
    dndEnabled: Boolean,
    thermalGuardEnabled: Boolean,
    overlayEnabled: Boolean,
    activeSessionRes: Int?,
    hasLastReport: Boolean,
    onToggleDnd: () -> Unit,
    onToggleThermal: () -> Unit,
    onToggleOverlay: () -> Unit,
    onStopBooster: () -> Unit,
    onOpenLastReport: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (activeSessionRes != null) {
            BoosterPillChip(
                label = gfxString(R.string.booster_active_pill, activeSessionRes),
                active = true,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = GfxColors.OnAccentDark,
                        modifier = Modifier.size(15.dp)
                    )
                },
                onClick = onStopBooster,
                testTag = "booster_active_chip",
                trailingStop = true
            )
        }

        BoosterPillChip(
            label = gfxString(R.string.booster_chip_dnd),
            active = dndEnabled,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DoNotDisturbOn,
                    contentDescription = null,
                    tint = if (dndEnabled) GfxColors.OnAccentDark else GfxColors.TextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            },
            onClick = onToggleDnd,
            testTag = "booster_dnd_chip"
        )

        BoosterPillChip(
            label = gfxString(R.string.booster_chip_thermal),
            active = thermalGuardEnabled,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Thermostat,
                    contentDescription = null,
                    tint = if (thermalGuardEnabled) GfxColors.OnAccentDark else GfxColors.TextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            },
            onClick = onToggleThermal,
            testTag = "booster_thermal_chip"
        )

        BoosterPillChip(
            label = gfxString(R.string.booster_chip_overlay),
            active = overlayEnabled,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = null,
                    tint = if (overlayEnabled) GfxColors.OnAccentDark else GfxColors.TextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            },
            onClick = onToggleOverlay,
            testTag = "booster_overlay_chip"
        )

        if (hasLastReport) {
            BoosterPillChip(
                label = gfxString(R.string.booster_last_report_button),
                active = false,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Assessment,
                        contentDescription = null,
                        tint = GfxColors.AccentSky,
                        modifier = Modifier.size(15.dp)
                    )
                },
                onClick = onOpenLastReport,
                testTag = "booster_report_chip"
            )
        }
    }
}

@Composable
private fun BoosterPillChip(
    label: String,
    active: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    testTag: String,
    trailingStop: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(GfxRadii.Pill),
        color = if (active) GfxColors.AccentSky else GfxColors.SurfacePrimary.copy(alpha = 0.86f),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) GfxColors.AccentSky else GfxColors.BorderSubtle
        ),
        modifier = Modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            icon()
            Text(
                text = label,
                style = GfxTextStyles.Helper,
                color = if (active) GfxColors.OnAccentDark else GfxColors.TextPrimary,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
            )
            if (trailingStop) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = gfxString(R.string.booster_stop_button),
                    tint = GfxColors.OnAccentDark,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShizukuStatusStrip(
    status: ShizukuStatus,
    onActionClick: () -> Unit,
    onRecheckClick: () -> Unit,
    onLongPressDiagnostics: () -> Unit
) {
    val (label, dotColor, actionLabel) = when (status) {
        ShizukuStatus.READY -> Triple(
            gfxString(R.string.shizuku_ready),
            GfxColors.StatusVerified,
            null
        )
        ShizukuStatus.NO_PERMISSION -> Triple(
            gfxString(R.string.shizuku_no_permission),
            GfxColors.StatusPartial,
            gfxString(R.string.verifier_action_grant_shizuku)
        )
        ShizukuStatus.NOT_RUNNING -> Triple(
            gfxString(R.string.shizuku_not_running),
            GfxColors.StatusPartial,
            gfxString(R.string.verifier_action_open_shizuku)
        )
        ShizukuStatus.NOT_INSTALLED -> Triple(
            gfxString(R.string.shizuku_not_installed),
            GfxColors.StatusFailed,
            gfxString(R.string.verifier_action_install_shizuku)
        )
    }

    Surface(
        shape = RoundedCornerShape(GfxRadii.Pill),
        color = GfxColors.SurfacePrimary.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, GfxColors.BorderSubtle),
        modifier = Modifier
            .combinedClickable(
                onClick = onActionClick,
                onLongClick = onLongPressDiagnostics
            )
            .testTag("home_shizuku_status_strip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = dotColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = GfxTextStyles.Helper,
                color = GfxColors.TextPrimary
            )
            if (actionLabel != null) {
                TextButton(
                    onClick = onActionClick,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = actionLabel,
                        color = GfxColors.AccentSky,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            TextButton(
                onClick = onRecheckClick,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("home_shizuku_recheck_button")
            ) {
                Text(
                    text = gfxString(R.string.verifier_action_recheck),
                    color = GfxColors.TextSecondary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun EmptyGamesCard(
    onAddGameClick: () -> Unit
) {
    GfxSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 460.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.SportsEsports,
                contentDescription = null,
                tint = GfxColors.AccentSky,
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = gfxString(R.string.home_no_games_title),
                    style = GfxTextStyles.CardTitle,
                    color = GfxColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = gfxString(R.string.home_no_games_subtitle),
                    style = GfxTextStyles.Helper,
                    color = GfxColors.TextSecondary
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Button(
            onClick = onAddGameClick,
            modifier = Modifier
                .height(48.dp)
                .testTag("home_empty_add_game_button"),
            shape = RoundedCornerShape(GfxRadii.Button),
            colors = ButtonDefaults.buttonColors(
                containerColor = GfxColors.AccentSky,
                contentColor = GfxColors.OnAccentDark
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = gfxString(R.string.home_empty_cta),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun StatusBannerRow(
    icon: @Composable () -> Unit,
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
    borderColor: Color = GfxColors.BorderSubtle
) {
    Surface(
        shape = RoundedCornerShape(GfxRadii.Card),
        color = GfxColors.SurfacePrimary.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            icon()
            Text(
                text = text,
                style = GfxTextStyles.Helper,
                color = GfxColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onAction,
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = GfxColors.AccentSky,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
