package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.preferences.GfxPreferencesRepository
import com.example.data.usage.PlayTimeTracker
import com.example.domain.engine.FrameStatsCollector
import com.example.domain.engine.LightModeApplier
import com.example.domain.engine.VerificationStatus
import com.example.domain.model.GameSettings
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class GameBoosterService : Service() {

    companion object {
        const val ACTION_START_SESSION = "com.example.action.BOOSTER_START"
        const val ACTION_STOP_SESSION = "com.example.action.BOOSTER_STOP"
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_GAME_NAME = "extra_game_name"
        const val EXTRA_BASE_RES = "extra_base_res"
        const val EXTRA_FPS_LIMIT = "extra_fps_limit"
        const val EXTRA_LIGHT_ENABLED = "extra_light_enabled"

        private const val CHANNEL_SESSION = "gfx_booster_session"
        private const val CHANNEL_THERMAL = "gfx_thermal_alerts"
        private const val NOTIF_ID_SESSION = 5101
        private const val NOTIF_ID_THERMAL = 5102
    }

    @Inject lateinit var boosterController: BoosterController
    @Inject lateinit var overlayController: BoosterOverlayController
    @Inject lateinit var lightModeApplier: LightModeApplier
    @Inject lateinit var frameStatsCollector: FrameStatsCollector
    @Inject lateinit var playTimeTracker: PlayTimeTracker
    @Inject lateinit var prefsRepo: GfxPreferencesRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeMonitorJob: Job? = null
    private var thermalListenerRegistered = false
    private var isStopping = false

    private var activePackage: String = ""
    private var activeGameName: String = ""
    private var baseResolutionPercent: Int = 70
    private var currentAppliedResolution: Int = 70
    private var activeFpsLimit: Int? = null
    private var lightModeActiveForSession: Boolean = false
    private var thermalGuardEnabled: Boolean = true
    private var awayTicksCount: Int = 0
    private var lastThermalHandledStatus: Int = PowerManager.THERMAL_STATUS_NONE

    private val thermalListener = PowerManager.OnThermalStatusChangedListener { status ->
        serviceScope.launch {
            handleThermalChange(status)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SESSION -> {
                stopAndFinalize(autoStopped = false)
                return START_NOT_STICKY
            }

            ACTION_START_SESSION -> {
                val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
                if (pkg.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val gameName = intent.getStringExtra(EXTRA_GAME_NAME) ?: pkg
                val baseRes = intent.getIntExtra(EXTRA_BASE_RES, 70).coerceIn(50, 90)
                val rawFps = intent.getIntExtra(EXTRA_FPS_LIMIT, -1)
                val fps = if (rawFps > 0) rawFps else null
                val lightEnabled = intent.getBooleanExtra(EXTRA_LIGHT_ENABLED, false)

                startForegroundSession(
                    packageName = pkg,
                    gameName = gameName,
                    baseRes = baseRes,
                    fpsLimit = fps,
                    lightEnabled = lightEnabled
                )
            }
        }
        return START_STICKY
    }

    private fun startForegroundSession(
        packageName: String,
        gameName: String,
        baseRes: Int,
        fpsLimit: Int?,
        lightEnabled: Boolean
    ) {
        isStopping = false
        activePackage = packageName
        activeGameName = gameName
        baseResolutionPercent = baseRes
        currentAppliedResolution = baseRes
        activeFpsLimit = fpsLimit
        lightModeActiveForSession = lightEnabled
        awayTicksCount = 0

        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val initialThermal = runCatching {
            powerManager?.currentThermalStatus ?: PowerManager.THERMAL_STATUS_NONE
        }.getOrDefault(PowerManager.THERMAL_STATUS_NONE)
        lastThermalHandledStatus = initialThermal

        val initialNotif = buildSessionNotification(
            gameName = gameName,
            packageName = packageName,
            resolutionPercent = baseRes,
            thermalStatus = initialThermal,
            dndActive = false
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIF_ID_SESSION,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID_SESSION, initialNotif)
        }

        serviceScope.launch {
            val stored = prefsRepo.stateFlow.first()
            thermalGuardEnabled = stored.thermalAutoDownscaleEnabled
            val dndApplied = boosterController.applyDndIfAllowed(stored.boosterDndEnabled)
            val overlayStarted = if (stored.overlayHudEnabled) {
                overlayController.show {
                    boosterController.setOverlayActiveState(active = false, revokedUnexpectedly = true)
                    serviceScope.launch { prefsRepo.setOverlayHudEnabled(false) }
                }
            } else {
                false
            }

            boosterController.beginSessionState(
                packageName = packageName,
                gameDisplayName = gameName,
                baseResolutionPercent = baseRes,
                initialThermalStatus = initialThermal,
                dndEnabled = dndApplied,
                overlayActive = overlayStarted
            )

            updateSessionNotification(dndApplied)
            requestTileRefresh()
            registerThermalListener()
            startActiveGameWatchdog()
        }
    }

    private fun registerThermalListener() {
        if (thermalListenerRegistered) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            pm.addThermalStatusListener(mainExecutor, thermalListener)
            thermalListenerRegistered = true
        }
    }

    private fun unregisterThermalListener() {
        if (!thermalListenerRegistered) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            pm.removeThermalStatusListener(thermalListener)
        }
        thermalListenerRegistered = false
    }

    private suspend fun handleThermalChange(status: Int) {
        if (isStopping || activePackage.isBlank()) return
        boosterController.updateThermalOnly(status)

        if (!thermalGuardEnabled) {
            updateSessionNotification(boosterController.sessionState.value.dndApplied)
            return
        }

        val thermalLabel = boosterController.thermalLabel(status)

        if (status >= PowerManager.THERMAL_STATUS_MODERATE) {
            val nextRes = (currentAppliedResolution - 5).coerceAtLeast(50)
            if (nextRes < currentAppliedResolution) {
                val applied = applyResolutionUpdate(nextRes)
                if (applied) {
                    currentAppliedResolution = nextRes
                    val msg = getString(R.string.booster_thermal_downscale_notif, nextRes, thermalLabel)
                    boosterController.updateThermalProgress(status, nextRes, msg)
                    postThermalAlert(msg)
                } else if (lastThermalHandledStatus < PowerManager.THERMAL_STATUS_MODERATE) {
                    val msg = getString(R.string.booster_thermal_unsupported, thermalLabel)
                    boosterController.updateThermalProgress(status, currentAppliedResolution, msg)
                    postThermalAlert(msg)
                }
            }
        } else if (status == PowerManager.THERMAL_STATUS_NONE || status == PowerManager.THERMAL_STATUS_LIGHT) {
            if (currentAppliedResolution < baseResolutionPercent) {
                val applied = applyResolutionUpdate(baseResolutionPercent)
                if (applied) {
                    currentAppliedResolution = baseResolutionPercent
                    val msg = getString(
                        R.string.booster_thermal_restored_notif,
                        thermalLabel,
                        baseResolutionPercent
                    )
                    boosterController.updateThermalProgress(status, baseResolutionPercent, msg)
                    postThermalAlert(msg)
                }
            }
        }

        lastThermalHandledStatus = status
        updateSessionNotification(boosterController.sessionState.value.dndApplied)
    }

    private suspend fun applyResolutionUpdate(targetPercent: Int): Boolean {
        if (!lightModeActiveForSession) return false
        val tempSettings = GameSettings(
            packageName = activePackage,
            lightModeEnabled = true,
            resolutionPercent = targetPercent,
            fpsLimit = activeFpsLimit
        )
        val result = lightModeApplier.applyAndVerify(activePackage, tempSettings)
        return result.status == VerificationStatus.APPLIED || result.status == VerificationStatus.PARTIAL
    }

    private fun startActiveGameWatchdog() {
        activeMonitorJob?.cancel()
        activeMonitorJob = serviceScope.launch {
            while (isActive && !isStopping) {
                delay(15_000L)
                if (!playTimeTracker.hasUsageAccess()) continue
                val startedAt = boosterController.sessionState.value.startedAtMs
                // Allow initial 45s launch grace period before checking if user exited game
                if (System.currentTimeMillis() - startedAt < 45_000L) continue

                val foregroundPkg = detectRecentForegroundPackage()
                if (foregroundPkg != null &&
                    foregroundPkg != activePackage &&
                    foregroundPkg != packageName &&
                    !foregroundPkg.contains("systemui")
                ) {
                    awayTicksCount += 1
                    if (awayTicksCount >= 2) {
                        stopAndFinalize(autoStopped = true)
                        break
                    }
                } else if (foregroundPkg == activePackage) {
                    awayTicksCount = 0
                }
            }
        }
    }

    private fun detectRecentForegroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(now - 35_000L, now) }.getOrNull() ?: return null
        val ev = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTs = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            if (ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED && ev.timeStamp >= latestTs) {
                latestTs = ev.timeStamp
                latestPkg = ev.packageName
            }
        }
        return latestPkg
    }

    private fun stopAndFinalize(autoStopped: Boolean) {
        if (isStopping) return
        isStopping = true
        activeMonitorJob?.cancel()
        unregisterThermalListener()
        overlayController.hide()
        boosterController.restoreDndIfApplied()

        serviceScope.launch {
            if (lightModeActiveForSession && currentAppliedResolution < baseResolutionPercent) {
                applyResolutionUpdate(baseResolutionPercent)
            }
            val fpsReport = if (activePackage.isNotBlank()) {
                frameStatsCollector.collectForPackage(activePackage)
            } else {
                com.example.domain.model.FpsMetricsReport()
            }
            val endMsg = getString(
                if (autoStopped) R.string.booster_timeline_auto_ended else R.string.booster_timeline_ended
            )
            boosterController.finalizeSession(endMsg, fpsReport)
            requestTileRefresh()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun updateSessionNotification(dndActive: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val notif = buildSessionNotification(
            gameName = activeGameName,
            packageName = activePackage,
            resolutionPercent = currentAppliedResolution,
            thermalStatus = boosterController.sessionState.value.currentThermalStatus,
            dndActive = dndActive
        )
        runCatching { nm.notify(NOTIF_ID_SESSION, notif) }
    }

    private fun postThermalAlert(message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notif = NotificationCompat.Builder(this, CHANNEL_THERMAL)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle(activeGameName.ifBlank { getString(R.string.app_name) })
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIF_ID_THERMAL, notif) }
    }

    private fun buildSessionNotification(
        gameName: String,
        packageName: String,
        resolutionPercent: Int,
        thermalStatus: Int,
        dndActive: Boolean
    ): Notification {
        val openGameIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        } ?: Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

        val openGamePending = PendingIntent.getActivity(
            this,
            101,
            openGameIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val openAppPending = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopPending = PendingIntent.getService(
            this,
            102,
            Intent(this, GameBoosterService::class.java).apply {
                action = ACTION_STOP_SESSION
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val thermalText = boosterController.thermalLabel(thermalStatus)
        val dndText = getString(if (dndActive) R.string.booster_dnd_on else R.string.booster_dnd_off)

        return NotificationCompat.Builder(this, CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle(getString(R.string.booster_notif_title, gameName))
            .setContentText(getString(R.string.booster_notif_body, resolutionPercent, thermalText, dndText))
            .setContentIntent(openAppPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, getString(R.string.booster_action_open_game), openGamePending)
            .addAction(0, getString(R.string.booster_action_stop), stopPending)
            .build()
    }

    private fun ensureNotificationChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val sessionChannel = NotificationChannel(
            CHANNEL_SESSION,
            getString(R.string.booster_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.booster_channel_desc)
        }
        val thermalChannel = NotificationChannel(
            CHANNEL_THERMAL,
            getString(R.string.booster_thermal_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.booster_thermal_channel_desc)
        }
        nm.createNotificationChannel(sessionChannel)
        nm.createNotificationChannel(thermalChannel)
    }

    private fun requestTileRefresh() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, GfxQuickSettingsTileService::class.java)
            )
        }
    }

    override fun onDestroy() {
        activeMonitorJob?.cancel()
        unregisterThermalListener()
        overlayController.hide()
        boosterController.restoreDndIfApplied()
        serviceScope.cancel()
        super.onDestroy()
    }
}
