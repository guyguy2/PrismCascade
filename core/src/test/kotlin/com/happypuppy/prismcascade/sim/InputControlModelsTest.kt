package com.happypuppy.prismcascade.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class InputControlModelsTest {

    @Test
    fun trackballIgnoresJitterBelowDeadzoneAndScalesWithSensitivity() {
        val jitter = TrackballModel.computeSteering(1.2f, 1.5f, 1f / 60f, 1.0f)
        assertEquals(0f, jitter.x, 0.0001f)
        assertEquals(0f, jitter.y, 0.0001f)

        val lowSens = TrackballModel.computeSteering(5f, 0f, 1f / 60f, 0.6f)
        val highSens = TrackballModel.computeSteering(5f, 0f, 1f / 60f, 1.8f)
        assertTrue(highSens.x > lowSens.x)
        assertEquals(0f, highSens.y, 0.0001f)

        val saturated = TrackballModel.computeSteering(200f, 200f, 1f / 60f, 1.8f)
        assertTrue(hypot(saturated.x, saturated.y) <= 1.001f)
    }

    @Test
    fun virtualStickAppliesTwelvePercentDeadzoneAndUnitCircleClamp() {
        // Inside 12% of 64 = 7.68 u deadzone
        val inside = VirtualStickModel.computeSteering(100f, 100f, 104f, 103f)
        assertEquals(0f, inside.x, 0.0001f)
        assertEquals(0f, inside.y, 0.0001f)

        val mid = VirtualStickModel.computeSteering(100f, 100f, 136f, 100f)
        assertTrue(mid.x in 0.4f..0.6f)

        val farDiagonal = VirtualStickModel.computeSteering(100f, 100f, 300f, 300f)
        assertEquals(1.0f, hypot(farDiagonal.x, farDiagonal.y), 0.001f)
    }

    @Test
    fun tiltRecalibrationZerosCurrentPostureAndClampsSixToTwentySixDegrees() {
        val tilt = TiltCalibrationModel()
        val resting = TiltSample(x = 0.08f, y = -0.55f, available = true)
        tilt.recalibrate(resting)

        val neutralOut = tilt.computeSteering(resting)
        assertEquals(0f, neutralOut.x, 0.0001f)
        assertEquals(0f, neutralOut.y, 0.0001f)

        // Small tremor inside 6 deg (~0.1045) stays zero
        val smallShift = TiltSample(x = 0.14f, y = -0.55f, available = true)
        assertEquals(0f, tilt.computeSteering(smallShift).x, 0.0001f)

        // Mid tilt (~16 deg = 0.275) produces partial output
        val midTilt = TiltSample(x = 0.08f + 0.275f, y = -0.55f, available = true)
        val midOut = tilt.computeSteering(midTilt)
        assertTrue(midOut.x in 0.4f..0.65f)

        // Extreme tilt (> 26 deg = 0.438) clamps cleanly to 1.0
        val maxTilt = TiltSample(x = 0.08f + 0.70f, y = -0.55f, available = true)
        val maxOut = tilt.computeSteering(maxTilt)
        assertEquals(1.0f, maxOut.x, 0.001f)
    }

    @Test
    fun unavailableTiltSampleReturnsZero() {
        val tilt = TiltCalibrationModel()
        val out = tilt.computeSteering(TiltSample(x = 0.5f, y = 0.5f, available = false))
        assertEquals(0f, out.x, 0.0001f)
        assertEquals(0f, out.y, 0.0001f)
    }

    @Test
    fun trackballZeroDtReturnsZeroSafely() {
        val out = TrackballModel.computeSteering(25f, 10f, 0f, 1.0f)
        assertEquals(0f, out.x, 0.0001f)
        assertEquals(0f, out.y, 0.0001f)
    }

    @Test
    fun virtualStickZeroDistanceReturnsZero() {
        val out = VirtualStickModel.computeSteering(200f, 200f, 200f, 200f)
        assertEquals(0f, out.x, 0.0001f)
        assertEquals(0f, out.y, 0.0001f)
    }

    @Test
    fun virtualStickAnchorClampSupportsWideIpadAndTallIphoneViewports() {
        // Wide iPad (~3:4 under ExtendViewport(540, 960)): leftX = -90, worldW = 720
        val ipadRight = VirtualStickModel.clampAnchor(
            wx = 620f,
            wy = 220f,
            leftX = -90f,
            bottomY = 0f,
            worldW = 720f,
            topHudBottomY = 820f,
            safeBottom = 20f,
        )
        assertEquals(566f, ipadRight.x, 0.001f)
        assertEquals(220f, ipadRight.y, 0.001f)

        val ipadLeft = VirtualStickModel.clampAnchor(
            wx = -80f,
            wy = 220f,
            leftX = -90f,
            bottomY = 0f,
            worldW = 720f,
            topHudBottomY = 820f,
            safeBottom = 20f,
        )
        assertEquals(-26f, ipadLeft.x, 0.001f)

        // Tall iPhone (~19.5:9 under ExtendViewport(540, 960)): bottomY = -105, safeBottom = 34
        val iphoneLow = VirtualStickModel.clampAnchor(
            wx = 180f,
            wy = -100f,
            leftX = 0f,
            bottomY = -105f,
            worldW = 540f,
            topHudBottomY = 920f,
            safeBottom = 34f,
        )
        assertEquals(180f, iphoneLow.x, 0.001f)
        assertEquals(-23f, iphoneLow.y, 0.001f)

        val iphoneMid = VirtualStickModel.clampAnchor(
            wx = 200f,
            wy = 500f,
            leftX = 0f,
            bottomY = -105f,
            worldW = 540f,
            topHudBottomY = 920f,
            safeBottom = 34f,
        )
        assertEquals(500f, iphoneMid.y, 0.001f)
    }
}
