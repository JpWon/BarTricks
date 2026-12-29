package com.silvereagle.magic.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import com.silvereagle.magic.R
import com.silvereagle.magic.audio.SilverSoundEngine
import com.silvereagle.magic.config.AppSettings
import com.silvereagle.magic.config.EntryTriggerMode
import com.silvereagle.magic.config.ExitGestureMode
import com.silvereagle.magic.haptics.HapticEngine
import com.silvereagle.magic.physics.CoinPhysicsEngine
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Full-screen transparent magic canvas showing ONLY the Silver Eagle directly over
 * the user's actual Samsung phone wallpaper.
 *
 * Lifecycle:
 *  - ARMED: Screen is 100% invisible (pure phone wallpaper).
 *  - ENTERING: Glass ripple + spring pop-in right under the magician's hand.
 *  - ACTIVE: 120Hz tilt physics, dynamic metallic cartwheel sheen, realistic drop shadow,
 *            finger drag/flick, double-tap 3D flip between Walking Liberty & Landing Eagle.
 *  - EXITING: Smoothly drops off the bottom edge (or swipes out) back into reality, then resets to ARMED.
 */
class SilverEagleCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    enum class TrickStage { ARMED, ENTERING, ACTIVE, EXITING }

    interface Listener {
        fun onSecretMenuRequested()
    }

    var listener: Listener? = null

    private val settings = AppSettings(context)
    private val physics = CoinPhysicsEngine()
    private val soundEngine = SilverSoundEngine()
    private val hapticEngine = HapticEngine(context)

    private var obverseBitmap: Bitmap? = null
    private var reverseBitmap: Bitmap? = null

    private var stage: TrickStage = TrickStage.ARMED
    private var showingHeads: Boolean = true

    // Live gravity/accelerometer vector in screen coordinates (m/s^2)
    private var gravityX: Float = 0f
    private var gravityY: Float = 0f
    private var lastFrameNanos: Long = 0L

    // Animations
    private var enterProgress: Float = 0f
    private var exitProgress: Float = 0f
    private var exitVelX: Float = 0f
    private var exitVelY: Float = 0f
    private var rippleX: Float = 0f
    private var rippleY: Float = 0f
    private var rippleProgress: Float = 1f

    // 3D Flip animation
    private var isFlipping: Boolean = false
    private var flipProgress: Float = 0f
    private var flipSwappedHalfway: Boolean = false

    // Calibration preview mode (shows coin in center with subtle rim guide while adjusting mm slider)
    private var calibrationPreviewActive: Boolean = false

    // Touch interaction & gesture tracking
    private var isDraggingCoin: Boolean = false
    private var dragOffsetX: Float = 0f
    private var dragOffsetY: Float = 0f
    private var velocityTracker: VelocityTracker? = null
    private var lastCoinTapMs: Long = 0L
    private var pendingLiftEntryPoint: Pair<Float, Float>? = null

    // Secret magician menu gesture: 4 rapid taps in top-left 140dp corner OR 3-finger touch
    private var secretCornerTapCount: Int = 0
    private var lastSecretTapMs: Long = 0L

    // Cooldown so rapid micro-bounces don't spam clink audio
    private var lastClinkMs: Long = 0L

    // Subtle first-launch whisper hint (fades out cleanly once dismissed or used)
    private var showFirstLaunchHint: Boolean = !settings.hasCompletedFirstLaunch
    private var firstLaunchHintStartMs: Long = SystemClock.uptimeMillis()

    // Paints
    private val coinPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val calibrationRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.argb(210, 120, 220, 255)
        strokeWidth = 3f
    }
    private val hintBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(155, 12, 16, 22)
    }
    private val hintTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 240, 244, 250)
        textAlign = Paint.Align.CENTER
        textSize = 36f
    }

    private val drawMatrix = Matrix()

    init {
        isClickable = true
        isFocusable = true
        loadCoinArtwork()
        applySettings()
        soundEngine.warmup()
    }

    private fun loadCoinArtwork() {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        obverseBitmap = BitmapFactory.decodeResource(resources, R.drawable.coin_obverse, opts)
        reverseBitmap = BitmapFactory.decodeResource(resources, R.drawable.coin_reverse, opts)
    }

    fun applySettings() {
        setBackgroundColor(if (settings.pureBlackScreen) Color.BLACK else Color.TRANSPARENT)
        if (settings.pureBlackScreen) {
            // Keep screen 100% pitch black on launch so the phone looks genuinely turned off
            showFirstLaunchHint = false
        }
        soundEngine.enabled = settings.soundEnabled
        hapticEngine.enabled = settings.hapticsEnabled
        updateCoinRadiusFromMm(AppSettings.DEFAULT_SILVER_EAGLE_MM)
        invalidate()
    }

    fun setCalibrationPreview(active: Boolean) {
        calibrationPreviewActive = active
        if (active) {
            showFirstLaunchHint = false
            settings.hasCompletedFirstLaunch = true
            updateCoinRadiusFromMm(AppSettings.DEFAULT_SILVER_EAGLE_MM)
            if (width > 0 && height > 0) {
                physics.spawnAt(width * 0.5f, height * 0.42f)
            }
        }
        invalidate()
    }

    fun updateCoinRadiusFromMm(diameterMm: Float) {
        val metrics = resources.displayMetrics
        val avgDpi = ((metrics.xdpi + metrics.ydpi) * 0.5f).coerceIn(160f, 800f)
        val diameterPx = (diameterMm / 25.4f) * avgDpi
        physics.radius = (diameterPx * 0.5f).coerceAtLeast(48f)
        invalidate()
    }

    fun updateGravity(screenAccelX: Float, screenAccelY: Float) {
        gravityX = screenAccelX
        gravityY = screenAccelY
    }

    /** Called by accelerometer slap detector in MainActivity. */
    fun onSlapImpactDetected() {
        if (calibrationPreviewActive) return
        if (stage == TrickStage.ARMED && settings.entryTriggerMode == EntryTriggerMode.TAP_OR_SLAP) {
            summonCoinAt(width * 0.5f, height * 0.5f)
        }
    }

    /** Called by Volume Down stealth button in MainActivity. */
    fun onVolumeStealthTrigger() {
        if (calibrationPreviewActive) return
        when (stage) {
            TrickStage.ARMED -> {
                if (settings.entryTriggerMode == EntryTriggerMode.VOLUME_STEALTH || settings.volumeTriggerAlwaysArmed) {
                    summonCoinAt(width * 0.5f, height * 0.52f)
                }
            }
            TrickStage.ACTIVE -> {
                triggerExit(0f, 1600f)
            }
            else -> Unit
        }
    }

    fun resetToArmed() {
        stage = TrickStage.ARMED
        isDraggingCoin = false
        isFlipping = false
        rippleProgress = 1f
        invalidate()
    }

    fun releaseResources() {
        soundEngine.release()
        velocityTracker?.recycle()
        velocityTracker = null
    }

    private fun summonCoinAt(x: Float, y: Float) {
        if (width <= 0 || height <= 0) return
        showFirstLaunchHint = false
        settings.hasCompletedFirstLaunch = true

        val delayMs = settings.entryDelayMs.toLong()
        val spawnAction = {
            if (stage == TrickStage.ARMED) {
                showingHeads = settings.startHeadsUp
                physics.stageWidth = width.toFloat()
                physics.stageHeight = height.toFloat()
                physics.spawnAt(x, y)
                stage = TrickStage.ENTERING
                enterProgress = 0f
                rippleX = physics.x
                rippleY = physics.y
                rippleProgress = 0f
                lastFrameNanos = System.nanoTime()
                soundEngine.playGlassEntry()
                hapticEngine.vibrateEntryThud()
                invalidate()
            }
        }

        if (delayMs > 0L) {
            postDelayed(spawnAction, delayMs)
        } else {
            spawnAction()
        }
    }

    private fun triggerExit(vx: Float, vy: Float) {
        if (stage != TrickStage.ACTIVE) return
        stage = TrickStage.EXITING
        exitProgress = 0f
        exitVelX = vx
        exitVelY = vy
        rippleProgress = 1f
        isDraggingCoin = false
        soundEngine.playExitRelease()
        hapticEngine.vibrateExitPulse()
        invalidate()
    }

    private fun triggerCoinFlip() {
        if (isFlipping || stage != TrickStage.ACTIVE) return
        isFlipping = true
        flipProgress = 0f
        flipSwappedHalfway = false
        soundEngine.playCoinFlip()
        hapticEngine.vibrateCoinFlip()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        physics.stageWidth = w.toFloat()
        physics.stageHeight = h.toFloat()
        updateCoinRadiusFromMm(AppSettings.DEFAULT_SILVER_EAGLE_MM)
        if (calibrationPreviewActive) {
            physics.spawnAt(w * 0.5f, h * 0.42f)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (calibrationPreviewActive) return false

        // Secret 3-finger touch opens calibration/settings immediately
        if (event.pointerCount >= 3 && event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            pendingLiftEntryPoint = null
            isDraggingCoin = false
            listener?.onSecretMenuRequested()
            return true
        }

        // Secret 4 rapid taps in top-left corner opens calibration/settings
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val cornerSizePx = 115f * resources.displayMetrics.density
            if (event.x <= cornerSizePx && event.y <= cornerSizePx) {
                val now = SystemClock.uptimeMillis()
                if (now - lastSecretTapMs < 650L) {
                    secretCornerTapCount++
                } else {
                    secretCornerTapCount = 1
                }
                lastSecretTapMs = now
                if (secretCornerTapCount >= 4) {
                    secretCornerTapCount = 0
                    pendingLiftEntryPoint = null
                    listener?.onSecretMenuRequested()
                    return true
                }
            } else {
                secretCornerTapCount = 0
            }
        }

        when (stage) {
            TrickStage.ARMED -> handleArmedTouch(event)
            TrickStage.ACTIVE -> handleActiveTouch(event)
            else -> Unit
        }
        return true
    }

    private fun handleArmedTouch(event: MotionEvent) {
        when (settings.entryTriggerMode) {
            EntryTriggerMode.TAP_OR_SLAP -> {
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    // Avoid summoning on top-left secret corner taps
                    val cornerSizePx = 115f * resources.displayMetrics.density
                    if (!(event.x <= cornerSizePx && event.y <= cornerSizePx)) {
                        summonCoinAt(event.x, event.y)
                    }
                }
            }
            EntryTriggerMode.LIFT_HAND_REVEAL -> {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val cornerSizePx = 115f * resources.displayMetrics.density
                        if (!(event.x <= cornerSizePx && event.y <= cornerSizePx)) {
                            pendingLiftEntryPoint = event.x to event.y
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (pendingLiftEntryPoint != null) {
                            pendingLiftEntryPoint = event.x to event.y
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        pendingLiftEntryPoint?.let { (px, py) ->
                            pendingLiftEntryPoint = null
                            summonCoinAt(px, py)
                        }
                    }
                    MotionEvent.ACTION_CANCEL -> pendingLiftEntryPoint = null
                }
            }
            EntryTriggerMode.VOLUME_STEALTH -> {
                // Intentionally ignore screen taps so spectators can touch the phone freely
            }
        }
    }

    private fun handleActiveTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val dist = hypot(event.x - physics.x, event.y - physics.y)
                if (dist <= physics.radius * 1.25f) {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastCoinTapMs < 290L) {
                        lastCoinTapMs = 0L
                        triggerCoinFlip()
                        return
                    }
                    lastCoinTapMs = now

                    isDraggingCoin = true
                    dragOffsetX = physics.x - event.x
                    dragOffsetY = physics.y - event.y
                    physics.vx = 0f
                    physics.vy = 0f
                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (isDraggingCoin) {
                    velocityTracker?.addMovement(event)
                    physics.x = (event.x + dragOffsetX).coerceIn(physics.radius * 0.4f, width - physics.radius * 0.4f)
                    physics.y = (event.y + dragOffsetY).coerceIn(physics.radius * 0.4f, height - physics.radius * 0.4f)
                    invalidate()
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDraggingCoin) {
                    isDraggingCoin = false
                    velocityTracker?.addMovement(event)
                    velocityTracker?.computeCurrentVelocity(1000, 5200f)
                    val throwVx = velocityTracker?.xVelocity ?: 0f
                    val throwVy = velocityTracker?.yVelocity ?: 0f
                    velocityTracker?.recycle()
                    velocityTracker = null

                    val allowFlickExit = settings.exitGestureMode != ExitGestureMode.POUR_ONLY
                    val nearBottom = physics.y >= height - physics.radius * 1.5f && throwVy > 1350f
                    val nearAnyEdgeFlick = settings.exitGestureMode == ExitGestureMode.FLICK_ONLY &&
                        hypot(throwVx, throwVy) > 2100f &&
                        (physics.x < physics.radius * 1.4f ||
                            physics.x > width - physics.radius * 1.4f ||
                            physics.y < physics.radius * 1.4f ||
                            physics.y > height - physics.radius * 1.4f)

                    if (allowFlickExit && (nearBottom || nearAnyEdgeFlick)) {
                        triggerExit(throwVx * 0.7f, max(throwVy, 1200f))
                    } else {
                        physics.vx = throwVx * 0.72f
                        physics.vy = throwVy * 0.72f
                        physics.angularVelocityDeg = (throwVx * 0.08f).coerceIn(-480f, 480f)
                    }
                }
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val nowNanos = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 0.016f else ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNanos = nowNanos

        if (calibrationPreviewActive) {
            drawCoin(canvas, scale = 1f, alpha = 255)
            // Draw crisp reference ring around the rim for matching the physical Silver Eagle
            canvas.drawCircle(physics.x, physics.y, physics.radius + 2f, calibrationRingPaint)
            return
        }

        when (stage) {
            TrickStage.ARMED -> {
                if (showFirstLaunchHint) {
                    drawSubtleFirstLaunchHint(canvas)
                    postInvalidateOnAnimation()
                }
                return
            }

            TrickStage.ENTERING -> {
                enterProgress = (enterProgress + dt * 4.8f).coerceAtMost(1f)
                rippleProgress = (rippleProgress + dt * 2.4f).coerceAtMost(1f)
                // Slight spring overshoot for organic glass pop-in
                val scale = if (enterProgress < 0.75f) {
                    val t = enterProgress / 0.75f
                    0.78f + 0.27f * sin(t * (Math.PI.toFloat() * 0.5f))
                } else {
                    val t = (enterProgress - 0.75f) / 0.25f
                    1.05f - 0.05f * t
                }
                if (!settings.pureBlackScreen) {
                    drawGlassRipple(canvas)
                }
                drawCoin(canvas, scale = scale, alpha = (enterProgress * 255f).toInt().coerceIn(0, 255))
                if (enterProgress >= 1f) {
                    stage = TrickStage.ACTIVE
                }
                postInvalidateOnAnimation()
            }

            TrickStage.ACTIVE -> {
                if (!isDraggingCoin) {
                    val allowPour = settings.exitGestureMode != ExitGestureMode.FLICK_ONLY
                    val stepResult = physics.step(
                        dtSeconds = dt,
                        accelX = gravityX,
                        accelY = gravityY,
                        tiltSensitivity = settings.gravityWeight,
                        allowPourOut = allowPour,
                        sidewaysSensitivity = settings.sidewaysSensitivity,
                        slipOffAngleDeg = settings.slipOffAngleDeg,
                        allowSideSlip = allowPour
                    )
                    if (stepResult.pouredOutBottom) {
                        when (stepResult.exitWall) {
                            CoinPhysicsEngine.Wall.LEFT -> triggerExit(-max(abs(physics.vx), 1350f), physics.vy * 0.4f)
                            CoinPhysicsEngine.Wall.RIGHT -> triggerExit(max(abs(physics.vx), 1350f), physics.vy * 0.4f)
                            else -> triggerExit(physics.vx * 0.5f, max(physics.vy, 1650f))
                        }
                    } else if (stepResult.impacts.isNotEmpty()) {
                        val strongest = stepResult.impacts.maxOf { it.impactSpeedPxPerSec }
                        val nowMs = SystemClock.uptimeMillis()
                        if (nowMs - lastClinkMs > 85L) {
                            lastClinkMs = nowMs
                            val intensity = ((strongest - 150f) / 1100f).coerceIn(0.15f, 1f)
                            soundEngine.playEdgeClink(intensity)
                            hapticEngine.vibrateEdgeClink(intensity)
                        }
                    }
                }

                if (rippleProgress < 1f) {
                    rippleProgress = (rippleProgress + dt * 2.2f).coerceAtMost(1f)
                    if (!settings.pureBlackScreen) {
                        drawGlassRipple(canvas)
                    }
                }

                if (isFlipping) {
                    flipProgress += dt * 3.1f
                    if (flipProgress >= 0.5f && !flipSwappedHalfway) {
                        showingHeads = !showingHeads
                        flipSwappedHalfway = true
                    }
                    if (flipProgress >= 1f) {
                        isFlipping = false
                        flipProgress = 0f
                    }
                }

                drawCoin(canvas, scale = 1f, alpha = 255)
                postInvalidateOnAnimation()
            }

            TrickStage.EXITING -> {
                exitProgress = (exitProgress + dt * 3.4f).coerceAtMost(1f)
                physics.x += exitVelX * dt
                physics.y += exitVelY * dt
                exitVelY += (2400f * settings.gravityWeight.coerceIn(0.6f, 2.5f)) * dt

                val alpha = ((1f - exitProgress) * 255f).toInt().coerceIn(0, 255)
                val scale = (1f - exitProgress * 0.14f).coerceAtLeast(0.8f)
                drawCoin(canvas, scale = scale, alpha = alpha)

                val offscreen = physics.y - physics.radius > height + 80f ||
                    physics.x + physics.radius < -80f ||
                    physics.x - physics.radius > width + 80f
                if (exitProgress >= 1f || offscreen) {
                    stage = TrickStage.ARMED
                    rippleProgress = 1f
                    invalidate()
                } else {
                    postInvalidateOnAnimation()
                }
            }
        }
    }

    private fun drawGlassRipple(canvas: Canvas) {
        if (rippleProgress >= 1f) return
        val alpha = ((1f - rippleProgress) * 145f).toInt().coerceIn(0, 255)
        ripplePaint.color = Color.argb(alpha, 235, 245, 255)
        ripplePaint.strokeWidth = (6f * (1f - rippleProgress * 0.7f)).coerceAtLeast(1.5f)
        val radius = physics.radius * (0.88f + rippleProgress * 0.65f)
        canvas.drawCircle(rippleX, rippleY, radius, ripplePaint)
    }

    private fun drawCoin(canvas: Canvas, scale: Float, alpha: Int) {
        val bitmap = if (showingHeads) obverseBitmap else reverseBitmap
        val r = physics.radius * scale
        if (r <= 1f) return

        // 3D flip foreshortening on X axis + tiny pop toward glass
        val flipScaleX = if (isFlipping) {
            abs(cos(flipProgress * Math.PI.toFloat())).coerceAtLeast(0.06f)
        } else {
            1f
        }
        val flipLiftScale = if (isFlipping) {
            1f + 0.12f * sin(flipProgress * Math.PI.toFloat())
        } else {
            1f
        }

        val cx = physics.x
        val cy = physics.y

        // 1. Dynamic soft contact shadow cast opposite the phone tilt onto the live wallpaper
        val shadowShiftX = (-gravityX * 1.9f).coerceIn(-18f, 18f)
        val shadowShiftY = (10f - gravityY * 1.4f).coerceIn(2f, 24f)
        val shadowR = r * flipLiftScale * 1.07f
        val shadowAlpha = (alpha * 0.56f).toInt().coerceIn(0, 165)
        shadowPaint.shader = RadialGradient(
            cx + shadowShiftX,
            cy + shadowShiftY,
            shadowR,
            intArrayOf(
                Color.argb(shadowAlpha, 0, 0, 0),
                Color.argb((shadowAlpha * 0.55f).toInt(), 0, 0, 0),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.58f, 0.85f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.save()
        canvas.translate(cx + shadowShiftX, cy + shadowShiftY)
        canvas.scale(flipScaleX, 1f)
        canvas.translate(-(cx + shadowShiftX), -(cy + shadowShiftY))
        canvas.drawCircle(cx + shadowShiftX, cy + shadowShiftY, shadowR, shadowPaint)
        canvas.restore()

        // 2. Coin sprite (Walking Liberty / Type 2 Landing Eagle)
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(physics.rotationDeg)
        canvas.scale(flipScaleX * flipLiftScale, flipLiftScale)

        if (bitmap != null) {
            coinPaint.alpha = alpha
            val bmpScale = (r * 2f) / min(bitmap.width, bitmap.height).toFloat()
            drawMatrix.reset()
            drawMatrix.postTranslate(-bitmap.width * 0.5f, -bitmap.height * 0.5f)
            drawMatrix.postScale(bmpScale, bmpScale)
            canvas.drawBitmap(bitmap, drawMatrix, coinPaint)
        } else {
            coinPaint.alpha = alpha
            coinPaint.color = Color.LTGRAY
            canvas.drawCircle(0f, 0f, r, coinPaint)
        }

        // 3. Dynamic silver specular sheen reacting live to tilt angle
        val lightX = (-gravityX / 9.8f).coerceIn(-1f, 1f) * r * 0.65f
        val lightY = (-gravityY / 9.8f).coerceIn(-1f, 1f) * r * 0.65f
        val sheenAlpha = (alpha * 0.24f).toInt().coerceIn(0, 72)
        sheenPaint.shader = RadialGradient(
            lightX,
            lightY,
            r * 1.15f,
            intArrayOf(
                Color.argb(sheenAlpha, 255, 255, 255),
                Color.argb((sheenAlpha * 0.25f).toInt(), 220, 232, 245),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, r * 0.98f, sheenPaint)
        canvas.restore()
    }

    private fun drawSubtleFirstLaunchHint(canvas: Canvas) {
        val elapsedMs = SystemClock.uptimeMillis() - firstLaunchHintStartMs
        if (elapsedMs > 5500L) {
            showFirstLaunchHint = false
            return
        }
        val fade = when {
            elapsedMs < 400L -> elapsedMs / 400f
            elapsedMs > 4200L -> ((5500L - elapsedMs) / 1300f).coerceIn(0f, 1f)
            else -> 1f
        }

        val cx = width * 0.5f
        val cy = height * 0.86f
        val dp = resources.displayMetrics.density
        val padH = 22f * dp
        val padV = 14f * dp
        val line1 = "Armed • Tap glass to drop Silver Eagle inside"
        val line2 = "3-finger tap or 4× top-left tap for Calibration & Settings"

        hintTextPaint.textSize = 13.5f * dp
        val w1 = hintTextPaint.measureText(line1)
        hintTextPaint.textSize = 11.5f * dp
        val w2 = hintTextPaint.measureText(line2)
        val boxHalfW = max(w1, w2) * 0.5f + padH

        hintBgPaint.alpha = (155f * fade).toInt()
        canvas.drawRoundRect(
            cx - boxHalfW,
            cy - 28f * dp - padV,
            cx + boxHalfW,
            cy + 22f * dp + padV,
            24f * dp,
            24f * dp,
            hintBgPaint
        )

        hintTextPaint.alpha = (240f * fade).toInt()
        hintTextPaint.textSize = 13.5f * dp
        canvas.drawText(line1, cx, cy - 6f * dp, hintTextPaint)

        hintTextPaint.alpha = (185f * fade).toInt()
        hintTextPaint.textSize = 11.5f * dp
        canvas.drawText(line2, cx, cy + 16f * dp, hintTextPaint)
    }
}
