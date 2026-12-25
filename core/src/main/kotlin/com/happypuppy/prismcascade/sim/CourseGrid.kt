package com.happypuppy.prismcascade.sim

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

data class CourseTile(
    val baseHeight: Float = 0f,
    val slopeX: Float = 0f,
    val slopeY: Float = 0f,
    val surface: SurfaceType = SurfaceType.VOID,
    val platformId: Int = -1,
)

data class MovingPlatformDef(
    val id: Int,
    val originTx: Float,
    val originTy: Float,
    val widthTiles: Int,
    val lengthTiles: Int,
    val baseZ: Float,
    val ampX: Float,
    val ampY: Float,
    val ampZ: Float,
    val periodSec: Float,
    val phaseOffset: Float = 0f,
    val surface: SurfaceType = SurfaceType.STONE,
) {
    fun currentOffset(simTime: Float): Vec3 {
        if (periodSec <= 0f) return Vec3()
        val omega = (2.0 * PI / periodSec).toFloat()
        val s = sin(omega * simTime + phaseOffset)
        return Vec3(ampX * s, ampY * s, ampZ * s)
    }

    fun currentVelocity(simTime: Float): Vec3 {
        if (periodSec <= 0f) return Vec3()
        val omega = (2.0 * PI / periodSec).toFloat()
        val c = cos(omega * simTime + phaseOffset) * omega
        return Vec3(ampX * c, ampY * c, ampZ * c)
    }
}

enum class CrumbleStage {
    IDLE,
    SHAKING,
    COLLAPSED,
}

data class CrumbleTileState(
    var stage: CrumbleStage = CrumbleStage.IDLE,
    var timer: Float = 0f,
)

data class SurfaceSample(
    val solid: Boolean,
    val z: Float,
    val nx: Float,
    val ny: Float,
    val nz: Float,
    val surface: SurfaceType,
    val tx: Int,
    val ty: Int,
    val platformVx: Float = 0f,
    val platformVy: Float = 0f,
    val platformVz: Float = 0f,
    val platformId: Int = -1,
) {
    companion object {
        val EMPTY = SurfaceSample(
            solid = false,
            z = -100f,
            nx = 0f,
            ny = 0f,
            nz = 1f,
            surface = SurfaceType.VOID,
            tx = -1,
            ty = -1,
        )
    }
}

class CourseGrid(
    val width: Int,
    val length: Int,
    private val tiles: Array<CourseTile>,
    val movingPlatforms: List<MovingPlatformDef> = emptyList(),
) {
    val crumbleStates: MutableMap<Long, CrumbleTileState> = HashMap()

    init {
        require(width in 1..MAX_WIDTH) { "Course width out of bounds: $width" }
        require(length in 1..MAX_LENGTH) { "Course length out of bounds: $length" }
        require(tiles.size == width * length) { "Tiles size ${tiles.size} != ${width * length}" }
    }

    fun tileKey(tx: Int, ty: Int): Long = (tx.toLong() shl 16) or (ty.toLong() and 0xFFFFL)

    fun getTile(tx: Int, ty: Int): CourseTile {
        if (tx !in 0 until width || ty !in 0 until length) return VOID_TILE
        return tiles[ty * width + tx]
    }

    fun triggerCrumble(tx: Int, ty: Int): Boolean {
        val tile = getTile(tx, ty)
        if (tile.surface != SurfaceType.CRUMBLE) return false
        val key = tileKey(tx, ty)
        val state = crumbleStates.getOrPut(key) { CrumbleTileState() }
        if (state.stage == CrumbleStage.IDLE) {
            state.stage = CrumbleStage.SHAKING
            state.timer = CRUMBLE_SHAKE_SECONDS
            return true
        }
        return false
    }

    fun getCrumbleState(tx: Int, ty: Int): CrumbleTileState? = crumbleStates[tileKey(tx, ty)]

    fun stepCrumbles(dt: Float) {
        if (crumbleStates.isEmpty()) return
        val iter = crumbleStates.values.iterator()
        while (iter.hasNext()) {
            val state = iter.next()
            when (state.stage) {
                CrumbleStage.IDLE -> Unit
                CrumbleStage.SHAKING -> {
                    state.timer -= dt
                    if (state.timer <= 0f) {
                        state.stage = CrumbleStage.COLLAPSED
                        state.timer = CRUMBLE_REFORM_SECONDS
                    }
                }
                CrumbleStage.COLLAPSED -> {
                    state.timer -= dt
                    if (state.timer <= 0f) {
                        state.stage = CrumbleStage.IDLE
                        state.timer = 0f
                    }
                }
            }
        }
    }

    fun resetDynamicState() {
        crumbleStates.clear()
    }

    fun sampleSurface(wx: Float, wy: Float, simTime: Float): SurfaceSample {
        var best = sampleStaticTile(wx, wy)

        // Prefer whichever solid surface is higher (tie-breaking toward moving platforms so shuttles carry cleanly).
        for (i in movingPlatforms.indices) {
            val plat = movingPlatforms[i]
            val offset = plat.currentOffset(simTime)
            val minX = plat.originTx + offset.x
            val minY = plat.originTy + offset.y
            val maxX = minX + plat.widthTiles
            val maxY = minY + plat.lengthTiles
            if (wx >= minX && wx < maxX && wy >= minY && wy < maxY) {
                val platZ = plat.baseZ + offset.z
                if (!best.solid || platZ >= best.z - 1e-3f) {
                    val vel = plat.currentVelocity(simTime)
                    best = SurfaceSample(
                        solid = true,
                        z = platZ,
                        nx = 0f,
                        ny = 0f,
                        nz = 1f,
                        surface = plat.surface,
                        tx = floor(wx).toInt(),
                        ty = floor(wy).toInt(),
                        platformVx = vel.x,
                        platformVy = vel.y,
                        platformVz = vel.z,
                        platformId = plat.id,
                    )
                }
            }
        }
        return best
    }

    private fun sampleStaticTile(wx: Float, wy: Float): SurfaceSample {
        val tx = floor(wx).toInt()
        val ty = floor(wy).toInt()
        if (tx !in 0 until width || ty !in 0 until length) return SurfaceSample.EMPTY

        val tile = tiles[ty * width + tx]
        if (tile.surface == SurfaceType.VOID || tile.baseHeight <= 0f) {
            return SurfaceSample.EMPTY
        }

        if (tile.surface == SurfaceType.CRUMBLE) {
            val state = crumbleStates[tileKey(tx, ty)]
            if (state != null && state.stage == CrumbleStage.COLLAPSED) {
                return SurfaceSample.EMPTY
            }
        }

        val fx = wx - tx
        val fy = wy - ty
        val z = tile.baseHeight + tile.slopeX * (fx - 0.5f) + tile.slopeY * (fy - 0.5f)
        val rawNx = -tile.slopeX
        val rawNy = -tile.slopeY
        val rawNz = 1f
        val len = sqrt(rawNx * rawNx + rawNy * rawNy + rawNz * rawNz)
        return SurfaceSample(
            solid = true,
            z = z,
            nx = rawNx / len,
            ny = rawNy / len,
            nz = rawNz / len,
            surface = tile.surface,
            tx = tx,
            ty = ty,
        )
    }

    companion object {
        const val MAX_WIDTH = 24
        const val MAX_LENGTH = 96
        const val CRUMBLE_SHAKE_SECONDS = 0.65f
        const val CRUMBLE_REFORM_SECONDS = 3.5f
        val VOID_TILE = CourseTile(baseHeight = 0f, surface = SurfaceType.VOID)
    }
}
