package com.happypuppy.prismcascade.sim

import kotlin.math.min

/**
 * Pure-Kotlin isometric terrain band planner (zero libGDX/Android imports).
 * Partitions course rows into baked static chunk bands and dynamic crumble-interleaved bands
 * so embedded static tiles (e.g. Course 6 STONE tiles inside CRUMBLE fields) and downstream
 * static tiles draw in exact ascending (tx + ty) painter's order.
 */
data class CourseRenderBand(
    val yStart: Int,
    val yEnd: Int,
    val isDynamic: Boolean,
)

object CourseRenderPlan {
    const val STATIC_ROWS_PER_CHUNK = 12

    fun buildBands(grid: CourseGrid, rowsPerChunk: Int = STATIC_ROWS_PER_CHUNK): List<CourseRenderBand> {
        val rowHasCrumble = BooleanArray(grid.length)
        for (ty in 0 until grid.length) {
            for (tx in 0 until grid.width) {
                if (grid.getTile(tx, ty).surface == SurfaceType.CRUMBLE) {
                    rowHasCrumble[ty] = true
                    break
                }
            }
        }

        val bands = mutableListOf<CourseRenderBand>()
        var y = 0
        while (y < grid.length) {
            if (rowHasCrumble[y]) {
                val start = y
                while (y + 1 < grid.length && rowHasCrumble[y + 1]) {
                    y++
                }
                bands.add(CourseRenderBand(yStart = start, yEnd = y, isDynamic = true))
                y++
            } else {
                val start = y
                val maxEnd = min(grid.length - 1, start + rowsPerChunk - 1)
                var end = start
                while (end + 1 <= maxEnd && !rowHasCrumble[end + 1]) {
                    end++
                }
                bands.add(CourseRenderBand(yStart = start, yEnd = end, isDynamic = false))
                y = end + 1
            }
        }
        return bands
    }

    inline fun forEachTileInPainterOrder(
        grid: CourseGrid,
        yStart: Int,
        yEnd: Int,
        action: (tx: Int, ty: Int, tile: CourseTile) -> Unit,
    ) {
        val minSum = yStart
        val maxSum = (grid.width - 1) + yEnd
        for (sum in minSum..maxSum) {
            for (ty in yStart..yEnd) {
                val tx = sum - ty
                if (tx !in 0 until grid.width) continue
                val tile = grid.getTile(tx, ty)
                if (tile.surface == SurfaceType.VOID || tile.baseHeight <= 0f) continue
                action(tx, ty, tile)
            }
        }
    }
}
