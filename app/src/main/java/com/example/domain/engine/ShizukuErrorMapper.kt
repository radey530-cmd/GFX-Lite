package com.example.domain.engine

import com.example.R
import com.example.data.shizuku.ShellExecResult
import com.example.data.shizuku.ShizukuBinderNotReceivedException
import com.example.data.shizuku.ShizukuManager
import com.example.data.shizuku.ShizukuNotInstalledException
import com.example.data.shizuku.ShizukuPermissionMissingException
import com.example.data.shizuku.ShizukuPreV11Exception
import com.example.data.shizuku.ShizukuReadyResult

object ShizukuErrorMapper {

    fun toVerificationItem(
        featureKey: String,
        readyResult: ShizukuReadyResult,
        shizukuManager: ShizukuManager
    ): VerificationItem? {
        val state = shizukuManager.liveState.value
        val detail = "pingBinder=${state.binderAlive}, preV11=${state.preV11}, " +
            "perm=${state.permissionGranted}, svc=${state.userServiceConnected}"

        return when (readyResult) {
            is ShizukuReadyResult.Connected -> null
            ShizukuReadyResult.NotInstalled -> VerificationItem(
                featureKey = featureKey,
                status = VerificationStatus.FAILED,
                reason = shizukuManager.formatString(R.string.shizuku_not_installed),
                detail = detail,
                fixAction = VerificationFixAction.INSTALL_OR_OPEN_SHIZUKU
            )
            ShizukuReadyResult.BinderNotReceived -> VerificationItem(
                featureKey = featureKey,
                status = VerificationStatus.FAILED,
                reason = shizukuManager.formatString(R.string.shizuku_binder_not_received),
                detail = state.lastException ?: detail,
                fixAction = VerificationFixAction.OPEN_SHIZUKU_APP
            )
            ShizukuReadyResult.PreV11Unsupported -> VerificationItem(
                featureKey = featureKey,
                status = VerificationStatus.FAILED,
                reason = shizukuManager.formatString(R.string.shizuku_pre_v11_error),
                detail = detail,
                fixAction = VerificationFixAction.OPEN_SHIZUKU_APP
            )
            ShizukuReadyResult.PermissionMissing -> VerificationItem(
                featureKey = featureKey,
                status = VerificationStatus.FAILED,
                reason = shizukuManager.formatString(R.string.shizuku_permission_missing_error),
                detail = detail,
                fixAction = VerificationFixAction.REQUEST_SHIZUKU_PERMISSION
            )
            is ShizukuReadyResult.BindFailed -> VerificationItem(
                featureKey = featureKey,
                status = VerificationStatus.FAILED,
                reason = shizukuManager.formatString(
                    R.string.shizuku_userservice_bind_failed,
                    readyResult.reason
                ),
                detail = detail,
                fixAction = VerificationFixAction.RECHECK_SHIZUKU
            )
        }
    }

    fun fromThrowable(
        featureKey: String,
        throwable: Throwable,
        shizukuManager: ShizukuManager
    ): VerificationItem {
        return when (throwable) {
            is ShizukuNotInstalledException -> toVerificationItem(
                featureKey,
                ShizukuReadyResult.NotInstalled,
                shizukuManager
            )!!
            is ShizukuBinderNotReceivedException -> toVerificationItem(
                featureKey,
                ShizukuReadyResult.BinderNotReceived,
                shizukuManager
            )!!
            is ShizukuPreV11Exception -> toVerificationItem(
                featureKey,
                ShizukuReadyResult.PreV11Unsupported,
                shizukuManager
            )!!
            is ShizukuPermissionMissingException -> toVerificationItem(
                featureKey,
                ShizukuReadyResult.PermissionMissing,
                shizukuManager
            )!!
            else -> VerificationItem(
                featureKey = featureKey,
                status = VerificationStatus.FAILED,
                reason = shizukuManager.formatString(
                    R.string.shizuku_command_failed,
                    throwable.message?.takeIf { it.isNotBlank() } ?: throwable.javaClass.simpleName
                ),
                fixAction = VerificationFixAction.NONE_RETRY
            )
        }
    }

    fun fromCommandFailure(
        featureKey: String,
        exec: ShellExecResult,
        shizukuManager: ShizukuManager
    ): VerificationItem {
        val output = listOf(exec.stderr.trim(), exec.stdout.trim())
            .filter { it.isNotBlank() }
            .joinToString(" | ")
            .ifBlank { "exitCode=${exec.exitCode}" }
        return VerificationItem(
            featureKey = featureKey,
            status = VerificationStatus.FAILED,
            reason = shizukuManager.formatString(R.string.shizuku_command_failed, output),
            detail = "exitCode=${exec.exitCode}",
            fixAction = VerificationFixAction.NONE_RETRY
        )
    }
}
