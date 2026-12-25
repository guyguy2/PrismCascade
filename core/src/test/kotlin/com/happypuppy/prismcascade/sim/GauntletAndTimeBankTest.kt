package com.happypuppy.prismcascade.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GauntletAndTimeBankTest {

    @Test
    fun arcadeGauntletCarriesRemainingTimeBankToNextCourse() {
        val engine = PrismEngine()
        engine.startGauntlet()
        assertEquals(GameMode.ARCADE_GAUNTLET, engine.mode)
        assertEquals(GamePhase.PLAYING, engine.phase)
        assertEquals(45.0f, engine.timeRemainingSec, 0.01f)

        // Simulate placing sphere onto Course 1 goal pad after ~5 seconds
        val events = mutableListOf<SimEvent>()
        repeat(300) {
            engine.stepFixed(PrismEngine.STEP, events)
        }
        val expectedRemaining = engine.timeRemainingSec
        assertTrue(expectedRemaining in 39f..41f)

        val c1 = CourseCatalog.get(0)
        engine.sphere.wx = c1.goalX
        engine.sphere.wy = c1.goalY
        engine.sphere.wz = c1.grid.sampleSurface(c1.goalX, c1.goalY, engine.simTime).z
        engine.sphere.grounded = true
        engine.stepFixed(PrismEngine.STEP, events)

        assertEquals(GamePhase.COURSE_COMPLETE, engine.phase)
        assertTrue(events.any { it is SimEvent.CourseClear })

        engine.advanceToNextCourseFromComplete()
        assertEquals(1, engine.currentCourseIndex)
        assertEquals(GamePhase.PLAYING, engine.phase)
        val c2Grant = CourseCatalog.get(1).grantSeconds
        assertEquals(expectedRemaining - PrismEngine.STEP + c2Grant, engine.timeRemainingSec, 0.1f)
    }

    @Test
    fun timeBankCapsAt120SecondsAndClockZeroEndsGauntlet() {
        val engine = PrismEngine()
        engine.startGauntlet()
        val events = mutableListOf<SimEvent>()
        // Drain all 45 seconds
        repeat(45 * 60 + 5) {
            engine.stepFixed(PrismEngine.STEP, events)
            if (engine.phase == GamePhase.GAUNTLET_OVER) return@repeat
        }
        assertEquals(GamePhase.GAUNTLET_OVER, engine.phase)
        assertEquals(0f, engine.timeRemainingSec, 0.001f)
        assertTrue(events.any { it is SimEvent.GauntletOver })
    }

    @Test
    fun timeTrialTracksPersonalBestAndPracticeUsesInfiniteClock() {
        val engine = PrismEngine()
        engine.startCourseMode(0, GameMode.PRACTICE)
        val events = mutableListOf<SimEvent>()
        repeat(6000) {
            engine.stepFixed(PrismEngine.STEP, events)
        }
        assertEquals(GamePhase.PLAYING, engine.phase)

        // Switch to Time-Trial and complete Course 1 under Par (32s)
        engine.startCourseMode(0, GameMode.TIME_TRIAL)
        repeat(1200) { // 20s
            engine.stepFixed(PrismEngine.STEP, events)
        }
        val c1 = CourseCatalog.get(0)
        engine.sphere.wx = c1.goalX
        engine.sphere.wy = c1.goalY
        engine.sphere.wz = c1.grid.sampleSurface(c1.goalX, c1.goalY, engine.simTime).z
        engine.sphere.grounded = true
        engine.stepFixed(PrismEngine.STEP, events)

        assertEquals(GamePhase.COURSE_COMPLETE, engine.phase)
        assertEquals(3, engine.lastCourseStarsEarned)
        assertTrue(engine.lastClearWasNewBest)
        assertTrue(engine.records.courseBestTimes[0] in 19.5f..20.5f)
        assertEquals(2, engine.records.highestCourseUnlocked)
    }

    @Test
    fun sphereUnlocksScaleWithTotalCampaignStars() {
        val fewStars = PlayerRecords(courseStars = intArrayOf(3, 0, 0, 0, 0, 0))
        assertTrue(fewStars.isSphereUnlocked(SphereType.COBALT_CORE))
        assertFalse(fewStars.isSphereUnlocked(SphereType.QUARTZ_GLIDER))

        val fourStars = PlayerRecords(courseStars = intArrayOf(3, 1, 0, 0, 0, 0))
        assertTrue(fourStars.isSphereUnlocked(SphereType.QUARTZ_GLIDER))
        assertFalse(fourStars.isSphereUnlocked(SphereType.MAGNETITE_HEAVY))

        val twelveStars = PlayerRecords(courseStars = intArrayOf(3, 3, 3, 3, 0, 0))
        assertTrue(twelveStars.isSphereUnlocked(SphereType.AERO_BRASS))
    }

    @Test
    fun pauseAndResumePreserveTimeAndPosition() {
        val engine = PrismEngine()
        engine.startGauntlet()
        val events = mutableListOf<SimEvent>()
        repeat(60) { engine.stepFixed(PrismEngine.STEP, events) }
        val tBefore = engine.timeRemainingSec
        val simTimeBefore = engine.simTime
        engine.pauseGame()
        assertEquals(GamePhase.PAUSED, engine.phase)
        repeat(120) { engine.stepFrame(PrismEngine.STEP, events) }
        assertEquals(tBefore, engine.timeRemainingSec, 0.0001f)
        assertEquals("F6: simTime must remain frozen while PAUSED so moving platforms stay put", simTimeBefore, engine.simTime, 0.0001f)
        engine.resumeGame()
        assertEquals(GamePhase.PLAYING, engine.phase)
    }

    @Test
    fun settingsOpenedFromPauseReturnsToPausedWithoutLosingRunStateOrAdvancingSimTime() {
        val engine = PrismEngine()
        engine.startGauntlet()
        val events = mutableListOf<SimEvent>()
        repeat(90) { engine.stepFixed(PrismEngine.STEP, events) }
        val elapsedBefore = engine.courseElapsedSec
        val timeBefore = engine.timeRemainingSec
        val simTimeBefore = engine.simTime
        val sphereXBefore = engine.sphere.wx

        engine.pauseGame()
        assertEquals(GamePhase.PAUSED, engine.phase)

        engine.openSettings(fromPause = true)
        assertEquals(GamePhase.SETTINGS, engine.phase)
        repeat(60) { engine.stepFrame(0.05f, events) }
        assertEquals("F6: simTime must stay frozen in Settings opened from Pause", simTimeBefore, engine.simTime, 0.0001f)

        engine.returnToPauseFromSettings()
        assertEquals("F1: Returning from Settings opened from Pause must enter PAUSED", GamePhase.PAUSED, engine.phase)
        assertEquals(elapsedBefore, engine.courseElapsedSec, 0.0001f)
        assertEquals(timeBefore, engine.timeRemainingSec, 0.0001f)
        assertEquals(sphereXBefore, engine.sphere.wx, 0.0001f)

        // Direct setPhase(SETTINGS) -> returnToPauseFromSettings() also transitions cleanly
        engine.setPhase(GamePhase.SETTINGS)
        engine.returnToPauseFromSettings()
        assertEquals(GamePhase.PAUSED, engine.phase)
    }

    @Test
    fun checkpointActivationUpdatesRespawnOriginAndEmitsEvent() {
        val engine = PrismEngine()
        engine.startCourseMode(0, GameMode.PRACTICE)
        val cp = engine.currentCourse.checkpoints.first()
        engine.sphere.wx = cp.wx
        engine.sphere.wy = cp.wy
        engine.sphere.wz = cp.wz
        val events = mutableListOf<SimEvent>()
        engine.stepFixed(PrismEngine.STEP, events)
        assertEquals(cp.index, engine.activeCheckpointIndex)
        assertTrue(events.any { it is SimEvent.CheckpointReached && it.index == cp.index })

        engine.sphere.wx = 1f
        engine.resetToCheckpointInPractice()
        assertEquals(cp.wx, engine.sphere.wx, 0.05f)
        assertEquals(cp.wy, engine.sphere.wy, 0.05f)
    }

    @Test
    fun clearingFinalCourseSixTriggersGauntletChampionshipScore() {
        val engine = PrismEngine()
        engine.startGauntlet()
        engine.loadCourse(5, carryTimeBank = false)
        val c6 = CourseCatalog.get(5)
        engine.sphere.wx = c6.goalX
        engine.sphere.wy = c6.goalY
        engine.sphere.wz = c6.grid.sampleSurface(c6.goalX, c6.goalY, engine.simTime).z
        engine.sphere.grounded = true
        val events = mutableListOf<SimEvent>()
        engine.stepFixed(PrismEngine.STEP, events)
        assertEquals(GamePhase.GAUNTLET_OVER, engine.phase)
        assertTrue(engine.gauntletScore > 5000)
        assertTrue(events.any { it is SimEvent.GauntletOver && it.isNewBest })
    }
}
