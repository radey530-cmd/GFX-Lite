package com.example.domain.engine

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.example.R
import com.example.data.game.GameDetector
import com.example.data.preferences.GfxPreferencesRepository
import com.example.data.shizuku.ShizukuManager
import com.example.data.shizuku.ShizukuStatus
import com.example.domain.model.GameSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class VerificationReport(
    val packageName: String,
    val shizukuStatus: ShizukuStatus,
    val items: List<VerificationItem>,
    val isLaunchFlow: Boolean
) {
    val allApplied: Boolean
        get() = items.isNotEmpty() && items.all { it.status == VerificationStatus.APPLIED }
}

@Singleton
class SettingsVerifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shizukuManager: ShizukuManager,
    private val lightModeApplier: LightModeApplier,
    private val textureBackend: TextureBackend,
    private val gameDetector: GameDetector,
    private val prefsRepo: GfxPreferencesRepository
) {
    suspend fun applyAndVerifyLightMode(
        packageName: String,
        settings: GameSettings,
        isLaunchFlow: Boolean = false
    ): VerificationReport = withContext(Dispatchers.IO) {
        prefsRepo.saveGameSettings(settings)
        val shizukuState = shizukuManager.refreshStatus()
        val items = mutableListOf<VerificationItem>()

        val lightResult = lightModeApplier.applyAndVerify(packageName, settings)
        items += lightResult

        if (lightResult.status == VerificationStatus.APPLIED || lightResult.status == VerificationStatus.PARTIAL) {
            stampAppliedVersion(settings)
        }

        VerificationReport(
            packageName = packageName,
            shizukuStatus = shizukuState,
            items = items,
            isLaunchFlow = isLaunchFlow
        )
    }

    suspend fun applyAndVerifyTexture(
        packageName: String,
        settings: GameSettings,
        isLaunchFlow: Boolean = false
    ): VerificationReport = withContext(Dispatchers.IO) {
        val shizukuState = shizukuManager.refreshStatus()
        val consentAccepted = prefsRepo.stateFlow.first().textureConsentAccepted
        if (settings.textureEnabled && settings.textureLevel > 0 && !consentAccepted) {
            return@withContext VerificationReport(
                packageName = packageName,
                shizukuStatus = shizukuState,
                items = listOf(
                    VerificationItem(
                        featureKey = "texture",
                        status = VerificationStatus.FAILED,
                        reason = context.getString(R.string.consent_texture_warning),
                        fixAction = VerificationFixAction.OPEN_TEXTURE_CONSENT
                    )
                ),
                isLaunchFlow = isLaunchFlow
            )
        }

        prefsRepo.saveGameSettings(settings)
        val result = textureBackend.applyAndVerify(packageName, settings)
        if (result.status == VerificationStatus.APPLIED || result.status == VerificationStatus.PARTIAL) {
            stampAppliedVersion(settings)
        }
        VerificationReport(
            packageName = packageName,
            shizukuStatus = shizukuManager.refreshStatus(),
            items = listOf(result),
            isLaunchFlow = isLaunchFlow
        )
    }

    suspend fun restoreTextureAndVerify(
        packageName: String,
        resetSettings: GameSettings
    ): VerificationReport = withContext(Dispatchers.IO) {
        val result = textureBackend.restoreAndVerify(packageName)
        if (result.status == VerificationStatus.APPLIED || result.status == VerificationStatus.NOT_VERIFIED) {
            prefsRepo.saveGameSettings(resetSettings)
        }
        VerificationReport(
            packageName = packageName,
            shizukuStatus = shizukuManager.refreshStatus(),
            items = listOf(result),
            isLaunchFlow = false
        )
    }

    suspend fun prepareAndVerifyForLaunch(settings: GameSettings): VerificationReport =
        withContext(Dispatchers.IO) {
            val shizukuState = shizukuManager.refreshStatus()
            val items = mutableListOf<VerificationItem>()

            if (!settings.lightModeEnabled && !settings.textureEnabled) {
                return@withContext VerificationReport(
                    packageName = settings.packageName,
                    shizukuStatus = shizukuState,
                    items = emptyList(),
                    isLaunchFlow = true
                )
            }

            if (shizukuState != ShizukuStatus.READY) {
                items += VerificationItem(
                    featureKey = "shizuku",
                    status = VerificationStatus.FAILED,
                    reason = when (shizukuState) {
                        ShizukuStatus.NOT_INSTALLED -> "Shizuku غير مثبت"
                        ShizukuStatus.NOT_RUNNING -> "خدمة Shizuku غير نشطة"
                        ShizukuStatus.NO_PERMISSION -> "مطلوب إذن Shizuku"
                        ShizukuStatus.READY -> ""
                    },
                    fixAction = when (shizukuState) {
                        ShizukuStatus.NOT_INSTALLED -> VerificationFixAction.INSTALL_OR_OPEN_SHIZUKU
                        ShizukuStatus.NOT_RUNNING -> VerificationFixAction.WIRELESS_DEBUGGING_HELP
                        ShizukuStatus.NO_PERMISSION -> VerificationFixAction.REQUEST_SHIZUKU_PERMISSION
                        ShizukuStatus.READY -> VerificationFixAction.NONE
                    }
                )
                return@withContext VerificationReport(
                    packageName = settings.packageName,
                    shizukuStatus = shizukuState,
                    items = items,
                    isLaunchFlow = true
                )
            }

            var anyAppliedOrPartial = false

            if (settings.lightModeEnabled) {
                val lightResult = lightModeApplier.applyAndVerify(settings.packageName, settings)
                items += lightResult
                if (lightResult.status == VerificationStatus.APPLIED ||
                    lightResult.status == VerificationStatus.PARTIAL
                ) {
                    anyAppliedOrPartial = true
                }
            }

            if (settings.textureEnabled) {
                val consentAccepted = prefsRepo.stateFlow.first().textureConsentAccepted
                if (!consentAccepted) {
                    items += VerificationItem(
                        featureKey = "texture",
                        status = VerificationStatus.FAILED,
                        reason = context.getString(R.string.consent_texture_warning),
                        fixAction = VerificationFixAction.OPEN_TEXTURE_CONSENT
                    )
                } else {
                    val textureResult = textureBackend.applyAndVerify(settings.packageName, settings)
                    items += textureResult
                    if (textureResult.status == VerificationStatus.APPLIED ||
                        textureResult.status == VerificationStatus.PARTIAL
                    ) {
                        anyAppliedOrPartial = true
                    }
                }
            }

            if (anyAppliedOrPartial) {
                stampAppliedVersion(settings)
            }

            VerificationReport(
                packageName = settings.packageName,
                shizukuStatus = shizukuState,
                items = items,
                isLaunchFlow = true
            )
        }

    suspend fun forceStopAndRestartGame(packageName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!CmdGameParser.isSafePackageName(packageName)) {
                return@withContext Result.failure(IllegalArgumentException("Invalid package name"))
            }
            val exec = shizukuManager.execShell("am force-stop $packageName")
                .getOrElse { return@withContext Result.failure(it) }
            if (!exec.isSuccess) {
                return@withContext Result.failure(
                    IllegalStateException(exec.stderr.ifBlank { "am force-stop failed" })
                )
            }
            gameDetector.launchGame(packageName)
        }

    private suspend fun stampAppliedVersion(settings: GameSettings) {
        val pkgInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    settings.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(settings.packageName, 0)
            }
        }.getOrNull() ?: return

        val updated = settings.copy(
            appliedVersionCode = PackageInfoCompat.getLongVersionCode(pkgInfo),
            appliedLastUpdateTime = pkgInfo.lastUpdateTime
        )
        prefsRepo.saveGameSettings(updated)
    }
}
