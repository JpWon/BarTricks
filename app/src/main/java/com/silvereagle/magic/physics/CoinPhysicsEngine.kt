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

    /** Tracks how long the phone has been steeply tilted while coin rests at an exit edge */
    private var bottomPourChargeSec: Float = 0f
    private var sidePourChargeSec: Float = 0f

    fun spawnAt(centerX: Float, centerY: Float, initialVx: Float = 0f, initialVy: Float = 0f) {
        x = centerX.coerceIn(radius, (stageWidth - radius).coerceAtLeast(radius))
        y = centerY.coerceIn(radius, (stageHeight - radius).coerceAtLeast(radius))
        vx = initialVx
        vy = initialVy
        angularVelocityDeg = 0f
        bottomPourChargeSec = 0f
        sidePourChargeSec = 0f
    }

    /**
     * Advances simulation by dtSeconds.
     *
     * @param accelX Screen-space acceleration along X (positive = right), in m/s^2.
     * @param accelY Screen-space acceleration along Y (positive = down), in m/s^2.
     * @param tiltSensitivity Overall gravity/tilt multiplier (legacy + heavy gravity weight).
     * @param allowPourOut Whether steeply tilting past slipOffAngleDeg lets the coin slip off the edge.
     * @param sidewaysSensitivity Independent multiplier for left/right sideways movement.
     * @param slipOffAngleDeg Tilt angle in degrees where the coin slips cleanly off the glass.
     * @param allowSideSlip Whether steep sideways tilts can also slip the coin off left/right edges.
     */
    fun step(
        dtSeconds: Float,
        accelX: Float,
        accelY: Float,
        tiltSensitivity: Float,
        allowPourOut: Boolean,
        sidewaysSensitivity: Float = 1.0f,
        slipOffAngleDeg: Float = 42f,
        allowSideSlip: Boolean = false
    ): StepResult {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        val impacts = mutableListOf<ImpactEvent>()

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

        // Threshold component in m/s^2 for the configured slip-off angle: sin(angle) * g
        val slipAccelThreshold = (kotlin.math.sin(Math.toRadians(slipOffAngleDeg.coerceIn(20f, 75f).toDouble())).toFloat() * 9.81f)
        var pouredOut = false
        var exitWall: Wall? = null

        // Sideways slip-off detection (when coin hits left/right edge under steep sideways tilt)
        val atLeftEdge = x <= minX + 2f
        val atRightEdge = x >= maxX - 2f
        val steepLeft = allowSideSlip && atLeftEdge && (-accelX * sidewaysSensitivity) >= slipAccelThreshold
        val steepRight = allowSideSlip && atRightEdge && (accelX * sidewaysSensitivity) >= slipAccelThreshold

        if (allowPourOut && (steepLeft || steepRight)) {
            sidePourChargeSec += dt
            if (sidePourChargeSec >= 0.14f || abs(vx) > 750f) {
                pouredOut = true
                exitWall = if (steepLeft) Wall.LEFT else Wall.RIGHT
            }
        } else {
            sidePourChargeSec = (sidePourChargeSec - dt * 2.5f).coerceAtLeast(0f)
        }

        // Left / Right bezels
        if (!pouredOut && x < minX) {
            val speed = abs(vx)
            x = minX
            vx = abs(vx) * restitution
            angularVelocityDeg += vy * 0.04f
            if (speed >= minClinkSpeedPx) {
                impacts += ImpactEvent(Wall.LEFT, speed)
            }
        } else if (!pouredOut && x > maxX) {
            val speed = abs(vx)
            x = maxX
            vx = -abs(vx) * restitution
            angularVelocityDeg -= vy * 0.04f
            if (speed >= minClinkSpeedPx) {
                impacts += ImpactEvent(Wall.RIGHT, speed)
            }
        }

        // Top bezel
        if (!pouredOut && y < minY) {
            val speed = abs(vy)
            y = minY
            vy = abs(vy) * restitution
            if (speed >= minClinkSpeedPx) {
                impacts += ImpactEvent(Wall.TOP, speed)
            }
        }

        // Bottom bezel + natural steep pour-out detection
        val atBottomEdge = y >= maxY - 2f
        val steepDownTilt = accelY >= slipAccelThreshold

        if (!pouredOut && allowPourOut && atBottomEdge && steepDownTilt) {
            bottomPourChargeSec += dt
            // Release quickly once angled past the slip-off threshold or carrying downward momentum
            if (bottomPourChargeSec >= 0.16f || (vy > 700f && accelY >= slipAccelThreshold * 0.85f)) {
                pouredOut = true
                exitWall = Wall.BOTTOM
            }
        } else if (!pouredOut) {
            bottomPourChargeSec = (bottomPourChargeSec - dt * 2.5f).coerceAtLeast(0f)
        }

        if (!pouredOut && y > maxY) {
            val speed = abs(vy)
            y = maxY
            vy = -abs(vy) * restitution
            if (speed >= minClinkSpeedPx) {
                impacts += ImpactEvent(Wall.BOTTOM, speed)
            }
        }

        return StepResult(impacts = impacts, pouredOutBottom = pouredOut, exitWall = exitWall)
    }

    fun applyImpulse(impulseVx: Float, impulseVy: Float, spinDegPerSec: Float = 0f) {
        vx += impulseVx
        vy += impulseVy
        angularVelocityDeg += spinDegPerSec
    }
}
