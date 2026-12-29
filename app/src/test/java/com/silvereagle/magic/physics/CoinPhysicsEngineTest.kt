package com.silvereagle.magic.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoinPhysicsEngineTest {

    @Test
    fun coinStaysWithinScreenBoundsAndEmitsWallImpact() {
        val engine = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
            spawnAt(centerX = 140f, centerY = 1000f, initialVx = -900f, initialVy = 0f)
        }

        val result = engine.step(
            dtSeconds = 0.04f,
            accelX = -4f,
            accelY = 0f,
            tiltSensitivity = 1f,
            allowPourOut = true
        )

        assertEquals(120f, engine.x, 0.01f)
        assertTrue("Expected left wall bounce impact", result.impacts.any { it.wall == CoinPhysicsEngine.Wall.LEFT })
        assertTrue("Expected velocity reversal after left bounce", engine.vx > 0f)
        assertFalse(result.pouredOutBottom)
    }

    @Test
    fun steepDownwardTiltAtBottomEdgeTriggersPourOut() {
        val engine = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
            spawnAt(centerX = 500f, centerY = 1880f, initialVx = 0f, initialVy = 120f)
        }

        var pouredOut = false
        repeat(20) {
            val res = engine.step(
                dtSeconds = 0.03f,
                accelX = 0f,
                accelY = 9.4f,
                tiltSensitivity = 1f,
                allowPourOut = true
            )
            if (res.pouredOutBottom) {
                pouredOut = true
                return@repeat
            }
        }

        assertTrue("Expected coin to pour out bottom edge on sustained steep vertical tilt", pouredOut)
    }
}
