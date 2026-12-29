package com.silvereagle.magic.physics

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure 2D rigid-body physics for the Silver Eagle sliding and rolling inside the glass.
 * Unit-testable without Android dependencies.
 *
 * Exit rules:
 *  - Tilting on either axis ALWAYS bounces solidly off Left and Right borders, and off
 *    Top/Bottom borders at all normal tilt angles.
 *  - Bottom-Center (upright) or Top-Center (upside-down) ONLY drops out when the phone is
 *    tilted near vertical (~68°+) and held steady at the exact center.
 *  - Left-Middle and Right-Middle ONLY exit via finger pull when the phone is flat & stationary
 *    (checked via [isPhoneFlat] and [canPullOutSide]).
 */
class CoinPhysicsEngine {

    enum class Wall { LEFT, RIGHT, TOP, BOTTOM }

    data class ImpactEvent(
        val wall: Wall,
        val impactSpeedPxPerSec: Float
    )

    data class StepResult(
        val impacts: List<ImpactEvent>,
        val pouredOutBottom: Boolean,
        val exitWall: Wall? = if (pouredOutBottom) Wall.BOTTOM else null
    )

    var x: Float = 0f
    var y: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var rotationDeg: Float = 0f
    var angularVelocityDeg: Float = 0f

    var radius: Float = 140f
    var stageWidth: Float = 1080f
    var stageHeight: Float = 2400f

    /** Coefficient of restitution when hitting the phone bezel */
    var restitution: Float = 0.44f

    /** Damping per second when sliding across the glass (lower = slicker glass) */
    var linearDrag: Float = 1.10f

    /** Base gravity acceleration scale in px/s^2 per m/s^2 */
    var gravityScalePx: Float = 420f

    /** Minimum impact speed to emit an audible/haptic clink */
    var minClinkSpeedPx: Float = 155f

    /** Tracks brief grace period after spawn so a newly entered coin never instantly exits */
    private var spawnGraceSec: Float = 0f

    /** Tracks sustained near-vertical hold time at Bottom-Center or Top-Center before dropping out */
    private var verticalPourChargeSec: Float = 0f

    fun spawnAt(centerX: Float, centerY: Float, initialVx: Float = 0f, initialVy: Float = 0f) {
        x = centerX.coerceIn(radius, (stageWidth - radius).coerceAtLeast(radius))
        y = centerY.coerceIn(radius, (stageHeight - radius).coerceAtLeast(radius))
        vx = initialVx
        vy = initialVy
        angularVelocityDeg = 0f
        spawnGraceSec = 0.40f
        verticalPourChargeSec = 0f
    }

    /** True when the phone is resting flat & stationary (within ~16° of horizontal on both axes). */
    fun isPhoneFlat(accelX: Float, accelY: Float): Boolean =
        hypot(accelX, accelY) <= FLAT_MAX_TILT_ACCEL

    /** True when [posY] lies inside the exact vertical midpoint gate for Left-Middle / Right-Middle pull exits. */
    fun isInSideMiddleGate(posY: Float): Boolean {
        val minY = radius
        val maxY = (stageHeight - radius).coerceAtLeast(radius)
        val vertSpan = (maxY - minY).coerceAtLeast(0f)
        val sideGateHalfH = (vertSpan * 0.16f).coerceIn(
            minOf(radius * 0.35f, vertSpan * 0.35f),
            radius * 0.65f
        )
        return abs(posY - stageHeight * 0.5f) <= sideGateHalfH
    }

    /** True only when the phone is flat & stationary AND the coin is aligned with Left-Middle or Right-Middle. */
    fun canPullOutSide(posY: Float, accelX: Float, accelY: Float): Boolean =
        isPhoneFlat(accelX, accelY) && isInSideMiddleGate(posY)

    /**
     * Evaluates whether a flat, stationary finger pull/swipe at Left-Middle or Right-Middle
     * should pull the coin cleanly out of the side of the screen.
     */
    fun evaluateFlatSidePullExit(
        posX: Float,
        posY: Float,
        accelX: Float,
        accelY: Float,
        throwVx: Float = 0f,
        isRelease: Boolean = false
    ): Wall? {
        if (!canPullOutSide(posY, accelX, accelY)) return null
        val leftPullThreshold = radius * 0.58f
        val rightPullThreshold = stageWidth - radius * 0.58f
        if (posX <= leftPullThreshold) return Wall.LEFT
        if (posX >= rightPullThreshold) return Wall.RIGHT

        if (isRelease) {
            if (posX <= radius * 1.15f && throwVx <= -420f) return Wall.LEFT
            if (posX >= stageWidth - radius * 1.15f && throwVx >= 420f) return Wall.RIGHT
        }
        return null
    }

    /**
     * Advances simulation by dtSeconds.
     *
     * Tilting in any direction bounces solidly off Left and Right walls, and off Top/Bottom
     * walls unless the phone is held near vertical (~68°+) at exact Bottom-Center (upright)
     * or Top-Center (upside-down).
     */
    fun step(
        dtSeconds: Float,
        accelX: Float,
        accelY: Float,
        tiltSensitivity: Float,
        allowPourOut: Boolean,
        sidewaysSensitivity: Float = 1.0f,
        slipOffAngleDeg: Float = 70f,
        allowSideSlip: Boolean = false
    ): StepResult {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        val impacts = mutableListOf<ImpactEvent>()
        if (spawnGraceSec > 0f) {
            spawnGraceSec = (spawnGraceSec - dt).coerceAtLeast(0f)
        }

        // Apply subtle static friction deadzone so the coin settles naturally when flat
        val deadzone = 0.22f
        val effectiveAx = if (abs(accelX) < deadzone) 0f else accelX
        val effectiveAy = if (abs(accelY) < deadzone) 0f else accelY

        // Progressive steep-tilt boost: tilting steeper accelerates the coin more aggressively
        // just like overcoming static friction on smooth phone glass.
        val tiltMag = hypot(effectiveAx, effectiveAy)
        val steepBoost = 1f + ((tiltMag / 9.81f).coerceIn(0f, 1.2f) * 0.65f)

        val axAccel = effectiveAx * gravityScalePx * tiltSensitivity * sidewaysSensitivity * steepBoost
        val ayAccel = effectiveAy * gravityScalePx * tiltSensitivity * steepBoost
        vx += axAccel * dt
        vy += ayAccel * dt

        // Higher gravity weight feels slicker & heavier on glass (slightly less viscous drag)
        val effectiveDrag = (linearDrag / tiltSensitivity.coerceIn(0.6f, 2.2f)).coerceIn(0.35f, 2.0f)
        val damping = (1f - effectiveDrag * dt).coerceIn(0.75f, 1f)
        vx *= damping
        vy *= damping

        // Snap near-zero creep to rest
        if (hypot(vx, vy) < 6f && effectiveAx == 0f && effectiveAy == 0f) {
            vx = 0f
            vy = 0f
        }

        x += vx * dt
        y += vy * dt

        // Realistic rolling rotation proportional to horizontal + tangential motion
        val safeRadius = radius.coerceAtLeast(16f)
        val rollDeltaDeg = ((vx * dt) / safeRadius) * (180f / Math.PI.toFloat()) * 0.55f
        rotationDeg = (rotationDeg + rollDeltaDeg + angularVelocityDeg * dt) % 360f
        angularVelocityDeg *= (1f - 2.6f * dt).coerceIn(0.7f, 1f)

        val minX = radius
        val maxX = (stageWidth - radius).coerceAtLeast(radius)
        val minY = radius
        val maxY = (stageHeight - radius).coerceAtLeast(radius)

        val centerX = stageWidth * 0.5f
        val horizSpan = (maxX - minX).coerceAtLeast(0f)
        val topBottomGateHalfW = (horizSpan * 0.22f).coerceIn(
            minOf(radius * 0.30f, horizSpan * 0.38f),
            radius * 0.65f
        )

        // Left & Right walls ALWAYS bounce solidly when tilting or sliding (no tilt exit on sides)
        if (x < minX) {
            val speed = abs(vx)
            x = minX
            vx = abs(vx) * restitution
            angularVelocityDeg += vy * 0.04f
            if (speed >= minClinkSpeedPx) {
                impacts += ImpactEvent(Wall.LEFT, speed)
            }
        } else if (x > maxX) {
            val speed = abs(vx)
            x = maxX
            vx = -abs(vx) * restitution
            angularVelocityDeg -= vy * 0.04f
            if (speed >= minClinkSpeedPx) {
                impacts += ImpactEvent(Wall.RIGHT, speed)
            }
        }

        // Near-vertical pour exit at Bottom-Center (phone upright) or Top-Center (phone upside-down)
        val canVerticalPour = allowPourOut && spawnGraceSec <= 0f && abs(accelX) <= MAX_VERTICAL_POUR_SIDE_ACCEL
        val inCenterX = abs(x - centerX) <= topBottomGateHalfW
        val nearVerticalDown = canVerticalPour && inCenterX && y >= maxY - 2f && accelY >= NEAR_VERTICAL_ACCEL_Y
        val nearVerticalUp = canVerticalPour && inCenterX && y <= minY + 2f && accelY <= -NEAR_VERTICAL_ACCEL_Y

        var exited = false
        var exitWall: Wall? = null

        if (nearVerticalDown || nearVerticalUp) {
            verticalPourChargeSec += dt
            if (verticalPourChargeSec >= VERTICAL_POUR_HOLD_SEC) {
                exited = true
                exitWall = if (nearVerticalDown) Wall.BOTTOM else Wall.TOP
            }
        } else {
            verticalPourChargeSec = (verticalPourChargeSec - dt * 3.0f).coerceAtLeast(0f)
        }

        // Top & Bottom solid bounce barriers whenever not dropping out at near-vertical center
        if (!exited && y < minY) {
            val speed = abs(vy)
            y = minY
            vy = abs(vy) * restitution
            if (speed >= minClinkSpeedPx) {
                impacts += ImpactEvent(Wall.TOP, speed)
            }
        } else if (!exited && y > maxY) {
            val speed = abs(vy)
            y = maxY
            vy = -abs(vy) * restitution
            if (speed >= minClinkSpeedPx) {
                impacts += ImpactEvent(Wall.BOTTOM, speed)
            }
        }

        return StepResult(impacts = impacts, pouredOutBottom = exited, exitWall = exitWall)
    }

    fun applyImpulse(impulseVx: Float, impulseVy: Float, spinDegPerSec: Float = 0f) {
        vx += impulseVx
        vy += impulseVy
        angularVelocityDeg += spinDegPerSec
    }

    companion object {
        /** ~67-70° from flat (sin(67.3°) * 9.81 ≈ 9.05 m/s²): requires deliberate near-vertical tilt to drop out. */
        const val NEAR_VERTICAL_ACCEL_Y = 9.05f

        /** Phone must be held reasonably straight vertically (not tilted sideways) to pour out bottom/top center. */
        const val MAX_VERTICAL_POUR_SIDE_ACCEL = 3.2f

        /** Brief deliberate hold at near-vertical center so quick bounces never accidentally slip out. */
        const val VERTICAL_POUR_HOLD_SEC = 0.16f

        /** Within ~16.5° of flat on both axes so Left/Right pull exits only work when phone is flat & stationary. */
        const val FLAT_MAX_TILT_ACCEL = 2.8f
    }
}
