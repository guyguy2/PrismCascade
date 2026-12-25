package com.happypuppy.prismcascade.sim

import kotlin.math.exp
import kotlin.math.hypot

/**
 * Pure-Kotlin input models for Relative Trackball, Floating Virtual Stick, and Tilt + Recalibrate.
 * Shared by PrismInputController (libGDX) and InputControlModelsTest (JVM).
 */
object TrackballModel {
    const val DEADZONE_U_PER_SEC = 48f
    const val FULL_SPEED_U_PER_SEC = 260f
    const val BLEND_PREV = 0.35f
    const val BLEND_NEW = 0.85f
    const val ACTIVE_DECAY_RATE = 4.0f
    const val RELEASE_DECAY_RATE = 5.5f

    fun computeSteering(dx: Float, dy: Float, dt: Float, sensitivity: Float): Vec2 {
        val dist = hypot(dx, dy)
        if (dist <= 1e-4f || dt <= 1e-5f) return Vec2(0f, 0f)
        val rawSpeed = dist / dt
        if (rawSpeed <= DEADZONE_U_PER_SEC) return Vec2(0f, 0f)
        val sens = sensitivity.coerceIn(0.6f, 1.8f)
        val speed = (rawSpeed - DEADZONE_U_PER_SEC) * sens
        val mag = (speed / (FULL_SPEED_U_PER_SEC - DEADZONE_U_PER_SEC)).coerceIn(0f, 1f)
        return Vec2((dx / dist) * mag, (dy / dist) * mag)
    }

    fun blendImpulse(prev: Vec2, target: Vec2): Vec2 {
        val bx = prev.x * BLEND_PREV + target.x * BLEND_NEW
        val by = prev.y * BLEND_PREV + target.y * BLEND_NEW
        val mag = hypot(bx, by)
        return if (mag > 1f) Vec2(bx / mag, by / mag) else Vec2(bx, by)
    }

    fun decayImpulse(impulse: Vec2, dt: Float, pointerActive: Boolean): Vec2 {
        val safeDt = maxOf(0f, dt)
        val rate = if (pointerActive) ACTIVE_DECAY_RATE else RELEASE_DECAY_RATE
        val decay = exp(-rate * safeDt)
        val nx = impulse.x * decay
        val ny = impulse.y * decay
        return if (hypot(nx, ny) < 0.005f) Vec2(0f, 0f) else Vec2(nx, ny)
    }
}

/**
 * Pure-Kotlin per-pointer trackball delta buffer so same-frame flicks followed by touchUp
 * are preserved until render() consumes them once.
 */
class TrackballTouchState {
    var pointerActive: Boolean = false
        private set
    var prevX: Float = 0f
        private set
    var prevY: Float = 0f
        private set
    var pendingDx: Float = 0f
        private set
    var pendingDy: Float = 0f
        private set
    var impulse: Vec2 = Vec2(0f, 0f)
        private set

    fun onTouchDown(wx: Float, wy: Float) {
        pointerActive = true
        prevX = wx
        prevY = wy
        pendingDx = 0f
        pendingDy = 0f
    }

    fun onTouchDragged(wx: Float, wy: Float) {
        pendingDx += (wx - prevX)
        pendingDy += (wy - prevY)
        prevX = wx
        prevY = wy
    }

    fun onTouchUp() {
        // Keep pendingDx/pendingDy intact so the next sampleFrame() consumes same-frame flicks.
        pointerActive = false
    }

    fun reset() {
        pointerActive = false
        pendingDx = 0f
        pendingDy = 0f
        impulse = Vec2(0f, 0f)
    }

    fun sampleFrame(dt: Float, sensitivity: Float): Vec2 {
        if (pendingDx != 0f || pendingDy != 0f) {
            val v = TrackballModel.computeSteering(pendingDx, pendingDy, dt, sensitivity)
            if (v.x != 0f || v.y != 0f) {
                impulse = TrackballModel.blendImpulse(impulse, v)
            }
            pendingDx = 0f
            pendingDy = 0f
        }
        val out = impulse
        impulse = TrackballModel.decayImpulse(impulse, dt, pointerActive)
        return out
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
