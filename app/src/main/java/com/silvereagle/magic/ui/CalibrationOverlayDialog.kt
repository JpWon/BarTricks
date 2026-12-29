package com.silvereagle.magic.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import com.silvereagle.magic.config.AppSettings
import com.silvereagle.magic.config.EntryTriggerMode
import com.silvereagle.magic.config.ExitGestureMode
import com.silvereagle.magic.tricks.TrickRegistry
import java.util.Locale

/**
 * Secret magician-only calibration & settings sheet (opened via 3-finger touch or 4x top-left tap).
 * Anchored to the bottom half of the screen so you can lay your real 40.6 mm Silver Eagle
 * directly on the coin preview above the sheet and dial in an exact physical match.
 */
class CalibrationOverlayDialog(
    context: Context,
    private val settings: AppSettings,
    private val onDiameterPreview: (Float) -> Unit,
    private val onSettingsApplied: () -> Unit,
    private val onDismissed: () -> Unit
) : Dialog(context) {

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setCancelable(true)
        setContentView(buildContentView())

        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setDimAmount(0.18f)
        }

        setOnDismissListener { onDismissed() }
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun buildContentView(): LinearLayout {
        val outer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(22))
            background = GradientDrawable().apply {
                setColor(Color.argb(232, 16, 20, 28))
                cornerRadii = floatArrayOf(
                    dp(22).toFloat(), dp(22).toFloat(),
                    dp(22).toFloat(), dp(22).toFloat(),
                    0f, 0f, 0f, 0f
                )
            }
        }

        val header = TextView(context).apply {
            text = "Magician Setup • Silver Eagle Physics"
            textSize = 17f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(4))
        }
        val sub = TextView(context).apply {
            text = "Locked to standard 40.6 mm Silver Eagle. Dial in gravity, sideways response, and slip-off angle."
            textSize = 12.5f
            setTextColor(Color.argb(195, 195, 210, 230))
            setPadding(0, 0, 0, dp(10))
        }
        outer.addView(header)
        outer.addView(sub)

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(360)
            )
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        // 1. Gravity Weight (0.40x to 4.00x, default 1.80x = heavy realistic silver fall)
        content.addView(sectionTitle("Gravity & Tilt Physics"))
        val gravityLabel = TextView(context).apply {
            text = formatGravity(settings.gravityWeight)
            textSize = 13.5f
            setTextColor(Color.argb(255, 130, 225, 255))
            setPadding(0, dp(4), 0, dp(4))
        }
        val gravitySeek = SeekBar(context).apply {
            max = 360 // 0.40 .. 4.00 in 0.01 steps
            progress = ((settings.gravityWeight - 0.4f) * 100f).toInt().coerceIn(0, 360)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val g = 0.4f + progress / 100f
                    settings.gravityWeight = g
                    gravityLabel.text = formatGravity(g)
                    onSettingsApplied()
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        content.addView(gravityLabel)
        content.addView(gravitySeek)

        // 2. Sideways Tilt Sensitivity (0.30x to 3.00x, default 1.35x)
        val sideLabel = TextView(context).apply {
            text = formatSideways(settings.sidewaysSensitivity)
            textSize = 13.5f
            setTextColor(Color.argb(235, 220, 230, 242))
            setPadding(0, dp(10), 0, dp(4))
        }
        val sideSeek = SeekBar(context).apply {
            max = 270 // 0.30 .. 3.00 in 0.01 steps
            progress = ((settings.sidewaysSensitivity - 0.3f) * 100f).toInt().coerceIn(0, 270)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val s = 0.3f + progress / 100f
                    settings.sidewaysSensitivity = s
                    sideLabel.text = formatSideways(s)
                    onSettingsApplied()
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        content.addView(sideLabel)
        content.addView(sideSeek)

        // 3. Slip-Off Angle (22° to 72°, default 40°)
        val slipLabel = TextView(context).apply {
            text = formatSlipAngle(settings.slipOffAngleDeg)
            textSize = 13.5f
            setTextColor(Color.argb(235, 220, 230, 242))
            setPadding(0, dp(10), 0, dp(4))
        }
        val slipSeek = SeekBar(context).apply {
            max = 50 // 22° .. 72° in 1° steps
            progress = (settings.slipOffAngleDeg - 22f).toInt().coerceIn(0, 50)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val deg = 22f + progress
                    settings.slipOffAngleDeg = deg
                    slipLabel.text = formatSlipAngle(deg)
                    onSettingsApplied()
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        content.addView(slipLabel)
        content.addView(slipSeek)

        // 2. Entry Trigger Mode
        content.addView(sectionTitle("Entry Trigger (Vanish → Screen)"))
        val entryGroup = RadioGroup(context)
        EntryTriggerMode.entries.forEach { mode ->
            val rb = RadioButton(context).apply {
                id = ViewGroup.generateViewId()
                text = "${mode.label}\n${mode.summary}"
                textSize = 12.5f
                setTextColor(Color.WHITE)
                setPadding(dp(4), dp(6), dp(4), dp(6))
                isChecked = settings.entryTriggerMode == mode
                setOnClickListener {
                    settings.entryTriggerMode = mode
                    onSettingsApplied()
                }
            }
            entryGroup.addView(rb)
        }
        content.addView(entryGroup)

        // 3. Exit Gesture Mode
        content.addView(sectionTitle("Exit Trigger (Screen → Hand)"))
        val exitGroup = RadioGroup(context)
        ExitGestureMode.entries.forEach { mode ->
            val rb = RadioButton(context).apply {
                id = ViewGroup.generateViewId()
                text = mode.label
                textSize = 13f
                setTextColor(Color.WHITE)
                setPadding(dp(4), dp(5), dp(4), dp(5))
                isChecked = settings.exitGestureMode == mode
                setOnClickListener {
                    settings.exitGestureMode = mode
                    onSettingsApplied()
                }
            }
            exitGroup.addView(rb)
        }
        content.addView(exitGroup)

        // 4. Starting Coin Face, Audio, Haptics
        content.addView(sectionTitle("Realism & Performance"))
        content.addView(makeSwitch("Pure Black 'Screen Off' Background", settings.pureBlackScreen) {
            settings.pureBlackScreen = it
            onSettingsApplied()
        })
        content.addView(makeSwitch("Start Heads-Up (Walking Liberty)", settings.startHeadsUp) {
            settings.startHeadsUp = it
            onSettingsApplied()
        })
        content.addView(makeSwitch("Silver & Glass Sound Effects", settings.soundEnabled) {
            settings.soundEnabled = it
            onSettingsApplied()
        })
        content.addView(makeSwitch("Samsung Haptic Feedback", settings.hapticsEnabled) {
            settings.hapticsEnabled = it
            onSettingsApplied()
        })
        content.addView(makeSwitch("Volume Stealth Triggers Always Armed (Down = Instant, Up = Delayed)", settings.volumeTriggerAlwaysArmed) {
            settings.volumeTriggerAlwaysArmed = it
            onSettingsApplied()
        })

        // Volume Up delayed appear/vanish timer (1.0s to 15.0s in 0.5s steps, default 5.0s)
        val volUpDelayLabel = TextView(context).apply {
            text = formatVolumeUpDelay(settings.volumeUpDelayMs)
            textSize = 13.5f
            setTextColor(Color.argb(235, 220, 230, 242))
            setPadding(0, dp(10), 0, dp(4))
        }
        val volUpDelaySeek = SeekBar(context).apply {
            max = 28 // 1.0s .. 15.0s in 0.5s steps
            progress = ((settings.volumeUpDelayMs - 1000) / 500).coerceIn(0, 28)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val delayMs = 1000 + progress * 500
                    settings.volumeUpDelayMs = delayMs
                    volUpDelayLabel.text = formatVolumeUpDelay(delayMs)
                    onSettingsApplied()
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        content.addView(volUpDelayLabel)
        content.addView(volUpDelaySeek)

        // 5. Phase 2 Preview: 15-Trick Slot Architecture
        content.addView(sectionTitle("15-Trick Roster (Phase 2 Ready)"))
        val slotListText = TrickRegistry.defaultSlots.joinToString("\n") { slot ->
            val status = if (slot.implemented) "● ACTIVE" else "○ planned"
            val label = settings.getTrickCustomLabel(slot.slotNumber, slot.defaultLabel)
            "${slot.slotNumber}. $label  [$status]"
        }
        content.addView(TextView(context).apply {
            text = slotListText
            textSize = 11.5f
            setTextColor(Color.argb(185, 195, 208, 224))
            setPadding(0, dp(4), 0, dp(10))
        })

        scroll.addView(content)
        outer.addView(scroll)

        val doneButton = Button(context).apply {
            text = "Hide Setup & Arm Screen"
            setTextColor(Color.BLACK)
            background = GradientDrawable().apply {
                setColor(Color.argb(255, 135, 225, 255))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
            }
            setOnClickListener {
                onSettingsApplied()
                dismiss()
            }
        }
        outer.addView(doneButton)

        return outer
    }

    private fun sectionTitle(title: String): TextView = TextView(context).apply {
        text = title
        textSize = 13.5f
        setTextColor(Color.argb(255, 130, 225, 255))
        setPadding(0, dp(14), 0, dp(4))
    }

    private fun makeSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit): Switch =
        Switch(context).apply {
            text = label
            textSize = 13f
            setTextColor(Color.WHITE)
            isChecked = checked
            setPadding(0, dp(6), 0, dp(6))
            setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
        }

    private fun formatGravity(weight: Float): String =
        String.format(Locale.US, "Gravity Weight: %.2fx (Higher = heavier, faster fall)", weight)

    private fun formatSideways(sens: Float): String =
        String.format(Locale.US, "Sideways Tilt Sensitivity: %.2fx", sens)

    private fun formatSlipAngle(deg: Float): String =
        String.format(Locale.US, "Edge Slip-Off Angle: %.0f° (Lower = slips off easier)", deg)

    private fun formatVolumeUpDelay(delayMs: Int): String =
        String.format(Locale.US, "Volume Up Appear/Vanish Delay: %.1fs", delayMs / 1000f)
}
