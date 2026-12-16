package com.example.domain.engine

import android.content.Context
import com.example.R
import com.example.data.shizuku.ShizukuManager
import com.example.data.shizuku.ShizukuReadyResult
import com.example.domain.model.FpsMetricsReport
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FrameStatsCollector @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shizukuManager: ShizukuManager
) {
    suspend fun collectForPackage(packageName: String): FpsMetricsReport = withContext(Dispatchers.IO) {
        if (!CmdGameParser.isSafePackageName(packageName)) {
            return@withContext FpsMetricsReport(
                isMeasurable = false,
                unmeasurableReason = context.getString(R.string.report_unmeasurable_no_frames)
            )
        }

        if (shizukuManager.awaitReady() !is ShizukuReadyResult.Connected) {
            return@withContext FpsMetricsReport(
                isMeasurable = false,
                unmeasurableReason = context.getString(R.string.report_unmeasurable_no_shizuku)
            )
        }

        val gfxOut = shizukuManager.execShell("dumpsys gfxinfo $packageName framestats")
            .getOrNull()
            ?.stdout
            .orEmpty()

        val parsedGfx = CmdGameParser.parseGfxInfoFramestats(gfxOut)
        if (parsedGfx != null) {
            return@withContext FpsMetricsReport(
                isMeasurable = true,
                avgFps = parsedGfx.avgFps,
                onePercentLowFps = parsedGfx.onePercentLowFps,
                jankyPercent = parsedGfx.jankyPercent,
                totalFrames = parsedGfx.totalFrames,
                sourceDetail = parsedGfx.sourceDetail
            )
        }

        // Fallback to SurfaceFlinger latency if accessible
        val sfOut = shizukuManager.execShell("dumpsys SurfaceFlinger --latency")
            .getOrNull()
            ?.stdout
            .orEmpty()
        val parsedSf = CmdGameParser.parseSurfaceFlingerLatency(sfOut)
        if (parsedSf != null) {
            return@withContext FpsMetricsReport(
                isMeasurable = true,
                avgFps = parsedSf.avgFps,
                onePercentLowFps = parsedSf.onePercentLowFps,
                jankyPercent = parsedSf.jankyPercent,
                totalFrames = parsedSf.totalFrames,
                sourceDetail = parsedSf.sourceDetail
            )
        }

        FpsMetricsReport(
            isMeasurable = false,
            unmeasurableReason = context.getString(R.string.report_unmeasurable_no_frames)
        )
    }
}
