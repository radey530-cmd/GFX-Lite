package com.example.data.telemetry

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class BatterySnapshot(
    val percent: Int?,
    val tempCelsius: Float?
)

@Singleton
class DeviceTelemetryCollector @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun readBatterySnapshot(): BatterySnapshot {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return BatterySnapshot(null, null)

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        } else {
            null
        }

        val rawTemp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val tempCelsius = if (rawTemp != Int.MIN_VALUE && rawTemp > -200 && rawTemp < 1500) {
            rawTemp / 10f
        } else {
            null
        }

        return BatterySnapshot(percent = percent, tempCelsius = tempCelsius)
    }

    suspend fun readCpuFrequencyGhz(
        shizukuCatReader: (suspend (String) -> String?)? = null
    ): Float? = withContext(Dispatchers.IO) {
        val cpuDir = File("/sys/devices/system/cpu")
        val coreDirs = runCatching {
            cpuDir.listFiles { file ->
                file.isDirectory && file.name.matches(Regex("cpu\\d+"))
            }?.sortedBy { it.name.removePrefix("cpu").toIntOrNull() ?: 0 }
        }.getOrNull().orEmpty()

        val freqValuesKhz = mutableListOf<Long>()
        val targetPaths = if (coreDirs.isNotEmpty()) {
            coreDirs.map { "${it.absolutePath}/cpufreq/scaling_cur_freq" }
        } else {
            (0..7).map { "/sys/devices/system/cpu/cpu$it/cpufreq/scaling_cur_freq" }
        }

        for (path in targetPaths) {
            val file = File(path)
            val directVal = runCatching {
                if (file.canRead()) file.readText().trim().toLongOrNull() else null
            }.getOrNull()
            if (directVal != null && directVal > 0L) {
                freqValuesKhz += directVal
            }
        }

        if (freqValuesKhz.isEmpty() && shizukuCatReader != null) {
            for (path in targetPaths) {
                val remoteVal = runCatching {
                    shizukuCatReader(path)?.trim()?.toLongOrNull()
                }.getOrNull()
                if (remoteVal != null && remoteVal > 0L) {
                    freqValuesKhz += remoteVal
                }
            }
        }

        if (freqValuesKhz.isEmpty()) {
            null
        } else {
            val avgKhz = freqValuesKhz.average()
            (avgKhz / 1_000_000.0).toFloat()
        }
    }

    suspend fun measureDnsPingMedianMs(): Float? = withContext(Dispatchers.IO) {
        val samples = mutableListOf<Float>()
        repeat(3) {
            val elapsedMs = runCatching {
                Socket().use { socket ->
                    val startNs = System.nanoTime()
                    socket.connect(InetSocketAddress("1.1.1.1", 53), 1500)
                    val endNs = System.nanoTime()
                    (endNs - startNs) / 1_000_000f
                }
            }.getOrNull()
            if (elapsedMs != null && elapsedMs >= 0f) {
                samples += elapsedMs
            }
        }
        if (samples.isEmpty()) {
            null
        } else {
            samples.sort()
            val mid = samples.size / 2
            if (samples.size % 2 == 1) {
                samples[mid]
            } else {
                (samples[mid - 1] + samples[mid]) / 2f
            }
        }
    }

    suspend fun runCpuMicroBenchmark300ms(): Double = withContext(Dispatchers.Default) {
        val durationNs = 300_000_000L
        val startNs = System.nanoTime()
        var iterations = 0L
        var accInt = 0x13579BDF.toLong()
        var accDouble = 1.0001

        while (System.nanoTime() - startNs < durationNs) {
            // Fixed work chunk per loop iteration to keep timer overhead minimal
            for (i in 0 until 256) {
                accInt = (accInt * 1664525L + 1013904223L) xor (accInt ushr 13)
                accDouble += sqrt((accInt and 0xFFFFL).toDouble() + 1.0) * 0.0001
            }
            iterations += 256L
        }

        val elapsedMs = ((System.nanoTime() - startNs).coerceAtLeast(1L)) / 1_000_000.0
        // Tie accumulator into result minimally to prevent dead-code elimination
        val guard = if (accDouble > 0.0) 1.0 else 0.999999
        (iterations.toDouble() / elapsedMs) * guard
    }

    fun computePerformanceIndexPercent(currentScore: Double, baselineScore: Double): Int {
        if (baselineScore <= 0.0) return 100
        return ((currentScore / baselineScore) * 100.0).roundToInt().coerceAtLeast(1)
    }
}
