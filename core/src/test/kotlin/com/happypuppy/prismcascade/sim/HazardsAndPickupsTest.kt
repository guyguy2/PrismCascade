package com.happypuppy.prismcascade.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HazardsAndPickupsTest {

    private fun stoneGrid(): CourseGrid {
        val tiles = Array(144) { CourseTile(baseHeight = 5f, surface = SurfaceType.STONE) }
        return CourseGrid(12, 12, tiles)
    }

    @Test
    fun steelRamPatrolsAndScalesKnockbackByMassMultiplier() {
        val grid = stoneGrid()
        val spec = EnemySpec(0, EnemyType.STEEL_RAM, 4f, 5f, 8f, 5f, 5f, speed = 4.5f)
        val cobalt = SphereState(wx = 4.2f, wy = 5f, wz = 5f, grounded = true)
        val heavy = SphereState(wx = 4.2f, wy = 5f, wz = 5f, grounded = true)
        val eventsA = mutableListOf<SimEvent>()
        val eventsB = mutableListOf<SimEvent>()

        HazardSystem.stepEnemies(listOf(ActiveEnemy(spec)), cobalt, grid, SphereType.COBALT_CORE.profile(), 0f, 1f / 60f, eventsA)
        HazardSystem.stepEnemies(listOf(ActiveEnemy(spec)), heavy, grid, SphereType.MAGNETITE_HEAVY.profile(), 0f, 1f / 60f, eventsB)

        assertTrue(eventsA.any { it is SimEvent.RamClang })
        assertTrue(eventsB.any { it is SimEvent.RamClang })
        assertTrue("Magnetite Heavy reduces knockback", heavy.horizSpeed() < cobalt.horizSpeed())
    }

    @Test
    fun corrosiveSlimeDissolvesUnshieldedAndShieldPrismAbsorbsSafely() {
        val grid = stoneGrid()
        val spec = EnemySpec(1, EnemyType.CORROSIVE_SLIME, 5f, 5f, 7f, 5f, 5f, speed = 2.0f)

        val exposed = SphereState(wx = 5.1f, wy = 5f, wz = 5f, grounded = true, hasShield = false)
        val eventsExposed = mutableListOf<SimEvent>()
        HazardSystem.stepEnemies(listOf(ActiveEnemy(spec)), exposed, grid, SphereType.COBALT_CORE.profile(), 0f, 1f / 60f, eventsExposed)
        assertTrue(exposed.shattered)
        assertEquals(ShatterReason.SLIME_DISSOLVE, exposed.shatterReason)

        val shielded = SphereState(wx = 5.1f, wy = 5f, wz = 5f, grounded = true, hasShield = true)
        val eventsShielded = mutableListOf<SimEvent>()
        HazardSystem.stepEnemies(listOf(ActiveEnemy(spec)), shielded, grid, SphereType.COBALT_CORE.profile(), 0f, 1f / 60f, eventsShielded)
        assertFalse(shielded.shattered)
        assertFalse(shielded.hasShield)
        assertTrue(shielded.shieldTimer > 0.5f)
        assertTrue(shielded.vz > 3f)
        assertTrue(eventsShielded.any { it is SimEvent.ShieldAbsorb })
    }

    @Test
    fun chaserOrbActivatesInsideAggroRadiusAndTracksPlayer() {
        val grid = stoneGrid()
        val spec = EnemySpec(2, EnemyType.CHASER_ORB, 2f, 2f, 2f, 2f, 5f, speed = 6.0f, aggroRadius = 6.5f)
        val chaser = ActiveEnemy(spec)
        val farSphere = SphereState(wx = 10f, wy = 10f, wz = 5f)
        val events = mutableListOf<SimEvent>()

        HazardSystem.stepEnemies(listOf(chaser), farSphere, grid, SphereType.COBALT_CORE.profile(), 0f, 1f / 60f, events)
        assertFalse(chaser.aggroActive)

        val nearSphere = SphereState(wx = 5f, wy = 2f, wz = 5f)
        repeat(15) {
            HazardSystem.stepEnemies(listOf(chaser), nearSphere, grid, SphereType.COBALT_CORE.profile(), it / 60f, 1f / 60f, events)
        }
        assertTrue(chaser.aggroActive)
        assertTrue(chaser.wx > 2.05f)
    }

    @Test
    fun gustFanAppliesLateralForceReducedByPulseGrip() {
        val fan = GustFanSpec(0, originX = 2f, originY = 5f, baseZ = 5f, dirX = 1f, dirY = 0f, lengthTiles = 5f, halfWidth = 1f, strength = 6.8f)
        val fInside = HazardSystem.computeGustForce(listOf(fan), 4f, 5f, 5f)
        val fOutside = HazardSystem.computeGustForce(listOf(fan), 9f, 5f, 5f)
        assertTrue(fInside.x > 4f)
        assertEquals(0f, fOutside.x, 0.001f)

        val grid = stoneGrid()
        val unbraced = SphereState(wx = 4f, wy = 5f, wz = 5f, grounded = true)
        val braced = SphereState(wx = 4f, wy = 5f, wz = 5f, grounded = true, gripPulseTimer = 0.25f)
        val ev = mutableListOf<SimEvent>()
        SpherePhysics.step(unbraced, grid, SphereType.COBALT_CORE.profile(), 0f, 0f, fInside.x, 0f, 0f, 1f / 60f, ev)
        SpherePhysics.step(braced, grid, SphereType.COBALT_CORE.profile(), 0f, 0f, fInside.x, 0f, 0f, 1f / 60f, ev)
        assertTrue(braced.vx < unbraced.vx)
    }

    @Test
    fun crumblingTileShakesZero65sThenCollapsesAndReformsInThreePointFiveSeconds() {
        val tiles = Array(9) { CourseTile(baseHeight = 5f, surface = SurfaceType.CRUMBLE) }
        val grid = CourseGrid(3, 3, tiles)
        assertTrue(grid.triggerCrumble(1, 1))
        assertTrue(grid.sampleSurface(1.5f, 1.5f, 0f).solid)

        // Step 0.70s -> collapsed
        repeat(7) { grid.stepCrumbles(0.10f) }
        assertFalse(grid.sampleSurface(1.5f, 1.5f, 0f).solid)

        // Step 3.60s -> reformed
        repeat(36) { grid.stepCrumbles(0.10f) }
        assertTrue(grid.sampleSurface(1.5f, 1.5f, 0f).solid)
    }

    @Test
    fun chronoShardAddsThreeSecondsAndOverdriveGrantsBoost() {
        val shard = ActivePickup(PickupSpec(0, PickupType.CHRONO_SHARD, 5f, 5f, 5.45f))
        val ring = ActivePickup(PickupSpec(1, PickupType.OVERDRIVE_RING, 6f, 5f, 5.45f))
        val sphere = SphereState(wx = 5.1f, wy = 5f, wz = 5f)
        val events = mutableListOf<SimEvent>()
        var bonus = 0f

        assertEquals(1, HazardSystem.checkPickups(listOf(shard, ring), sphere, events) { bonus += it })
        assertEquals(3.0f, bonus, 0.001f)
        assertTrue(shard.collected)

        sphere.wx = 6.1f
        assertEquals(1, HazardSystem.checkPickups(listOf(shard, ring), sphere, events) { bonus += it })
        assertTrue(sphere.overdriveTimer > 1.5f)
    }

    @Test
    fun shieldPrismAbsorbsOneContactAndGrantsBriefInvulnerability() {
        val shield = ActivePickup(PickupSpec(2, PickupType.SHIELD_PRISM, 5f, 5f, 5.45f))
        val sphere = SphereState(wx = 5f, wy = 5f, wz = 5f)
        val events = mutableListOf<SimEvent>()
        assertEquals(1, HazardSystem.checkPickups(listOf(shield), sphere, events) {})
        assertTrue(sphere.hasShield)
    }

    @Test
    fun chaserOrbReturnsTowardAnchorWhenPlayerLeavesAggroRadius() {
        val grid = stoneGrid()
        val spec = EnemySpec(3, EnemyType.CHASER_ORB, 2f, 2f, 2f, 2f, 5f, speed = 6f, aggroRadius = 6.5f)
        val chaser = ActiveEnemy(spec, wx = 5f, wy = 2f, wz = 5f, aggroActive = true)
        val farSphere = SphereState(wx = 11f, wy = 11f, wz = 5f)
        val events = mutableListOf<SimEvent>()
        repeat(20) {
            HazardSystem.stepEnemies(listOf(chaser), farSphere, grid, SphereType.COBALT_CORE.profile(), it / 60f, 1f / 60f, events)
        }
        assertFalse(chaser.aggroActive)
        assertTrue(chaser.wx < 5f)
    }

    @Test
    fun startupSplashClampsColdSpikeAndSupportsTapToSkip() {
        val splash = com.happypuppy.prismcascade.ui.StartupSplashController()
        splash.step(2.0f, reducedMotion = false) // clamped to 0.05s
        assertTrue(splash.isActive)
        assertTrue(splash.progress < 0.1f)
        assertTrue(splash.skip())
        assertFalse(splash.isActive)
    }

    @Test
    fun startupSplashHonorsReducedMotionWithoutScaling() {
        val splash = com.happypuppy.prismcascade.ui.StartupSplashController()
        splash.step(0.05f, reducedMotion = true)
        assertEquals(1f, splash.contentScale, 0.0001f)
        assertEquals(1f, splash.contentAlpha, 0.0001f)
    }
}
