package com.example.service

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import com.example.R
import com.example.data.preferences.GfxPreferencesRepository
import com.example.domain.model.BoosterSessionState
import com.example.domain.model.GameSettings
import com.example.domain.model.SessionReport
import com.example.domain.model.ThermalTimelineEntry
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BoosterController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefsRepo: GfxPreferencesRepository
) {
    private val _sessionState = MutableStateFlow(BoosterSessionState())
    val sessionState: StateFlow<BoosterSessionState> = _sessionState.asStateFlow()

    private val _overlayRevokedNotice = MutableStateFlow(false)
    val overlayRevokedNotice: StateFlow<Boolean> = _overlayRevokedNotice.asStateFlow()

    private var savedInterruptionFilter: Int? = null
    private var dndAppliedByUs: Boolean = false

    fun startBoosterSession(
        packageName: String,
        gameDisplayName: String,
        settings: GameSettings
    ) {
        val intent = Intent(context, GameBoosterService::class.java).apply {
            action = GameBoosterService.ACTION_START_SESSION
            putExtra(GameBoosterService.EXTRA_PACKAGE_NAME, packageName)
            putExtra(GameBoosterService.EXTRA_GAME_NAME, gameDisplayName)
            putExtra(GameBoosterService.EXTRA_BASE_RES, settings.resolutionPercent)
            putExtra(GameBoosterService.EXTRA_FPS_LIMIT, settings.fpsLimit ?: -1)
            putExtra(GameBoosterService.EXTRA_LIGHT_ENABLED, settings.lightModeEnabled)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun stopBoosterSession() {
        val intent = Intent(context, GameBoosterService::class.java).apply {
            action = GameBoosterService.ACTION_STOP_SESSION
        }
        runCatching { context.startService(intent) }
    }

    internal fun beginSessionState(
        packageName: String,
        gameDisplayName: String,
        baseResolutionPercent: Int,
        initialThermalStatus: Int,
        dndEnabled: Boolean,
        overlayActive: Boolean
    ) {
        val now = System.currentTimeMillis()
        val label = thermalLabel(initialThermalStatus)
        val entry = ThermalTimelineEntry(
            timestampMs = now,
            thermalStatus = initialThermalStatus,
            thermalLabel = label,
            appliedResolutionPercent = baseResolutionPercent,
            message = context.getString(R.string.booster_timeline_started, baseResolutionPercent)
        )
        _overlayRevokedNotice.value = false
        _sessionState.value = BoosterSessionState(
            isActive = true,
            packageName = packageName,
            gameDisplayName = gameDisplayName,
            startedAtMs = now,
            baseResolutionPercent = baseResolutionPercent,
            currentResolutionPercent = baseResolutionPercent,
            lowestResolutionPercent = baseResolutionPercent,
            currentThermalStatus = initialThermalStatus,
            dndApplied = dndEnabled,
            overlayActive = overlayActive,
            timeline = listOf(entry)
        )
    }

    internal fun updateThermalProgress(
        thermalStatus: Int,
        newResolutionPercent: Int,
        message: String
    ) {
        _sessionState.update { cur ->
            if (!cur.isActive) return@update cur
            val entry = ThermalTimelineEntry(
                timestampMs = System.currentTimeMillis(),
                thermalStatus = thermalStatus,
                thermalLabel = thermalLabel(thermalStatus),
                appliedResolutionPercent = newResolutionPercent,
                message = message
            )
            cur.copy(
                currentResolutionPercent = newResolutionPercent,
                lowestResolutionPercent = minOf(cur.lowestResolutionPercent, newResolutionPercent),
                currentThermalStatus = thermalStatus,
                timeline = (cur.timeline + entry).takeLast(40)
            )
        }
    }

    internal fun updateThermalOnly(thermalStatus: Int) {
        _sessionState.update { cur ->
            if (!cur.isActive) cur else cur.copy(currentThermalStatus = thermalStatus)
        }
    }

    internal fun setOverlayActiveState(active: Boolean, revokedUnexpectedly: Boolean = false) {
        if (revokedUnexpectedly) {
            _overlayRevokedNotice.value = true
        }
        _sessionState.update { cur ->
            cur.copy(overlayActive = active)
        }
    }

    fun consumeOverlayRevokedNotice() {
        _overlayRevokedNotice.value = false
    }

    internal fun applyDndIfAllowed(enableRequested: Boolean): Boolean {
        if (!enableRequested) return false
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        if (!nm.isNotificationPolicyAccessGranted) return false
        return runCatching {
            if (!dndAppliedByUs) {
                savedInterruptionFilter = nm.currentInterruptionFilter
            }
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            dndAppliedByUs = true
            true
        }.getOrDefault(false)
    }

    internal fun restoreDndIfApplied() {
        if (!dndAppliedByUs) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (nm.isNotificationPolicyAccessGranted) {
            runCatching {
                val previous = savedInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
                nm.setInterruptionFilter(previous)
            }
        }
        savedInterruptionFilter = null
        dndAppliedByUs = false
    }

    internal suspend fun finalizeSession(
        endReasonMessage: String,
        fpsMetrics: com.example.domain.model.FpsMetricsReport
    ): SessionReport? {
        val current = _sessionState.value
        if (!current.isActive || current.packageName == null) {
            _sessionState.value = BoosterSessionState()
            return null
        }

        val now = System.currentTimeMillis()
        val endEntry = ThermalTimelineEntry(
            timestampMs = now,
            thermalStatus = current.currentThermalStatus,
            thermalLabel = thermalLabel(current.currentThermalStatus),
            appliedResolutionPercent = current.currentResolutionPercent,
            message = endReasonMessage
        )
        val report = SessionReport(
            packageName = current.packageName,
            gameDisplayName = current.gameDisplayName ?: current.packageName,
            startedAtMs = current.startedAtMs,
            endedAtMs = now,
            durationMs = (now - current.startedAtMs).coerceAtLeast(0L),
            baseResolutionPercent = current.baseResolutionPercent,
            lowestResolutionPercent = current.lowestResolutionPercent,
            dndWasEnabled = current.dndApplied,
            thermalEvents = (current.timeline + endEntry).takeLast(50),
            fpsMetrics = fpsMetrics
        )
        prefsRepo.saveLastSessionReport(report)
        _sessionState.value = BoosterSessionState()
        return report
    }

    fun thermalLabel(status: Int): String {
        return when (status) {
            PowerManager.THERMAL_STATUS_NONE -> context.getString(R.string.booster_thermal_none)
            PowerManager.THERMAL_STATUS_LIGHT -> context.getString(R.string.booster_thermal_light)
            PowerManager.THERMAL_STATUS_MODERATE -> context.getString(R.string.booster_thermal_moderate)
            PowerManager.THERMAL_STATUS_SEVERE -> context.getString(R.string.booster_thermal_severe)
            else -> context.getString(R.string.booster_thermal_critical)
        }
    }
}
