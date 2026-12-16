package com.example.domain.model

import android.os.PowerManager
import kotlinx.serialization.Serializable

@Serializable
data class ThermalTimelineEntry(
    val timestampMs: Long,
    val thermalStatus: Int,
    val thermalLabel: String,
    val appliedResolutionPercent: Int,
    val message: String
)

@Serializable
data class FpsMetricsReport(
    val isMeasurable: Boolean = false,
    val avgFps: Float? = null,
    val onePercentLowFps: Float? = null,
    val jankyPercent: Float? = null,
    val totalFrames: Int? = null,
    val sourceDetail: String = "",
    val unmeasurableReason: String? = null
)

@Serializable
data class SessionReport(
    val packageName: String,
    val gameDisplayName: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val durationMs: Long,
    val baseResolutionPercent: Int,
    val lowestResolutionPercent: Int,
    val dndWasEnabled: Boolean,
    val thermalEvents: List<ThermalTimelineEntry> = emptyList(),
    val fpsMetrics: FpsMetricsReport = FpsMetricsReport()
)

data class BoosterSessionState(
    val isActive: Boolean = false,
    val packageName: String? = null,
    val gameDisplayName: String? = null,
    val startedAtMs: Long = 0L,
    val baseResolutionPercent: Int = 70,
    val currentResolutionPercent: Int = 70,
    val lowestResolutionPercent: Int = 70,
    val currentThermalStatus: Int = PowerManager.THERMAL_STATUS_NONE,
    val dndApplied: Boolean = false,
    val overlayActive: Boolean = false,
    val timeline: List<ThermalTimelineEntry> = emptyList()
)
