package com.happypuppy.prismcascade.sim

import kotlin.math.hypot

data class ScreenPoint(
    val sx: Float,
    val sy: Float,
)

/**
 * Isometric 2:1 projection math and screen-space to ground-plane steering basis.
 * Pure Kotlin (zero GDX / Android dependencies).
 */
object IsoProjection {
    const val HALF_TILE_W = 24f
    const val HALF_TILE_H = 12f
    const val ELEV_PX = 14f
    private const val INV_SQRT2 = 0.70710677f

    fun worldToScreen(
        wx: Float,
        wy: Float,
        wz: Float,
        camWx: Float,
        camWy: Float,
        camWz: Float,
        camCenterX: Float,
        camCenterY: Float,
    ): ScreenPoint {
        val dx = wx - camWx
        val dy = wy - camWy
        val dz = wz - camWz
        val sx = camCenterX + (dx - dy) * HALF_TILE_W
        val sy = camCenterY - (dx + dy) * HALF_TILE_H + dz * ELEV_PX
        return ScreenPoint(sx, sy)
    }

    /**
     * Converts normalized screen-space steering vector (inX = screen right, inY = screen up)
     * into ground-plane world steering acceleration vector (worldForceX, worldForceY).
     */
    fun screenInputToWorldForce(inX: Float, inY: Float): Vec2 {
        val mag = hypot(inX, inY)
        val (nx, ny) = if (mag > 1f) (inX / mag) to (inY / mag) else inX to inY
        val worldForceX = (nx - ny) * INV_SQRT2
        val worldForceY = (-nx - ny) * INV_SQRT2
        return Vec2(worldForceX, worldForceY)
    }
}

/**
 * Deterministic 64-bit SplitMix PRNG for reproducible particle bursts and ambient phases.
 */
class SplitMix64(seed: Long) {
    private var state: Long = seed

    fun nextLong(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    fun nextFloat(): Float {
        val bits = (nextLong() ushr 40).toInt() and 0xFFFFFF
        return bits / 16777216f
    }

    fun range(min: Float, max: Float): Float = min + (max - min) * nextFloat()
}
