package com.happypuppy.prismcascade.sim

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure-Kotlin input models for Relative Trackball, Floating Virtual Stick, and Tilt + Recalibrate.
 * Shared by PrismInputController (libGDX) and InputControlModelsTest (JVM).
 */
object TrackballModel {
    const val DEADZONE_U = 2.5f
    const val FULL_SPEED_U_PER_SEC = 520f

    fun computeSteering(dx: Float, dy: Float, dt: Float, sensitivity: Float): Vec2 {
        val dist = hypot(dx, dy)
        if (dist < DEADZONE_U || dt <= 1e-5f) return Vec2(0f, 0f)
        val sens = sensitivity.coerceIn(0.6f, 1.8f)
        val effectiveDist = dist - DEADZONE_U
        val speed = (effectiveDist / dt) * sens
        val mag = (speed / FULL_SPEED_U_PER_SEC).coerceIn(0f, 1f)
        return Vec2((dx / dist) * mag, (dy / dist) * mag)
    }
}

object VirtualStickModel {
    const val MAX_RADIUS_U = 64f
    const val DEADZONE_RATIO = 0.12f

    fun computeSteering(anchorX: Float, anchorY: Float, pointerX: Float, pointerY: Float): Vec2 {
        val dx = pointerX - anchorX
        val dy = pointerY - anchorY
        val dist = hypot(dx, dy)
        val deadzone = MAX_RADIUS_U * DEADZONE_RATIO
        if (dist <= deadzone) return Vec2(0f, 0f)
        val clampedRatio = ((dist - deadzone) / (MAX_RADIUS_U - deadzone)).coerceIn(0f, 1f)
        return Vec2((dx / dist) * clampedRatio, (dy / dist) * clampedRatio)
    }

    fun clampAnchor(
        wx: Float,
        wy: Float,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        topHudBottomY: Float,
        safeBottom: Float,
    ): Vec2 {
        val minX = leftX + MAX_RADIUS_U
        val maxX = maxOf(minX, leftX + worldW - MAX_RADIUS_U)
        val minY = bottomY + maxOf(safeBottom + 48f, MAX_RADIUS_U)
        val maxY = maxOf(minY, topHudBottomY - MAX_RADIUS_U)
        return Vec2(wx.coerceIn(minX, maxX), wy.coerceIn(minY, maxY))
    }
}

class TiltCalibrationModel {
    var neutralX: Float = 0f
        private set
    var neutralY: Float = -0.34f
        private set

    fun recalibrate(sample: TiltSample) {
        if (!sample.available) return
        neutralX = sample.x
        neutralY = sample.y
    }

    fun setNeutral(nx: Float, ny: Float) {
        neutralX = nx
        neutralY = ny
    }

    fun computeSteering(sample: TiltSample): Vec2 {
        if (!sample.available) return Vec2(0f, 0f)
        // sin(6 deg) ~= 0.1045, sin(26 deg) ~= 0.4384
        val relX = sample.x - neutralX
        val relY = sample.y - neutralY
        val mag = hypot(relX, relY)
        if (mag <= SIN_6_DEG) return Vec2(0f, 0f)
        val scaled = ((mag - SIN_6_DEG) / (SIN_26_DEG - SIN_6_DEG)).coerceIn(0f, 1f)
        return Vec2((relX / mag) * scaled, (relY / mag) * scaled)
    }

    companion object {
        const val SIN_6_DEG = 0.10452846f
        const val SIN_26_DEG = 0.43837115f
    }
}
