package com.happypuppy.prismcascade.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.prismcascade.sim.IsoProjection
import com.happypuppy.prismcascade.sim.PickupType
import com.happypuppy.prismcascade.sim.ShatterReason
import com.happypuppy.prismcascade.sim.SimEvent
import com.happypuppy.prismcascade.sim.SplitMix64
import com.happypuppy.prismcascade.ui.GameUiPalette
import com.happypuppy.prismcascade.ui.GameUiPrimitives
import kotlin.math.cos
import kotlin.math.sin

private class ParticleSlot {
    var active: Boolean = false
    var wx: Float = 0f
    var wy: Float = 0f
    var wz: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var vz: Float = 0f
    var life: Float = 0f
    var maxLife: Float = 1f
    var size: Float = 4f
    val color: Color = Color(Color.WHITE)
}

class ParticleAndFxRenderer {
    private val pool = Array(96) { ParticleSlot() }
    private var cursor = 0
    private val rng = SplitMix64(0xFA5701L)
    private val scratchColor = Color()

    fun spawnFromEvents(events: List<SimEvent>, reducedMotion: Boolean) {
        if (reducedMotion) return
        for (i in events.indices) {
            when (val ev = events[i]) {
                is SimEvent.MarbleShatter -> {
                    val col = if (ev.reason == ShatterReason.SLIME_DISSOLVE) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.ACCENT_PRIMARY
                    burst(ev.wx, ev.wy, ev.wz + 0.25f, 18, col, speed = 4.2f, life = 0.65f, size = 4.5f)
                }
                is SimEvent.BounceCatapult -> burst(ev.wx, ev.wy, ev.wz + 0.2f, 10, GameUiPalette.ACCENT_WARN, speed = 3.2f, life = 0.45f, size = 4.0f)
                is SimEvent.PulseHop -> burst(ev.wx, ev.wy, ev.wz + 0.1f, 8, GameUiPalette.ACCENT_PRIMARY, speed = 2.6f, life = 0.35f, size = 3.5f)
                is SimEvent.BoostWhoosh -> burst(ev.wx, ev.wy, 0f, 4, GameUiPalette.ACCENT_PRIMARY, speed = 2.0f, life = 0.25f, size = 3.0f)
                is SimEvent.PickupCollected -> {
                    val col = when (ev.type) {
                        PickupType.CHRONO_SHARD -> GameUiPalette.ACCENT_WARN
                        PickupType.SHIELD_PRISM -> GameUiPalette.ACCENT_SUCCESS
                        PickupType.OVERDRIVE_RING -> GameUiPalette.ACCENT_PRIMARY
                    }
                    burst(ev.wx, ev.wy, ev.wz, 14, col, speed = 3.4f, life = 0.50f, size = 4.2f)
                }
                is SimEvent.RamClang -> burst(ev.wx, ev.wy, ev.wz + 0.2f, 10, GameUiPalette.ACCENT_DANGER, speed = 3.6f, life = 0.40f, size = 3.8f)
                is SimEvent.ShieldAbsorb -> burst(ev.wx, ev.wy, ev.wz + 0.2f, 14, GameUiPalette.ACCENT_SUCCESS, speed = 3.8f, life = 0.48f, size = 4.2f)
                is SimEvent.CheckpointReached -> burst(ev.wx, ev.wy, 1f, 12, GameUiPalette.ACCENT_PRIMARY, speed = 3.0f, life = 0.55f, size = 4.0f)
                else -> Unit
            }
        }
    }

    fun burst(
        wx: Float,
        wy: Float,
        wz: Float,
        count: Int,
        color: Color,
        speed: Float,
        life: Float,
        size: Float,
    ) {
        for (n in 0 until count) {
            val slot = pool[cursor]
            cursor = (cursor + 1) % pool.size
            val ang = rng.range(0f, 6.283185f)
            val spd = rng.range(speed * 0.4f, speed)
            slot.active = true
            slot.wx = wx
            slot.wy = wy
            slot.wz = wz
            slot.vx = cos(ang) * spd
            slot.vy = sin(ang) * spd
            slot.vz = rng.range(2.2f, 5.8f)
            slot.life = life
            slot.maxLife = life
            slot.size = size
            slot.color.set(color)
        }
    }

    fun update(dt: Float) {
        for (i in pool.indices) {
            val p = pool[i]
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) {
                p.active = false
                continue
            }
            p.wx += p.vx * dt
            p.wy += p.vy * dt
            p.vz -= 16f * dt
            p.wz += p.vz * dt
        }
    }

    fun clear() {
        for (p in pool) p.active = false
    }

    fun render(
        shapes: ShapeRenderer,
        camWx: Float,
        camWy: Float,
        camWz: Float,
        camCenterX: Float,
        camCenterY: Float,
    ) {
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        for (i in pool.indices) {
            val p = pool[i]
            if (!p.active) continue
            val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
            val dx = p.wx - camWx
            val dy = p.wy - camWy
            val dz = p.wz - camWz
            val sx = camCenterX + (dx - dy) * IsoProjection.HALF_TILE_W
            val sy = camCenterY - (dx + dy) * IsoProjection.HALF_TILE_H + dz * IsoProjection.ELEV_PX
            scratchColor.set(p.color.r, p.color.g, p.color.b, alpha)
            shapes.color = scratchColor
            val sz = p.size * (0.5f + 0.5f * alpha)
            shapes.rect(sx - sz * 0.5f, sy - sz * 0.5f, sz, sz)
        }
        shapes.end()
    }
}
