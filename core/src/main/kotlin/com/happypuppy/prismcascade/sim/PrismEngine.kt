package com.happypuppy.prismcascade.sim

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin fixed-timestep simulation engine for Prism Cascade.
 * Zero android.* or com.badlogic.gdx.* imports.
 */
class PrismEngine(
    initialBundle: SaveBundle = SaveBundle(),
) {
    var settings: GameSettings = initialBundle.settings
        private set
    var records: PlayerRecords = initialBundle.records
        private set

    var mode: GameMode = GameMode.ARCADE_GAUNTLET
        private set
    var phase: GamePhase = GamePhase.READY
        private set

    var currentCourseIndex: Int = 0
        private set
    var currentCourse: CourseDef = CourseCatalog.get(0)
        private set

    val sphere: SphereState = SphereState()
    val enemies: MutableList<ActiveEnemy> = mutableListOf()
    val pickups: MutableList<ActivePickup> = mutableListOf()
    val rng: SplitMix64 = SplitMix64(0x505249534DL)

    var simTime: Float = 0f
        private set
    var courseElapsedSec: Float = 0f
        private set
    var timeRemainingSec: Float = 45f
        private set
    var gauntletScore: Int = 0
        private set
    var coursesClearedInRun: Int = 0
        private set
    var pickupsInRun: Int = 0
        private set
    var activeCheckpointIndex: Int = -1
        private set
    var lastCourseStarsEarned: Int = 0
        private set
    var lastClearWasNewBest: Boolean = false
        private set
    var lastClearSplitDeltaSec: Float? = null
        private set
    var courseCompleteTimer: Float = 0f
        private set
    var settingsOpenedFromPause: Boolean = false
        private set

    private var accumulator: Float = 0f
    private var lastUrgentSecond: Int = -1
    private var pendingWorldForceX: Float = 0f
    private var pendingWorldForceY: Float = 0f
    private val frameEvents: MutableList<SimEvent> = ArrayList(16)

    // Camera tracking target (smoothed in render/engine)
    var camWx: Float = 0f
        private set
    var camWy: Float = 0f
        private set
    var camWz: Float = 0f
        private set

    init {
        loadCourse(0, carryTimeBank = false)
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings): SaveBundle {
        settings = transform(settings)
        return SaveBundle(settings, records)
    }

    fun resetRecords(): SaveBundle {
        records = PlayerRecords()
        settings = settings.copy(selectedSphere = SphereType.COBALT_CORE)
        return SaveBundle(settings, records)
    }

    fun setPhase(next: GamePhase) {
        if (next != GamePhase.SETTINGS) {
            settingsOpenedFromPause = false
        }
        phase = next
    }

    fun openSettings(fromPause: Boolean = false) {
        settingsOpenedFromPause = fromPause
        phase = GamePhase.SETTINGS
    }

    fun returnToPauseFromSettings() {
        if (phase == GamePhase.SETTINGS) {
            settingsOpenedFromPause = false
            phase = GamePhase.PAUSED
        }
    }

    fun pauseGame() {
        if (phase == GamePhase.PLAYING) {
            phase = GamePhase.PAUSED
        }
    }

    fun resumeGame() {
        if (phase == GamePhase.PAUSED) {
            phase = GamePhase.PLAYING
        }
    }

    fun startGauntlet() {
        mode = GameMode.ARCADE_GAUNTLET
        gauntletScore = 0
        coursesClearedInRun = 0
        pickupsInRun = 0
        loadCourse(0, carryTimeBank = false)
        phase = GamePhase.PLAYING
    }

    fun startCourseMode(courseIndex: Int, targetMode: GameMode) {
        require(targetMode != GameMode.ARCADE_GAUNTLET)
        mode = targetMode
        gauntletScore = 0
        coursesClearedInRun = 0
        pickupsInRun = 0
        loadCourse(courseIndex.coerceIn(0, CourseCatalog.COURSE_COUNT - 1), carryTimeBank = false)
        phase = GamePhase.PLAYING
    }

    fun restartCurrentCourse() {
        if (mode == GameMode.ARCADE_GAUNTLET) {
            startGauntlet()
        } else {
            loadCourse(currentCourseIndex, carryTimeBank = false)
            phase = GamePhase.PLAYING
        }
    }

    fun resetToCheckpointInPractice() {
        if (mode == GameMode.PRACTICE && phase == GamePhase.PLAYING) {
            respawnAtActiveCheckpoint()
        }
    }

    fun advanceToNextCourseFromComplete() {
        if (mode == GameMode.ARCADE_GAUNTLET && currentCourseIndex + 1 < CourseCatalog.COURSE_COUNT) {
            loadCourse(currentCourseIndex + 1, carryTimeBank = true)
            phase = GamePhase.PLAYING
        } else {
            phase = GamePhase.READY
        }
    }

    fun setScreenSteering(inX: Float, inY: Float) {
        val wf = IsoProjection.screenInputToWorldForce(inX, inY)
        pendingWorldForceX = wf.x
        pendingWorldForceY = wf.y
    }

    fun setWorldForceDirect(fx: Float, fy: Float) {
        pendingWorldForceX = fx
        pendingWorldForceY = fy
    }

    fun triggerPulse(): Boolean {
        if (phase != GamePhase.PLAYING) return false
        return SpherePhysics.requestPulse(sphere, settings.selectedSphere.profile(), frameEvents)
    }

    fun loadCourse(index: Int, carryTimeBank: Boolean) {
        currentCourseIndex = index.coerceIn(0, CourseCatalog.COURSE_COUNT - 1)
        currentCourse = CourseCatalog.get(currentCourseIndex)
        currentCourse.grid.resetDynamicState()
        enemies.clear()
        for (spec in currentCourse.enemies) {
            enemies.add(ActiveEnemy(spec))
        }
        pickups.clear()
        for (spec in currentCourse.pickups) {
            pickups.add(ActivePickup(spec))
        }

        sphere.resetAt(currentCourse.spawnX, currentCourse.spawnY, currentCourse.spawnZ, currentCourse.minCourseZ)
        activeCheckpointIndex = -1
        courseElapsedSec = 0f
        lastUrgentSecond = -1
        lastCourseStarsEarned = 0
        lastClearWasNewBest = false
        lastClearSplitDeltaSec = null
        courseCompleteTimer = 0f

        timeRemainingSec = when (mode) {
            GameMode.ARCADE_GAUNTLET -> {
                val base = if (carryTimeBank) timeRemainingSec else 0f
                (base + currentCourse.grantSeconds).coerceAtMost(MAX_TIME_BANK_SECONDS)
            }
            GameMode.TIME_TRIAL -> 0f
            GameMode.PRACTICE -> 0f
        }
        camWx = sphere.wx
        camWy = sphere.wy
        camWz = sphere.wz
    }

    fun stepFrame(rawDt: Float, outEvents: MutableList<SimEvent>) {
        outEvents.clear()
        if (frameEvents.isNotEmpty()) {
            outEvents.addAll(frameEvents)
            frameEvents.clear()
        }

        if (phase == GamePhase.COURSE_COMPLETE) {
            val dt = rawDt.coerceIn(0f, MAX_DT)
            courseCompleteTimer += dt
            return
        }

        if (phase == GamePhase.PAUSED || (phase == GamePhase.SETTINGS && settingsOpenedFromPause)) {
            return
        }

        if (phase != GamePhase.PLAYING) {
            // Gentle idle demo rotation / preview timer on menus
            simTime += rawDt.coerceIn(0f, MAX_DT)
            return
        }

        val clampedDt = rawDt.coerceIn(0f, MAX_DT)
        accumulator += clampedDt
        var steps = 0
        while (accumulator >= STEP && steps < MAX_SUBSTEPS) {
            stepFixed(STEP, outEvents)
            accumulator -= STEP
            steps++
            if (phase != GamePhase.PLAYING) break
        }
    }

    fun stepFixed(dt: Float, outEvents: MutableList<SimEvent>) {
        if (phase != GamePhase.PLAYING) return
        simTime += dt
        courseElapsedSec += dt

        // Countdown clock in Arcade Gauntlet
        if (mode == GameMode.ARCADE_GAUNTLET) {
            timeRemainingSec = max(0f, timeRemainingSec - dt)
            val secCeil = kotlin.math.ceil(timeRemainingSec).toInt()
            if (timeRemainingSec > 0f && secCeil in 1..9 && secCeil != lastUrgentSecond) {
                lastUrgentSecond = secCeil
                outEvents.add(SimEvent.ClockUrgentTick(secCeil))
            }
            if (timeRemainingSec <= 0f) {
                finishGauntlet(outEvents)
                return
            }
        }

        // Handle shatter respawn timer
        if (sphere.shattered) {
            sphere.shatterTimer -= dt
            if (sphere.shatterTimer <= 0f) {
                respawnAtActiveCheckpoint()
            }
            updateCamera(dt)
            return
        }

        // Dynamic grid & hazards
        currentCourse.grid.stepCrumbles(dt)
        val gust = HazardSystem.computeGustForce(currentCourse.gustFans, sphere.wx, sphere.wy, sphere.wz)

        val profile = settings.selectedSphere.profile()
        SpherePhysics.step(
            sphere = sphere,
            grid = currentCourse.grid,
            profile = profile,
            worldForceX = pendingWorldForceX,
            worldForceY = pendingWorldForceY,
            gustAccelX = gust.x,
            gustAccelY = gust.y,
            simTime = simTime,
            dt = dt,
            events = outEvents,
        )

        HazardSystem.stepEnemies(
            enemies = enemies,
            sphere = sphere,
            grid = currentCourse.grid,
            profile = profile,
            simTime = simTime,
            dt = dt,
            events = outEvents,
        )

        val gained = HazardSystem.checkPickups(pickups, sphere, outEvents) { extraSec ->
            if (mode == GameMode.ARCADE_GAUNTLET) {
                timeRemainingSec = min(MAX_TIME_BANK_SECONDS, timeRemainingSec + extraSec)
            }
        }
        pickupsInRun += gained

        // Checkpoints
        for (cp in currentCourse.checkpoints) {
            if (cp.index > activeCheckpointIndex) {
                val dist = hypot(sphere.wx - cp.wx, sphere.wy - cp.wy)
                if (dist <= 1.2f && abs(sphere.wz - cp.wz) <= 1.0f) {
                    activeCheckpointIndex = cp.index
                    outEvents.add(SimEvent.CheckpointReached(cp.index, cp.wx, cp.wy))
                }
            }
        }

        // Goal Pad check
        val sample = currentCourse.grid.sampleSurface(sphere.wx, sphere.wy, simTime)
        if (sphere.grounded && sample.solid && sample.surface == SurfaceType.GOAL_PAD) {
            completeCurrentCourse(outEvents)
        }

        updateCamera(dt)
    }

    private fun updateCamera(dt: Float) {
        val lookX = sphere.wx + (sphere.vx * 0.22f).coerceIn(-2.2f, 2.2f)
        val lookY = sphere.wy + (sphere.vy * 0.22f).coerceIn(-2.2f, 2.2f)
        val alpha = (1f - kotlin.math.exp(-7.5f * dt)).coerceIn(0f, 1f)
        camWx += (lookX - camWx) * alpha
        camWy += (lookY - camWy) * alpha
        camWz += (sphere.wz - camWz) * alpha
    }

    private fun respawnAtActiveCheckpoint() {
        val cp = currentCourse.checkpoints.firstOrNull { it.index == activeCheckpointIndex }
        if (cp != null) {
            sphere.resetAt(cp.wx, cp.wy, cp.wz + 0.1f, currentCourse.minCourseZ)
        } else {
            sphere.resetAt(currentCourse.spawnX, currentCourse.spawnY, currentCourse.spawnZ + 0.1f, currentCourse.minCourseZ)
        }
        currentCourse.grid.resetDynamicState()
        for (e in enemies) e.reset()
        camWx = sphere.wx
        camWy = sphere.wy
        camWz = sphere.wz
    }

    private fun completeCurrentCourse(outEvents: MutableList<SimEvent>) {
        val clearTime = courseElapsedSec
        val stars = computeStars(clearTime, currentCourse.parSeconds)
        lastCourseStarsEarned = stars

        val prevBest = records.courseBestTimes[currentCourseIndex]
        lastClearSplitDeltaSec = if (prevBest > 0f) clearTime - prevBest else null
        lastClearWasNewBest = (prevBest <= 0f || clearTime < prevBest)

        if (mode != GameMode.PRACTICE) {
            val newTimes = records.courseBestTimes.copyOf()
            if (lastClearWasNewBest) newTimes[currentCourseIndex] = clearTime
            val newStars = records.courseStars.copyOf()
            if (stars > newStars[currentCourseIndex]) newStars[currentCourseIndex] = stars
            val nextUnlock = max(records.highestCourseUnlocked, min(CourseCatalog.COURSE_COUNT, currentCourse.number + 1))
            records = records.copy(
                highestCourseUnlocked = nextUnlock,
                courseBestTimes = newTimes,
                courseStars = newStars,
            )
        }

        if (mode == GameMode.ARCADE_GAUNTLET) {
            coursesClearedInRun++
            if (currentCourseIndex + 1 >= CourseCatalog.COURSE_COUNT) {
                // Championship clear!
                finishGauntlet(outEvents, clearedAll = true)
                return
            }
        }

        courseCompleteTimer = 0f
        phase = GamePhase.COURSE_COMPLETE
        outEvents.add(SimEvent.CourseClear(currentCourseIndex, clearTime, stars, timeRemainingSec))
    }

    private fun finishGauntlet(outEvents: MutableList<SimEvent>, clearedAll: Boolean = false) {
        val timeBonus = if (clearedAll) (timeRemainingSec * SCORE_PER_REMAINING_SEC).toInt() else 0
        gauntletScore = coursesClearedInRun * SCORE_PER_COURSE + pickupsInRun * SCORE_PER_PICKUP + timeBonus
        val isNewBest = gauntletScore > records.bestGauntletScore
        if (isNewBest) {
            records = records.copy(bestGauntletScore = gauntletScore)
        }
        phase = GamePhase.GAUNTLET_OVER
        outEvents.add(SimEvent.GauntletOver(gauntletScore, coursesClearedInRun, isNewBest))
    }

    companion object {
        const val STEP = 1f / 60f
        const val MAX_DT = 0.05f
        const val MAX_SUBSTEPS = 4
        const val MAX_TIME_BANK_SECONDS = 120.0f
        const val SCORE_PER_COURSE = 5000
        const val SCORE_PER_PICKUP = 250
        const val SCORE_PER_REMAINING_SEC = 250

        fun computeStars(clearTimeSec: Float, parSeconds: Float): Int = when {
            clearTimeSec <= parSeconds -> 3
            clearTimeSec <= parSeconds * 1.28f -> 2
            else -> 1
        }
    }
}
