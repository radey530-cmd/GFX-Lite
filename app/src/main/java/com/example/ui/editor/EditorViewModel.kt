package com.example.ui.editor

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.view.Display
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.game.GameDetector
import com.example.data.preferences.GfxPreferencesRepository
import com.example.data.shizuku.ShizukuManager
import com.example.data.shizuku.ShizukuStatus
import com.example.domain.engine.LightModeApplier
import com.example.domain.engine.SettingsVerifier
import com.example.domain.engine.VerificationFixAction
import com.example.domain.engine.VerificationReport
import com.example.domain.engine.VerificationStatus
import com.example.domain.logic.EditorCalculator
import com.example.domain.logic.RecommendedResolution
import com.example.domain.model.AutoProfile
import com.example.domain.model.GameSettings
import com.example.domain.model.TexturePreset
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class PendingTextureConsentAction {
    ENABLE_SWITCH,
    SAVE_AND_APPLY
}

data class EditorUiState(
    val packageName: String = "",
    val gameDisplayName: String = "",
    val gameIconBitmap: Bitmap? = null,
    val isPresetTarget: Boolean = true,
    val settings: GameSettings = GameSettings(packageName = ""),
    val textureConsentAccepted: Boolean = false,
    val showTextureConsentDialog: Boolean = false,
    val pendingConsentAction: PendingTextureConsentAction? = null,
    val lastVerificationTab: EditorTab = EditorTab.LIGHT_MODE,
    val recommendedResolution: RecommendedResolution = RecommendedResolution(
        percent = 70,
        thermalLabel = "UNKNOWN",
        ramGb = 0,
        maxRefreshHz = 60
    ),
    val supportedFpsOptions: List<Int?> = listOf(null, 90, 60, 30),
    val showRecommendedTooltip: Boolean = false,
    val isApplying: Boolean = false,
    val verificationReport: VerificationReport? = null,
    val showWirelessGuide: Boolean = false,
    val showWmSizeDialog: Boolean = false,
    val isLoaded: Boolean = false
)

@HiltViewModel
class EditorViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameDetector: GameDetector,
    private val prefsRepo: GfxPreferencesRepository,
    private val shizukuManager: ShizukuManager,
    private val lightModeApplier: LightModeApplier,
    private val settingsVerifier: SettingsVerifier
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    fun loadGame(packageName: String) {
        if (_uiState.value.isLoaded && _uiState.value.packageName == packageName) return
        viewModelScope.launch {
            val stored = prefsRepo.stateFlow.first()
            val games = gameDetector.loadTrackedGames(
                customPackages = stored.customPackages,
                settingsMap = stored.gameSettings,
                playTimeMap = stored.playTimeMs
            )
            val matched = games.firstOrNull { it.packageName == packageName }
            val existingSettings = stored.gameSettings[packageName]
                ?: matched?.settings
                ?: GameSettings(packageName = packageName)

            val (recRes, refreshRates) = readDeviceCapabilities()
            val cmdCaps = if (shizukuManager.refreshStatus() == ShizukuStatus.READY) {
                lightModeApplier.detectCapabilities(packageName)
            } else {
                null
            }
            val cmdSupportedFps: Set<Int>? = if (cmdCaps != null && !cmdCaps.supportsFps) {
                emptySet<Int>()
            } else {
                null
            }
            val fpsOptions = EditorCalculator.buildSupportedFpsOptions(
                displayRefreshRates = refreshRates,
                cmdGameSupportedFps = cmdSupportedFps
            )

            _uiState.update {
                it.copy(
                    packageName = packageName,
                    gameDisplayName = matched?.displayName ?: packageName,
                    gameIconBitmap = matched?.iconBitmap,
                    isPresetTarget = matched?.isPresetTarget ?: false,
                    settings = existingSettings,
                    textureConsentAccepted = stored.textureConsentAccepted,
                    recommendedResolution = recRes,
                    supportedFpsOptions = fpsOptions,
                    isLoaded = true
                )
            }
        }
    }

    private fun readDeviceCapabilities(): Pair<RecommendedResolution, List<Float>> {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermalStatus = runCatching {
            powerManager?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
        }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { activityManager?.getMemoryInfo(memInfo) }

        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val defaultDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val refreshRates = runCatching {
            defaultDisplay?.supportedModes?.map { it.refreshRate }.orEmpty()
        }.getOrDefault(emptyList())
        val maxHz = refreshRates.maxOrNull() ?: defaultDisplay?.refreshRate ?: 60f

        val recommended = EditorCalculator.computeRecommendedResolution(
            thermalStatus = thermalStatus,
            totalRamBytes = memInfo.totalMem,
            maxRefreshHz = maxHz
        )
        return recommended to refreshRates
    }

    fun toggleFeatureEnabled(tab: EditorTab, enabled: Boolean) {
        if (tab == EditorTab.TEXTURE && enabled && !_uiState.value.textureConsentAccepted) {
            _uiState.update {
                it.copy(
                    showTextureConsentDialog = true,
                    pendingConsentAction = PendingTextureConsentAction.ENABLE_SWITCH
                )
            }
            return
        }
        _uiState.update { state ->
            val updated = if (tab == EditorTab.TEXTURE) {
                state.settings.copy(textureEnabled = enabled)
            } else {
                state.settings.copy(lightModeEnabled = enabled)
            }
            state.copy(settings = updated)
        }
    }

    fun acceptTextureConsent() {
        val pendingAction = _uiState.value.pendingConsentAction
        viewModelScope.launch {
            prefsRepo.setTextureConsentAccepted(true)
        }
        _uiState.update { state ->
            state.copy(
                textureConsentAccepted = true,
                showTextureConsentDialog = false,
                pendingConsentAction = null,
                settings = state.settings.copy(textureEnabled = true)
            )
        }
        if (pendingAction == PendingTextureConsentAction.SAVE_AND_APPLY) {
            saveAndApplyTexture()
        }
    }

    fun declineTextureConsent() {
        _uiState.update { state ->
            state.copy(
                showTextureConsentDialog = false,
                pendingConsentAction = null,
                settings = state.settings.copy(textureEnabled = false)
            )
        }
    }

    fun selectTexturePreset(preset: TexturePreset) {
        _uiState.update { state ->
            state.copy(
                settings = EditorCalculator.applyTexturePreset(preset, state.settings)
            )
        }
    }

    fun setTextureLevel(level: Int) {
        _uiState.update { state ->
            state.copy(
                settings = state.settings.copy(
                    textureLevel = level.coerceIn(0, 4),
                    autoProfile = AutoProfile.CUSTOM.name
                )
            )
        }
    }

    fun setSharpDistance(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                settings = state.settings.copy(
                    sharpDistance = enabled,
                    autoProfile = AutoProfile.CUSTOM.name
                )
            )
        }
    }

    fun setSharpPixels(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                settings = state.settings.copy(
                    sharpPixels = enabled,
                    autoProfile = AutoProfile.CUSTOM.name
                )
            )
        }
    }

    fun setResolutionStep(stepIndex: Int) {
        val percent = EditorCalculator.stepIndexToResolution(stepIndex)
        _uiState.update { state ->
            state.copy(
                settings = state.settings.copy(
                    resolutionPercent = percent,
                    autoProfile = AutoProfile.CUSTOM.name
                )
            )
        }
    }

    fun setFpsLimit(fps: Int?) {
        _uiState.update { state ->
            state.copy(
                settings = state.settings.copy(
                    fpsLimit = fps,
                    autoProfile = AutoProfile.CUSTOM.name
                )
            )
        }
    }

    fun selectAutoProfile(profile: AutoProfile) {
        _uiState.update { state ->
            val updated = EditorCalculator.applyAutoProfile(
                profile = profile,
                recommendedResolution = state.recommendedResolution.percent,
                current = state.settings
            )
            state.copy(settings = updated)
        }
        viewModelScope.launch {
            prefsRepo.saveGameSettings(_uiState.value.settings)
        }
    }

    fun toggleRecommendedTooltip() {
        _uiState.update { it.copy(showRecommendedTooltip = !it.showRecommendedTooltip) }
    }

    fun saveAndApplyTexture() {
        val current = _uiState.value.settings
        if (current.packageName.isBlank()) return
        if (current.textureEnabled && current.textureLevel > 0 && !_uiState.value.textureConsentAccepted) {
            _uiState.update {
                it.copy(
                    showTextureConsentDialog = true,
                    pendingConsentAction = PendingTextureConsentAction.SAVE_AND_APPLY
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isApplying = true, lastVerificationTab = EditorTab.TEXTURE) }
            val report = settingsVerifier.applyAndVerifyTexture(
                packageName = current.packageName,
                settings = current,
                isLaunchFlow = false
            )
            _uiState.update { it.copy(isApplying = false, verificationReport = report) }
        }
    }

    fun saveAndApplyLightMode() {
        val current = _uiState.value.settings
        if (current.packageName.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isApplying = true, lastVerificationTab = EditorTab.LIGHT_MODE) }
            val report = settingsVerifier.applyAndVerifyLightMode(
                packageName = current.packageName,
                settings = current,
                isLaunchFlow = false
            )
            _uiState.update { it.copy(isApplying = false, verificationReport = report) }
        }
    }

    fun restoreTextureOriginal() {
        val current = _uiState.value.settings
        if (current.packageName.isBlank()) return
        val resetSettings = current.copy(
            textureEnabled = false,
            textureLevel = 0,
            sharpPixels = false,
            sharpDistance = false,
            autoProfile = AutoProfile.CUSTOM.name
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isApplying = true, lastVerificationTab = EditorTab.TEXTURE) }
            val report = settingsVerifier.restoreTextureAndVerify(
                packageName = current.packageName,
                resetSettings = resetSettings
            )
            val status = report.items.firstOrNull()?.status
            val resetUi = status == VerificationStatus.APPLIED || status == VerificationStatus.NOT_VERIFIED
            _uiState.update { state ->
                state.copy(
                    isApplying = false,
                    settings = if (resetUi) resetSettings else state.settings,
                    verificationReport = report
                )
            }
        }
    }

    fun resetLightToDefault() {
        val updated = _uiState.value.settings.copy(
            lightModeEnabled = false,
            resolutionPercent = _uiState.value.recommendedResolution.percent,
            fpsLimit = null,
            autoProfile = AutoProfile.BALANCED.name
        )
        _uiState.update {
            it.copy(
                settings = updated,
                isApplying = true,
                lastVerificationTab = EditorTab.LIGHT_MODE
            )
        }
        viewModelScope.launch {
            val report = settingsVerifier.applyAndVerifyLightMode(
                packageName = updated.packageName,
                settings = updated,
                isLaunchFlow = false
            )
            _uiState.update { it.copy(isApplying = false, verificationReport = report) }
        }
    }

    fun restartGameViaShizuku(onResult: (Result<Unit>) -> Unit) {
        val pkg = _uiState.value.packageName
        if (pkg.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isApplying = true) }
            val ready = shizukuManager.awaitReady()
            if (ready !is com.example.data.shizuku.ShizukuReadyResult.Connected) {
                _uiState.update { it.copy(isApplying = false) }
                when (ready) {
                    com.example.data.shizuku.ShizukuReadyResult.NotInstalled,
                    com.example.data.shizuku.ShizukuReadyResult.BinderNotReceived,
                    com.example.data.shizuku.ShizukuReadyResult.PreV11Unsupported -> shizukuManager.openShizukuAppOrStore()
                    com.example.data.shizuku.ShizukuReadyResult.PermissionMissing -> shizukuManager.requestPermission()
                    else -> Unit
                }
                val item = com.example.domain.engine.ShizukuErrorMapper.toVerificationItem(
                    featureKey = "shizuku",
                    readyResult = ready,
                    shizukuManager = shizukuManager
                )
                onResult(Result.failure(IllegalStateException(item?.reason ?: "Shizuku error")))
                return@launch
            }
            val res = settingsVerifier.forceStopAndRestartGame(pkg)
            _uiState.update { it.copy(isApplying = false) }
            onResult(res)
        }
    }

    fun dismissVerificationSheet() {
        _uiState.update { it.copy(verificationReport = null) }
    }

    fun handleVerificationFixAction(action: VerificationFixAction) {
        when (action) {
            VerificationFixAction.INSTALL_OR_OPEN_SHIZUKU,
            VerificationFixAction.OPEN_SHIZUKU_APP -> shizukuManager.openShizukuAppOrStore()
            VerificationFixAction.REQUEST_SHIZUKU_PERMISSION -> shizukuManager.requestPermission()
            VerificationFixAction.WIRELESS_DEBUGGING_HELP -> _uiState.update {
                it.copy(showWirelessGuide = true)
            }
            VerificationFixAction.OFFER_WM_SIZE_FALLBACK -> _uiState.update {
                it.copy(showWmSizeDialog = true)
            }
            VerificationFixAction.OPEN_TEXTURE_CONSENT -> _uiState.update {
                it.copy(
                    verificationReport = null,
                    showTextureConsentDialog = true,
                    pendingConsentAction = PendingTextureConsentAction.SAVE_AND_APPLY
                )
            }
            VerificationFixAction.RECHECK_SHIZUKU,
            VerificationFixAction.NONE_RETRY -> {
                viewModelScope.launch {
                    shizukuManager.recheckAndBind()
                    if (_uiState.value.lastVerificationTab == EditorTab.TEXTURE) {
                        saveAndApplyTexture()
                    } else {
                        saveAndApplyLightMode()
                    }
                }
            }
            else -> Unit
        }
    }

    fun dismissWirelessGuide() {
        _uiState.update { it.copy(showWirelessGuide = false) }
    }

    fun openShizukuApp() {
        shizukuManager.openShizukuAppOrStore()
    }

    fun dismissWmSizeDialog() {
        _uiState.update { it.copy(showWmSizeDialog = false) }
    }

    suspend fun startWmSizeTest(): Boolean {
        return lightModeApplier.applyWmSizeFallback(_uiState.value.settings.resolutionPercent).isSuccess
    }

    suspend fun revertWmSize() {
        lightModeApplier.resetWmSize()
    }
}
