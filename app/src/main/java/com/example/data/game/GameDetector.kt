package com.example.data.game

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.example.core.AppConfig
import com.example.domain.model.GameSettings
import com.example.domain.model.InstalledGame
import com.example.domain.model.LauncherAppEntry
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GameDetector @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val pm: PackageManager = context.packageManager

    suspend fun loadTrackedGames(
        customPackages: Set<String>,
        settingsMap: Map<String, GameSettings>,
        playTimeMap: Map<String, Long>
    ): List<InstalledGame> = withContext(Dispatchers.IO) {
        val orderedTargets = (AppConfig.PRESET_PACKAGES + customPackages).distinct()
        val result = mutableListOf<InstalledGame>()

        for (pkg in orderedTargets) {
            val pkgInfo = getPackageInfoOrNull(pkg) ?: continue
            val appInfo = pkgInfo.applicationInfo ?: continue
            val label = pm.getApplicationLabel(appInfo).toString().ifBlank { pkg }
            val iconBitmap = runCatching {
                drawableToBitmap(pm.getApplicationIcon(appInfo), 192)
            }.getOrNull()

            val versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo)
            val versionName = pkgInfo.versionName ?: ""
            val lastUpdateTime = pkgInfo.lastUpdateTime
            val settings = settingsMap[pkg] ?: GameSettings(packageName = pkg)
            val needsReapply = settings.appliedVersionCode > 0L && (
                versionCode != settings.appliedVersionCode ||
                    lastUpdateTime != settings.appliedLastUpdateTime
                )

            result += InstalledGame(
                packageName = pkg,
                displayName = label,
                versionName = versionName,
                versionCode = versionCode,
                lastUpdateTime = lastUpdateTime,
                iconBitmap = iconBitmap,
                isPresetTarget = pkg in AppConfig.PRESET_PACKAGES,
                playTimeMs = playTimeMap[pkg] ?: 0L,
                settings = settings,
                needsReapplyAfterUpdate = needsReapply
            )
        }
        result
    }

    suspend fun queryInstalledLauncherApps(
        excludePackages: Set<String>
    ): List<LauncherAppEntry> = withContext(Dispatchers.IO) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0L)
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val seen = HashSet<String>()
        val entries = mutableListOf<LauncherAppEntry>()
        for (info in resolveInfos) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == context.packageName || pkg in excludePackages || !seen.add(pkg)) continue
            val label = info.loadLabel(pm).toString().ifBlank { pkg }
            val icon = runCatching {
                drawableToBitmap(info.loadIcon(pm), 128)
            }.getOrNull()
            entries += LauncherAppEntry(
                packageName = pkg,
                displayName = label,
                iconBitmap = icon
            )
        }
        entries.sortedBy { it.displayName.lowercase() }
    }

    fun launchGame(packageName: String): Result<Unit> {
        return runCatching {
            val launchIntent = pm.getLaunchIntentForPackage(packageName)
                ?: throw IllegalStateException("No launch activity found for $packageName")
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        }
    }

    private fun getPackageInfoOrNull(packageName: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable, targetSizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val bmp = drawable.bitmap
            return if (bmp.width > targetSizePx || bmp.height > targetSizePx) {
                Bitmap.createScaledBitmap(bmp, targetSizePx, targetSizePx, true)
            } else {
                bmp
            }
        }
        val width = drawable.intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(targetSizePx) ?: targetSizePx
        val height = drawable.intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(targetSizePx) ?: targetSizePx
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}
