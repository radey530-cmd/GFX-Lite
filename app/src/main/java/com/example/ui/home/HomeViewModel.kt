package com.example.ui.home

import android.app.NotificationManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.game.GameDetector
import com.example.data.preferences.GfxPreferencesRepository
import com.example.data.preferences.StoredAppState
import com.example.data.shizuku.ShizukuManager
import com.example.data.shizuku.ShizukuStatus
import com.example.data.telemetry.DeviceTelemetryCollector
import com.example.data.usage.PlayTimeTracker
import com.example.domain.engine.LightModeApplier
import com.example.domain.engine.SettingsVerifier
import com.example.domain.engine.VerificationFixAction
import com.example.domain.engine.VerificationReport
import com.example.domain.model.BoosterSessionState
import com.example.domain.model.DeviceTelemetry
import com.example.domain.model.InstalledGame
import com.example.domain.model.LauncherAppEntry
import com.example.domain.model.SessionReport
import com.example.service.BoosterController
import com.example.service.BoosterOverlayController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val games: List<InstalledGame> = emptyList(),
    val selectedGame: InstalledGame? = null,
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val hasUsageAccess: Boolean = false,
    val showAddGameSheet: Boolean = false,
    val isLoadingLauncherApps: Boolean = false,
    val launcherApps: List<LauncherAppEntry> = emptyList(),
    val appSearchQuery: String = "",
    val showPerformanceSheet: Boolean = false,
    val isRunningBenchmark: Boolean = false,
    val isPreparingLaunch: Boolean = false,
    val verificationReport: VerificationReport? = null,
    val showWirelessGuide: Boolean = false,
    val showWmSizeDialog: Boolean = false,
    val showTextureConsentDialog: Boolean = false,
    val boosterDndEnabled: Boolean = false,
    val thermalAutoDownscaleEnabled: Boolean = true,
    val overlayHudEnabled: Boolean = false,
    val hasDndPolicyAccess: Boolean = false,
    val canDrawOverlay: Boolean = false,
    val boosterSession: BoosterSessionState = BoosterSessionState(),
    val lastSessionReport: SessionReport? = null,
    val showSessionReportSheet: Boolean = false,
    val overlayRevokedNotice: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameDetector: GameDetector,
    private val prefsRepo: GfxPreferencesRepository,
    private val telemetryCollector: DeviceTelemetryCollector,
    private val playTimeTracker: PlayTimeTracker,
    private val shizukuManager: ShizukuManager,
    private val settingsVerifier: SettingsVerifier,
    private val lightModeApplier: LightModeApplier,
    private val boosterController: BoosterController,
    private val overlayController: BoosterOverlayController
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var telemetryLoopJob: Job? = null
    private var latestStoredState: StoredAppState = StoredAppState()

    init {
        viewModelScope.launch {
            shizukuManager.status.collectLatest { s ->
                _uiState.update { it.copy(shizukuStatus = s) }
            }
        }
        viewModelScope.launch {
            prefsRepo.ensureFirstRunTimestamp(System.currentTimeMillis())
            prefsRepo.stateFlow.collectLatest { stored ->
                latestStoredState = stored
                _uiState.update {
                    it.copy(
                        boosterDndEnabled = stored.boosterDndEnabled,
                        thermalAutoDownscaleEnabled = stored.thermalAutoDownscaleEnabled,
                        overlayHudEnabled = stored.overlayHudEnabled,
                        lastSessionReport = stored.lastSessionReport
                    )
                }
                refreshGamesAndUsage(stored)
            }
        }
        viewModelScope.launch {
            boosterController.sessionState.collectLatest { session ->
                _uiState.update { it.copy(boosterSession = session) }
            }
        }
        viewModelScope.launch {
            boosterController.overlayRevokedNotice.collectLatest { revoked ->
                if (revoked) {
                    _uiState.update { it.copy(overlayRevokedNotice = true) }
                }
            }
        }
        runPerformanceBenchmark(recalibrate = false)
    }

    override fun onCleared() {
        shizukuManager.unregisterListeners()
        super.onCleared()
    }

    fun onScreenVisibleChanged(visible: Boolean) {
        if (visible) {
            shizukuManager.refreshStatus()
            refreshSpecialPermissionStates()
            refreshUsageAndGames()
            startTelemetryLoop()
        } else {
            telemetryLoopJob?.cancel()
            telemetryLoopJob = null
        }
    }

    private fun refreshSpecialPermissionStates() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dndAccess = nm?.isNotificationPolicyAccessGranted == true
        val overlayAllowed = overlayController.canDrawOverlay()
        _uiState.update {
            it.copy(
                hasDndPolicyAccess = dndAccess,
                canDrawOverlay = overlayAllowed
            )
        }
    }

    private fun startTelemetryLoop() {
        if (telemetryLoopJob?.isActive == true) return
        telemetryLoopJob = viewModelScope.launch {
            while (isActive) {
                refreshTelemetryOnce()
                delay(5_000L)
            }
        }
    }

    private suspend fun refreshTelemetryOnce() {
        val battery = telemetryCollector.readBatterySnapshot()
        val shizukuReader: (suspend (String) -> String?)? =
            if (shizukuManager.refreshStatus() == ShizukuStatus.READY) {
                { path -> shizukuManager.readTextFile(path) }
            } else {
                null
            }
        val cpuFreq = telemetryCollector.readCpuFrequencyGhz(shizukuReader)
        val pingMs = telemetryCollector.measureDnsPingMedianMs()
        _uiState.update { state ->
            state.copy(
                telemetry = state.telemetry.copy(
                    batteryPercent = battery.percent,
                    batteryTempCelsius = battery.tempCelsius,
                    cpuFreqGhz = cpuFreq,
                    dnsPingMs = pingMs
                )
            )
        }
    }

    fun refreshUsageAndGames() {
        viewModelScope.launch {
            refreshGamesAndUsage(latestStoredState)
        }
    }

    private suspend fun refreshGamesAndUsage(stored: StoredAppState) {
        val hasUsage = playTimeTracker.hasUsageAccess()
        val games = gameDetector.loadTrackedGames(
            customPackages = stored.customPackages,
            settingsMap = stored.gameSettings,
            playTimeMap = stored.playTimeMs
        )

        if (hasUsage && games.isNotEmpty()) {
            val nowMs = System.currentTimeMillis()
            val firstRun = if (stored.firstRunTimestampMs > 0L) stored.firstRunTimestampMs else nowMs
            val deltas = playTimeTracker.collectIncrementalPlayTime(
                trackedPackages = games.map { it.packageName }.toSet(),
                firstRunTimestampMs = firstRun,
                lastScannedMs = stored.lastUsageScanMs,
                nowMs = nowMs
            )
            if (deltas.isNotEmpty() || nowMs - stored.lastUsageScanMs > 30_000L) {
                prefsRepo.updatePlayTime(deltas, nowMs)
            }
        }

        val selected = games.firstOrNull { it.packageName == stored.selectedPackage }
            ?: games.firstOrNull()

        if (selected != null && stored.selectedPackage != selected.packageName) {
            prefsRepo.setSelectedPackage(selected.packageName)
        }

        _uiState.update {
            it.copy(
                isLoading = false,
                games = games,
                selectedGame = selected,
                hasUsageAccess = hasUsage
            )
        }
    }

    fun runPerformanceBenchmark(recalibrate: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningBenchmark = true) }
            val currentScore = telemetryCollector.runCpuMicroBenchmark300ms()
            val baseline = if (recalibrate) {
                prefsRepo.resetBenchmarkBaseline(currentScore)
                currentScore
            } else {
                prefsRepo.getOrSetBenchmarkBaseline(currentScore)
            }
            val indexPercent = telemetryCollector.computePerformanceIndexPercent(currentScore, baseline)
            _uiState.update { state ->
                state.copy(
                    isRunningBenchmark = false,
                    telemetry = state.telemetry.copy(
                        performanceIndexPercent = indexPercent,
                        currentBenchmarkScore = currentScore,
                        baselineBenchmarkScore = baseline
                    )
                )
            }
        }
    }

    fun selectGame(packageName: String) {
        viewModelScope.launch {
            prefsRepo.setSelectedPackage(packageName)
        }
    }

    fun openAddGameSheet() {
        _uiState.update {
            it.copy(
                showAddGameSheet = true,
                isLoadingLauncherApps = true,
                appSearchQuery = ""
            )
        }
        viewModelScope.launch {
            val existing = _uiState.value.games.map { it.packageName }.toSet()
            val apps = gameDetector.queryInstalledLauncherApps(excludePackages = existing)
            _uiState.update {
                it.copy(
                    isLoadingLauncherApps = false,
                    launcherApps = apps
                )
            }
        }
    }

    fun dismissAddGameSheet() {
        _uiState.update { it.copy(showAddGameSheet = false) }
    }

    fun updateAppSearchQuery(query: String) {
        _uiState.update { it.copy(appSearchQuery = query) }
    }

    fun addCustomGame(packageName: String) {
        viewModelScope.launch {
            prefsRepo.addCustomPackage(packageName)
            _uiState.update { it.copy(showAddGameSheet = false) }
        }
    }

    fun removeCustomGame(packageName: String) {
        viewModelScope.launch {
            prefsRepo.removeCustomPackage(packageName)
        }
    }

    fun openPerformanceSheet() {
        _uiState.update { it.copy(showPerformanceSheet = true) }
    }

    fun dismissPerformanceSheet() {
        _uiState.update { it.copy(showPerformanceSheet = false) }
    }

    fun onShizukuChipClicked() {
        when (shizukuManager.refreshStatus()) {
            ShizukuStatus.NOT_INSTALLED -> shizukuManager.openShizukuAppOrStore()
            ShizukuStatus.NOT_RUNNING -> _uiState.update { it.copy(showWirelessGuide = true) }
            ShizukuStatus.NO_PERMISSION -> shizukuManager.requestPermission()
            ShizukuStatus.READY -> Unit
        }
    }

    fun recheckShizuku() {
        viewModelScope.launch {
            shizukuManager.recheckAndBind()
        }
    }

    fun triggerLaunchFlow(onLaunchResult: (Result<Unit>) -> Unit) {
        val game = _uiState.value.selectedGame ?: run {
            onLaunchResult(Result.failure(IllegalStateException("No game selected")))
            return
        }
        if (!game.settings.lightModeEnabled && !game.settings.textureEnabled) {
            val launchRes = gameDetector.launchGame(game.packageName)
            if (launchRes.isSuccess) {
                boosterController.startBoosterSession(game.packageName, game.displayName, game.settings)
            }
            onLaunchResult(launchRes)
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isPreparingLaunch = true) }
            val report = settingsVerifier.prepareAndVerifyForLaunch(game.settings)
            _uiState.update { it.copy(isPreparingLaunch = false) }

            if (report.items.isEmpty() || report.allApplied) {
                val launchRes = gameDetector.launchGame(game.packageName)
                if (launchRes.isSuccess) {
                    boosterController.startBoosterSession(game.packageName, game.displayName, game.settings)
                }
                onLaunchResult(launchRes)
            } else {
                _uiState.update { it.copy(verificationReport = report) }
            }
        }
    }

    fun launchSelectedGameAnyway(onLaunchResult: (Result<Unit>) -> Unit) {
        val game = _uiState.value.selectedGame ?: return
        _uiState.update { it.copy(verificationReport = null) }
        val launchRes = gameDetector.launchGame(game.packageName)
        if (launchRes.isSuccess) {
            boosterController.startBoosterSession(game.packageName, game.displayName, game.settings)
        }
        onLaunchResult(launchRes)
    }

    fun toggleBoosterDnd(onNeedPolicyAccess: () -> Unit) {
        refreshSpecialPermissionStates()
        val next = !_uiState.value.boosterDndEnabled
        if (next && !_uiState.value.hasDndPolicyAccess) {
            onNeedPolicyAccess()
            return
        }
        viewModelScope.launch {
            prefsRepo.setBoosterDndEnabled(next)
        }
    }

    fun toggleThermalGuard() {
        val next = !_uiState.value.thermalAutoDownscaleEnabled
        viewModelScope.launch {
            prefsRepo.setThermalAutoDownscaleEnabled(next)
        }
    }

    fun toggleOverlayHud(onNeedOverlayPermission: () -> Unit) {
        refreshSpecialPermissionStates()
        val next = !_uiState.value.overlayHudEnabled
        if (next && !_uiState.value.canDrawOverlay) {
            onNeedOverlayPermission()
            return
        }
        viewModelScope.launch {
            prefsRepo.setOverlayHudEnabled(next)
        }
    }

    fun stopActiveBooster() {
        boosterController.stopBoosterSession()
    }

    fun openLastSessionReport() {
        if (_uiState.value.lastSessionReport != null) {
            _uiState.update { it.copy(showSessionReportSheet = true) }
        }
    }

    fun dismissSessionReport() {
        _uiState.update { it.copy(showSessionReportSheet = false) }
    }

    fun consumeOverlayRevokedNotice() {
        boosterController.consumeOverlayRevokedNotice()
        _uiState.update { it.copy(overlayRevokedNotice = false) }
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
                it.copy(verificationReport = null, showTextureConsentDialog = true)
            }
            VerificationFixAction.RECHECK_SHIZUKU,
            VerificationFixAction.NONE_RETRY -> {
                val game = _uiState.value.selectedGame ?: return
                viewModelScope.launch {
                    shizukuManager.recheckAndBind()
                    val report = settingsVerifier.prepareAndVerifyForLaunch(game.settings)
                    _uiState.update { it.copy(verificationReport = report) }
                }
            }
            else -> Unit
        }
    }

    fun acceptTextureConsent(onLaunchResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            prefsRepo.setTextureConsentAccepted(true)
            _uiState.update { it.copy(showTextureConsentDialog = false) }
            triggerLaunchFlow(onLaunchResult)
        }
    }

    fun declineTextureConsent() {
        val selected = _uiState.value.selectedGame
        viewModelScope.launch {
            if (selected != null && selected.settings.textureEnabled) {
                prefsRepo.saveGameSettings(selected.settings.copy(textureEnabled = false))
            }
            _uiState.update { it.copy(showTextureConsentDialog = false) }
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
        val res = _uiState.value.selectedGame?.settings?.resolutionPercent ?: 70
        return lightModeApplier.applyWmSizeFallback(res).isSuccess
    }

    suspend fun revertWmSize() {
        lightModeApplier.resetWmSize()
    }
}
