package com.example.domain.engine

import com.example.data.shizuku.ShizukuManager
import com.example.data.shizuku.ShizukuStatus
import com.example.domain.model.GameSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class VerificationStatus {
    APPLIED,
    PARTIAL,
    FAILED,
    UNSUPPORTED,
    NOT_VERIFIED
}

enum class VerificationFixAction {
    NONE,
    INSTALL_OR_OPEN_SHIZUKU,
    REQUEST_SHIZUKU_PERMISSION,
    WIRELESS_DEBUGGING_HELP,
    OFFER_WM_SIZE_FALLBACK,
    OPEN_TEXTURE_CONSENT,
    NONE_RETRY
}

data class VerificationItem(
    val featureKey: String,
    val status: VerificationStatus,
    val reason: String,
    val detail: String? = null,
    val fixAction: VerificationFixAction = VerificationFixAction.NONE
)

@Singleton
class LightModeApplier @Inject constructor(
    private val shizukuManager: ShizukuManager
) {
    suspend fun detectCapabilities(packageName: String? = null): CmdGameCapabilities =
        withContext(Dispatchers.IO) {
            if (shizukuManager.refreshStatus() != ShizukuStatus.READY) {
                return@withContext CmdGameCapabilities()
            }
            val helpResult = shizukuManager.execShell("cmd game help").getOrNull()
                ?: return@withContext CmdGameCapabilities()
            val combinedHelp = "${helpResult.stdout}\n${helpResult.stderr}"
            val caps = CmdGameParser.parseCmdGameHelp(combinedHelp)

            if (packageName != null && CmdGameParser.isSafePackageName(packageName) && !caps.supportsListConfigs) {
                val probe = shizukuManager.execShell("cmd game list-configs $packageName").getOrNull()
                if (probe != null && probe.isSuccess) {
                    return@withContext caps.copy(supportsListConfigs = true)
                }
            }
            caps
        }

    suspend fun applyAndVerify(
        packageName: String,
        settings: GameSettings
    ): VerificationItem = withContext(Dispatchers.IO) {
        if (!CmdGameParser.isSafePackageName(packageName)) {
            return@withContext VerificationItem(
                featureKey = "light_mode",
                status = VerificationStatus.FAILED,
                reason = "Invalid package name",
                fixAction = VerificationFixAction.NONE
            )
        }

        when (val status = shizukuManager.refreshStatus()) {
            ShizukuStatus.NOT_INSTALLED -> return@withContext VerificationItem(
                featureKey = "light_mode",
                status = VerificationStatus.FAILED,
                reason = "Shizuku غير مثبت",
                fixAction = VerificationFixAction.INSTALL_OR_OPEN_SHIZUKU
            )
            ShizukuStatus.NOT_RUNNING -> return@withContext VerificationItem(
                featureKey = "light_mode",
                status = VerificationStatus.FAILED,
                reason = "خدمة Shizuku غير نشطة",
                fixAction = VerificationFixAction.WIRELESS_DEBUGGING_HELP
            )
            ShizukuStatus.NO_PERMISSION -> return@withContext VerificationItem(
                featureKey = "light_mode",
                status = VerificationStatus.FAILED,
                reason = "مطلوب إذن Shizuku",
                fixAction = VerificationFixAction.REQUEST_SHIZUKU_PERMISSION
            )
            ShizukuStatus.READY -> Unit
        }

        val caps = detectCapabilities(packageName)
        if (!caps.supportsGameCommand || (!caps.supportsDownscale && !caps.supportsFps)) {
            return@withContext VerificationItem(
                featureKey = "light_mode",
                status = VerificationStatus.UNSUPPORTED,
                reason = "غير مدعوم على جهازك (cmd game --downscale/--fps غير متاح)",
                detail = caps.rawHelpOutput.lines().take(3).joinToString(" | ").ifBlank { null },
                fixAction = VerificationFixAction.OFFER_WM_SIZE_FALLBACK
            )
        }

        if (!settings.lightModeEnabled) {
            val resetResult = shizukuManager.execShell("cmd game reset $packageName")
            val exec = resetResult.getOrNull()
                ?: return@withContext VerificationItem(
                    featureKey = "light_mode",
                    status = VerificationStatus.FAILED,
                    reason = resetResult.exceptionOrNull()?.message ?: "Shell execution error",
                    fixAction = VerificationFixAction.NONE_RETRY
                )

            if (!exec.isSuccess) {
                return@withContext VerificationItem(
                    featureKey = "light_mode",
                    status = VerificationStatus.FAILED,
                    reason = exec.stderr.ifBlank { "cmd game reset exit=${exec.exitCode}" },
                    fixAction = VerificationFixAction.NONE_RETRY
                )
            }

            val modeReadback = shizukuManager.execShell("cmd game mode $packageName").getOrNull()?.stdout.orEmpty()
            val parsedMode = CmdGameParser.parseGameModeOutput(modeReadback)
            return@withContext VerificationItem(
                featureKey = "light_mode",
                status = VerificationStatus.APPLIED,
                reason = "تمت إعادة الوضع الخفيف للافتراضي",
                detail = parsedMode?.let { "mode=$it" }
            )
        }

        val downscaleArg = String.format(
            Locale.US,
            "%.2f",
            settings.resolutionPercent.coerceIn(50, 90) / 100f
        )
        val fpsArg = settings.fpsLimit?.toString() ?: "disable"

        val parts = mutableListOf("cmd", "game", "set", "--mode", "performance")
        if (caps.supportsDownscale) {
            parts += listOf("--downscale", downscaleArg)
        }
        if (caps.supportsFps) {
            parts += listOf("--fps", fpsArg)
        }
        parts += packageName

        val setResult = shizukuManager.execShell(parts.joinToString(" "))
        val exec = setResult.getOrNull()
            ?: return@withContext VerificationItem(
                featureKey = "light_mode",
                status = VerificationStatus.FAILED,
                reason = setResult.exceptionOrNull()?.message ?: "Shizuku remote error",
                fixAction = VerificationFixAction.NONE_RETRY
            )

        if (!exec.isSuccess) {
            return@withContext VerificationItem(
                featureKey = "light_mode",
                status = VerificationStatus.FAILED,
                reason = exec.stderr.ifBlank { exec.stdout }.ifBlank { "Exit code ${exec.exitCode}" },
                fixAction = VerificationFixAction.NONE_RETRY
            )
        }

        // Read back with cmd game list-configs and cmd game mode to verify
        val configsOut = shizukuManager.execShell("cmd game list-configs $packageName").getOrNull()?.stdout.orEmpty()
        val modeOut = shizukuManager.execShell("cmd game mode $packageName").getOrNull()?.stdout.orEmpty()
        val configs = CmdGameParser.parseListConfigs(configsOut)
        val activeMode = CmdGameParser.parseGameModeOutput(modeOut)
        val perfConfig = configs.firstOrNull {
            it.mode.equals("performance", ignoreCase = true) || it.mode == "2"
        } ?: configs.firstOrNull()

        val downscaleVerified = !caps.supportsDownscale ||
            CmdGameParser.downscaleMatches(perfConfig?.downscaleFactor, settings.resolutionPercent)
        val fpsVerified = !caps.supportsFps ||
            (perfConfig != null && perfConfig.fps == settings.fpsLimit)
        val modeVerified = activeMode == "performance"

        val detailLine = buildString {
            append("mode=${activeMode ?: "?"}")
            if (perfConfig != null) {
                append(", downscale=${perfConfig.downscaleFactor ?: "?"}")
                append(", fps=${perfConfig.fps?.toString() ?: "disable"}")
            }
        }

        return@withContext when {
            caps.supportsDownscale && caps.supportsFps && downscaleVerified && fpsVerified && modeVerified -> {
                VerificationItem(
                    featureKey = "light_mode",
                    status = VerificationStatus.APPLIED,
                    reason = "تم التحقق من تطبيق الدقة وحد FPS (${settings.resolutionPercent}%)",
                    detail = detailLine
                )
            }

            modeVerified || downscaleVerified || fpsVerified -> {
                val missing = buildList {
                    if (!caps.supportsDownscale) add("--downscale غير مدعوم")
                    else if (!downscaleVerified) add("لم تتطابق قراءة الدقة")
                    if (!caps.supportsFps) add("--fps غير مدعوم")
                    else if (!fpsVerified) add("لم يتطابق حد FPS")
                }.joinToString(" • ")
                VerificationItem(
                    featureKey = "light_mode",
                    status = VerificationStatus.PARTIAL,
                    reason = missing.ifBlank { "تطبيق جزئي — راجع القراءة الفعلية" },
                    detail = detailLine,
                    fixAction = if (!caps.supportsDownscale) VerificationFixAction.OFFER_WM_SIZE_FALLBACK else VerificationFixAction.NONE
                )
            }

            else -> {
                VerificationItem(
                    featureKey = "light_mode",
                    status = VerificationStatus.PARTIAL,
                    reason = "تم تنفيذ الأمر لكن القراءة الراجعة لم تؤكد التغيير",
                    detail = detailLine
                )
            }
        }
    }

    suspend fun applyWmSizeFallback(resolutionPercent: Int): Result<Pair<Int, Int>> =
        withContext(Dispatchers.IO) {
            val wmOut = shizukuManager.execShell("wm size").getOrElse { return@withContext Result.failure(it) }
            val physical = CmdGameParser.parsePhysicalSize(wmOut.stdout)
                ?: return@withContext Result.failure(IllegalStateException("Unable to parse physical display size"))

            val pct = resolutionPercent.coerceIn(50, 95) / 100f
            val scaledW = ((physical.first * pct).toInt() / 2) * 2
            val scaledH = ((physical.second * pct).toInt() / 2) * 2
            val applyOut = shizukuManager.execShell("wm size ${scaledW}x${scaledH}")
                .getOrElse { return@withContext Result.failure(it) }

            if (!applyOut.isSuccess) {
                return@withContext Result.failure(
                    IllegalStateException(applyOut.stderr.ifBlank { "wm size failed" })
                )
            }
            Result.success(scaledW to scaledH)
        }

    suspend fun resetWmSize(): Result<Unit> = withContext(Dispatchers.IO) {
        val res = shizukuManager.execShell("wm size reset")
            .getOrElse { return@withContext Result.failure(it) }
        if (!res.isSuccess) {
            return@withContext Result.failure(IllegalStateException(res.stderr.ifBlank { "wm size reset failed" }))
        }
        Result.success(Unit)
    }
}
