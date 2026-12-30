package com.silvereagle.magic.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoinPhysicsEngineTest {

    private fun advancePastSpawnGrace(engine: CoinPhysicsEngine) {
        repeat(15) {
            engine.step(
                dtSeconds = 0.03f,
                accelX = 0f,
                accelY = 0f,
                tiltSensitivity = 1f,
                allowPourOut = true
            )
        }
    }

    @Test
    fun tiltingSidewaysAlwaysBouncesOffLeftAndRightEvenAtVerticalMiddle() {
        val engine = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
            // Exact Left-Middle (y = 1000) under maximum 90-degree sideways tilt
            spawnAt(centerX = 140f, centerY = 1000f)
        }
        advancePastSpawnGrace(engine)
        engine.vx = -900f

        var sawBounce = false
        repeat(25) {
            val res = engine.step(
                dtSeconds = 0.03f,
                accelX = -9.8f,
                accelY = 0f,
                tiltSensitivity = 1.8f,
                allowPourOut = true,
                sidewaysSensitivity = 1.5f
            )
            assertFalse("Sideways tilting must NEVER exit through left/right border", res.pouredOutBottom)
            if (res.impacts.any { it.wall == CoinPhysicsEngine.Wall.LEFT }) {
                sawBounce = true
            }
        }
        assertTrue("Expected solid bounce impact on left wall", sawBounce)
    }

    @Test
    fun normalVerticalTiltAtBottomCenterBouncesWithoutExiting() {
        val engine = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
            spawnAt(centerX = 500f, centerY = 1850f)
        }
        advancePastSpawnGrace(engine)

        // ~50° tilt (sin(50°) * 9.81 ≈ 7.5 m/s²) — well below near-vertical threshold
        repeat(30) {
            val res = engine.step(
                dtSeconds = 0.03f,
                accelX = 0f,
                accelY = 7.5f,
                tiltSensitivity = 1.8f,
                allowPourOut = true
            )
            assertFalse("Normal tilt below near-vertical must bounce and stay inside screen", res.pouredOutBottom)
        }
    }

    @Test
    fun nearVerticalTiltDropsOutAtBottomCenterAndTopCenterOnly() {
        // 1. Bottom-Center near vertical upright -> exits BOTTOM
        val bottomEngine = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
            spawnAt(centerX = 500f, centerY = 1860f)
        }
        advancePastSpawnGrace(bottomEngine)
        var bottomExit: CoinPhysicsEngine.Wall? = null
        repeat(25) {
            val res = bottomEngine.step(
                dtSeconds = 0.03f,
                accelX = 0.2f,
                accelY = 9.5f,
                tiltSensitivity = 1.8f,
                allowPourOut = true
            )
            if (res.pouredOutBottom) {
                bottomExit = res.exitWall
                return@repeat
            }
        }
        assertEquals(CoinPhysicsEngine.Wall.BOTTOM, bottomExit)

        // 2. Top-Center near vertical upside-down -> exits TOP
        val topEngine = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
            spawnAt(centerX = 500f, centerY = 140f)
        }
        advancePastSpawnGrace(topEngine)
        var topExit: CoinPhysicsEngine.Wall? = null
        repeat(25) {
            val res = topEngine.step(
                dtSeconds = 0.03f,
                accelX = -0.2f,
                accelY = -9.5f,
                tiltSensitivity = 1.8f,
                allowPourOut = true
            )
            if (res.pouredOutBottom) {
                topExit = res.exitWall
                return@repeat
            }
        }
        assertEquals(CoinPhysicsEngine.Wall.TOP, topExit)

        // 3. Off-center bottom even at near vertical -> stays trapped
        val offCenterEngine = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
            spawnAt(centerX = 820f, centerY = 1860f)
        }
        advancePastSpawnGrace(offCenterEngine)
        repeat(25) {
            val res = offCenterEngine.step(
                dtSeconds = 0.03f,
                accelX = 0f,
                accelY = 9.6f,
                tiltSensitivity = 1.8f,
                allowPourOut = true
            )
            assertFalse("Off-center bottom must bounce even at near-vertical", res.pouredOutBottom)
        }
    }

    @Test
    fun leftAndRightMiddlePullOutOnlyWorksWhenPhoneIsFlatAndStationary() {
        val engine = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
        }

        // Flat phone + Left-Middle pull -> exits LEFT
        assertEquals(
            CoinPhysicsEngine.Wall.LEFT,
            engine.evaluateFlatSidePullExit(posX = 60f, posY = 1000f, accelX = 0.4f, accelY = -0.3f)
        )
        // Flat phone + Right-Middle pull -> exits RIGHT
        assertEquals(
            CoinPhysicsEngine.Wall.RIGHT,
            engine.evaluateFlatSidePullExit(posX = 940f, posY = 1000f, accelX = -0.5f, accelY = 0.4f)
        )
        // Tilted phone on X axis -> side pull blocked
        assertNull(
            engine.evaluateFlatSidePullExit(posX = 60f, posY = 1000f, accelX = -4.0f, accelY = 0f)
        )
        // Tilted phone on Y axis -> side pull blocked
        assertNull(
            engine.evaluateFlatSidePullExit(posX = 940f, posY = 1000f, accelX = 0f, accelY = 4.0f)
        )
        // Flat phone but off-middle (upper side) -> side pull blocked
        assertNull(
            engine.evaluateFlatSidePullExit(posX = 60f, posY = 400f, accelX = 0f, accelY = 0f)
        )
    }

    @Test
    fun higherSidewaysSensitivityAcceleratesFaster() {
        val heavy = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
            spawnAt(centerX = 500f, centerY = 1000f)
        }
        val light = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
            spawnAt(centerX = 500f, centerY = 1000f)
        }

        heavy.step(dtSeconds = 0.04f, accelX = 5.0f, accelY = 0f, tiltSensitivity = 2.2f, allowPourOut = true, sidewaysSensitivity = 2.0f)
        light.step(dtSeconds = 0.04f, accelX = 5.0f, accelY = 0f, tiltSensitivity = 0.8f, allowPourOut = true, sidewaysSensitivity = 0.8f)
        assertTrue("Heavier gravity + sideways sensitivity should move coin significantly faster", heavy.vx > light.vx * 3f)
    }
}
