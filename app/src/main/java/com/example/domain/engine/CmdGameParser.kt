package com.example.domain.engine

import kotlin.math.abs

data class CmdGameCapabilities(
    val supportsGameCommand: Boolean = false,
    val supportsDownscale: Boolean = false,
    val supportsFps: Boolean = false,
    val supportsListConfigs: Boolean = false,
    val rawHelpOutput: String = ""
)

data class CmdGameConfigEntry(
    val mode: String,
    val downscaleFactor: Float?,
    val fps: Int?
)

object CmdGameParser {

    private val PACKAGE_REGEX = Regex("^[a-zA-Z0-9._]+$")
    private val MODE_REGEX = Regex("""mode\s*=\s*([a-zA-Z0-9_]+)""", RegexOption.IGNORE_CASE)
    private val DOWNSCALE_REGEX = Regex("""downscale(?:Factor)?\s*=\s*([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
    private val FPS_REGEX = Regex("""fps\s*=\s*([a-zA-Z0-9_]+)""", RegexOption.IGNORE_CASE)
    private val PHYSICAL_SIZE_REGEX = Regex("""Physical size:\s*(\d+)x(\d+)""")
    private val OVERRIDE_SIZE_REGEX = Regex("""Override size:\s*(\d+)x(\d+)""")

    fun isSafePackageName(packageName: String): Boolean {
        return packageName.isNotBlank() && PACKAGE_REGEX.matches(packageName)
    }

    fun parseCmdGameHelp(output: String): CmdGameCapabilities {
        val lower = output.lowercase()
        val hasCmd = lower.contains("game") && (lower.contains("mode") || lower.contains("set"))
        return CmdGameCapabilities(
            supportsGameCommand = hasCmd,
            supportsDownscale = lower.contains("--downscale"),
            supportsFps = lower.contains("--fps"),
            supportsListConfigs = lower.contains("list-configs"),
            rawHelpOutput = output
        )
    }

    fun parseListConfigs(output: String): List<CmdGameConfigEntry> {
        if (output.isBlank()) return emptyList()
        val entries = mutableListOf<CmdGameConfigEntry>()
        output.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val modeMatch = MODE_REGEX.find(trimmed)
            val downscaleMatch = DOWNSCALE_REGEX.find(trimmed)
            val fpsMatch = FPS_REGEX.find(trimmed)

            if (modeMatch != null || downscaleMatch != null || fpsMatch != null) {
                val mode = modeMatch?.groupValues?.getOrNull(1) ?: "unknown"
                val downscale = downscaleMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()
                val rawFps = fpsMatch?.groupValues?.getOrNull(1)
                val parsedFps = when {
                    rawFps == null -> null
                    rawFps.equals("disable", ignoreCase = true) -> null
                    rawFps == "0" -> null
                    else -> rawFps.toIntOrNull()
                }
                entries += CmdGameConfigEntry(
                    mode = mode,
                    downscaleFactor = downscale,
                    fps = parsedFps
                )
            }
        }
        return entries
    }

    fun parseGameModeOutput(output: String): String? {
        val trimmed = output.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        return when {
            lower.contains("performance") || lower == "2" || lower.contains("mode: 2") -> "performance"
            lower.contains("battery") || lower == "3" || lower.contains("mode: 3") -> "battery"
            lower.contains("standard") || lower.contains("unsupported") || lower == "1" || lower == "0" -> "standard"
            else -> trimmed.lines().firstOrNull()?.take(48)
        }
    }

    fun parsePhysicalSize(wmSizeOutput: String): Pair<Int, Int>? {
        val match = PHYSICAL_SIZE_REGEX.find(wmSizeOutput) ?: return null
        val w = match.groupValues[1].toIntOrNull() ?: return null
        val h = match.groupValues[2].toIntOrNull() ?: return null
        return w to h
    }

    fun parseOverrideSize(wmSizeOutput: String): Pair<Int, Int>? {
        val match = OVERRIDE_SIZE_REGEX.find(wmSizeOutput) ?: return null
        val w = match.groupValues[1].toIntOrNull() ?: return null
        val h = match.groupValues[2].toIntOrNull() ?: return null
        return w to h
    }

    fun downscaleMatches(actual: Float?, requestedPercent: Int): Boolean {
        if (actual == null) return false
        val expected = requestedPercent / 100f
        return abs(actual - expected) <= 0.02f
    }

    fun parseGfxInfoFramestats(output: String): FpsParseResult? {
        if (output.isBlank()) return null
        val totalFramesRegex = Regex("""Total frames rendered:\s*(\d+)""")
        val jankyRegex = Regex("""Janky frames:\s*\d+\s*\((\d+(?:\.\d+)?)%\)""")

        val totalFrames = totalFramesRegex.find(output)?.groupValues?.get(1)?.toIntOrNull()
        val jankyFromHeader = jankyRegex.find(output)?.groupValues?.get(1)?.toFloatOrNull()

        var inProfileData = false
        var intendedIdx = 1
        var completedIdx = 13
        val frameCompletedNs = mutableListOf<Long>()
        val frameDurationsNs = mutableListOf<Long>()

        output.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line == "---PROFILEDATA---") {
                inProfileData = !inProfileData
                return@forEach
            }
            if (!inProfileData || line.isEmpty()) return@forEach

            val cols = line.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (cols.isEmpty()) return@forEach

            if (cols.firstOrNull()?.equals("Flags", ignoreCase = true) == true) {
                val iIdx = cols.indexOfFirst { it.equals("IntendedVsync", ignoreCase = true) }
                val cIdx = cols.indexOfFirst { it.equals("FrameCompleted", ignoreCase = true) }
                if (iIdx >= 0) intendedIdx = iIdx
                if (cIdx >= 0) completedIdx = cIdx
                return@forEach
            }

            if (cols.firstOrNull()?.toLongOrNull() == null) return@forEach
            val intended = cols.getOrNull(intendedIdx)?.toLongOrNull()
            val completed = cols.getOrNull(completedIdx)?.toLongOrNull()
            if (intended != null && completed != null && completed > intended) {
                frameCompletedNs += completed
                frameDurationsNs += (completed - intended)
            }
        }

        val intervalsNs = mutableListOf<Long>()
        for (i in 1 until frameCompletedNs.size) {
            val delta = frameCompletedNs[i] - frameCompletedNs[i - 1]
            if (delta in 1_000_000L..2_000_000_000L) {
                intervalsNs += delta
            }
        }

        if (intervalsNs.size < 5) {
            return null
        }

        val meanIntervalNs = intervalsNs.average()
        val avgFps = (1_000_000_000.0 / meanIntervalNs).toFloat()

        val sortedIntervals = intervalsNs.sorted()
        val p99Index = ((sortedIntervals.size - 1) * 0.99).toInt().coerceIn(0, sortedIntervals.lastIndex)
        val p99Ns = sortedIntervals[p99Index].coerceAtLeast(1L)
        val onePercentLowFps = (1_000_000_000.0 / p99Ns).toFloat()

        val computedJankPct = if (jankyFromHeader != null) {
            jankyFromHeader
        } else {
            val jankyCount = frameDurationsNs.count { it > 16_666_667L }
            (jankyCount * 100f) / frameDurationsNs.size.coerceAtLeast(1)
        }

        return FpsParseResult(
            avgFps = avgFps,
            onePercentLowFps = onePercentLowFps,
            jankyPercent = computedJankPct,
            totalFrames = totalFrames ?: frameCompletedNs.size,
            sourceDetail = "dumpsys gfxinfo framestats"
        )
    }

    fun parseSurfaceFlingerLatency(output: String): FpsParseResult? {
        if (output.isBlank()) return null
        val lines = output.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.size < 8) return null

        val refreshPeriodNs = lines.first().toLongOrNull()?.takeIf { it > 0L } ?: 16_666_667L
        val presentTimes = mutableListOf<Long>()

        lines.drop(1).forEach { line ->
            val parts = line.split(Regex("\\s+"))
            if (parts.size >= 3) {
                val actualPresent = parts[1].toLongOrNull()
                if (actualPresent != null && actualPresent > 0L && actualPresent < Long.MAX_VALUE / 2) {
                    presentTimes += actualPresent
                }
            }
        }

        val intervalsNs = mutableListOf<Long>()
        for (i in 1 until presentTimes.size) {
            val delta = presentTimes[i] - presentTimes[i - 1]
            if (delta in 1_000_000L..2_000_000_000L) {
                intervalsNs += delta
            }
        }
        if (intervalsNs.size < 5) return null

        val avgFps = (1_000_000_000.0 / intervalsNs.average()).toFloat()
        val sorted = intervalsNs.sorted()
        val p99Index = ((sorted.size - 1) * 0.99).toInt().coerceIn(0, sorted.lastIndex)
        val onePercentLowFps = (1_000_000_000.0 / sorted[p99Index].coerceAtLeast(1L)).toFloat()
        val jankyPct = (intervalsNs.count { it > (refreshPeriodNs * 1.5).toLong() } * 100f) / intervalsNs.size

        return FpsParseResult(
            avgFps = avgFps,
            onePercentLowFps = onePercentLowFps,
            jankyPercent = jankyPct,
            totalFrames = presentTimes.size,
            sourceDetail = "dumpsys SurfaceFlinger --latency"
        )
    }
}

data class FpsParseResult(
    val avgFps: Float,
    val onePercentLowFps: Float,
    val jankyPercent: Float,
    val totalFrames: Int,
    val sourceDetail: String
)
