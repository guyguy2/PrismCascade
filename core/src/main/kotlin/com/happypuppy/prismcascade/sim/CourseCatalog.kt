package com.happypuppy.prismcascade.sim

import kotlin.math.max
import kotlin.math.min

data class CheckpointDef(
    val index: Int,
    val wx: Float,
    val wy: Float,
    val wz: Float,
)

data class CoursePalette(
    val backdropKey: String,
    val topLightHex: String,
    val topMidHex: String,
    val leftShadeHex: String,
    val rightShadeHex: String,
    val accentHex: String,
)

data class CourseDef(
    val index: Int, // 0..5
    val number: Int, // 1..6
    val title: String,
    val shortCode: String,
    val subtitle: String,
    val grantSeconds: Float,
    val parSeconds: Float,
    val grid: CourseGrid,
    val spawnX: Float,
    val spawnY: Float,
    val spawnZ: Float,
    val goalX: Float,
    val goalY: Float,
    val minCourseZ: Float,
    val checkpoints: List<CheckpointDef>,
    val enemies: List<EnemySpec>,
    val gustFans: List<GustFanSpec>,
    val pickups: List<PickupSpec>,
    val palette: CoursePalette,
)

private class CourseBuilder(
    val width: Int,
    val length: Int,
) {
    private val tiles = Array(width * length) { CourseTile() }
    private val platforms = mutableListOf<MovingPlatformDef>()
    private val checkpoints = mutableListOf<CheckpointDef>()
    private val enemies = mutableListOf<EnemySpec>()
    private val fans = mutableListOf<GustFanSpec>()
    private val pickups = mutableListOf<PickupSpec>()
    private var nextPlatId = 0
    private var nextEnemyId = 0
    private var nextFanId = 0
    private var nextPickupId = 0

    fun setTile(
        tx: Int,
        ty: Int,
        height: Float,
        surface: SurfaceType = SurfaceType.STONE,
        slopeX: Float = 0f,
        slopeY: Float = 0f,
    ) {
        if (tx !in 0 until width || ty !in 0 until length) return
        tiles[ty * width + tx] = CourseTile(
            baseHeight = height,
            slopeX = slopeX,
            slopeY = slopeY,
            surface = surface,
        )
    }

    fun fillRect(
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        height: Float,
        surface: SurfaceType = SurfaceType.STONE,
        slopeX: Float = 0f,
        slopeY: Float = 0f,
    ) {
        for (y in max(0, y0)..min(length - 1, y1)) {
            for (x in max(0, x0)..min(width - 1, x1)) {
                setTile(x, y, height, surface, slopeX, slopeY)
            }
        }
    }

    fun fillRampY(
        x0: Int,
        x1: Int,
        yStart: Int,
        yEnd: Int,
        zStart: Float,
        zEnd: Float,
        surface: SurfaceType = SurfaceType.STONE,
        bankSlopeX: Float = 0f,
    ) {
        val count = (yEnd - yStart) + 1
        if (count <= 0) return
        val step = (zEnd - zStart) / count
        for (i in 0 until count) {
            val y = yStart + i
            val midZ = zStart + (i + 0.5f) * step
            for (x in max(0, x0)..min(width - 1, x1)) {
                setTile(x, y, midZ, surface, slopeX = bankSlopeX, slopeY = step)
            }
        }
    }

    fun fillRampX(
        y0: Int,
        y1: Int,
        xStart: Int,
        xEnd: Int,
        zStart: Float,
        zEnd: Float,
        surface: SurfaceType = SurfaceType.STONE,
        bankSlopeY: Float = 0f,
    ) {
        val dir = if (xEnd >= xStart) 1 else -1
        val count = kotlin.math.abs(xEnd - xStart) + 1
        val step = (zEnd - zStart) / count
        for (i in 0 until count) {
            val x = xStart + i * dir
            val midZ = zStart + (i + 0.5f) * step
            val slopeX = step * dir
            for (y in max(0, y0)..min(length - 1, y1)) {
                setTile(x, y, midZ, surface, slopeX = slopeX, slopeY = bankSlopeY)
            }
        }
    }

    fun addCurb(x0: Int, y0: Int, x1: Int, y1: Int, height: Float) {
        fillRect(x0, y0, x1, y1, height, SurfaceType.STONE)
    }

    fun addCheckpoint(tx: Int, ty: Int, z: Float, padRadius: Int = 1) {
        fillRect(tx - padRadius, ty - padRadius, tx + padRadius, ty + padRadius, z, SurfaceType.STONE)
        setTile(tx, ty, z, SurfaceType.CHECKPOINT)
        checkpoints.add(CheckpointDef(checkpoints.size, tx + 0.5f, ty + 0.5f, z))
    }

    fun addGoalPad(x0: Int, y0: Int, x1: Int, y1: Int, z: Float) {
        fillRect(x0, y0, x1, y1, z, SurfaceType.GOAL_PAD)
    }

    fun addPlatform(
        originTx: Float,
        originTy: Float,
        widthTiles: Int,
        lengthTiles: Int,
        baseZ: Float,
        ampX: Float = 0f,
        ampY: Float = 0f,
        ampZ: Float = 0f,
        periodSec: Float = 4.0f,
        phaseOffset: Float = 0f,
        surface: SurfaceType = SurfaceType.STONE,
    ) {
        platforms.add(
            MovingPlatformDef(
                id = nextPlatId++,
                originTx = originTx,
                originTy = originTy,
                widthTiles = widthTiles,
                lengthTiles = lengthTiles,
                baseZ = baseZ,
                ampX = ampX,
                ampY = ampY,
                ampZ = ampZ,
                periodSec = periodSec,
                phaseOffset = phaseOffset,
                surface = surface,
            )
        )
    }

    fun addEnemy(
        type: EnemyType,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        baseZ: Float,
        speed: Float,
    ) {
        enemies.add(EnemySpec(nextEnemyId++, type, startX, startY, endX, endY, baseZ, speed))
    }

    fun addFan(
        originX: Float,
        originY: Float,
        baseZ: Float,
        dirX: Float,
        dirY: Float,
        lengthTiles: Float = 5f,
        halfWidth: Float = 0.85f,
        strength: Float = 6.8f,
    ) {
        fans.add(GustFanSpec(nextFanId++, originX, originY, baseZ, dirX, dirY, lengthTiles, halfWidth, strength))
    }

    fun addPickup(type: PickupType, wx: Float, wy: Float, groundZ: Float) {
        pickups.add(PickupSpec(nextPickupId++, type, wx, wy, groundZ + 0.45f))
    }

    fun build(
        index: Int,
        title: String,
        shortCode: String,
        subtitle: String,
        grantSeconds: Float,
        parSeconds: Float,
        spawnX: Float,
        spawnY: Float,
        spawnZ: Float,
        goalX: Float,
        goalY: Float,
        palette: CoursePalette,
    ): CourseDef {
        var minZ = Float.MAX_VALUE
        for (t in tiles) {
            if (t.surface != SurfaceType.VOID && t.baseHeight > 0f) {
                minZ = min(minZ, t.baseHeight)
            }
        }
        for (p in platforms) {
            minZ = min(minZ, p.baseZ - kotlin.math.abs(p.ampZ))
        }
        if (minZ == Float.MAX_VALUE) minZ = 1f
        return CourseDef(
            index = index,
            number = index + 1,
            title = title,
            shortCode = shortCode,
            subtitle = subtitle,
            grantSeconds = grantSeconds,
            parSeconds = parSeconds,
            grid = CourseGrid(width, length, tiles, platforms),
            spawnX = spawnX,
            spawnY = spawnY,
            spawnZ = spawnZ,
            goalX = goalX,
            goalY = goalY,
            minCourseZ = minZ,
            checkpoints = checkpoints,
            enemies = enemies,
            gustFans = fans,
            pickups = pickups,
            palette = palette,
        )
    }
}

object CourseCatalog {
    const val COURSE_COUNT = 6

    val courses: List<CourseDef> by lazy {
        listOf(
            buildCourtyard(),
            buildCobaltSwitchbacks(),
            buildFrostfangViaduct(),
            buildSkyforgeCatwalks(),
            buildMireAndMagnetics(),
            buildPrismCitadel(),
        )
    }

    fun get(index: Int): CourseDef = courses[index.coerceIn(0, courses.lastIndex)]

    private fun buildCourtyard(): CourseDef {
        val b = CourseBuilder(width = 16, length = 56)
        // Start Terrace (z = 11.0)
        b.fillRect(5, 1, 10, 5, 11.0f, SurfaceType.STONE)
        b.addCurb(4, 1, 4, 5, 12.2f)
        b.addCurb(11, 1, 11, 5, 12.2f)
        // Gentle banked chute down to 8.5
        b.fillRampY(6, 9, 6, 13, 11.0f, 8.5f, SurfaceType.STONE, bankSlopeX = -0.06f)
        // Mid terrace + side Chrono Shard ledge
        b.fillRect(5, 14, 10, 18, 8.5f, SurfaceType.STONE)
        b.fillRect(2, 15, 4, 17, 8.5f, SurfaceType.STONE)
        b.addPickup(PickupType.CHRONO_SHARD, 3.0f, 16.5f, 8.5f)
        // Wide turn right -> X = 9..13
        b.fillRampX(15, 18, 11, 13, 8.5f, 7.6f, SurfaceType.STONE)
        // Forward bridge with gentle decline
        b.fillRampY(10, 13, 19, 27, 7.6f, 6.2f, SurfaceType.STONE)
        b.addCheckpoint(11, 28, 6.2f, padRadius = 1)
        b.fillRect(10, 28, 13, 30, 6.2f, SurfaceType.STONE)
        b.setTile(11, 29, 6.2f, SurfaceType.CHECKPOINT)
        // Risk-reward Overdrive Ring on right alcove
        b.fillRect(14, 28, 15, 30, 6.2f, SurfaceType.STONE)
        b.addPickup(PickupType.OVERDRIVE_RING, 14.8f, 29.5f, 6.2f)
        // Diagonal cascade left -> X = 5..8
        b.fillRampX(29, 31, 9, 6, 6.2f, 5.2f, SurfaceType.STONE)
        b.fillRampY(5, 8, 32, 39, 5.2f, 3.8f, SurfaceType.STONE, bankSlopeX = 0.08f)
        // Side Chrono Shard on left wing
        b.fillRect(2, 37, 4, 39, 4.0f, SurfaceType.STONE)
        b.addPickup(PickupType.CHRONO_SHARD, 3.0f, 38.5f, 4.0f)
        // Final sweeping boost runway to Goal Pad
        b.fillRect(5, 40, 9, 43, 3.8f, SurfaceType.STONE)
        b.fillRect(6, 44, 8, 46, 3.8f, SurfaceType.BOOST_PY)
        b.fillRampY(6, 8, 47, 50, 3.8f, 2.8f, SurfaceType.STONE)
        b.addGoalPad(5, 51, 9, 54, 2.8f)

        return b.build(
            index = 0,
            title = "Sunlit Courtyard",
            shortCode = "C1 COURTYARD",
            subtitle = "Banked stone chutes & chrono ledges",
            grantSeconds = 45f,
            parSeconds = 32f,
            spawnX = 8.0f,
            spawnY = 3.0f,
            spawnZ = 11.0f,
            goalX = 7.5f,
            goalY = 52.5f,
            palette = CoursePalette(
                backdropKey = "bg_courtyard",
                topLightHex = "#93C5FD",
                topMidHex = "#60A5FA",
                leftShadeHex = "#1E3A8A",
                rightShadeHex = "#172554",
                accentHex = "#22D3EE",
            ),
        )
    }

    private fun buildCobaltSwitchbacks(): CourseDef {
        val b = CourseBuilder(width = 18, length = 64)
        // Start pad z = 13.0
        b.fillRect(3, 1, 6, 4, 13.0f, SurfaceType.STONE)
        // Hairpin 1: East across top
        b.fillRampX(2, 4, 7, 14, 13.0f, 11.4f, SurfaceType.STONE)
        b.fillRect(12, 5, 14, 11, 11.4f, SurfaceType.STONE)
        b.setTile(13, 7, 11.4f, SurfaceType.BOOST_PY)
        b.addEnemy(EnemyType.STEEL_RAM, 12.4f, 9.5f, 14.6f, 9.5f, 11.4f, 4.4f)
        // Hairpin 2: West chute
        b.fillRampX(10, 12, 11, 4, 11.4f, 9.4f, SurfaceType.STONE)
        b.fillRect(2, 10, 3, 12, 9.4f, SurfaceType.STONE)
        b.addPickup(PickupType.SHIELD_PRISM, 2.8f, 11.5f, 9.4f)
        // Steep plunge south + Catapult step-up!
        b.fillRampY(3, 6, 13, 21, 9.4f, 6.8f, SurfaceType.STONE)
        b.fillRect(3, 22, 6, 24, 6.8f, SurfaceType.STONE)
        b.setTile(4, 24, 6.8f, SurfaceType.CATAPULT)
        b.setTile(5, 24, 6.8f, SurfaceType.CATAPULT)
        // Elevated landing plateau z = 8.4 (Catapult launches up to z ~ 9.2 safely)
        b.fillRect(3, 26, 7, 30, 8.4f, SurfaceType.STONE)
        b.addCheckpoint(5, 28, 8.4f, padRadius = 1)
        // Switchback East with patrolling Steel Ram
        b.fillRampX(27, 29, 8, 14, 8.4f, 6.8f, SurfaceType.STONE)
        b.addPickup(PickupType.CHRONO_SHARD, 14.5f, 28.0f, 6.8f)
        b.fillRampY(11, 14, 30, 38, 6.8f, 5.2f, SurfaceType.STONE)
        b.addEnemy(EnemyType.STEEL_RAM, 11.5f, 34.5f, 14.5f, 34.5f, 5.8f, 5.0f)
        // Mid Checkpoint + West hairpin
        b.fillRect(10, 39, 14, 42, 5.2f, SurfaceType.STONE)
        b.addCheckpoint(12, 41, 5.2f, padRadius = 1)
        b.fillRampX(40, 42, 9, 4, 5.2f, 4.0f, SurfaceType.STONE)
        // Boost alley + final Steel Ram guard
        b.fillRect(4, 43, 7, 49, 4.0f, SurfaceType.STONE)
        b.setTile(5, 45, 4.0f, SurfaceType.BOOST_PY)
        b.setTile(6, 45, 4.0f, SurfaceType.BOOST_PY)
        b.addEnemy(EnemyType.STEEL_RAM, 4.4f, 52.0f, 9.6f, 52.0f, 3.6f, 5.4f)
        b.fillRampX(48, 50, 8, 11, 4.0f, 3.6f, SurfaceType.STONE)
        b.fillRect(5, 51, 11, 56, 3.6f, SurfaceType.STONE)
        b.addPickup(PickupType.CHRONO_SHARD, 10.5f, 54.5f, 3.6f)
        b.fillRampY(7, 9, 57, 59, 3.6f, 2.8f, SurfaceType.STONE)
        b.addGoalPad(6, 60, 10, 62, 2.8f)

        return b.build(
            index = 1,
            title = "Cobalt Switchbacks",
            shortCode = "C2 SWITCHBACKS",
            subtitle = "Catapult step-ups & Steel Rams",
            grantSeconds = 38f,
            parSeconds = 40f,
            spawnX = 4.5f,
            spawnY = 2.5f,
            spawnZ = 13.0f,
            goalX = 8.5f,
            goalY = 61.5f,
            palette = CoursePalette(
                backdropKey = "bg_canyon",
                topLightHex = "#67E8F9",
                topMidHex = "#0EA5E9",
                leftShadeHex = "#164E63",
                rightShadeHex = "#082F49",
                accentHex = "#F59E0B",
            ),
        )
    }

    private fun buildFrostfangViaduct(): CourseDef {
        val b = CourseBuilder(width = 18, length = 70)
        // Start terrace z = 12.5
        b.fillRect(7, 1, 10, 5, 12.5f, SurfaceType.STONE)
        // Ice curve down
        b.fillRampY(7, 10, 6, 13, 12.5f, 10.2f, SurfaceType.ICE, bankSlopeX = -0.05f)
        // Sweeping Ice bend right + Shield Prism on outer ice lip
        b.fillRect(7, 14, 14, 17, 10.2f, SurfaceType.ICE)
        b.addPickup(PickupType.SHIELD_PRISM, 13.5f, 15.5f, 10.2f)
        // Narrow viaduct with Gust Fan pushing -X
        b.fillRect(10, 18, 12, 27, 9.6f, SurfaceType.STONE)
        b.fillRampY(10, 12, 17, 18, 10.2f, 9.6f, SurfaceType.STONE)
        b.addFan(originX = 13.5f, originY = 22.5f, baseZ = 9.6f, dirX = -1f, dirY = 0f, lengthTiles = 4.5f, halfWidth = 1.6f, strength = 6.4f)
        // Checkpoint 1 + Slime patrol plateau
        b.fillRect(8, 28, 13, 34, 9.2f, SurfaceType.STONE)
        b.fillRampY(10, 12, 27, 28, 9.6f, 9.2f, SurfaceType.STONE)
        b.addCheckpoint(11, 29, 9.2f, padRadius = 1)
        b.addEnemy(EnemyType.CORROSIVE_SLIME, 8.5f, 32.5f, 13.2f, 32.5f, 9.2f, 1.9f)
        // Ice chute left with Gust Fan pushing +X
        b.fillRampX(32, 34, 7, 4, 9.2f, 7.6f, SurfaceType.ICE)
        b.fillRect(3, 35, 6, 44, 7.6f, SurfaceType.ICE)
        b.addFan(originX = 2.0f, originY = 39.5f, baseZ = 7.6f, dirX = 1f, dirY = 0f, lengthTiles = 4.5f, halfWidth = 1.8f, strength = 6.6f)
        b.addPickup(PickupType.CHRONO_SHARD, 3.6f, 41.5f, 7.6f)
        // Stone bridge to Checkpoint 2
        b.fillRampY(4, 7, 45, 50, 7.6f, 5.8f, SurfaceType.STONE)
        b.fillRect(4, 51, 9, 55, 5.8f, SurfaceType.STONE)
        b.addCheckpoint(6, 52, 5.8f, padRadius = 1)
        b.addEnemy(EnemyType.CORROSIVE_SLIME, 4.5f, 54.5f, 9.2f, 54.5f, 5.8f, 2.2f)
        // Final Overdrive ice slalom to Goal
        b.fillRampX(52, 54, 10, 13, 5.8f, 4.8f, SurfaceType.STONE)
        b.addPickup(PickupType.OVERDRIVE_RING, 13.0f, 53.5f, 4.8f)
        b.fillRampY(9, 13, 55, 63, 4.8f, 3.0f, SurfaceType.ICE)
        b.fillRect(8, 64, 12, 65, 3.0f, SurfaceType.STONE)
        b.addGoalPad(8, 66, 12, 68, 3.0f)

        return b.build(
            index = 2,
            title = "Frostfang Viaduct",
            shortCode = "C3 FROSTFANG",
            subtitle = "Slick ice curves, Gust Fans & Slimes",
            grantSeconds = 35f,
            parSeconds = 46f,
            spawnX = 9.0f,
            spawnY = 3.0f,
            spawnZ = 12.5f,
            goalX = 10.5f,
            goalY = 67.5f,
            palette = CoursePalette(
                backdropKey = "bg_frostfang",
                topLightHex = "#A5F3FC",
                topMidHex = "#38BDF8",
                leftShadeHex = "#1E3A5F",
                rightShadeHex = "#0F172A",
                accentHex = "#67E8F9",
            ),
        )
    }

    private fun buildSkyforgeCatwalks(): CourseDef {
        val b = CourseBuilder(width = 18, length = 76)
        // High start terrace z = 14.0
        b.fillRect(7, 1, 10, 5, 14.0f, SurfaceType.STONE)
        // Crumbling bridge segment 1
        b.fillRampY(7, 10, 6, 9, 14.0f, 12.8f, SurfaceType.STONE)
        b.fillRect(7, 10, 9, 15, 12.8f, SurfaceType.CRUMBLE)
        b.fillRect(7, 16, 10, 20, 12.8f, SurfaceType.STONE)
        b.addPickup(PickupType.CHRONO_SHARD, 9.8f, 18.5f, 12.8f)
        // Moving Platform 1 across abyss (y = 21..27)
        b.addPlatform(
            originTx = 7.5f,
            originTy = 22.5f,
            widthTiles = 3,
            lengthTiles = 3,
            baseZ = 12.8f,
            ampY = 2.0f,
            periodSec = 4.2f,
        )
        // Junction island with Chaser Orb
        b.fillRect(6, 27, 12, 33, 12.2f, SurfaceType.STONE)
        b.addCheckpoint(9, 28, 12.2f, padRadius = 1)
        b.addEnemy(EnemyType.CHASER_ORB, 9.5f, 31.5f, 9.5f, 31.5f, 12.2f, 5.8f)
        // Catapult gap 1 (y = 34 -> lands on y = 37..42 at z = 11.4)
        b.setTile(8, 33, 12.2f, SurfaceType.CATAPULT)
        b.setTile(9, 33, 12.2f, SurfaceType.CATAPULT)
        b.setTile(10, 33, 12.2f, SurfaceType.CATAPULT)
        b.fillRect(7, 37, 11, 43, 11.4f, SurfaceType.STONE)
        b.addPickup(PickupType.SHIELD_PRISM, 10.5f, 40.0f, 11.4f)
        // Moving Platform 2 (lateral shuttle X = 4..12)
        b.addPlatform(
            originTx = 6.5f,
            originTy = 44.0f,
            widthTiles = 3,
            lengthTiles = 3,
            baseZ = 10.8f,
            ampX = 2.5f,
            periodSec = 3.8f,
        )
        // Checkpoint 2 island
        b.fillRect(6, 48, 11, 53, 10.4f, SurfaceType.STONE)
        b.addCheckpoint(8, 50, 10.4f, padRadius = 1)
        // Catapult gap 2 + Crumble island chain
        b.setTile(8, 53, 10.4f, SurfaceType.CATAPULT)
        b.setTile(9, 53, 10.4f, SurfaceType.CATAPULT)
        b.fillRect(7, 57, 10, 61, 9.4f, SurfaceType.STONE)
        b.addEnemy(EnemyType.CHASER_ORB, 8.5f, 59.5f, 8.5f, 59.5f, 9.4f, 6.0f)
        b.fillRect(7, 62, 10, 66, 9.0f, SurfaceType.CRUMBLE)
        b.fillRampY(7, 10, 67, 70, 9.0f, 7.6f, SurfaceType.STONE)
        b.addPickup(PickupType.CHRONO_SHARD, 7.5f, 68.5f, 8.2f)
        b.addGoalPad(7, 71, 10, 74, 7.6f)

        return b.build(
            index = 3,
            title = "Skyforge Catwalks",
            shortCode = "C4 SKYFORGE",
            subtitle = "Moving shuttles, crumble spans & Chasers",
            grantSeconds = 34f,
            parSeconds = 52f,
            spawnX = 9.0f,
            spawnY = 3.0f,
            spawnZ = 14.0f,
            goalX = 9.0f,
            goalY = 72.5f,
            palette = CoursePalette(
                backdropKey = "bg_skyforge",
                topLightHex = "#FDE68A",
                topMidHex = "#F59E0B",
                leftShadeHex = "#78350F",
                rightShadeHex = "#451A03",
                accentHex = "#34D399",
            ),
        )
    }

    private fun buildMireAndMagnetics(): CourseDef {
        val b = CourseBuilder(width = 20, length = 80)
        // Start terrace z = 12.0
        b.fillRect(8, 1, 11, 5, 12.0f, SurfaceType.STONE)
        // Wide Mud Basin lower path vs Narrow Conveyor Sky-Shortcut on right
        b.fillRampY(7, 12, 6, 10, 12.0f, 10.2f, SurfaceType.STONE)
        b.fillRect(5, 11, 11, 23, 10.0f, SurfaceType.MUD)
        b.fillRect(13, 11, 14, 23, 10.4f, SurfaceType.CONVEYOR_PY)
        b.fillRect(12, 11, 12, 13, 10.2f, SurfaceType.STONE) // bridge onto conveyor
        b.addPickup(PickupType.OVERDRIVE_RING, 14.0f, 17.5f, 10.4f)
        b.fillRect(6, 24, 15, 27, 10.0f, SurfaceType.STONE)
        b.addCheckpoint(10, 25, 10.0f, padRadius = 1)
        // Steel Ram gauntlet across Conveyor + Boost deck
        b.fillRect(7, 28, 13, 38, 9.4f, SurfaceType.CONVEYOR_PX)
        b.fillRampY(8, 12, 27, 28, 10.0f, 9.4f, SurfaceType.STONE)
        b.addEnemy(EnemyType.STEEL_RAM, 7.5f, 32.5f, 13.5f, 32.5f, 9.4f, 5.2f)
        b.addEnemy(EnemyType.STEEL_RAM, 13.5f, 36.5f, 7.5f, 36.5f, 9.4f, 5.4f)
        // Checkpoint 2 + Mud Slalom with Slime islands
        b.fillRect(8, 39, 13, 43, 9.0f, SurfaceType.STONE)
        b.addCheckpoint(10, 41, 9.0f, padRadius = 1)
        b.fillRect(6, 44, 15, 55, 8.2f, SurfaceType.MUD)
        b.fillRampY(8, 13, 43, 44, 9.0f, 8.2f, SurfaceType.STONE)
        // Dry stone islands inside the mud + Chrono Shard
        b.fillRect(9, 48, 12, 51, 8.5f, SurfaceType.BOOST_PY)
        b.addPickup(PickupType.CHRONO_SHARD, 14.5f, 50.0f, 8.2f)
        b.addEnemy(EnemyType.CORROSIVE_SLIME, 6.5f, 53.5f, 14.5f, 53.5f, 8.2f, 2.1f)
        // Checkpoint 3 + Sky-shortcut Boost spine
        b.fillRect(8, 56, 13, 60, 8.2f, SurfaceType.STONE)
        b.addCheckpoint(10, 58, 8.2f, padRadius = 1)
        b.fillRect(9, 61, 11, 70, 7.8f, SurfaceType.CONVEYOR_PY)
        b.setTile(10, 64, 7.8f, SurfaceType.BOOST_PY)
        b.setTile(10, 68, 7.8f, SurfaceType.BOOST_PY)
        b.addPickup(PickupType.SHIELD_PRISM, 10.5f, 65.5f, 7.8f)
        b.fillRampY(8, 12, 71, 74, 7.8f, 6.4f, SurfaceType.STONE)
        b.addGoalPad(8, 75, 12, 78, 6.4f)

        return b.build(
            index = 4,
            title = "Mire & Magnetics",
            shortCode = "C5 MIRE",
            subtitle = "Mud basins vs boost sky-shortcuts",
            grantSeconds = 32f,
            parSeconds = 56f,
            spawnX = 10.0f,
            spawnY = 3.0f,
            spawnZ = 12.0f,
            goalX = 10.5f,
            goalY = 76.5f,
            palette = CoursePalette(
                backdropKey = "bg_mire",
                topLightHex = "#5EEAD4",
                topMidHex = "#14B8A6",
                leftShadeHex = "#134E4A",
                rightShadeHex = "#042F2E",
                accentHex = "#2DD4BF",
            ),
        )
    }

    private fun buildPrismCitadel(): CourseDef {
        val b = CourseBuilder(width = 20, length = 86)
        // Grand Citadel Gate z = 15.0
        b.fillRect(8, 1, 11, 5, 15.0f, SurfaceType.STONE)
        // Alternating Ice-to-Boost slalom
        b.fillRampY(8, 11, 6, 12, 15.0f, 13.0f, SurfaceType.ICE)
        b.fillRect(8, 13, 12, 16, 13.0f, SurfaceType.BOOST_PY)
        b.fillRect(8, 17, 13, 21, 12.6f, SurfaceType.ICE)
        b.addEnemy(EnemyType.STEEL_RAM, 8.5f, 19.5f, 13.5f, 19.5f, 12.6f, 5.6f)
        // Checkpoint 1 + Checkerboard Crumble steps
        b.fillRect(8, 22, 12, 26, 12.2f, SurfaceType.STONE)
        b.addCheckpoint(10, 24, 12.2f, padRadius = 1)
        b.fillRect(8, 27, 11, 35, 11.8f, SurfaceType.CRUMBLE)
        b.setTile(9, 30, 11.8f, SurfaceType.STONE)
        b.setTile(10, 32, 11.8f, SurfaceType.STONE)
        b.addPickup(PickupType.CHRONO_SHARD, 10.5f, 32.5f, 11.8f)
        // Synchronized Gust Fans + Chaser Orb bridge
        b.fillRect(7, 36, 13, 45, 11.0f, SurfaceType.STONE)
        b.fillRampY(8, 11, 35, 36, 11.8f, 11.0f, SurfaceType.STONE)
        b.addCheckpoint(10, 37, 11.0f, padRadius = 1)
        b.addFan(originX = 6.0f, originY = 40.0f, baseZ = 11.0f, dirX = 1f, dirY = 0f, lengthTiles = 6.0f, halfWidth = 1.6f, strength = 7.0f)
        b.addEnemy(EnemyType.CHASER_ORB, 10.0f, 43.0f, 10.0f, 43.0f, 11.0f, 6.2f)
        // Moving Shuttle + Catapult launch
        b.addPlatform(
            originTx = 8.5f,
            originTy = 46.5f,
            widthTiles = 3,
            lengthTiles = 3,
            baseZ = 10.4f,
            ampY = 2.0f,
            periodSec = 3.6f,
        )
        b.fillRect(8, 51, 12, 56, 10.0f, SurfaceType.STONE)
        b.addCheckpoint(10, 52, 10.0f, padRadius = 1)
        b.addPickup(PickupType.SHIELD_PRISM, 11.5f, 54.0f, 10.0f)
        b.setTile(9, 56, 10.0f, SurfaceType.CATAPULT)
        b.setTile(10, 56, 10.0f, SurfaceType.CATAPULT)
        // High Citadel Ramp + Final Gauntlet
        b.fillRect(7, 60, 13, 68, 9.2f, SurfaceType.STONE)
        b.addPickup(PickupType.OVERDRIVE_RING, 10.0f, 62.5f, 9.2f)
        b.addEnemy(EnemyType.CORROSIVE_SLIME, 7.5f, 65.0f, 12.5f, 65.0f, 9.2f, 2.3f)
        b.addEnemy(EnemyType.STEEL_RAM, 12.5f, 67.5f, 7.5f, 67.5f, 9.2f, 5.8f)
        // Final Boost Conveyor Cascade to Crown Pad
        b.fillRampY(8, 11, 69, 77, 9.2f, 5.8f, SurfaceType.ICE)
        val rampStep = (5.8f - 9.2f) / 9f
        val rampMidZ72 = 9.2f + 3.5f * rampStep
        b.setTile(9, 72, rampMidZ72, SurfaceType.BOOST_PY, slopeY = rampStep)
        b.setTile(10, 72, rampMidZ72, SurfaceType.BOOST_PY, slopeY = rampStep)
        b.fillRect(8, 78, 12, 80, 5.8f, SurfaceType.STONE)
        b.addGoalPad(7, 81, 13, 84, 5.8f)

        return b.build(
            index = 5,
            title = "Prism Citadel",
            shortCode = "C6 CITADEL",
            subtitle = "Ice-boost slaloms & the Crown Pad",
            grantSeconds = 30f,
            parSeconds = 64f,
            spawnX = 10.0f,
            spawnY = 3.0f,
            spawnZ = 15.0f,
            goalX = 10.5f,
            goalY = 82.5f,
            palette = CoursePalette(
                backdropKey = "bg_citadel",
                topLightHex = "#C4B5FD",
                topMidHex = "#8B5CF6",
                leftShadeHex = "#4C1D95",
                rightShadeHex = "#2E1065",
                accentHex = "#22D3EE",
            ),
        )
    }
}
