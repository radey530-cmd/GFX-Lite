package com.example.domain.logic

import android.os.PowerManager
import com.example.domain.model.AutoProfile
import com.example.domain.model.GameSettings
import com.example.domain.model.TexturePreset
import kotlin.math.abs
import kotlin.math.roundToInt

data class RecommendedResolution(
    val percent: Int,
    val thermalLabel: String,
    val ramGb: Int,
    val maxRefreshHz: Int
)

object EditorCalculator {

    val RESOLUTION_STEPS: List<Int> = (50..90 step 5).toList() // 9 stops: 50, 55, ..., 90

    fun applyTexturePreset(preset: TexturePreset, current: GameSettings): GameSettings {
        return when (preset) {
            TexturePreset.SOFT -> current.copy(
                textureLevel = 1,
                sharpPixels = false,
                sharpDistance = false,
                autoProfile = AutoProfile.CUSTOM.name
            )
            TexturePreset.RETRO -> current.copy(
                textureLevel = 2,
                sharpPixels = true,
                sharpDistance = false,
                autoProfile = AutoProfile.CUSTOM.name
            )
            TexturePreset.FULL_BLOCKS -> current.copy(
                textureLevel = 3,
                sharpPixels = true,
                sharpDistance = true,
                autoProfile = AutoProfile.CUSTOM.name
            )
            TexturePreset.CUSTOM -> current
        }
    }

    fun applyAutoProfile(
        profile: AutoProfile,
        recommendedResolution: Int,
        current: GameSettings
    ): GameSettings {
        return when (profile) {
            AutoProfile.BATTERY -> current.copy(
                lightModeEnabled = true,
                resolutionPercent = 60,
                fpsLimit = 30,
                textureLevel = 2,
                sharpPixels = true,
                sharpDistance = false,
                autoProfile = profile.name
            )
            AutoProfile.BALANCED -> current.copy(
                lightModeEnabled = true,
                resolutionPercent = recommendedResolution.coerceIn(50, 90),
                fpsLimit = 60,
                textureLevel = 1,
                sharpPixels = false,
                sharpDistance = false,
                autoProfile = profile.name
            )
            AutoProfile.PERFORMANCE -> current.copy(
                lightModeEnabled = true,
                resolutionPercent = 55,
                fpsLimit = null,
                textureLevel = 3,
                sharpPixels = true,
                sharpDistance = true,
                autoProfile = profile.name
            )
            AutoProfile.CUSTOM -> current.copy(autoProfile = profile.name)
        }
    }

    fun computeRecommendedResolution(
        thermalStatus: Int,
        totalRamBytes: Long,
        maxRefreshHz: Float
    ): RecommendedResolution {
        val ramGb = if (totalRamBytes > 0L) {
            (totalRamBytes / (1024.0 * 1024.0 * 1024.0)).roundToInt().coerceAtLeast(1)
        } else {
            0
        }
        val refreshRounded = maxRefreshHz.roundToInt().coerceAtLeast(60)

        var score = 70
        if (ramGb in 1..4) score -= 10
        else if (ramGb >= 8) score += 5

        val thermalLabel = when {
            thermalStatus >= PowerManager.THERMAL_STATUS_SEVERE -> {
                score -= 15
                "SEVERE"
            }
            thermalStatus >= PowerManager.THERMAL_STATUS_MODERATE -> {
                score -= 10
                "MODERATE"
            }
            thermalStatus == PowerManager.THERMAL_STATUS_LIGHT -> {
                score -= 5
                "LIGHT"
            }
            thermalStatus == PowerManager.THERMAL_STATUS_NONE -> "NONE"
            else -> "UNKNOWN"
        }

        if (refreshRounded >= 120 && thermalStatus <= PowerManager.THERMAL_STATUS_LIGHT) {
            score += 5
        }

        // Snap to step of 5 in 50..90; fallback 70 if inputs unknown
        val snapped = if (ramGb == 0 && thermalLabel == "UNKNOWN") {
            70
        } else {
            ((score / 5.0).roundToInt() * 5).coerceIn(50, 90)
        }

        return RecommendedResolution(
            percent = snapped,
            thermalLabel = thermalLabel,
            ramGb = ramGb,
            maxRefreshHz = refreshRounded
        )
    }

    fun buildSupportedFpsOptions(
        displayRefreshRates: List<Float>,
        cmdGameSupportedFps: Set<Int>? = null
    ): List<Int?> {
        val standardRates = listOf(30, 45, 60, 90, 120, 144)
        val matchedFromDisplay = standardRates.filter { candidate ->
            // 30 and 45 are valid frame-rate divisors of 60/90/120Hz panels
            val hasDirectMode = displayRefreshRates.any { abs(it - candidate) <= 2.5f }
            val isDivisorOfPanel = displayRefreshRates.any { hz ->
                val rounded = hz.roundToInt()
                candidate == 30 && rounded >= 60 ||
                    (candidate == 45 && (rounded == 90 || rounded == 135))
            }
            hasDirectMode || isDivisorOfPanel
        }

        val baseRates = if (matchedFromDisplay.isEmpty()) {
            listOf(30, 60)
        } else {
            matchedFromDisplay
        }

        val filtered = if (cmdGameSupportedFps != null) {
            baseRates.filter { it in cmdGameSupportedFps }.ifEmpty { listOf(30, 60) }
        } else {
            baseRates
        }

        // null = Max ("الأقصى" / --fps disable), followed by descending or ascending rates
        // In RTL order: "الأقصى" | 90 | 60 | 30 -> list starts with null, then descending
        return listOf<Int?>(null) + filtered.sortedDescending()
    }

    fun resolutionToStepIndex(resolutionPercent: Int): Int {
        val snapped = ((resolutionPercent / 5.0).roundToInt() * 5).coerceIn(50, 90)
        return RESOLUTION_STEPS.indexOf(snapped).coerceAtLeast(0)
    }

    fun stepIndexToResolution(index: Int): Int {
        return RESOLUTION_STEPS[index.coerceIn(0, RESOLUTION_STEPS.lastIndex)]
    }
}
