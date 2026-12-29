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
        val pouredOutBottom: Boolean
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

    /** Damping per second when sliding across the glass */
    var linearDrag: Float = 1.65f

    /** Gravity acceleration scale in px/s^2 per m/s^2 */
    var gravityScalePx: Float = 265f

    /** Minimum impact speed to emit an audible/haptic clink */
    var minClinkSpeedPx: Float = 155f

    /** Tracks how long the phone has been steeply tilted while coin rests at bottom edge */
    private var bottomPourChargeSec: Float = 0f

    fun spawnAt(centerX: Float, centerY: Float, initialVx: Float = 0f, initialVy: Float = 0f) {
        x = centerX.coerceIn(radius, (stageWidth - radius).coerceAtLeast(radius))
        y = centerY.coerceIn(radius, (stageHeight - radius).coerceAtLeast(radius))
        vx = initialVx
        vy = initialVy
        angularVelocityDeg = 0f
        bottomPourChargeSec = 0f
    }

    /**
     * Advances simulation by dtSeconds.
     *
     * @param accelX Screen-space acceleration along X (positive = right), in m/s^2.
     * @param accelY Screen-space acceleration along Y (positive = down), in m/s^2.
     * @param tiltSensitivity Multiplier from AppSettings.
     * @param allowPourOut Whether steeply tilting downward can pour the coin out the bottom edge.
     */
    fun step(
        dtSeconds: Float,
        accelX: Float,
        accelY: Float,
        tiltSensitivity: Float,
        allowPourOut: Boolean
    ): StepResult {
        val dt = dtSeconds.coerceIn(0.001f, 0.05f)
        val impacts = mutableListOf<ImpactEvent>()

        // Apply subtle static friction deadzone so the coin settles naturally when flat
        val deadzone = 0.28f
        val effectiveAx = if (abs(accelX) < deadzone) 0f else accelX
        val effectiveAy = if (abs(accelY) < deadzone) 0f else accelY

        vx += effectiveAx * gravityScalePx * tiltSensitivity * dt
        vy += effectiveAy * gravityScalePx * tiltSensitivity * dt

        // Exponential damping
        val damping = (1f - linearDrag * dt).coerceIn(0.75f, 1f)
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

        // Left / Right bezels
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

        // Top bezel
        if (y < minY) {
            val speed = abs(vy)
            y = minY
            vy = abs(vy) * restitution
            if (speed >= minClinkSpeedPx) {
                impacts += ImpactEvent(Wall.TOP, speed)
            }
        }

        // Bottom bezel + steep pour-out detection
        var pouredOut = false
        val atBottomEdge = y >= maxY - 2f
        val steepDownTilt = accelY >= 8.2f // Phone tilted ~57+ degrees upright/vertical downward

        if (allowPourOut && atBottomEdge && steepDownTilt) {
            bottomPourChargeSec += dt
            if (bottomPourChargeSec >= 0.42f || (vy > 950f && accelY >= 7.2f)) {
                pouredOut = true
            }
        } else {
            bottomPourChargeSec = (bottomPourChargeSec - dt * 2f).coerceAtLeast(0f)
        }

        if (!pouredOut && y > maxY) {
            val speed = abs(vy)
            y = maxY
            vy = -abs(vy) * restitution
            if (speed >= minClinkSpeedPx) {
                impacts += ImpactEvent(Wall.BOTTOM, speed)
            }
        }

        return StepResult(impacts = impacts, pouredOutBottom = pouredOut)
    }

    fun applyImpulse(impulseVx: Float, impulseVy: Float, spinDegPerSec: Float = 0f) {
        vx += impulseVx
        vy += impulseVy
        angularVelocityDeg += spinDegPerSec
    }
}
