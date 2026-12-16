package com.example.data.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlayTimeTracker @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    suspend fun collectIncrementalPlayTime(
        trackedPackages: Set<String>,
        firstRunTimestampMs: Long,
        lastScannedMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Map<String, Long> = withContext(Dispatchers.IO) {
        if (!hasUsageAccess() || trackedPackages.isEmpty()) return@withContext emptyMap()
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext emptyMap()

        val startMs = maxOf(firstRunTimestampMs, lastScannedMs)
        if (nowMs <= startMs) return@withContext emptyMap()

        val events = runCatching {
            usageStatsManager.queryEvents(startMs, nowMs)
        }.getOrNull() ?: return@withContext emptyMap()

        val activeStarts = mutableMapOf<String, Long>()
        val totals = mutableMapOf<String, Long>()
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            if (pkg !in trackedPackages) continue

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (!activeStarts.containsKey(pkg)) {
                        activeStarts[pkg] = event.timeStamp
                    }
                }

                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val resumedAt = activeStarts.remove(pkg)
                    if (resumedAt != null && event.timeStamp > resumedAt) {
                        totals[pkg] = (totals[pkg] ?: 0L) + (event.timeStamp - resumedAt)
                    }
                }
            }
        }

        // Note: any currently active session without PAUSED yet will be captured on the next scan
        totals
    }
}
