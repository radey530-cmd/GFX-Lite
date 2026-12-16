package com.example.ui.editor

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.GfxBackButton
import com.example.ui.theme.GfxBackground
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.gfxString
import kotlinx.coroutines.launch

enum class EditorTab {
    TEXTURE,
    LIGHT_MODE
}

@Composable
fun EditorScreen(
    packageName: String,
    windowSizeClass: WindowSizeClass,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EditorViewModel = hiltViewModel()
) {
    LaunchedEffect(packageName) {
        viewModel.loadGame(packageName)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var activeTab by rememberSaveable { mutableStateOf(EditorTab.TEXTURE) }
    val isTwoPane = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
    val appLanguage = LocalAppLanguage.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val restartPendingMsg = gfxString(R.string.editor_restart_pending_engine)

    BackHandler(onBack = onBack)

    GfxBackground(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(12.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(GfxRadii.OuterContainer),
                color = GfxColors.BgPrimary.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, GfxColors.BorderSubtle)
            ) {
                if (isTwoPane) {
                    // Keep Left Pane physically on left (~35%) and Right Pane on right (~65%)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(0.36f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                EditorTopControls(
                                    activeTab = activeTab,
                                    onTabSelected = { activeTab = it },
                                    onBack = onBack
                                )
                                BeforeAfterView(
                                    activeTab = activeTab,
                                    textureLevel = uiState.settings.textureLevel,
                                    sharpPixels = uiState.settings.sharpPixels,
                                    sharpDistance = uiState.settings.sharpDistance,
                                    resolutionPercent = uiState.settings.resolutionPercent,
                                    modifier = Modifier.weight(1f)
                                )
                                CompositionLocalProvider(
                                    LocalLayoutDirection provides appLanguage.layoutDirection
                                ) {
                                    EditorGameSwitchCard(
                                        gameName = uiState.gameDisplayName.ifBlank { packageName },
                                        iconBitmap = uiState.gameIconBitmap,
                                        activeTab = activeTab,
                                        checked = if (activeTab == EditorTab.TEXTURE) {
                                            uiState.settings.textureEnabled
                                        } else {
                                            uiState.settings.lightModeEnabled
                                        },
                                        onCheckedChange = { enabled ->
                                            viewModel.toggleFeatureEnabled(activeTab, enabled)
                                        }
                                    )
                                }
                            }

                            CompositionLocalProvider(
                                LocalLayoutDirection provides appLanguage.layoutDirection
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(0.64f)
                                        .fillMaxHeight()
                                        .padding(vertical = 2.dp)
                                ) {
                                    EditorRightPane(
                                        activeTab = activeTab,
                                        uiState = uiState,
                                        viewModel = viewModel,
                                        onShowMessage = { msg ->
                                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                        },
                                        restartPendingMsg = restartPendingMsg
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            EditorTopControls(
                                activeTab = activeTab,
                                onTabSelected = { activeTab = it },
                                onBack = onBack
                            )
                        }
                        BeforeAfterView(
                            activeTab = activeTab,
                            textureLevel = uiState.settings.textureLevel,
                            sharpPixels = uiState.settings.sharpPixels,
                            sharpDistance = uiState.settings.sharpDistance,
                            resolutionPercent = uiState.settings.resolutionPercent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(215.dp)
                        )
                        EditorGameSwitchCard(
                            gameName = uiState.gameDisplayName.ifBlank { packageName },
                            iconBitmap = uiState.gameIconBitmap,
                            activeTab = activeTab,
                            checked = if (activeTab == EditorTab.TEXTURE) {
                                uiState.settings.textureEnabled
                            } else {
                                uiState.settings.lightModeEnabled
                            },
                            onCheckedChange = { enabled ->
                                viewModel.toggleFeatureEnabled(activeTab, enabled)
                            }
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            EditorRightPane(
                                activeTab = activeTab,
                                uiState = uiState,
                                viewModel = viewModel,
                                onShowMessage = { msg ->
                                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                restartPendingMsg = restartPendingMsg
                            )
                        }
                    }
                }
            }

            if (uiState.isApplying) {
                Surface(
                    color = GfxColors.BgPrimary.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator(
                            color = GfxColors.AccentSky
                        )
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            )
        }
    }

    val wmConfirmedMsg = gfxString(R.string.wm_applied_confirmed)

    uiState.verificationReport?.let { report ->
        com.example.ui.components.VerificationResultSheet(
            report = report,
            onFixAction = viewModel::handleVerificationFixAction,
            onLaunchAnyway = {},
            onDismiss = viewModel::dismissVerificationSheet
        )
    }

    if (uiState.showWirelessGuide) {
        com.example.ui.components.WirelessDebuggingGuideDialog(
            onOpenShizuku = viewModel::openShizukuApp,
            onDismiss = viewModel::dismissWirelessGuide
        )
    }

    if (uiState.showWmSizeDialog) {
        com.example.ui.components.WmSizeFallbackDialog(
            resolutionPercent = uiState.settings.resolutionPercent,
            onStartWmSizeTest = viewModel::startWmSizeTest,
            onConfirmWmSize = {
                coroutineScope.launch { snackbarHostState.showSnackbar(wmConfirmedMsg) }
            },
            onRevertWmSize = viewModel::revertWmSize,
            onDismiss = viewModel::dismissWmSizeDialog
        )
    }

    if (uiState.showTextureConsentDialog) {
        com.example.ui.components.TextureConsentDialog(
            onAccept = viewModel::acceptTextureConsent,
            onDecline = viewModel::declineTextureConsent
        )
    }
}

@Composable
private fun EditorRightPane(
    activeTab: EditorTab,
    uiState: EditorUiState,
    viewModel: EditorViewModel,
    onShowMessage: (String) -> Unit,
    restartPendingMsg: String
) {
    if (activeTab == EditorTab.TEXTURE) {
        TextureTabContent(
            settings = uiState.settings,
            onPresetSelected = viewModel::selectTexturePreset,
            onLevelSelected = viewModel::setTextureLevel,
            onSharpDistanceChanged = viewModel::setSharpDistance,
            onSharpPixelsChanged = viewModel::setSharpPixels,
            onRestartGameClick = {
                viewModel.restartGameViaShizuku { result ->
                    result.onFailure { err ->
                        onShowMessage(err.message ?: restartPendingMsg)
                    }
                }
            },
            onRestoreOriginal = viewModel::restoreTextureOriginal,
            onSave = viewModel::saveAndApplyTexture
        )
    } else {
        LightModeTabContent(
            settings = uiState.settings,
            recommended = uiState.recommendedResolution,
            supportedFpsOptions = uiState.supportedFpsOptions,
            showRecommendedTooltip = uiState.showRecommendedTooltip,
            onToggleRecommendedTooltip = viewModel::toggleRecommendedTooltip,
            onResolutionStepSelected = viewModel::setResolutionStep,
            onFpsSelected = viewModel::setFpsLimit,
            onAutoProfileSelected = viewModel::selectAutoProfile,
            onResetDefault = viewModel::resetLightToDefault,
            onSave = viewModel::saveAndApplyLightMode
        )
    }
}

@Composable
private fun EditorTopControls(
    activeTab: EditorTab,
    onTabSelected: (EditorTab) -> Unit,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GfxBackButton(
            onClick = onBack,
            testTag = "editor_back_button"
        )

        Surface(
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            shape = RoundedCornerShape(GfxRadii.Segmented),
            color = GfxColors.SurfacePrimary,
            border = BorderStroke(1.dp, GfxColors.BorderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EditorSegmentItem(
                    selected = activeTab == EditorTab.TEXTURE,
                    label = gfxString(R.string.editor_tab_texture),
                    iconRes = R.drawable.ic_pixel_cube,
                    onClick = { onTabSelected(EditorTab.TEXTURE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_tab_texture")
                )
                EditorSegmentItem(
                    selected = activeTab == EditorTab.LIGHT_MODE,
                    label = gfxString(R.string.editor_tab_light),
                    iconRes = R.drawable.ic_bolt,
                    onClick = { onTabSelected(EditorTab.LIGHT_MODE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_tab_light")
                )
            }
        }
    }
}

@Composable
private fun EditorSegmentItem(
    selected: Boolean,
    label: String,
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) GfxColors.AccentSky else Color.Transparent
    val contentColor = if (selected) GfxColors.OnAccentDark else GfxColors.TextSecondary

    Row(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(GfxRadii.SegmentedChip))
            .background(bgColor)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = GfxTextStyles.CardTitle,
            fontSize = 13.sp,
            color = contentColor,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EditorGameSwitchCard(
    gameName: String,
    iconBitmap: Bitmap?,
    activeTab: EditorTab,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val subtitle = if (activeTab == EditorTab.TEXTURE) {
        gfxString(R.string.editor_enable_texture, gameName)
    } else {
        gfxString(R.string.editor_enable_light)
    }
    val bmp = remember(iconBitmap) { iconBitmap?.asImageBitmap() }

    Surface(
        shape = RoundedCornerShape(GfxRadii.Card),
        color = GfxColors.SurfacePrimary,
        border = BorderStroke(1.dp, GfxColors.BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GfxRadii.Card))
            .clickable(role = Role.Switch, onClick = { onCheckedChange(!checked) })
            .testTag("editor_feature_enable_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = gameName,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GfxColors.SurfaceSecondary,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.SportsEsports,
                            contentDescription = gameName,
                            tint = GfxColors.AccentSky,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = gameName,
                    style = GfxTextStyles.CardTitle,
                    color = GfxColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = GfxTextStyles.Helper,
                    color = GfxColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            GfxSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                contentDescription = subtitle,
                modifier = Modifier.testTag("editor_feature_switch")
            )
        }
    }
}
