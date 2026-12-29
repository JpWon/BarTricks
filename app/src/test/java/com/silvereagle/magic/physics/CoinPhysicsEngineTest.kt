package com.silvereagle.magic.physics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun coinBouncesOffOffCenterWallsAsPhysicalBarrier() {
        val engine = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
            // Upper-left edge (well above vertical midpoint y = 1000)
            spawnAt(centerX = 140f, centerY = 450f, initialVx = 0f, initialVy = 0f)
        }
        advancePastSpawnGrace(engine)
        engine.vx = -900f

        val result = engine.step(
            dtSeconds = 0.04f,
            accelX = -8.5f,
            accelY = 0f,
            tiltSensitivity = 1.8f,
            allowPourOut = true
        )

        assertEquals(120f, engine.x, 0.01f)
        assertTrue("Expected left wall bounce impact", result.impacts.any { it.wall == CoinPhysicsEngine.Wall.LEFT })
        assertTrue("Expected velocity reversal after left bounce", engine.vx > 0f)
        assertFalse("Off-center border must never allow exit", result.pouredOutBottom)
    }

    @Test
    fun offCenterBottomAndTopWallsNeverExitEvenUnderSteepTilt() {
        val engine = CoinPhysicsEngine().apply {
            stageWidth = 1000f
            stageHeight = 2000f
            radius = 120f
            // Off-center toward right corner (center is x = 500)
            spawnAt(centerX = 820f, centerY = 1860f)
        }
        advancePastSpawnGrace(engine)

        repeat(20) {
            val res = engine.step(
                dtSeconds = 0.03f,
                accelX = 0f,
                accelY = 9.4f,
                tiltSensitivity = 1.8f,
                allowPourOut = true
            )
            assertFalse("Off-center bottom edge must bounce solidly", res.pouredOutBottom)
        }
    }

    @Test
    fun allFourExactCenterMidpointsAllowCleanExit() {
        fun assertCenterGateExits(
            startX: Float,
            startY: Float,
            accelX: Float,
            accelY: Float,
            expectedWall: CoinPhysicsEngine.Wall
        ) {
            val engine = CoinPhysicsEngine().apply {
                stageWidth = 1000f
                stageHeight = 2000f
                radius = 120f
                spawnAt(centerX = startX, centerY = startY)
            }
            advancePastSpawnGrace(engine)

            var exitedWall: CoinPhysicsEngine.Wall? = null
            repeat(25) {
                val res = engine.step(
                    dtSeconds = 0.03f,
                    accelX = accelX,
                    accelY = accelY,
                    tiltSensitivity = 1.8f,
                    allowPourOut = true,
                    sidewaysSensitivity = 1.35f,
                    allowSideSlip = true
                )
                if (res.pouredOutBottom) {
                    exitedWall = res.exitWall
                    return@repeat
                }
            }
            assertEquals("Expected clean exit through $expectedWall center gate", expectedWall, exitedWall)
        }

        // Top-Center
        assertCenterGateExits(startX = 500f, startY = 150f, accelX = 0f, accelY = -6.0f, expectedWall = CoinPhysicsEngine.Wall.TOP)
        // Bottom-Center
        assertCenterGateExits(startX = 500f, startY = 1850f, accelX = 0f, accelY = 6.0f, expectedWall = CoinPhysicsEngine.Wall.BOTTOM)
        // Left-Middle
        assertCenterGateExits(startX = 150f, startY = 1000f, accelX = -6.0f, accelY = 0f, expectedWall = CoinPhysicsEngine.Wall.LEFT)
        // Right-Middle
        assertCenterGateExits(startX = 850f, startY = 1000f, accelX = 6.0f, accelY = 0f, expectedWall = CoinPhysicsEngine.Wall.RIGHT)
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
