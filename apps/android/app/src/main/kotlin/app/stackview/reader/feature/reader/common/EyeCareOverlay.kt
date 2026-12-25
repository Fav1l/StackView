package app.stackview.reader.feature.reader.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Paint
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Full-screen, non-touchable warm filter in its own overlay window (SYSTEM_ALERT_WINDOW).
 * iReader-style eye-care: temperature tint + blue-light filter strength + backlight dim.
 */
private class EyeCareTintView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var tint = Color.rgb(255, 170, 105)
    private var tintAlpha = 0
    private var dimAlpha = 0

    fun update(settings: EyeCareSettings) {
        tint = colorForKelvin(settings.temperatureK)
        // Blue-light filter = tint strength. Backlight dim is a black veil on top.
        tintAlpha = ((settings.blueFilterPct.coerceIn(0, 80) / 100f) * 0.55f * 255).toInt()
        dimAlpha = ((settings.backlightDimPct.coerceIn(0, 40) / 100f) * 0.7f * 255).toInt()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (tintAlpha > 0) {
            paint.color = Color.argb(tintAlpha, Color.red(tint), Color.green(tint), Color.blue(tint))
            canvas.drawRect(0f, 0f, w, h, paint)
        }
        if (dimAlpha > 0) {
            paint.color = Color.argb(dimAlpha, 0, 0, 0)
            canvas.drawRect(0f, 0f, w, h, paint)
        }
    }
}

/** Rough black-body colour: enough for a warm reading filter, not a calibrated display transform. */
private fun colorForKelvin(kelvin: Int): Int {
    val temp = kelvin.coerceIn(1000, 6500) / 100f
    val red = if (temp <= 66f) 255f else (329.698727446 * Math.pow(temp - 60.0, -0.1332047592)).toFloat()
    val green = if (temp <= 66f) (99.4708025861 * kotlin.math.ln(temp.toDouble()) - 161.1195681661).toFloat()
        else (288.1221695283 * Math.pow(temp - 60.0, -0.0755148492)).toFloat()
    val blue = if (temp >= 66f) 255f else if (temp <= 19f) 0f else (138.5177312231 * kotlin.math.ln((temp - 10.0).coerceAtLeast(0.1)) - 305.0447927307).toFloat()
    return Color.rgb(red.coerceIn(0f,255f).toInt(), green.coerceIn(0f,255f).toInt(), blue.coerceIn(0f,255f).toInt())
}

internal object EyeCareOverlay {
    private var tintView: EyeCareTintView? = null

    fun apply(context: Context, settings: EyeCareSettings) {
        if (!settings.enabled) { hide(context); return }
        if (!Settings.canDrawOverlays(context)) return
        val app = context.applicationContext
        val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        var view = tintView
        if (view == null) {
            view = EyeCareTintView(app)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_LAYOUT_INSET_DECOR,
                PixelFormat.TRANSLUCENT,
            )
            params.gravity = Gravity.TOP or Gravity.START
            try {
                wm.addView(view, params)
                tintView = view
            } catch (_: Throwable) {
                tintView = null
                return
            }
        }
        view.update(settings)
    }

    fun hide(context: Context) {
        val view = tintView ?: return
        val wm = context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        try { wm.removeView(view) } catch (_: Throwable) {}
        tintView = null
    }
}

@Composable
internal fun EyeCareOverlayEffect(settings: EyeCareSettings) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, settings) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (settings.enabled) EyeCareOverlay.apply(context, settings) else EyeCareOverlay.hide(context)
                Lifecycle.Event.ON_STOP -> EyeCareOverlay.hide(context)
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        if (settings.enabled) EyeCareOverlay.apply(context, settings) else EyeCareOverlay.hide(context)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            EyeCareOverlay.hide(context)
        }
    }
}
