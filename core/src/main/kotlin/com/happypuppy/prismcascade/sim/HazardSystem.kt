package com.happypuppy.prismcascade.sim

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class EnemySpec(
    val id: Int,
    val type: EnemyType,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val baseZ: Float,
    val speed: Float,
    val aggroRadius: Float = 6.5f,
)

class ActiveEnemy(
    val spec: EnemySpec,
    var wx: Float = spec.startX,
    var wy: Float = spec.startY,
    var wz: Float = spec.baseZ,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var patrolT: Float = 0f,
    var patrolDir: Float = 1f,
    var hitCooldown: Float = 0f,
    var aggroActive: Boolean = false,
) {
    fun reset() {
        wx = spec.startX
        wy = spec.startY
        wz = spec.baseZ
        vx = 0f
        vy = 0f
        patrolT = 0f
        patrolDir = 1f
        hitCooldown = 0f
        aggroActive = false
    }
}

data class GustFanSpec(
    val id: Int,
    val originX: Float,
    val originY: Float,
    val baseZ: Float,
    val dirX: Float,
    val dirY: Float,
    val lengthTiles: Float = 5f,
    val halfWidth: Float = 0.85f,
    val strength: Float = 6.8f,
)

data class PickupSpec(
    val id: Int,
    val type: PickupType,
    val wx: Float,
    val wy: Float,
    val wz: Float,
)

class ActivePickup(
    val spec: PickupSpec,
    var collected: Boolean = false,
) {
    fun reset() {
        collected = false
    }
}

object HazardSystem {
    const val STEEL_RAM_CONTACT_DIST = 0.68f
    const val SLIME_CONTACT_DIST = 0.64f
    const val CHASER_CONTACT_DIST = 0.68f
    const val PICKUP_RADIUS = 0.72f
    const val CHRONO_SHARD_SECONDS = 3.0f
    const val STEEL_RAM_KNOCKBACK = 9.5f
    const val CHASER_MAX_SPEED = 6.2f

    fun computeGustForce(
        fans: List<GustFanSpec>,
        wx: Float,
        wy: Float,
        wz: Float,
    ): Vec2 {
        var fx = 0f
        var fy = 0f
        for (i in fans.indices) {
            val fan = fans[i]
            if (kotlin.math.abs(wz - fan.baseZ) > 1.6f) continue
            val dx = wx - fan.originX
            val dy = wy - fan.originY
            val along = dx * fan.dirX + dy * fan.dirY
            if (along < 0f || along > fan.lengthTiles) continue
            val perp = kotlin.math.abs(dx * (-fan.dirY) + dy * fan.dirX)
            if (perp <= fan.halfWidth) {
                val falloff = 1f - 0.25f * (along / fan.lengthTiles)
                fx += fan.dirX * fan.strength * falloff
                fy += fan.dirY * fan.strength * falloff
            }
        }
        return Vec2(fx, fy)
    }

    fun stepEnemies(
        enemies: List<ActiveEnemy>,
        sphere: SphereState,
        grid: CourseGrid,
        profile: SphereProfile,
        simTime: Float,
        dt: Float,
        events: MutableList<SimEvent>,
    ): Boolean {
        var dissolved = false
        for (i in enemies.indices) {
            val enemy = enemies[i]
            enemy.hitCooldown = max(0f, enemy.hitCooldown - dt)
            when (enemy.spec.type) {
                EnemyType.STEEL_RAM, EnemyType.CORROSIVE_SLIME -> {
                    val segDx = enemy.spec.endX - enemy.spec.startX
                    val segDy = enemy.spec.endY - enemy.spec.startY
                    val segLen = hypot(segDx, segDy)
                    if (segLen > 0.05f) {
                        val tStep = (enemy.spec.speed / segLen) * dt * enemy.patrolDir
                        enemy.patrolT += tStep
                        if (enemy.patrolT >= 1f) {
                            enemy.patrolT = 1f
                            enemy.patrolDir = -1f
                        } else if (enemy.patrolT <= 0f) {
                            enemy.patrolT = 0f
                            enemy.patrolDir = 1f
                        }
                        val nextX = enemy.spec.startX + segDx * enemy.patrolT
                        val nextY = enemy.spec.startY + segDy * enemy.patrolT
                        enemy.vx = (nextX - enemy.wx) / max(dt, 1e-4f)
                        enemy.vy = (nextY - enemy.wy) / max(dt, 1e-4f)
                        enemy.wx = nextX
                        enemy.wy = nextY
                    }
                    val surf = grid.sampleSurface(enemy.wx, enemy.wy, simTime)
                    if (surf.solid) enemy.wz = surf.z
                }
                EnemyType.CHASER_ORB -> {
                    val dx = sphere.wx - enemy.wx
                    val dy = sphere.wy - enemy.wy
                    val dist = hypot(dx, dy)
                    if (!sphere.shattered && dist <= enemy.spec.aggroRadius) {
                        enemy.aggroActive = true
                        if (dist > 0.05f) {
                            val accel = 11.5f
                            enemy.vx += (dx / dist) * accel * dt
                            enemy.vy += (dy / dist) * accel * dt
                        }
                    } else {
                        enemy.aggroActive = false
                        // Return gently toward anchor
                        val rx = enemy.spec.startX - enemy.wx
                        val ry = enemy.spec.startY - enemy.wy
                        val rDist = hypot(rx, ry)
                        if (rDist > 0.1f) {
                            enemy.vx += (rx / rDist) * 5.0f * dt
                            enemy.vy += (ry / rDist) * 5.0f * dt
                        } else {
                            enemy.vx *= 0.85f
                            enemy.vy *= 0.85f
                        }
                    }
                    val eSpeed = hypot(enemy.vx, enemy.vy)
                    if (eSpeed > CHASER_MAX_SPEED) {
                        enemy.vx = (enemy.vx / eSpeed) * CHASER_MAX_SPEED
                        enemy.vy = (enemy.vy / eSpeed) * CHASER_MAX_SPEED
                    }
                    val nextX = enemy.wx + enemy.vx * dt
                    val nextY = enemy.wy + enemy.vy * dt
                    val nextSurf = grid.sampleSurface(nextX, nextY, simTime)
                    if (nextSurf.solid && kotlin.math.abs(nextSurf.z - enemy.wz) <= 0.65f) {
                        enemy.wx = nextX
                        enemy.wy = nextY
                        enemy.wz = nextSurf.z
                    } else {
                        enemy.vx = -enemy.vx * 0.5f
                        enemy.vy = -enemy.vy * 0.5f
                    }
                }
            }

            if (sphere.shattered || enemy.hitCooldown > 0f) continue
            val dHoriz = hypot(sphere.wx - enemy.wx, sphere.wy - enemy.wy)
            val dVert = kotlin.math.abs(sphere.wz - enemy.wz)
            if (dVert > 0.75f) continue

            when (enemy.spec.type) {
                EnemyType.STEEL_RAM -> {
                    if (dHoriz < STEEL_RAM_CONTACT_DIST) {
                        enemy.hitCooldown = 0.35f
                        val nx = if (dHoriz > 1e-4f) (sphere.wx - enemy.wx) / dHoriz else 1f
                        val ny = if (dHoriz > 1e-4f) (sphere.wy - enemy.wy) / dHoriz else 0f
                        val overlap = STEEL_RAM_CONTACT_DIST - dHoriz
                        sphere.wx += nx * overlap
                        sphere.wy += ny * overlap
                        val kb = STEEL_RAM_KNOCKBACK / profile.massMult
                        sphere.vx += nx * kb
                        sphere.vy += ny * kb
                        events.add(SimEvent.RamClang(enemy.wx, enemy.wy, enemy.wz))
                    }
                }
                EnemyType.CHASER_ORB -> {
                    if (dHoriz < CHASER_CONTACT_DIST) {
                        enemy.hitCooldown = 0.35f
                        val nx = if (dHoriz > 1e-4f) (sphere.wx - enemy.wx) / dHoriz else 1f
                        val ny = if (dHoriz > 1e-4f) (sphere.wy - enemy.wy) / dHoriz else 0f
                        val overlap = CHASER_CONTACT_DIST - dHoriz
                        sphere.wx += nx * overlap
                        sphere.wy += ny * overlap
                        val kb = (7.2f / profile.massMult)
                        sphere.vx += nx * kb
                        sphere.vy += ny * kb
                        enemy.vx = -nx * 3.5f
                        enemy.vy = -ny * 3.5f
                        events.add(SimEvent.RamClang(enemy.wx, enemy.wy, enemy.wz))
                    }
                }
                EnemyType.CORROSIVE_SLIME -> {
                    if (dHoriz < SLIME_CONTACT_DIST) {
                        if (sphere.hasShield || sphere.shieldTimer > 0f) {
                            if (sphere.hasShield) {
                                sphere.hasShield = false
                                sphere.shieldTimer = SpherePhysics.SHIELD_INVULN_DURATION
                            }
                            enemy.hitCooldown = 0.5f
                            sphere.vz = 4.5f
                            sphere.grounded = false
                            events.add(SimEvent.ShieldAbsorb(sphere.wx, sphere.wy, sphere.wz))
                        } else {
                            sphere.shattered = true
                            sphere.shatterReason = ShatterReason.SLIME_DISSOLVE
                            sphere.shatterTimer = SpherePhysics.SHATTER_RESPAWN_DURATION
                            sphere.vx = 0f
                            sphere.vy = 0f
                            sphere.vz = 0f
                            dissolved = true
                            events.add(SimEvent.SlimeDissolve(sphere.wx, sphere.wy, sphere.wz))
                            events.add(SimEvent.MarbleShatter(sphere.wx, sphere.wy, sphere.wz, ShatterReason.SLIME_DISSOLVE))
                        }
                    }
                }
            }
        }
        return dissolved
    }

    fun checkPickups(
        pickups: List<ActivePickup>,
        sphere: SphereState,
        events: MutableList<SimEvent>,
        onChronoShard: (Float) -> Unit,
    ): Int {
        if (sphere.shattered) return 0
        var collectedCount = 0
        for (i in pickups.indices) {
            val p = pickups[i]
            if (p.collected) continue
            val d = hypot(sphere.wx - p.spec.wx, sphere.wy - p.spec.wy)
            val dz = kotlin.math.abs(sphere.wz - p.spec.wz)
            if (d <= PICKUP_RADIUS && dz <= 1.15f) {
                p.collected = true
                collectedCount++
                when (p.spec.type) {
                    PickupType.CHRONO_SHARD -> onChronoShard(CHRONO_SHARD_SECONDS)
                    PickupType.SHIELD_PRISM -> sphere.hasShield = true
                    PickupType.OVERDRIVE_RING -> sphere.overdriveTimer = SpherePhysics.OVERDRIVE_DURATION
                }
                events.add(SimEvent.PickupCollected(p.spec.type, p.spec.wx, p.spec.wy, p.spec.wz))
            }
        }
        return collectedCount
    }
}
