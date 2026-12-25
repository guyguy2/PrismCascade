package com.happypuppy.prismcascade.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class IsoProjectionAndGridTest {

    @Test
    fun higherElevationMapsHigherOnScreen() {
        val low = IsoProjection.worldToScreen(5f, 5f, 2f, 5f, 5f, 2f, 270f, 480f)
        val high = IsoProjection.worldToScreen(5f, 5f, 6f, 5f, 5f, 2f, 270f, 480f)
        assertEquals(low.sx, high.sx, 0.001f)
        assertTrue(high.sy > low.sy)
        assertEquals(4f * IsoProjection.ELEV_PX, high.sy - low.sy, 0.01f)
    }

    @Test
    fun increasingWxPlusWyMapsDownwardOnScreen() {
        val top = IsoProjection.worldToScreen(2f, 2f, 5f, 2f, 2f, 5f, 270f, 500f)
        val down = IsoProjection.worldToScreen(6f, 6f, 5f, 2f, 2f, 5f, 270f, 500f)
        assertEquals(top.sx, down.sx, 0.001f)
        assertTrue(down.sy < top.sy)
    }

    @Test
    fun increasingWxMovesDownRightAndWyMovesDownLeft() {
        val origin = IsoProjection.worldToScreen(4f, 4f, 4f, 4f, 4f, 4f, 270f, 480f)
        val plusX = IsoProjection.worldToScreen(5f, 4f, 4f, 4f, 4f, 4f, 270f, 480f)
        val plusY = IsoProjection.worldToScreen(4f, 5f, 4f, 4f, 4f, 4f, 270f, 480f)
        assertEquals(IsoProjection.HALF_TILE_W, plusX.sx - origin.sx, 0.01f)
        assertEquals(-IsoProjection.HALF_TILE_H, plusX.sy - origin.sy, 0.01f)
        assertEquals(-IsoProjection.HALF_TILE_W, plusY.sx - origin.sx, 0.01f)
        assertEquals(-IsoProjection.HALF_TILE_H, plusY.sy - origin.sy, 0.01f)
    }

    @Test
    fun screenRightAndDownInputProduceOrthogonalUnitWorldForces() {
        val right = IsoProjection.screenInputToWorldForce(1f, 0f)
        val down = IsoProjection.screenInputToWorldForce(0f, -1f)
        assertTrue(right.x > 0f && right.y < 0f)
        assertTrue(down.x > 0f && down.y > 0f)
        val dot = right.x * down.x + right.y * down.y
        assertEquals(0f, dot, 0.001f)
        assertEquals(1f, kotlin.math.hypot(right.x, right.y), 0.001f)
        assertEquals(1f, kotlin.math.hypot(down.x, down.y), 0.001f)
    }

    @Test
    fun screenInputMagnitudeOverOneIsNormalized() {
        val force = IsoProjection.screenInputToWorldForce(3f, 4f)
        assertEquals(1f, kotlin.math.hypot(force.x, force.y), 0.001f)
    }

    @Test
    fun continuousRampSlopeInterpolatesElevationSmoothly() {
        val tiles = Array(9) {
            CourseTile(baseHeight = 5.0f, slopeX = 0f, slopeY = -0.5f, surface = SurfaceType.STONE)
        }
        val grid = CourseGrid(3, 3, tiles)
        val sStart = grid.sampleSurface(1.5f, 1.05f, 0f)
        val sMid = grid.sampleSurface(1.5f, 1.50f, 0f)
        val sEnd = grid.sampleSurface(1.5f, 1.95f, 0f)
        assertTrue(sStart.solid && sMid.solid && sEnd.solid)
        assertTrue(sStart.z > sMid.z && sMid.z > sEnd.z)
        assertEquals(5.0f, sMid.z, 0.001f)
        assertTrue(sStart.ny > 0f && sStart.nz > 0f)
    }

    @Test
    fun movingPlatformBridgesVoidAndUpdatesElevation() {
        val tiles = Array(16) { CourseTile(baseHeight = 0f, surface = SurfaceType.VOID) }
        val plat = MovingPlatformDef(
            id = 0,
            originTx = 1f,
            originTy = 1f,
            widthTiles = 2,
            lengthTiles = 2,
            baseZ = 6f,
            ampX = 0f,
            ampY = 0f,
            ampZ = 1.5f,
            periodSec = 4f,
        )
        val grid = CourseGrid(4, 4, tiles, listOf(plat))
        val atZero = grid.sampleSurface(1.5f, 1.5f, 0f)
        val atQuarter = grid.sampleSurface(1.5f, 1.5f, 1f)
        assertTrue(atZero.solid && atQuarter.solid)
        assertEquals(6.0f, atZero.z, 0.01f)
        assertEquals(7.5f, atQuarter.z, 0.01f)
        assertFalse(grid.sampleSurface(0.2f, 0.2f, 0f).solid)
    }

    @Test
    fun splitMixPrngIsDeterministic() {
        val a = SplitMix64(42L)
        val b = SplitMix64(42L)
        for (i in 0 until 20) {
            assertEquals(a.nextLong(), b.nextLong())
        }
        val c = SplitMix64(99L)
        assertNotEquals(SplitMix64(42L).nextLong(), c.nextLong())
        val f = SplitMix64(123L).range(2f, 5f)
        assertTrue(f in 2f..5f)
    }

    @Test
    fun outOfBoundsGridQueriesReturnNonSolidEmptySample() {
        val grid = CourseGrid(3, 3, Array(9) { CourseTile(baseHeight = 5f, surface = SurfaceType.STONE) })
        assertFalse(grid.sampleSurface(-0.1f, 1.5f, 0f).solid)
        assertFalse(grid.sampleSurface(3.1f, 1.5f, 0f).solid)
        assertFalse(grid.sampleSurface(1.5f, -0.5f, 0f).solid)
        assertFalse(grid.sampleSurface(1.5f, 3.2f, 0f).solid)
    }

    @Test
    fun movingPlatformVelocityMatchesDerivativeOfSinusoidalMotion() {
        val plat = MovingPlatformDef(0, 1f, 1f, 2, 2, 5f, ampX = 2f, ampY = 0f, ampZ = 0f, periodSec = 4f)
        val velAtZero = plat.currentVelocity(0f)
        val velAtPeak = plat.currentVelocity(1f)
        assertTrue(velAtZero.x > 3.0f)
        assertEquals(0f, velAtPeak.x, 0.01f)
    }

    @Test
    fun courseSixHigherStaticBridgeIsNotOverriddenByLowerMovingShuttle() {
        val c6 = CourseCatalog.get(5)
        // Moving shuttle: originTy = 46.5, ampY = 2.0, periodSec = 3.6 -> at t = 2.7s, sin = -1, minY = 44.5
        val tMinY = 3.6f * 0.75f
        val bridgeSample = c6.grid.sampleSurface(10.0f, 45.2f, tMinY)
        assertTrue("Bridge sample must be solid", bridgeSample.solid)
        assertEquals("F5: Higher static bridge (z=11.0) must win over lower shuttle (z=10.4)", 11.0f, bridgeSample.z, 0.01f)
        assertEquals("F5: Static bridge must report platformId = -1", -1, bridgeSample.platformId)

        // Just past the bridge (y = 46.5 is VOID statically), the shuttle must carry the sphere
        val shuttleSample = c6.grid.sampleSurface(10.0f, 46.5f, tMinY)
        assertTrue("Shuttle sample over void must be solid", shuttleSample.solid)
        assertEquals(10.4f, shuttleSample.z, 0.01f)
        assertEquals(0, shuttleSample.platformId)
    }

    @Test
    fun screenInputUpAndLeftMapToOppositeDiagonalWorldAxes() {
        val up = IsoProjection.screenInputToWorldForce(0f, 1f)
        val left = IsoProjection.screenInputToWorldForce(-1f, 0f)
        assertTrue(up.x < 0f && up.y < 0f)
        assertTrue(left.x < 0f && left.y > 0f)
    }
}
