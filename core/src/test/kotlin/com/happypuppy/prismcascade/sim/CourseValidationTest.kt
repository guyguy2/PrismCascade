package com.happypuppy.prismcascade.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.floor

class CourseValidationTest {

    @Test
    fun allSixCoursesHaveValidBoundsSpawnCheckpointsAndGoalPad() {
        assertEquals(6, CourseCatalog.COURSE_COUNT)
        assertEquals(6, CourseCatalog.courses.size)

        for (course in CourseCatalog.courses) {
            val grid = course.grid
            assertTrue("${course.title} length <= 96", grid.length <= CourseGrid.MAX_LENGTH)
            assertTrue("${course.title} width <= 24", grid.width <= CourseGrid.MAX_WIDTH)

            val spawnSample = grid.sampleSurface(course.spawnX, course.spawnY, 0f)
            assertTrue("${course.title} spawn must be solid", spawnSample.solid)
            assertEquals("${course.title} spawn z mismatch", course.spawnZ, spawnSample.z, 0.2f)

            val goalSample = grid.sampleSurface(course.goalX, course.goalY, 0f)
            assertTrue("${course.title} goal must be solid", goalSample.solid)
            assertEquals("${course.title} goal surface must be GOAL_PAD", SurfaceType.GOAL_PAD, goalSample.surface)

            assertTrue("${course.title} must have >= 1 checkpoint", course.checkpoints.isNotEmpty())
            for (cp in course.checkpoints) {
                val cpSample = grid.sampleSurface(cp.wx, cp.wy, 0f)
                assertTrue("${course.title} checkpoint ${cp.index} must be solid", cpSample.solid)
            }

            for (pickup in course.pickups) {
                val pTx = floor(pickup.wx).toInt()
                val pTy = floor(pickup.wy).toInt()
                assertTrue("${course.title} pickup inside grid", pTx in 0 until grid.width && pTy in 0 until grid.length)
                val pSample = grid.sampleSurface(pickup.wx, pickup.wy, 0f)
                assertTrue("${course.title} pickup must sit over solid tile", pSample.solid)
            }

            assertTrue("${course.title} grant > 0 and par > 0", course.grantSeconds > 0f && course.parSeconds > 0f)
            assertTrue("${course.title} must have >= 1 solid goal tile", countSurface(grid, SurfaceType.GOAL_PAD) >= 4)
        }
    }

    @Test
    fun allSixCoursesHaveContiguousWalkablePathsFromSpawnToGoal() {
        for (course in CourseCatalog.courses) {
            val grid = course.grid
            val startTx = floor(course.spawnX).toInt()
            val startTy = floor(course.spawnY).toInt()
            val goalTx = floor(course.goalX).toInt()
            val goalTy = floor(course.goalY).toInt()

            // BFS over solid tiles + moving platforms + catapult jump envelopes (up to 4 tiles forward)
            val visited = HashSet<Long>()
            val queue = ArrayDeque<Pair<Int, Int>>()
            queue.add(startTx to startTy)
            visited.add(grid.tileKey(startTx, startTy))

            fun isReachableTile(tx: Int, ty: Int): Boolean {
                if (tx !in 0 until grid.width || ty !in 0 until grid.length) return false
                val t = grid.getTile(tx, ty)
                if (t.surface != SurfaceType.VOID && t.baseHeight > 0f) return true
                // Or covered by a moving platform at some phase in its cycle
                for (p in grid.movingPlatforms) {
                    val minX = floor(p.originTx - kotlin.math.abs(p.ampX)).toInt()
                    val maxX = floor(p.originTx + kotlin.math.abs(p.ampX)).toInt() + p.widthTiles
                    val minY = floor(p.originTy - kotlin.math.abs(p.ampY)).toInt()
                    val maxY = floor(p.originTy + kotlin.math.abs(p.ampY)).toInt() + p.lengthTiles
                    if (tx in minX..maxX && ty in minY..maxY) return true
                }
                return false
            }

            var reachedGoal = false
            while (queue.isNotEmpty()) {
                val (cx, cy) = queue.removeFirst()
                if (cx == goalTx && cy == goalTy) {
                    reachedGoal = true
                    break
                }
                val currTile = grid.getTile(cx, cy)
                val maxJump = if (currTile.surface == SurfaceType.CATAPULT) 4 else 1
                for (dy in -1..maxJump) {
                    for (dx in -1..1) {
                        if (dx == 0 && dy == 0) continue
                        val nx = cx + dx
                        val ny = cy + dy
                        val key = grid.tileKey(nx, ny)
                        if (key !in visited && isReachableTile(nx, ny)) {
                            visited.add(key)
                            queue.add(nx to ny)
                        }
                    }
                }
            }
            assertTrue("${course.title} must have a reachable route from spawn to goal", reachedGoal)
        }
    }

    @Test
    fun allSixCoursesHaveDistinctTitlesShortCodesAndPickups() {
        val titles = CourseCatalog.courses.map { it.title }.toSet()
        val codes = CourseCatalog.courses.map { it.shortCode }.toSet()
        assertEquals(6, titles.size)
        assertEquals(6, codes.size)
        for (course in CourseCatalog.courses) {
            assertTrue("${course.title} has >= 2 pickups", course.pickups.size >= 2)
        }
        // Course 1 has zero enemies for onboarding
        assertEquals(0, CourseCatalog.get(0).enemies.size)
        // Later courses introduce enemies/hazards
        assertTrue(CourseCatalog.get(1).enemies.isNotEmpty())
        assertTrue(CourseCatalog.get(2).gustFans.isNotEmpty())
        assertTrue(CourseCatalog.get(3).grid.movingPlatforms.isNotEmpty())
    }

    private fun countSurface(grid: CourseGrid, target: SurfaceType): Int {
        var c = 0
        for (y in 0 until grid.length) {
            for (x in 0 until grid.width) {
                if (grid.getTile(x, y).surface == target) c++
            }
        }
        return c
    }
}
