package com.example.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.R
import com.example.data.game.GameDetector
import com.example.data.preferences.GfxPreferencesRepository
import com.example.domain.model.GameSettings
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class GfxQuickSettingsTileService : TileService() {

    @Inject lateinit var boosterController: BoosterController
    @Inject lateinit var prefsRepo: GfxPreferencesRepository
    @Inject lateinit var gameDetector: GameDetector

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        tileScope.launch {
            val session = boosterController.sessionState.value
            val tile = qsTile ?: return@launch
            if (session.isActive) {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.tile_booster_label)
                tile.subtitle = session.gameDisplayName
            } else {
                val stored = prefsRepo.stateFlow.first()
                val games = gameDetector.loadTrackedGames(
                    customPackages = stored.customPackages,
                    settingsMap = stored.gameSettings,
                    playTimeMap = stored.playTimeMs
                )
                val target = games.firstOrNull { it.packageName == stored.selectedPackage } ?: games.firstOrNull()
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.tile_booster_label)
                tile.subtitle = target?.displayName
            }
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val session = boosterController.sessionState.value
        if (session.isActive) {
            boosterController.stopBoosterSession()
            qsTile?.let { tile ->
                tile.state = Tile.STATE_INACTIVE
                tile.updateTile()
            }
            return
        }

        tileScope.launch {
            val stored = prefsRepo.stateFlow.first()
            val games = gameDetector.loadTrackedGames(
                customPackages = stored.customPackages,
                settingsMap = stored.gameSettings,
                playTimeMap = stored.playTimeMs
            )
            val target = games.firstOrNull { it.packageName == stored.selectedPackage } ?: games.firstOrNull()
            if (target == null) {
                val appIntent = Intent(this@GfxQuickSettingsTileService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchCollapsed(appIntent)
                return@launch
            }

            val settings = stored.gameSettings[target.packageName] ?: GameSettings(packageName = target.packageName)
            boosterController.startBoosterSession(
                packageName = target.packageName,
                gameDisplayName = target.displayName,
                settings = settings
            )

            qsTile?.let { tile ->
                tile.state = Tile.STATE_ACTIVE
                tile.subtitle = target.displayName
                tile.updateTile()
            }

            val launchIntent = packageManager.getLaunchIntentForPackage(target.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            if (launchIntent != null) {
                launchCollapsed(launchIntent)
            }
        }
    }

    private fun launchCollapsed(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this,
                5201,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }
}
