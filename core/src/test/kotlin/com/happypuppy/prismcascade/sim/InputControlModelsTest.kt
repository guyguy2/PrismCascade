package com.happypuppy.prismcascade.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class InputControlModelsTest {

    @Test
    fun trackballIgnoresJitterBelowDeadzoneAndScalesWithSensitivity() {
        val jitter = TrackballModel.computeSteering(0.4f, 0.3f, 1f / 60f, 1.0f)
        assertEquals(0f, jitter.x, 0.0001f)
        assertEquals(0f, jitter.y, 0.0001f)

        // Medium drag at 120Hz (220 u/s -> ~1.83u per frame) must still steer smoothly
        val medium120Hz = TrackballModel.computeSteering(1.83f, 0f, 1f / 120f, 1.0f)
        assertTrue("Expected noticeable steering at 120Hz, got ${medium120Hz.x}", medium120Hz.x > 0.4f)

        val lowSens = TrackballModel.computeSteering(2.5f, 0f, 1f / 60f, 0.6f)
        val highSens = TrackballModel.computeSteering(2.5f, 0f, 1f / 60f, 1.8f)
        assertTrue(highSens.x > lowSens.x)
        assertEquals(0f, highSens.y, 0.0001f)

        val saturated = TrackballModel.computeSteering(200f, 200f, 1f / 60f, 1.8f)
        assertTrue(hypot(saturated.x, saturated.y) <= 1.001f)
    }

    @Test
    fun trackballBlendClampsToUnitCircleAndReversesSnappily() {
        val firstFlick = TrackballModel.blendImpulse(Vec2(0f, 0f), Vec2(1f, 0f))
        assertTrue("First flick should jump to >= 0.80, got ${firstFlick.x}", firstFlick.x >= 0.80f)

        val diagonal = TrackballModel.blendImpulse(Vec2(0.8f, 0.8f), Vec2(1f, 1f))
        assertTrue("Diagonal blend must stay within unit circle, got ${hypot(diagonal.x, diagonal.y)}", hypot(diagonal.x, diagonal.y) <= 1.001f)

        val reversed = TrackballModel.blendImpulse(Vec2(1f, 0f), Vec2(-1f, 0f))
        assertTrue("Opposite flick must immediately reverse direction, got ${reversed.x}", reversed.x < -0.4f)
    }

    @Test
    fun trackballDecayRetainsMoreImpulseWhilePointerActiveAndSettlesToZero() {
        val start = Vec2(1f, 0f)
        val activeAfter100ms = TrackballModel.decayImpulse(start, 0.10f, pointerActive = true)
        val releasedAfter100ms = TrackballModel.decayImpulse(start, 0.10f, pointerActive = false)
        assertTrue(
            "Active hold (${activeAfter100ms.x}) should retain more impulse than release (${releasedAfter100ms.x})",
            activeAfter100ms.x > releasedAfter100ms.x,
        )
        assertTrue("Released flick should still carry > 0.50 at 100ms", releasedAfter100ms.x > 0.50f)

        val settled = TrackballModel.decayImpulse(Vec2(0.004f, 0f), 0.016f, pointerActive = false)
        assertEquals(0f, settled.x, 0.0001f)
        assertEquals(0f, settled.y, 0.0001f)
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
    fun trackballVelocityDeadzoneIsRefreshRateIndependentAcross60HzAnd120Hz() {
        val steer60Hz = TrackballModel.computeSteering(100f / 60f, 0f, 1f / 60f, 1.0f)
        val steer120Hz = TrackballModel.computeSteering(100f / 120f, 0f, 1f / 120f, 1.0f)
        assertTrue("100 u/s drag at 60Hz should steer", steer60Hz.x > 0.2f)
        assertEquals("F4: 100 u/s drag at 120Hz must match 60Hz", steer60Hz.x, steer120Hz.x, 0.001f)

        val fast60Hz = TrackballModel.computeSteering(150f / 60f, 0f, 1f / 60f, 1.0f)
        val fast120Hz = TrackballModel.computeSteering(150f / 120f, 0f, 1f / 120f, 1.0f)
        assertEquals("F4: 150 u/s drag at 120Hz must match 60Hz", fast60Hz.x, fast120Hz.x, 0.001f)
    }

    @Test
    fun trackballSameFrameFlickBeforeTouchUpIsConsumedOnceAndCleared() {
        val state = TrackballTouchState()
        state.onTouchDown(100f, 100f)
        state.onTouchDragged(120f, 100f)
        state.onTouchUp()

        val first = state.sampleFrame(1f / 60f, 1.0f)
        assertTrue("F3: Same-frame flick before touchUp must produce non-zero impulse, got ${first.x}", first.x > 0.5f)
        assertEquals("Pending dx must clear after consumption", 0f, state.pendingDx, 0.0001f)
        assertEquals("Pending dy must clear after consumption", 0f, state.pendingDy, 0.0001f)

        val second = state.sampleFrame(1f / 60f, 1.0f)
        assertTrue("Released flick must decay monotonically", second.x < first.x && second.x > 0f)
    }

    @Test
    fun trackballSubDeadzoneDragDoesNotAccumulateSawtoothSpike() {
        val state = TrackballTouchState()
        state.onTouchDown(100f, 100f)
        // 30 u/s drag (< 48 u/s deadzone) across 10 frames at 120Hz must stay zero
        var x = 100f
        repeat(10) {
            x += 30f / 120f
            state.onTouchDragged(x, 100f)
            val v = state.sampleFrame(1f / 120f, 1.0f)
            assertEquals("F4: Sub-deadzone slow drag must stay zero without sawtooth spike", 0f, v.x, 0.0001f)
        }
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
