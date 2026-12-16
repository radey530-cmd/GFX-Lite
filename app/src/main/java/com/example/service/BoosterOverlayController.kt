package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.data.telemetry.DeviceTelemetryCollector
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class BoosterOverlayController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val telemetryCollector: DeviceTelemetryCollector
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayView: LinearLayout? = null
    private var textView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var refreshRunnable: Runnable? = null

    fun canDrawOverlay(): Boolean = Settings.canDrawOverlays(context)

    fun show(onRevoked: () -> Unit): Boolean {
        if (!canDrawOverlay()) {
            onRevoked()
            return false
        }
        mainHandler.post {
            if (overlayView != null) return@post
            if (!canDrawOverlay()) {
                onRevoked()
                return@post
            }
            attachOverlayView(onRevoked)
        }
        return true
    }

    fun hide() {
        mainHandler.post {
            refreshRunnable?.let { mainHandler.removeCallbacks(it) }
            refreshRunnable = null
            overlayView?.let { view ->
                runCatching { windowManager?.removeViewImmediate(view) }
            }
            overlayView = null
            textView = null
            layoutParams = null
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachOverlayView(onRevoked: () -> Unit) {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        windowManager = wm

        val density = context.resources.displayMetrics.density
        val padH = (12 * density).roundToInt()
        val padV = (7 * density).roundToInt()

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 18 * density
            setColor(Color.parseColor("#E60E141D"))
            setStroke((1 * density).roundToInt().coerceAtLeast(1), Color.parseColor("#667DD3FC"))
        }

        val label = TextView(context).apply {
            setTextColor(Color.parseColor("#7DD3FC"))
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            text = readStatsLine()
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = bg
            setPadding(padH, padV, padH, padV)
            addView(label)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).roundToInt()
            y = (72 * density).roundToInt()
        }

        var startX = 0
        var startY = 0
        var touchStartX = 0f
        var touchStartY = 0f

        container.setOnTouchListener { _: View, event: MotionEvent ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchStartX).roundToInt()
                    params.y = startY + (event.rawY - touchStartY).roundToInt()
                    runCatching {
                        wm.updateViewLayout(container, params)
                    }.onFailure {
                        hide()
                        onRevoked()
                    }
                    true
                }
                else -> false
            }
        }

        try {
            wm.addView(container, params)
            overlayView = container
            textView = label
            layoutParams = params
            startUpdates(onRevoked)
        } catch (_: Throwable) {
            overlayView = null
            textView = null
            layoutParams = null
            onRevoked()
        }
    }

    private fun startUpdates(onRevoked: () -> Unit) {
        val runnable = object : Runnable {
            override fun run() {
                if (overlayView == null) return
                if (!canDrawOverlay()) {
                    hide()
                    onRevoked()
                    return
                }
                textView?.text = readStatsLine()
                mainHandler.postDelayed(this, 2_000L)
            }
        }
        refreshRunnable = runnable
        mainHandler.postDelayed(runnable, 2_000L)
    }

    private fun readStatsLine(): String {
        val battery = telemetryCollector.readBatterySnapshot()
        val tempStr = battery.tempCelsius?.let { String.format(Locale.US, "%.1f°C", it) } ?: "—°C"
        val batStr = battery.percent?.let { "$it%" } ?: "—%"
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val hz = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate?.roundToInt() ?: 60
        return "$tempStr  •  $batStr  •  ${hz}Hz"
    }
}
