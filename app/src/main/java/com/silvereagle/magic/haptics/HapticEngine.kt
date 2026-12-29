package com.silvereagle.magic.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Tactile haptic feedback tuned for Samsung linear actuators.
 */
class HapticEngine(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    @Volatile
    var enabled: Boolean = true

    fun vibrateEntryThud() {
        if (!enabled) return
        vibrateOneShot(durationMs = 34L, amplitude = 220)
    }

    fun vibrateEdgeClink(intensity01: Float) {
        if (!enabled) return
        val amp = (65 + (intensity01.coerceIn(0f, 1f) * 165f)).toInt().coerceIn(45, 255)
        val dur = (10 + (intensity01.coerceIn(0f, 1f) * 14f)).toLong()
        vibrateOneShot(durationMs = dur, amplitude = amp)
    }

    fun vibrateCoinFlip() {
        if (!enabled) return
        vibrateOneShot(durationMs = 14L, amplitude = 135)
    }

    fun vibrateExitPulse() {
        if (!enabled) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        try {
            val pattern = longArrayOf(0, 18, 28, 36)
            val amplitudes = intArrayOf(0, 140, 0, 235)
            vib.vibrate(VibrationEffect.createWaveform(pattern, amplitudes, -1))
        } catch (_: Throwable) {
            vibrateOneShot(durationMs = 30L, amplitude = 200)
        }
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        try {
            vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        } catch (_: Throwable) {
            // Safe fallback on restricted devices
        }
    }
}
