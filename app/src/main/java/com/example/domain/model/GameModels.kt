package com.example.domain.model

import android.graphics.Bitmap
import kotlinx.serialization.Serializable

enum class TextureLevel(val level: Int) {
    ORIGINAL(0),
    LIGHT(1),
    RETRO(2),
    BLOCKS(3),
    MAX(4);

    companion object {
        fun fromLevel(level: Int): TextureLevel =
            entries.firstOrNull { it.level == level } ?: ORIGINAL
    }
}

enum class TexturePreset {
    SOFT,
    RETRO,
    FULL_BLOCKS,
    CUSTOM
}

enum class AutoProfile {
    BATTERY,
    BALANCED,
    PERFORMANCE,
    CUSTOM
}

@Serializable
data class GameSettings(
    val packageName: String,
    val textureEnabled: Boolean = false,
    val textureLevel: Int = 1,
    val sharpPixels: Boolean = false,
    val sharpDistance: Boolean = false,
    val lightModeEnabled: Boolean = false,
    val resolutionPercent: Int = 70,
    val fpsLimit: Int? = null, // null means Max / --fps disable
    val autoProfile: String = AutoProfile.BALANCED.name,
    val appliedVersionCode: Long = -1L,
    val appliedLastUpdateTime: Long = -1L
) {
    fun resolveTexturePreset(): TexturePreset {
        return when {
            textureLevel == 1 && !sharpPixels && !sharpDistance -> TexturePreset.SOFT
            textureLevel == 2 && sharpPixels && !sharpDistance -> TexturePreset.RETRO
            textureLevel == 3 && sharpPixels && sharpDistance -> TexturePreset.FULL_BLOCKS
            else -> TexturePreset.CUSTOM
        }
    }
}

data class InstalledGame(
    val packageName: String,
    val displayName: String,
    val versionName: String,
    val versionCode: Long,
    val lastUpdateTime: Long,
    val iconBitmap: Bitmap?,
    val isPresetTarget: Boolean,
    val playTimeMs: Long,
    val settings: GameSettings,
    val needsReapplyAfterUpdate: Boolean
)

data class LauncherAppEntry(
    val packageName: String,
    val displayName: String,
    val iconBitmap: Bitmap?
)

data class DeviceTelemetry(
    val batteryPercent: Int? = null,
    val batteryTempCelsius: Float? = null,
    val cpuFreqGhz: Float? = null,
    val dnsPingMs: Float? = null,
    val performanceIndexPercent: Int? = null,
    val currentBenchmarkScore: Double? = null,
    val baselineBenchmarkScore: Double? = null
)
