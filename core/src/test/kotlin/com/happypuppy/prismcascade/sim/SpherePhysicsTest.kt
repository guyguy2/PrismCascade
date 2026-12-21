package com.happypuppy.prismcascade.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpherePhysicsTest {

    private fun flatGrid(
        width: Int = 10,
        length: Int = 10,
        height: Float = 5f,
        surface: SurfaceType = SurfaceType.STONE,
        slopeX: Float = 0f,
        slopeY: Float = 0f,
    ): CourseGrid {
        val tiles = Array(width * length) {
            CourseTile(baseHeight = height, slopeX = slopeX, slopeY = slopeY, surface = surface)
        }
        return CourseGrid(width, length, tiles)
    }

    @Test
    fun downhillSlopeAcceleratesSphereWithoutInput() {
        val grid = flatGrid(slopeY = -0.35f)
        val sphere = SphereState(wx = 5f, wy = 2f, wz = 5f, grounded = true)
        val events = mutableListOf<SimEvent>()
        val profile = SphereType.COBALT_CORE.profile()
        repeat(30) {
            SpherePhysics.step(sphere, grid, profile, 0f, 0f, 0f, 0f, it / 60f, 1f / 60f, events)
        }
        assertTrue("Expected positive vy downhill, got ${sphere.vy}", sphere.vy > 1.5f)
        assertTrue(sphere.wy > 2.2f)
    }

    @Test
    fun iceCarriesMoreMomentumThanStoneAndMudDampsFastest() {
        val profile = SphereType.COBALT_CORE.profile()
        fun runCoast(surface: SurfaceType): Float {
            val grid = flatGrid(width = 16, length = 16, surface = surface)
            val sphere = SphereState(wx = 4f, wy = 4f, wz = 5f, vx = 8f, grounded = true)
            val events = mutableListOf<SimEvent>()
            repeat(20) {
                SpherePhysics.step(sphere, grid, profile, 0f, 0f, 0f, 0f, it / 60f, 1f / 60f, events)
            }
            return sphere.vx
        }
        val iceVx = runCoast(SurfaceType.ICE)
        val stoneVx = runCoast(SurfaceType.STONE)
        val mudVx = runCoast(SurfaceType.MUD)
        assertTrue("Ice ($iceVx) > Stone ($stoneVx) > Mud ($mudVx)", iceVx > stoneVx && stoneVx > mudVx)
    }

    @Test
    fun boostPadAcceleratesAlongBoostDirectionAndEmitsWhoosh() {
        val grid = flatGrid(surface = SurfaceType.BOOST_PY)
        val sphere = SphereState(wx = 5f, wy = 3f, wz = 5f, grounded = true)
        val events = mutableListOf<SimEvent>()
        SpherePhysics.step(sphere, grid, SphereType.COBALT_CORE.profile(), 0f, 0f, 0f, 0f, 0f, 1f / 60f, events)
        assertTrue(sphere.vy > 0.2f)
        assertTrue(events.any { it is SimEvent.BoostWhoosh })
    }

    @Test
    fun conveyorAppliesDriftBiasAlongBelt() {
        val grid = flatGrid(surface = SurfaceType.CONVEYOR_PX)
        val sphere = SphereState(wx = 3f, wy = 5f, wz = 5f, grounded = true)
        val events = mutableListOf<SimEvent>()
        repeat(30) {
            SpherePhysics.step(sphere, grid, SphereType.COBALT_CORE.profile(), 0f, 0f, 0f, 0f, it / 60f, 1f / 60f, events)
        }
        assertTrue("Conveyor should drift +X, vx=${sphere.vx}", sphere.vx > 1.5f)
    }

    @Test
    fun catapultLaunchesSphereUpwardWithCooldownLock() {
        val grid = flatGrid(surface = SurfaceType.CATAPULT)
        val sphere = SphereState(wx = 5f, wy = 5f, wz = 5f, vy = 2f, grounded = true)
        val events = mutableListOf<SimEvent>()
        SpherePhysics.step(sphere, grid, SphereType.COBALT_CORE.profile(), 0f, 0f, 0f, 0f, 0f, 1f / 60f, events)
        assertFalse(sphere.grounded)
        assertTrue(sphere.vz > 10f)
        assertTrue(sphere.catapultLockTimer > 0.2f)
        assertTrue(events.any { it is SimEvent.BounceCatapult })
    }

    @Test
    fun raisedWallBlocksSphereAndEmitsWallClack() {
        val tiles = Array(100) { CourseTile(baseHeight = 5f, surface = SurfaceType.STONE) }
        for (y in 0 until 10) {
            tiles[y * 10 + 6] = CourseTile(baseHeight = 7.5f, surface = SurfaceType.STONE)
        }
        val grid = CourseGrid(10, 10, tiles)
        val sphere = SphereState(wx = 5.4f, wy = 5.5f, wz = 5f, vx = 9f, grounded = true)
        val events = mutableListOf<SimEvent>()
        repeat(10) {
            SpherePhysics.step(sphere, grid, SphereType.COBALT_CORE.profile(), 0f, 0f, 0f, 0f, it / 60f, 1f / 60f, events)
        }
        assertTrue("Sphere must stay outside wall x <= 6.0, wx=${sphere.wx}", sphere.wx <= 6.0f - SpherePhysics.RADIUS + 0.05f)
        assertTrue(events.any { it is SimEvent.WallClack })
    }

    @Test
    fun flatDropShattersWhileSteepDownwardRampCushionsLanding() {
        val profile = SphereType.COBALT_CORE.profile()

        // Flat stone landing at high downward velocity -> shatters
        val flatGrid = flatGrid(height = 5f, slopeY = 0f)
        val flatSphere = SphereState(wx = 5f, wy = 5f, wz = 5.05f, vy = 8f, vz = -13.5f, grounded = false)
        val flatEvents = mutableListOf<SimEvent>()
        SpherePhysics.step(flatSphere, flatGrid, profile, 0f, 0f, 0f, 0f, 0f, 1f / 60f, flatEvents)
        assertTrue("High flat impact should shatter", flatSphere.shattered)
        assertTrue(flatEvents.any { it is SimEvent.MarbleShatter && it.reason == ShatterReason.DROP_IMPACT })

        // Steep downward slope aligned with vy absorbs normal impact velocity safely
        val rampGrid = flatGrid(height = 5f, slopeY = -0.75f)
        val rampSphere = SphereState(wx = 5f, wy = 5.5f, wz = 5.05f, vy = 8f, vz = -13.5f, grounded = false)
        val rampEvents = mutableListOf<SimEvent>()
        SpherePhysics.step(rampSphere, rampGrid, profile, 0f, 0f, 0f, 0f, 0f, 1f / 60f, rampEvents)
        assertFalse("Aligned downward slope should cushion landing", rampSphere.shattered)
    }

    @Test
    fun pulseTriggersBrakeWhenSlowAndMicroHopWhenMovingWithCooldown() {
        val profile = SphereType.AERO_BRASS.profile()
        val slowSphere = SphereState(wx = 5f, wy = 5f, wz = 5f, vx = 0.5f, grounded = true)
        val events = mutableListOf<SimEvent>()
        assertTrue(SpherePhysics.triggerPulse(slowSphere, profile, events))
        assertTrue(slowSphere.gripPulseTimer > 0.2f)
        assertEquals(profile.pulseCooldown, slowSphere.pulseCooldownTimer, 0.001f)
        assertFalse("Cooldown blocks immediate re-trigger", SpherePhysics.triggerPulse(slowSphere, profile, events))

        val fastSphere = SphereState(wx = 5f, wy = 5f, wz = 5f, vx = 5.0f, grounded = true)
        assertTrue(SpherePhysics.triggerPulse(fastSphere, profile, events))
        assertFalse(fastSphere.grounded)
        assertEquals(SpherePhysics.PULSE_HOP_VZ, fastSphere.vz, 0.001f)
        assertTrue(events.any { it is SimEvent.PulseHop })
    }

    @Test
    fun quartzGliderSurvivesHigherDropThanCobaltCore() {
        val grid = flatGrid(height = 5f)
        val impactVz = -13.2f
        val cobalt = SphereState(wx = 5f, wy = 5f, wz = 5.05f, vz = impactVz, grounded = false)
        val quartz = SphereState(wx = 5f, wy = 5f, wz = 5.05f, vz = impactVz, grounded = false)
        val events = mutableListOf<SimEvent>()
        SpherePhysics.step(cobalt, grid, SphereType.COBALT_CORE.profile(), 0f, 0f, 0f, 0f, 0f, 1f / 60f, events)
        SpherePhysics.step(quartz, grid, SphereType.QUARTZ_GLIDER.profile(), 0f, 0f, 0f, 0f, 0f, 1f / 60f, events)
        assertTrue(cobalt.shattered)
        assertFalse(quartz.shattered)
    }

    @Test
    fun abyssFallBelowMinimumCourseElevationTriggersShatter() {
        val grid = flatGrid(width = 4, length = 4, height = 0f, surface = SurfaceType.VOID)
        val sphere = SphereState(wx = 2f, wy = 2f, wz = -2.0f, vz = -8f, grounded = false, minCourseZ = 2f)
        val events = mutableListOf<SimEvent>()
        SpherePhysics.step(sphere, grid, SphereType.COBALT_CORE.profile(), 0f, 0f, 0f, 0f, 0f, 1f / 60f, events)
        assertTrue(sphere.shattered)
        assertEquals(ShatterReason.ABYSS_FALL, sphere.shatterReason)
        assertTrue(events.any { it is SimEvent.AbyssFall })
    }

    @Test
    fun magnetiteHeavyHasHigherIceTractionThanCobaltCore() {
        val grid = flatGrid(width = 16, length = 16, height = 5f, surface = SurfaceType.ICE)
        val cobalt = SphereState(wx = 4f, wy = 4f, wz = 5f, grounded = true)
        val heavy = SphereState(wx = 4f, wy = 4f, wz = 5f, grounded = true)
        val events = mutableListOf<SimEvent>()
        repeat(15) {
            SpherePhysics.step(cobalt, grid, SphereType.COBALT_CORE.profile(), 1f, 0f, 0f, 0f, it / 60f, 1f / 60f, events)
            SpherePhysics.step(heavy, grid, SphereType.MAGNETITE_HEAVY.profile(), 1f, 0f, 0f, 0f, it / 60f, 1f / 60f, events)
        }
        assertTrue(heavy.vx > cobalt.vx)
    }

    @Test
    fun overdriveIncreasesHorizontalMaxSpeedAndAccel() {
        val grid = flatGrid(width = 20, length = 20, height = 5f, surface = SurfaceType.STONE)
        val normal = SphereState(wx = 2f, wy = 5f, wz = 5f, grounded = true)
        val boosted = SphereState(wx = 2f, wy = 5f, wz = 5f, grounded = true, overdriveTimer = 1.8f)
        val events = mutableListOf<SimEvent>()
        repeat(20) {
            SpherePhysics.step(normal, grid, SphereType.COBALT_CORE.profile(), 1f, 0f, 0f, 0f, it / 60f, 1f / 60f, events)
            SpherePhysics.step(boosted, grid, SphereType.COBALT_CORE.profile(), 1f, 0f, 0f, 0f, it / 60f, 1f / 60f, events)
        }
        assertTrue(boosted.vx > normal.vx)
    }

    @Test
    fun slimeTileDissolvesUnshieldedSphereAndBouncesShieldedSphere() {
        val grid = flatGrid(width = 6, length = 6, height = 5f, surface = SurfaceType.SLIME)
        val exposed = SphereState(wx = 3f, wy = 3f, wz = 5f, grounded = true)
        val shielded = SphereState(wx = 3f, wy = 3f, wz = 5f, grounded = true, hasShield = true)
        val eventsA = mutableListOf<SimEvent>()
        val eventsB = mutableListOf<SimEvent>()
        SpherePhysics.step(exposed, grid, SphereType.COBALT_CORE.profile(), 0f, 0f, 0f, 0f, 0f, 1f / 60f, eventsA)
        SpherePhysics.step(shielded, grid, SphereType.COBALT_CORE.profile(), 0f, 0f, 0f, 0f, 0f, 1f / 60f, eventsB)
        assertTrue(exposed.shattered)
        assertEquals(ShatterReason.SLIME_DISSOLVE, exposed.shatterReason)
        assertFalse(shielded.shattered)
        assertTrue(shielded.vz > 3f)
    }

    @Test
    fun movingPlatformCarriesGroundedSphereAlongX() {
        val tiles = Array(100) { CourseTile(baseHeight = 0f, surface = SurfaceType.VOID) }
        val plat = MovingPlatformDef(0, 3f, 3f, 3, 3, 5f, ampX = 2.0f, ampY = 0f, ampZ = 0f, periodSec = 4f)
        val grid = CourseGrid(10, 10, tiles, listOf(plat))
        val sphere = SphereState(wx = 4.5f, wy = 4.5f, wz = 5f, grounded = true)
        val events = mutableListOf<SimEvent>()
        SpherePhysics.step(sphere, grid, SphereType.COBALT_CORE.profile(), 0f, 0f, 0f, 0f, 0f, 1f / 60f, events)
        assertTrue("Sphere should ride +X platform velocity, wx=${sphere.wx}", sphere.wx > 4.51f)
    }

    @Test
    fun fullSteeringReachesSnappySpeedBelowMaxCap() {
        val grid = flatGrid(width = 24, length = 10, height = 5f, surface = SurfaceType.STONE)
        val sphere = SphereState(wx = 2f, wy = 5f, wz = 5f, grounded = true)
        val events = mutableListOf<SimEvent>()
        val profile = SphereType.COBALT_CORE.profile()
        repeat(15) { // 0.25s launch
            SpherePhysics.step(sphere, grid, profile, 1f, 0f, 0f, 0f, it / 60f, 1f / 60f, events)
        }
        assertTrue("Expected snappy launch speed > 4.0 u/s after 0.25s, got ${sphere.vx}", sphere.vx > 4.0f)

        repeat(120) { // reach steady state safely within MAX_WIDTH=24
            sphere.wx = 12f
            SpherePhysics.step(sphere, grid, profile, 1f, 0f, 0f, 0f, (15 + it) / 60f, 1f / 60f, events)
        }
        assertTrue("Steady state should exceed old 6.9 u/s cap, got ${sphere.vx}", sphere.vx > 9.0f)
        assertTrue("Steady state must stay below MAX_HORIZ_SPEED, got ${sphere.vx}", sphere.vx < SpherePhysics.MAX_HORIZ_SPEED)
    }

    @Test
    fun predictPulseActionDistinguishesGripVsHop() {
        val slowGrounded = SphereState(wx = 5f, wy = 5f, wz = 5f, vx = 0.5f, grounded = true)
        assertEquals(PulseAction.GRIP, SpherePhysics.predictPulseAction(slowGrounded))

        val fastGrounded = SphereState(wx = 5f, wy = 5f, wz = 5f, vx = 3.0f, grounded = true)
        assertEquals(PulseAction.HOP, SpherePhysics.predictPulseAction(fastGrounded))

        val airborneSlow = SphereState(wx = 5f, wy = 5f, wz = 6f, vx = 0.2f, grounded = false)
        assertEquals(PulseAction.HOP, SpherePhysics.predictPulseAction(airborneSlow))
    }

    @Test
    fun requestPulseBuffersHopAcrossLandingAndExtendedCoyoteWindow() {
        val grid = flatGrid(width = 10, length = 10, height = 5f, surface = SurfaceType.STONE)
        val profile = SphereType.COBALT_CORE.profile()
        val events = mutableListOf<SimEvent>()

        // Extended coyote window: 0.10s after leaving ledge still hops
        val coyoteSphere = SphereState(wx = 5f, wy = 5f, wz = 5.4f, vx = 3f, grounded = false, coyoteTimer = 0.10f)
        assertTrue(SpherePhysics.triggerPulse(coyoteSphere, profile, events))
        assertEquals(SpherePhysics.PULSE_HOP_VZ, coyoteSphere.vz, 0.001f)

        // Input buffer: tap while airborne past coyote, land shortly after -> fires automatically
        val landingEvents = mutableListOf<SimEvent>()
        val landingSphere = SphereState(wx = 5f, wy = 5f, wz = 5.25f, vx = 4f, vz = -6f, grounded = false, coyoteTimer = 0f)
        assertFalse(SpherePhysics.requestPulse(landingSphere, profile, landingEvents))
        assertTrue(landingSphere.pulseBufferTimer > 0.10f)

        // Step 6 frames (0.10s) so sphere lands and buffered hop fires
        repeat(6) {
            SpherePhysics.step(landingSphere, grid, profile, 0f, 0f, 0f, 0f, it / 60f, 1f / 60f, landingEvents)
        }
        assertTrue("Buffered hop should fire upon landing", landingEvents.any { it is SimEvent.PulseHop })
        assertEquals(0f, landingSphere.pulseBufferTimer, 0.0001f)
    }

    @Test
    fun bufferedPulseExpiresWhenCooldownLastsMuchLonger() {
        val grid = flatGrid(width = 10, length = 10, height = 5f, surface = SurfaceType.STONE)
        val profile = SphereType.COBALT_CORE.profile()
        val events = mutableListOf<SimEvent>()
        val sphere = SphereState(wx = 5f, wy = 5f, wz = 5f, vx = 4f, grounded = true, pulseCooldownTimer = 1.2f)
        assertFalse(SpherePhysics.requestPulse(sphere, profile, events))
        repeat(15) { // 0.25s > PULSE_BUFFER_DURATION (0.15s)
            SpherePhysics.step(sphere, grid, profile, 0f, 0f, 0f, 0f, it / 60f, 1f / 60f, events)
        }
        assertEquals(0f, sphere.pulseBufferTimer, 0.0001f)
        assertTrue("Buffered pulse must expire cleanly without firing late", events.none { it is SimEvent.PulseHop })
    }
}
