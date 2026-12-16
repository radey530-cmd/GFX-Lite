package com.example.ui.info

import android.Manifest
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.GfxPreferencesRepository
import com.example.data.shizuku.ShizukuManager
import com.example.data.shizuku.ShizukuStatus
import com.example.data.telemetry.DeviceTelemetryCollector
import com.example.data.usage.PlayTimeTracker
import com.example.domain.engine.CmdGameCapabilities
import com.example.domain.engine.LightModeApplier
import com.example.domain.engine.VerificationStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import javax.inject.Inject
import kotlin.math.roundToInt

enum class PermissionStateBadge {
    GRANTED,
    DENIED,
    NOT_REQUIRED
}

data class PermissionsUiState(
    val notifBadge: PermissionStateBadge = PermissionStateBadge.DENIED,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val dndBadge: PermissionStateBadge = PermissionStateBadge.DENIED,
    val usageBadge: PermissionStateBadge = PermissionStateBadge.DENIED,
    val exactAlarmBadge: PermissionStateBadge = PermissionStateBadge.NOT_REQUIRED,
    val overlayBadge: PermissionStateBadge = PermissionStateBadge.DENIED,
    val writeSettingsBadge: PermissionStateBadge = PermissionStateBadge.DENIED,
    val batteryOptBadge: PermissionStateBadge = PermissionStateBadge.DENIED,
    val writeSecureBadge: PermissionStateBadge = PermissionStateBadge.DENIED,
    val showWirelessGuide: Boolean = false,
    val lastGrantMessage: String? = null
)

@HiltViewModel
class PermissionsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shizukuManager: ShizukuManager,
    private val playTimeTracker: PlayTimeTracker
) : ViewModel() {

    private val _uiState = MutableStateFlow(PermissionsUiState())
    val uiState: StateFlow<PermissionsUiState> = _uiState.asStateFlow()

    fun refresh() {
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED
            ) PermissionStateBadge.GRANTED else PermissionStateBadge.DENIED
        } else {
            PermissionStateBadge.NOT_REQUIRED
        }

        val shizuku = shizukuManager.refreshStatus()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dnd = if (nm?.isNotificationPolicyAccessGranted == true) {
            PermissionStateBadge.GRANTED
        } else {
            PermissionStateBadge.DENIED
        }

        val usage = if (playTimeTracker.hasUsageAccess()) {
            PermissionStateBadge.GRANTED
        } else {
            PermissionStateBadge.DENIED
        }

        val exactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            if (am?.canScheduleExactAlarms() == true) {
                PermissionStateBadge.GRANTED
            } else {
                PermissionStateBadge.NOT_REQUIRED
            }
        } else {
            PermissionStateBadge.NOT_REQUIRED
        }

        val overlay = if (Settings.canDrawOverlays(context)) {
            PermissionStateBadge.GRANTED
        } else {
            PermissionStateBadge.DENIED
        }

        val writeSettings = if (Settings.System.canWrite(context)) {
            PermissionStateBadge.GRANTED
        } else {
            PermissionStateBadge.DENIED
        }

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryOpt = if (pm?.isIgnoringBatteryOptimizations(context.packageName) == true) {
            PermissionStateBadge.GRANTED
        } else {
            PermissionStateBadge.DENIED
        }

        val writeSecure = if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_SECURE_SETTINGS
            ) == PackageManager.PERMISSION_GRANTED
        ) PermissionStateBadge.GRANTED else PermissionStateBadge.DENIED

        _uiState.update {
            it.copy(
                notifBadge = notifGranted,
                shizukuStatus = shizuku,
                dndBadge = dnd,
                usageBadge = usage,
                exactAlarmBadge = exactAlarm,
                overlayBadge = overlay,
                writeSettingsBadge = writeSettings,
                batteryOptBadge = batteryOpt,
                writeSecureBadge = writeSecure
            )
        }
    }

    fun handleShizukuAction() {
        when (shizukuManager.refreshStatus()) {
            ShizukuStatus.NOT_INSTALLED -> shizukuManager.openShizukuAppOrStore()
            ShizukuStatus.NOT_RUNNING -> _uiState.update { it.copy(showWirelessGuide = true) }
            ShizukuStatus.NO_PERMISSION -> shizukuManager.requestPermission()
            ShizukuStatus.READY -> refresh()
        }
    }

    fun openShizukuApp() {
        shizukuManager.openShizukuAppOrStore()
    }

    fun dismissWirelessGuide() {
        _uiState.update { it.copy(showWirelessGuide = false) }
    }

    fun grantWriteSecureViaShizuku() {
        if (shizukuManager.refreshStatus() != ShizukuStatus.READY) {
            handleShizukuAction()
            return
        }
        viewModelScope.launch {
            val res = shizukuManager.execShell(
                "pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"
            )
            val msg = res.fold(
                onSuccess = { exec ->
                    if (exec.isSuccess) "OK" else exec.stderr.ifBlank { "Exit ${exec.exitCode}" }
                },
                onFailure = { it.message ?: "Error" }
            )
            refresh()
            _uiState.update { it.copy(lastGrantMessage = msg) }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(lastGrantMessage = null) }
    }
}

data class CapabilityFeatureEntry(
    val featureKey: String,
    val status: VerificationStatus,
    val detail: String
)

data class CapabilityReportUiState(
    val isScanning: Boolean = true,
    val supportedRefreshRatesHz: List<Int> = emptyList(),
    val activeRefreshHz: Int = 60,
    val glEsVersion: String = "—",
    val gpuRenderer: String = "—",
    val vulkanSupported: Boolean = false,
    val vulkanVersionLabel: String = "—",
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_INSTALLED,
    val cmdGameCapabilities: CmdGameCapabilities = CmdGameCapabilities(),
    val featureMatrix: List<CapabilityFeatureEntry> = emptyList()
)

@HiltViewModel
class CapabilitiesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shizukuManager: ShizukuManager,
    private val lightModeApplier: LightModeApplier,
    private val playTimeTracker: PlayTimeTracker,
    private val telemetryCollector: DeviceTelemetryCollector
) : ViewModel() {

    private val _uiState = MutableStateFlow(CapabilityReportUiState())
    val uiState: StateFlow<CapabilityReportUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true) }
            val result = withContext(Dispatchers.IO) {
                val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
                val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
                val rates = display?.supportedModes
                    ?.map { it.refreshRate.roundToInt() }
                    ?.distinct()
                    ?.sorted()
                    .orEmpty()
                val activeHz = display?.refreshRate?.roundToInt() ?: 60

                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val glesVer = runCatching { am?.deviceConfigurationInfo?.glEsVersion }.getOrNull() ?: "—"
                val eglRenderer = queryEglRenderer() ?: "—"

                val pm = context.packageManager
                val hasVulkan = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
                val vulkanVerInt = pm.systemAvailableFeatures
                    .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
                    ?.version ?: 0
                val vulkanLabel = if (hasVulkan && vulkanVerInt > 0) {
                    val major = (vulkanVerInt ushr 22) and 0x3FF
                    val minor = (vulkanVerInt ushr 12) and 0x3FF
                    val patch = vulkanVerInt and 0xFFF
                    "$major.$minor.$patch"
                } else if (hasVulkan) {
                    "1.0+"
                } else {
                    "—"
                }

                val shizuku = shizukuManager.refreshStatus()
                val cmdCaps = if (shizuku == ShizukuStatus.READY) {
                    lightModeApplier.detectCapabilities()
                } else {
                    CmdGameCapabilities()
                }

                val shizukuReader: (suspend (String) -> String?)? =
                    if (shizuku == ShizukuStatus.READY) {
                        { path -> shizukuManager.readTextFile(path) }
                    } else null
                val cpuGhz = telemetryCollector.readCpuFrequencyGhz(shizukuReader)
                val hasUsage = playTimeTracker.hasUsageAccess()

                val matrix = listOf(
                    CapabilityFeatureEntry(
                        featureKey = "light_mode",
                        status = when {
                            shizuku != ShizukuStatus.READY -> VerificationStatus.NOT_VERIFIED
                            cmdCaps.supportsGameCommand && (cmdCaps.supportsDownscale || cmdCaps.supportsFps) ->
                                VerificationStatus.APPLIED
                            else -> VerificationStatus.UNSUPPORTED
                        },
                        detail = if (shizuku == ShizukuStatus.READY) {
                            "downscale=${cmdCaps.supportsDownscale}, fps=${cmdCaps.supportsFps}"
                        } else {
                            shizuku.name
                        }
                    ),
                    CapabilityFeatureEntry(
                        featureKey = "texture",
                        status = if (shizuku == ShizukuStatus.READY) {
                            VerificationStatus.APPLIED
                        } else {
                            VerificationStatus.NOT_VERIFIED
                        },
                        detail = "PNG/JPG/WEBP + SHA-256"
                    ),
                    CapabilityFeatureEntry(
                        featureKey = "booster",
                        status = VerificationStatus.APPLIED,
                        detail = "FGS + PowerManager Thermal"
                    ),
                    CapabilityFeatureEntry(
                        featureKey = "framestats",
                        status = if (shizuku == ShizukuStatus.READY) {
                            VerificationStatus.APPLIED
                        } else {
                            VerificationStatus.NOT_VERIFIED
                        },
                        detail = "dumpsys gfxinfo / SurfaceFlinger"
                    ),
                    CapabilityFeatureEntry(
                        featureKey = "playtime",
                        status = if (hasUsage) VerificationStatus.APPLIED else VerificationStatus.NOT_VERIFIED,
                        detail = "UsageEvents"
                    ),
                    CapabilityFeatureEntry(
                        featureKey = "cpufreq",
                        status = if (cpuGhz != null) VerificationStatus.APPLIED else VerificationStatus.NOT_VERIFIED,
                        detail = cpuGhz?.let { String.format(java.util.Locale.US, "%.2f GHz", it) } ?: "SELinux /sys"
                    )
                )

                CapabilityReportUiState(
                    isScanning = false,
                    supportedRefreshRatesHz = rates,
                    activeRefreshHz = activeHz,
                    glEsVersion = glesVer,
                    gpuRenderer = eglRenderer,
                    vulkanSupported = hasVulkan,
                    vulkanVersionLabel = vulkanLabel,
                    shizukuStatus = shizuku,
                    cmdGameCapabilities = cmdCaps,
                    featureMatrix = matrix
                )
            }
            _uiState.value = result
        }
    }

    private fun queryEglRenderer(): String? = runCatching {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) return null
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
        val attribList = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, attribList, 0, configs, 0, 1, numConfigs, 0) ||
            numConfigs[0] <= 0 || configs[0] == null
        ) {
            EGL14.eglTerminate(display)
            return null
        }
        val pbufferAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        val surface = EGL14.eglCreatePbufferSurface(display, configs[0], pbufferAttribs, 0)
        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        val ctx = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        EGL14.eglMakeCurrent(display, surface, surface, ctx)
        val renderer = GLES20.glGetString(GLES20.GL_RENDERER)
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, surface)
        EGL14.eglDestroyContext(display, ctx)
        EGL14.eglTerminate(display)
        renderer
    }.getOrNull()
}

@HiltViewModel
class AboutBackupViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefsRepo: GfxPreferencesRepository
) : ViewModel() {

    fun exportToUri(uri: Uri, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val (jsonString, count) = prefsRepo.exportSettingsJson()
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        OutputStreamWriter(stream, Charsets.UTF_8).use { writer ->
                            writer.write(jsonString)
                        }
                    } ?: error("Cannot open output stream")
                    count
                }
            }
            onResult(res)
        }
    }

    fun importFromUri(uri: Uri, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                        InputStreamReader(stream, Charsets.UTF_8).use { it.readText() }
                    } ?: error("Cannot open input stream")
                    prefsRepo.importSettingsJson(raw).getOrThrow()
                }
            }
            onResult(res)
        }
    }
}
