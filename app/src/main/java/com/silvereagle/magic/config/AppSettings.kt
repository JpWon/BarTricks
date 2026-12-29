package com.silvereagle.magic.config

import android.content.Context
import android.content.SharedPreferences

enum class EntryTriggerMode(val id: String, val label: String, val summary: String) {
    TAP_OR_SLAP(
        "tap_or_slap",
        "Tap or Slap Glass",
        "Vanish the coin as you press/tap or slap it onto the phone—coin appears right where you touch."
    ),
    LIFT_HAND_REVEAL(
        "lift_reveal",
        "Hand-Lift Reveal",
        "Touch the glass while covering/vanishing the real coin; the digital coin appears cleanly when you lift your hand."
    ),
    VOLUME_STEALTH(
        "volume_stealth",
        "Volume Key Only (Stealth)",
        "Press Volume Down for instant summon/exit, or Volume Up for a 5-second delayed appear/vanish; screen touches won't trigger entry."
    );

    companion object {
        fun fromId(id: String?): EntryTriggerMode =
            entries.firstOrNull { it.id == id } ?: TAP_OR_SLAP
    }
}

enum class ExitGestureMode(val id: String, val label: String) {
    POUR_AND_FLICK("pour_and_flick", "Pour Off Bottom or Flick Out"),
    POUR_ONLY("pour_only", "Pour Off Bottom Edge Only"),
    FLICK_ONLY("flick_only", "Flick / Swipe Off Any Edge");

    companion object {
        fun fromId(id: String?): ExitGestureMode =
            entries.firstOrNull { it.id == id } ?: POUR_AND_FLICK
    }
}

class AppSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Physical diameter in millimeters. Real American Silver Eagle is 40.6 mm. */
    var coinDiameterMm: Float
        get() = prefs.getFloat(KEY_DIAMETER_MM, DEFAULT_SILVER_EAGLE_MM)
        set(value) = prefs.edit().putFloat(KEY_DIAMETER_MM, value.coerceIn(24f, 60f)).apply()

    var startHeadsUp: Boolean
        get() = prefs.getBoolean(KEY_START_HEADS, true)
        set(value) = prefs.edit().putBoolean(KEY_START_HEADS, value).apply()

    var entryTriggerMode: EntryTriggerMode
        get() = EntryTriggerMode.fromId(prefs.getString(KEY_ENTRY_MODE, EntryTriggerMode.TAP_OR_SLAP.id))
        set(value) = prefs.edit().putString(KEY_ENTRY_MODE, value.id).apply()

    var exitGestureMode: ExitGestureMode
        get() = ExitGestureMode.fromId(prefs.getString(KEY_EXIT_MODE, ExitGestureMode.POUR_AND_FLICK.id))
        set(value) = prefs.edit().putString(KEY_EXIT_MODE, value.id).apply()

    var soundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SOUND_ENABLED, value).apply()

    var hapticsEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTICS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_HAPTICS_ENABLED, value).apply()

    /** Gravity multiplier: 1.0 = baseline, higher = heavier / faster natural fall on glass */
    var gravityWeight: Float
        get() = prefs.getFloat(KEY_GRAVITY_WEIGHT, 1.80f)
        set(value) = prefs.edit().putFloat(KEY_GRAVITY_WEIGHT, value.coerceIn(0.4f, 4.0f)).apply()

    /** Independent sideways (left/right) tilt sensitivity multiplier */
    var sidewaysSensitivity: Float
        get() = prefs.getFloat(KEY_SIDEWAYS_SENSITIVITY, 1.35f)
        set(value) = prefs.edit().putFloat(KEY_SIDEWAYS_SENSITIVITY, value.coerceIn(0.3f, 3.0f)).apply()

    /** Tilt angle (degrees from flat) at which the coin naturally slips off the phone edge */
    var slipOffAngleDeg: Float
        get() = prefs.getFloat(KEY_SLIP_OFF_ANGLE_DEG, 40f)
        set(value) = prefs.edit().putFloat(KEY_SLIP_OFF_ANGLE_DEG, value.coerceIn(22f, 72f)).apply()

    /** Legacy overall tilt multiplier kept for compatibility */
    var tiltSensitivity: Float
        get() = prefs.getFloat(KEY_TILT_SENSITIVITY, 1.15f)
        set(value) = prefs.edit().putFloat(KEY_TILT_SENSITIVITY, value.coerceIn(0.4f, 2.5f)).apply()

    /** Delay (ms) before showing the coin on tap/slap so your hand hides the swap */
    var entryDelayMs: Int
        get() = prefs.getInt(KEY_ENTRY_DELAY_MS, 90)
        set(value) = prefs.edit().putInt(KEY_ENTRY_DELAY_MS, value.coerceIn(0, 600)).apply()

    /** Allow Volume stealth triggers even when another entry mode is active */
    var volumeTriggerAlwaysArmed: Boolean
        get() = prefs.getBoolean(KEY_VOLUME_ARMED, true)
        set(value) = prefs.edit().putBoolean(KEY_VOLUME_ARMED, value).apply()

    /** Delay (ms) before Volume Up appears or vanishes the coin (default 5000 ms = 5 seconds) */
    var volumeUpDelayMs: Int
        get() = prefs.getInt(KEY_VOLUME_UP_DELAY_MS, DEFAULT_VOLUME_UP_DELAY_MS)
        set(value) = prefs.edit().putInt(KEY_VOLUME_UP_DELAY_MS, value.coerceIn(1000, 15000)).apply()

    /** Active trick slot (1..15) for future multi-trick expansion */
    var activeTrickSlot: Int
        get() = prefs.getInt(KEY_ACTIVE_TRICK, 1)
        set(value) = prefs.edit().putInt(KEY_ACTIVE_TRICK, value.coerceIn(1, 15)).apply()

    /** Pure OLED black (#000000) background so the phone looks powered off until the coin appears */
    var pureBlackScreen: Boolean
        get() = prefs.getBoolean(KEY_PURE_BLACK_SCREEN, true)
        set(value) = prefs.edit().putBoolean(KEY_PURE_BLACK_SCREEN, value).apply()

    /** Show brief subtle first-run setup hint on launch (auto-dismissed once calibrated) */
    var hasCompletedFirstLaunch: Boolean
        get() = prefs.getBoolean(KEY_FIRST_LAUNCH_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_FIRST_LAUNCH_DONE, value).apply()

    fun getTrickCustomLabel(slot: Int, defaultLabel: String): String =
        prefs.getString("trick_label_$slot", defaultLabel) ?: defaultLabel

    fun setTrickCustomLabel(slot: Int, label: String) {
        prefs.edit().putString("trick_label_$slot", label.trim()).apply()
    }

    companion object {
        const val PREFS_NAME = "silver_eagle_magic_prefs"
        const val DEFAULT_SILVER_EAGLE_MM = 40.6f
        const val DEFAULT_VOLUME_UP_DELAY_MS = 5000

        private const val KEY_DIAMETER_MM = "coin_diameter_mm"
        private const val KEY_START_HEADS = "start_heads_up"
        private const val KEY_ENTRY_MODE = "entry_trigger_mode"
        private const val KEY_EXIT_MODE = "exit_gesture_mode"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_TILT_SENSITIVITY = "tilt_sensitivity"
        private const val KEY_GRAVITY_WEIGHT = "gravity_weight"
        private const val KEY_SIDEWAYS_SENSITIVITY = "sideways_sensitivity"
        private const val KEY_SLIP_OFF_ANGLE_DEG = "slip_off_angle_deg"
        private const val KEY_ENTRY_DELAY_MS = "entry_delay_ms"
        private const val KEY_VOLUME_ARMED = "volume_always_armed"
        private const val KEY_VOLUME_UP_DELAY_MS = "volume_up_delay_ms"
        private const val KEY_ACTIVE_TRICK = "active_trick_slot"
        private const val KEY_PURE_BLACK_SCREEN = "pure_black_screen"
        private const val KEY_FIRST_LAUNCH_DONE = "first_launch_done"
    }
}
