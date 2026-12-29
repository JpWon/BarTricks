package com.silvereagle.magic.physics

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure 2D rigid-body physics for the Silver Eagle sliding and rolling inside the glass.
 * Unit-testable without Android dependencies.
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

    fun spawnAt(centerX: Float, centerY: Float, initialVx: Float = 0f, initialVy: Float = 0f) {
        x = centerX.coerceIn(radius, (stageWidth - radius).coerceAtLeast(radius))
        y = centerY.coerceIn(radius, (stageHeight - radius).coerceAtLeast(radius))
        vx = initialVx
        vy = initialVy
        angularVelocityDeg = 0f
        spawnGraceSec = 0.40f
    }

    /**
     * Advances simulation by dtSeconds.
     *
     * Every border acts as a solid physical invisible barrier EXCEPT the 4 exact edge midpoints:
     * Top-Center, Bottom-Center, Left-Middle, and Right-Middle. Rolling or tilting outward into
     * one of those 4 center gates lets the coin slide cleanly off the screen.
     */
    fun step(
        dtSeconds: Float,
        accelX: Float,
        accelY: Float,
        tiltSensitivity: Float,
        allowPourOut: Boolean,
        sidewaysSensitivity: Float = 1.0f,
        slipOffAngleDeg: Float = 42f,
        allowSideSlip: Boolean = true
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
        val centerY = stageHeight * 0.5f
        val horizSpan = (maxX - minX).coerceAtLeast(0f)
        val vertSpan = (maxY - minY).coerceAtLeast(0f)

        // Tight center-gate half-widths around the exact midpoint of each edge:
        // hitting dead-center rolls smoothly off; everywhere else bounces off a solid invisible barrier.
        val topBottomGateHalfW = (horizSpan * 0.18f).coerceIn(
            minOf(radius * 0.28f, horizSpan * 0.35f),
            radius * 0.65f
        )
        val leftRightGateHalfH = (vertSpan * 0.14f).coerceIn(
            minOf(radius * 0.30f, vertSpan * 0.35f),
            radius * 0.60f
        )

        val canExitNow = allowPourOut && spawnGraceSec <= 0f
        val minOutwardSpeed = 160f
        val minOutwardAccel = 2.0f

        var exited = false
        var exitWall: Wall? = null

        // Check Left / Right borders (solid barrier except exact Left-Middle / Right-Middle)
        if (x < minX) {
            val inLeftMiddleGate = abs(y - centerY) <= leftRightGateHalfH
            val pushingOutLeft = (-vx >= minOutwardSpeed) || (-accelX * sidewaysSensitivity >= minOutwardAccel)
            if (canExitNow && allowSideSlip && inLeftMiddleGate && pushingOutLeft) {
                exited = true
                exitWall = Wall.LEFT
            } else {
                val speed = abs(vx)
                x = minX
                vx = abs(vx) * restitution
                angularVelocityDeg += vy * 0.04f
                if (speed >= minClinkSpeedPx) {
                    impacts += ImpactEvent(Wall.LEFT, speed)
                }
            }
        } else if (x > maxX) {
            val inRightMiddleGate = abs(y - centerY) <= leftRightGateHalfH
            val pushingOutRight = (vx >= minOutwardSpeed) || (accelX * sidewaysSensitivity >= minOutwardAccel)
            if (canExitNow && allowSideSlip && inRightMiddleGate && pushingOutRight) {
                exited = true
                exitWall = Wall.RIGHT
            } else {
                val speed = abs(vx)
                x = maxX
                vx = -abs(vx) * restitution
                angularVelocityDeg -= vy * 0.04f
                if (speed >= minClinkSpeedPx) {
                    impacts += ImpactEvent(Wall.RIGHT, speed)
                }
            }
        }

        // Check Top / Bottom borders (solid barrier except exact Top-Center / Bottom-Center)
        if (!exited && y < minY) {
            val inTopCenterGate = abs(x - centerX) <= topBottomGateHalfW
            val pushingOutTop = (-vy >= minOutwardSpeed) || (-accelY >= minOutwardAccel)
            if (canExitNow && inTopCenterGate && pushingOutTop) {
                exited = true
                exitWall = Wall.TOP
            } else {
                val speed = abs(vy)
                y = minY
                vy = abs(vy) * restitution
                if (speed >= minClinkSpeedPx) {
                    impacts += ImpactEvent(Wall.TOP, speed)
                }
            }
        } else if (!exited && y > maxY) {
            val inBottomCenterGate = abs(x - centerX) <= topBottomGateHalfW
            val pushingOutBottom = (vy >= minOutwardSpeed) || (accelY >= minOutwardAccel)
            if (canExitNow && inBottomCenterGate && pushingOutBottom) {
                exited = true
                exitWall = Wall.BOTTOM
            } else {
                val speed = abs(vy)
                y = maxY
                vy = -abs(vy) * restitution
                if (speed >= minClinkSpeedPx) {
                    impacts += ImpactEvent(Wall.BOTTOM, speed)
                }
            }
        }

        return StepResult(impacts = impacts, pouredOutBottom = exited, exitWall = exitWall)
    }

    fun applyImpulse(impulseVx: Float, impulseVy: Float, spinDegPerSec: Float = 0f) {
        vx += impulseVx
        vy += impulseVy
        angularVelocityDeg += spinDegPerSec
    }
}
