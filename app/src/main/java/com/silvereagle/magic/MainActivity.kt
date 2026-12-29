package com.silvereagle.magic

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.silvereagle.magic.config.AppSettings
import com.silvereagle.magic.ui.CalibrationOverlayDialog
import com.silvereagle.magic.ui.SilverEagleCanvasView
import kotlin.math.abs

/**
 * Transparent full-screen stage activity.
 * Displays the user's real Samsung home-screen wallpaper behind the interactive Silver Eagle.
 */
class MainActivity : AppCompatActivity(), SensorEventListener, SilverEagleCanvasView.Listener {

    private lateinit var settings: AppSettings
    private lateinit var canvasView: SilverEagleCanvasView
    private var sensorManager: SensorManager? = null
    private var gravitySensor: Sensor? = null
    private var accelerometerSensor: Sensor? = null
    private var linearAccelSensor: Sensor? = null

    private var calibrationDialog: CalibrationOverlayDialog? = null
    private var lastSlapMs: Long = 0L

    // Low-pass filter state when falling back to raw accelerometer
    private var filteredGx = 0f
    private var filteredGy = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        settings = AppSettings(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyBackdropMode()
        enableImmersiveFullscreen()

        canvasView = SilverEagleCanvasView(this).apply {
            listener = this@MainActivity
        }
        setContentView(canvasView)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        accelerometerSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        linearAccelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    }

    override fun onResume() {
        super.onResume()
        applyBackdropMode()
        enableImmersiveFullscreen()
        canvasView.applySettings()

        val sm = sensorManager ?: return
        if (gravitySensor != null) {
            sm.registerListener(this, gravitySensor, SensorManager.SENSOR_DELAY_GAME)
        } else if (accelerometerSensor != null) {
            sm.registerListener(this, accelerometerSensor, SensorManager.SENSOR_DELAY_GAME)
        }
        linearAccelSensor?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        canvasView.cancelPendingVolumeTrigger()
        sensorManager?.unregisterListener(this)
    }

    override fun onDestroy() {
        calibrationDialog?.dismiss()
        canvasView.releaseResources()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableImmersiveFullscreen()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (event == null || event.repeatCount == 0) {
                canvasView.onVolumeStealthTrigger()
            }
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            if (event == null || event.repeatCount == 0) {
                canvasView.onVolumeUpDelayedTrigger()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> {
                // Portrait screen coordinates: tilting phone right gives negative sensor X
                val screenAx = -event.values[0]
                val screenAy = event.values[1]
                canvasView.updateGravity(screenAx, screenAy)
            }

            Sensor.TYPE_ACCELEROMETER -> {
                val alpha = 0.82f
                filteredGx = alpha * filteredGx + (1f - alpha) * event.values[0]
                filteredGy = alpha * filteredGy + (1f - alpha) * event.values[1]
                canvasView.updateGravity(-filteredGx, filteredGy)

                // Fallback Z-axis slap detection when no linear acceleration sensor exists
                val linearZ = abs(event.values[2] - 9.81f)
                if (linearZ > 11.5f) {
                    maybeTriggerSlap()
                }
            }

            Sensor.TYPE_LINEAR_ACCELERATION -> {
                // Sharp tap/slap perpendicular to the glass (Z axis spike)
                if (abs(event.values[2]) > 9.5f) {
                    maybeTriggerSlap()
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSecretMenuRequested() {
        if (calibrationDialog?.isShowing == true) return
        canvasView.setCalibrationPreview(true)
        calibrationDialog = CalibrationOverlayDialog(
            context = this,
            settings = settings,
            onDiameterPreview = { mm -> canvasView.updateCoinRadiusFromMm(mm) },
            onSettingsApplied = {
                applyBackdropMode()
                canvasView.applySettings()
            },
            onDismissed = {
                canvasView.setCalibrationPreview(false)
                canvasView.resetToArmed()
                applyBackdropMode()
                enableImmersiveFullscreen()
            }
        ).also { it.show() }
    }

    private fun maybeTriggerSlap() {
        val now = SystemClock.uptimeMillis()
        if (now - lastSlapMs > 700L) {
            lastSlapMs = now
            canvasView.onSlapImpactDetected()
        }
    }

    private fun applyBackdropMode() {
        if (settings.pureBlackScreen) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawableResource(android.R.color.black)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawableResource(android.R.color.transparent)
        }
    }

    private fun enableImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}
