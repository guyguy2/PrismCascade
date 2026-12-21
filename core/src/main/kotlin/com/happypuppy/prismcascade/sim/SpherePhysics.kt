package com.happypuppy.prismcascade.sim

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class PulseAction {
    HOP,
    GRIP,
}

class SphereState(
    var wx: Float = 0f,
    var wy: Float = 0f,
    var wz: Float = 2f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var vz: Float = 0f,
    var grounded: Boolean = true,
    var shattered: Boolean = false,
    var shatterReason: ShatterReason = ShatterReason.DROP_IMPACT,
    var shatterTimer: Float = 0f,
    var coyoteTimer: Float = 0f,
    var pulseCooldownTimer: Float = 0f,
    var pulseBufferTimer: Float = 0f,
    var gripPulseTimer: Float = 0f,
    var catapultLockTimer: Float = 0f,
    var shieldTimer: Float = 0f,
    var hasShield: Boolean = false,
    var overdriveTimer: Float = 0f,
    var boostEventTimer: Float = 0f,
    var rollAngleRad: Float = 0f,
    var minCourseZ: Float = 0f,
) {
    fun resetAt(x: Float, y: Float, z: Float, minZ: Float = 0f) {
        wx = x
        wy = y
        wz = z
        vx = 0f
        vy = 0f
        vz = 0f
        grounded = true
        shattered = false
        shatterTimer = 0f
        coyoteTimer = 0f
        pulseCooldownTimer = 0f
        pulseBufferTimer = 0f
        gripPulseTimer = 0f
        catapultLockTimer = 0f
        shieldTimer = 0f
        hasShield = false
        overdriveTimer = 0f
        boostEventTimer = 0f
        rollAngleRad = 0f
        minCourseZ = minZ
    }

    fun horizSpeed(): Float = hypot(vx, vy)
}

object SpherePhysics {
    const val RADIUS = 0.34f
    const val GRAVITY = 28.0f
    const val STEP_CLIMB_MAX = 0.32f
    const val MAX_HORIZ_SPEED = 18.5f
    const val BASE_ACCEL = 25.0f
    const val WALL_RESTITUTION = 0.48f
    const val LANDING_RESTITUTION = 0.28f
    const val LANDING_BOUNCE_MIN = 3.2f
    const val AIR_STEER_BASE = 0.32f
    const val PULSE_HOP_VZ = 6.6f
    const val PULSE_HOP_SPEED_THRESHOLD = 2.2f
    const val PULSE_GRIP_DURATION = 0.35f
    const val PULSE_GRIP_DAMP_MULT = 2.4f
    const val COYOTE_DURATION = 0.12f
    const val PULSE_BUFFER_DURATION = 0.15f
    const val CATAPULT_VZ = 11.8f
    const val CATAPULT_FWD_ASSIST = 2.5f
    const val CATAPULT_LOCK = 0.35f
    const val BOOST_ACCEL = 18.5f
    const val CONVEYOR_DRIFT_SPEED = 3.6f
    const val OVERDRIVE_DURATION = 1.8f
    const val SHIELD_INVULN_DURATION = 0.8f
    const val SHATTER_RESPAWN_DURATION = 1.1f

    private val RADIAL_COS = FloatArray(8) { i -> cos(i * Math.PI / 4.0).toFloat() }
    private val RADIAL_SIN = FloatArray(8) { i -> sin(i * Math.PI / 4.0).toFloat() }

    fun predictPulseAction(sphere: SphereState): PulseAction {
        return if (sphere.horizSpeed() >= PULSE_HOP_SPEED_THRESHOLD || !sphere.grounded) {
            PulseAction.HOP
        } else {
            PulseAction.GRIP
        }
    }

    fun requestPulse(
        sphere: SphereState,
        profile: SphereProfile,
        events: MutableList<SimEvent>,
    ): Boolean {
        if (triggerPulse(sphere, profile, events)) {
            sphere.pulseBufferTimer = 0f
            return true
        }
        if (!sphere.shattered) {
            sphere.pulseBufferTimer = PULSE_BUFFER_DURATION
        }
        return false
    }

    fun triggerPulse(
        sphere: SphereState,
        profile: SphereProfile,
        events: MutableList<SimEvent>,
    ): Boolean {
        if (sphere.shattered || sphere.pulseCooldownTimer > 0f) return false
        if (!sphere.grounded && sphere.coyoteTimer <= 0f) return false

        sphere.pulseCooldownTimer = profile.pulseCooldown
        val speed = sphere.horizSpeed()
        if (speed >= PULSE_HOP_SPEED_THRESHOLD || (!sphere.grounded && sphere.coyoteTimer > 0f)) {
            sphere.vz = PULSE_HOP_VZ
            sphere.grounded = false
            sphere.coyoteTimer = 0f
            events.add(SimEvent.PulseHop(sphere.wx, sphere.wy, sphere.wz))
        } else {
            sphere.gripPulseTimer = PULSE_GRIP_DURATION
            events.add(SimEvent.BrakeHum(sphere.wx, sphere.wy))
        }
        return true
    }

    fun step(
        sphere: SphereState,
        grid: CourseGrid,
        profile: SphereProfile,
        worldForceX: Float,
        worldForceY: Float,
        gustAccelX: Float,
        gustAccelY: Float,
        simTime: Float,
        dt: Float,
        events: MutableList<SimEvent>,
    ) {
        if (sphere.shattered) {
            sphere.shatterTimer -= dt
            return
        }

        val subDt = dt * 0.5f
        for (micro in 0 until 2) {
            stepMicro(
                sphere = sphere,
                grid = grid,
                profile = profile,
                worldForceX = worldForceX,
                worldForceY = worldForceY,
                gustAccelX = gustAccelX,
                gustAccelY = gustAccelY,
                simTime = simTime + micro * subDt,
                subDt = subDt,
                events = events,
            )
            if (sphere.shattered) break
        }
    }

    private fun stepMicro(
        sphere: SphereState,
        grid: CourseGrid,
        profile: SphereProfile,
        worldForceX: Float,
        worldForceY: Float,
        gustAccelX: Float,
        gustAccelY: Float,
        simTime: Float,
        subDt: Float,
        events: MutableList<SimEvent>,
    ) {
        sphere.pulseCooldownTimer = max(0f, sphere.pulseCooldownTimer - subDt)
        sphere.pulseBufferTimer = max(0f, sphere.pulseBufferTimer - subDt)
        sphere.gripPulseTimer = max(0f, sphere.gripPulseTimer - subDt)
        sphere.catapultLockTimer = max(0f, sphere.catapultLockTimer - subDt)
        sphere.shieldTimer = max(0f, sphere.shieldTimer - subDt)
        sphere.overdriveTimer = max(0f, sphere.overdriveTimer - subDt)
        sphere.boostEventTimer = max(0f, sphere.boostEventTimer - subDt)

        val currentSample = grid.sampleSurface(sphere.wx, sphere.wy, simTime)
        if (sphere.grounded) {
            if (!currentSample.solid || sphere.wz > currentSample.z + STEP_CLIMB_MAX + 0.05f) {
                sphere.grounded = false
                sphere.coyoteTimer = COYOTE_DURATION
            } else {
                sphere.coyoteTimer = COYOTE_DURATION
            }
        } else {
            sphere.coyoteTimer = max(0f, sphere.coyoteTimer - subDt)
        }

        if (sphere.pulseBufferTimer > 0f && triggerPulse(sphere, profile, events)) {
            sphere.pulseBufferTimer = 0f
        }

        val gustFactor = if (sphere.gripPulseTimer > 0f) 0.35f / profile.massMult else 1f / profile.massMult
        var ax = gustAccelX * gustFactor
        var ay = gustAccelY * gustFactor

        val overdriveMult = if (sphere.overdriveTimer > 0f) 1.25f else 1f

        if (sphere.grounded && currentSample.solid) {
            // Moving platform carry
            sphere.wx += currentSample.platformVx * subDt
            sphere.wy += currentSample.platformVy * subDt

            // Slope gravity tangent
            ax += GRAVITY * currentSample.nx * currentSample.nz
            ay += GRAVITY * currentSample.ny * currentSample.nz

            val (tractionMult, dragMult) = surfacePhysics(currentSample.surface, profile)
            val uphillDot = worldForceX * currentSample.nx + worldForceY * currentSample.ny
            val uphillScale = if (uphillDot < -0.05f) profile.uphillMult else 1f
            val slopeLockAssist = if (sphere.overdriveTimer > 0f) 1.15f else 1f

            ax += worldForceX * BASE_ACCEL * profile.accelMult * tractionMult * uphillScale * overdriveMult * slopeLockAssist
            ay += worldForceY * BASE_ACCEL * profile.accelMult * tractionMult * uphillScale * overdriveMult * slopeLockAssist

            // Surface special triggers
            when (currentSample.surface) {
                SurfaceType.BOOST_PX -> {
                    ax += BOOST_ACCEL * overdriveMult
                    emitBoostIfReady(sphere, events)
                }
                SurfaceType.BOOST_PY -> {
                    ay += BOOST_ACCEL * overdriveMult
                    emitBoostIfReady(sphere, events)
                }
                SurfaceType.BOOST_NX -> {
                    ax -= BOOST_ACCEL * overdriveMult
                    emitBoostIfReady(sphere, events)
                }
                SurfaceType.BOOST_NY -> {
                    ay -= BOOST_ACCEL * overdriveMult
                    emitBoostIfReady(sphere, events)
                }
                SurfaceType.CONVEYOR_PX -> ax += (CONVEYOR_DRIFT_SPEED - sphere.vx) * 5.0f
                SurfaceType.CONVEYOR_PY -> ay += (CONVEYOR_DRIFT_SPEED - sphere.vy) * 5.0f
                SurfaceType.CONVEYOR_NX -> ax += (-CONVEYOR_DRIFT_SPEED - sphere.vx) * 5.0f
                SurfaceType.CONVEYOR_NY -> ay += (-CONVEYOR_DRIFT_SPEED - sphere.vy) * 5.0f
                SurfaceType.CATAPULT -> {
                    if (sphere.catapultLockTimer <= 0f) {
                        sphere.vz = CATAPULT_VZ
                        val spd = sphere.horizSpeed()
                        if (spd > 0.1f) {
                            sphere.vx += (sphere.vx / spd) * CATAPULT_FWD_ASSIST
                            sphere.vy += (sphere.vy / spd) * CATAPULT_FWD_ASSIST
                        } else if (hypot(worldForceX, worldForceY) > 0.1f) {
                            sphere.vx += worldForceX * CATAPULT_FWD_ASSIST
                            sphere.vy += worldForceY * CATAPULT_FWD_ASSIST
                        }
                        sphere.grounded = false
                        sphere.catapultLockTimer = CATAPULT_LOCK
                        events.add(SimEvent.BounceCatapult(sphere.wx, sphere.wy, sphere.wz))
                    }
                }
                SurfaceType.CRUMBLE -> {
                    if (grid.triggerCrumble(currentSample.tx, currentSample.ty)) {
                        events.add(SimEvent.CrumbleCrack(currentSample.tx, currentSample.ty))
                    }
                }
                SurfaceType.SLIME -> {
                    if (sphere.hasShield || sphere.shieldTimer > 0f) {
                        if (sphere.hasShield) {
                            sphere.hasShield = false
                            sphere.shieldTimer = SHIELD_INVULN_DURATION
                        }
                        sphere.vz = 4.5f
                        sphere.grounded = false
                        events.add(SimEvent.ShieldAbsorb(sphere.wx, sphere.wy, sphere.wz))
                    } else {
                        triggerShatter(sphere, ShatterReason.SLIME_DISSOLVE, events)
                        events.add(SimEvent.SlimeDissolve(sphere.wx, sphere.wy, sphere.wz))
                        return
                    }
                }
                else -> Unit
            }

            // Integrate horizontal velocity + frame-rate independent exponential damping
            sphere.vx += ax * subDt
            sphere.vy += ay * subDt

            val pulseBrakeBoost = if (sphere.gripPulseTimer > 0f) PULSE_GRIP_DAMP_MULT * profile.brakeDampingMult else 1.0f
            val gripBoost = profile.gripMult
            val damp = exp(-dragMult * gripBoost * pulseBrakeBoost * subDt)
            sphere.vx *= damp
            sphere.vy *= damp
        } else {
            // Airborne steering + gravity
            val airSteer = AIR_STEER_BASE * profile.airSteerMult
            ax += worldForceX * BASE_ACCEL * profile.accelMult * airSteer
            ay += worldForceY * BASE_ACCEL * profile.accelMult * airSteer
            sphere.vx += ax * subDt
            sphere.vy += ay * subDt
            sphere.vz -= GRAVITY * subDt
            val airDamp = exp(-0.18f * subDt)
            sphere.vx *= airDamp
            sphere.vy *= airDamp
        }

        // Clamp horizontal speed
        val maxSpeed = MAX_HORIZ_SPEED * overdriveMult
        val hSpeed = sphere.horizSpeed()
        if (hSpeed > maxSpeed) {
            val s = maxSpeed / hSpeed
            sphere.vx *= s
            sphere.vy *= s
        }

        // Integrate position
        sphere.wx += sphere.vx * subDt
        sphere.wy += sphere.vy * subDt
        if (!sphere.grounded) {
            sphere.wz += sphere.vz * subDt
        }
        sphere.rollAngleRad += sphere.horizSpeed() * subDt / RADIUS

        // Wall / step collision
        resolveWallContacts(sphere, grid, simTime, events)

        // Ground landing / tracking
        val postSample = grid.sampleSurface(sphere.wx, sphere.wy, simTime)
        if (sphere.grounded) {
            if (postSample.solid && postSample.z <= sphere.wz + STEP_CLIMB_MAX) {
                sphere.wz = postSample.z
                sphere.vz = postSample.platformVz
            } else {
                sphere.grounded = false
            }
        } else if (postSample.solid && sphere.vz <= 0f && sphere.wz <= postSample.z + 0.04f && sphere.wz >= postSample.z - 0.85f) {
            val impactNormal = -(sphere.vx * postSample.nx + sphere.vy * postSample.ny + sphere.vz * postSample.nz)
            if (impactNormal > profile.shatterSpeed) {
                sphere.wz = postSample.z
                triggerShatter(sphere, ShatterReason.DROP_IMPACT, events)
                return
            } else if (impactNormal > LANDING_BOUNCE_MIN) {
                sphere.wz = postSample.z
                val bounceSpeed = impactNormal * LANDING_RESTITUTION
                if (bounceSpeed > 1.35f) {
                    if (sphere.pulseBufferTimer > 0f && sphere.pulseCooldownTimer <= 0f) {
                        sphere.grounded = true
                        sphere.coyoteTimer = COYOTE_DURATION
                        if (triggerPulse(sphere, profile, events)) {
                            sphere.pulseBufferTimer = 0f
                        }
                    } else {
                        sphere.vz = bounceSpeed
                        sphere.grounded = false
                    }
                } else {
                    sphere.vz = postSample.platformVz
                    sphere.grounded = true
                }
            } else {
                sphere.wz = postSample.z
                sphere.vz = postSample.platformVz
                sphere.grounded = true
            }
        }

        // Abyss fall check
        if (sphere.wz < sphere.minCourseZ - 3.5f) {
            events.add(SimEvent.AbyssFall(sphere.wx, sphere.wy, sphere.wz))
            triggerShatter(sphere, ShatterReason.ABYSS_FALL, events)
        }
    }

    private fun emitBoostIfReady(sphere: SphereState, events: MutableList<SimEvent>) {
        if (sphere.boostEventTimer <= 0f) {
            sphere.boostEventTimer = 0.25f
            events.add(SimEvent.BoostWhoosh(sphere.wx, sphere.wy))
        }
    }

    private fun triggerShatter(
        sphere: SphereState,
        reason: ShatterReason,
        events: MutableList<SimEvent>,
    ) {
        sphere.shattered = true
        sphere.shatterReason = reason
        sphere.shatterTimer = SHATTER_RESPAWN_DURATION
        sphere.vx = 0f
        sphere.vy = 0f
        sphere.vz = 0f
        events.add(SimEvent.MarbleShatter(sphere.wx, sphere.wy, sphere.wz, reason))
    }

    private fun surfacePhysics(surface: SurfaceType, profile: SphereProfile): Pair<Float, Float> = when (surface) {
        SurfaceType.ICE -> (0.24f * profile.iceTractionMult) to 0.28f
        SurfaceType.MUD -> 0.52f to 6.80f
        SurfaceType.BOOST_PX, SurfaceType.BOOST_PY, SurfaceType.BOOST_NX, SurfaceType.BOOST_NY -> 1.00f to 1.80f
        SurfaceType.CONVEYOR_PX, SurfaceType.CONVEYOR_PY, SurfaceType.CONVEYOR_NX, SurfaceType.CONVEYOR_NY -> 0.90f to 2.40f
        else -> 1.00f to 2.40f
    }

    fun resolveWallContacts(
        sphere: SphereState,
        grid: CourseGrid,
        simTime: Float,
        events: MutableList<SimEvent>,
    ) {
        val centerTx = floor(sphere.wx).toInt()
        val centerTy = floor(sphere.wy).toInt()
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val ntx = centerTx + dx
                val nty = centerTy + dy
                val sampleX = (ntx + 0.5f)
                val sampleY = (nty + 0.5f)
                val neighbor = grid.sampleSurface(sampleX, sampleY, simTime)
                if (!neighbor.solid) continue

                val closestX = sphere.wx.coerceIn(ntx.toFloat(), ntx + 1f)
                val closestY = sphere.wy.coerceIn(nty.toFloat(), nty + 1f)
                val edgeSample = grid.sampleSurface(
                    closestX.coerceIn(ntx + 0.001f, ntx + 0.999f),
                    closestY.coerceIn(nty + 0.001f, nty + 0.999f),
                    simTime,
                )
                val wallZ = if (edgeSample.solid) edgeSample.z else neighbor.z
                if (wallZ <= sphere.wz + STEP_CLIMB_MAX) continue

                val diffX = sphere.wx - closestX
                val diffY = sphere.wy - closestY
                val dist = hypot(diffX, diffY)
                if (dist < RADIUS && dist > 1e-5f) {
                    val nx = diffX / dist
                    val ny = diffY / dist
                    val pen = RADIUS - dist
                    sphere.wx += nx * pen
                    sphere.wy += ny * pen
                    val vn = sphere.vx * nx + sphere.vy * ny
                    if (vn < 0f) {
                        val impactSpeed = -vn
                        sphere.vx -= (1f + WALL_RESTITUTION) * vn * nx
                        sphere.vy -= (1f + WALL_RESTITUTION) * vn * ny
                        if (impactSpeed > 1.8f) {
                            events.add(SimEvent.WallClack(impactSpeed))
                        }
                    }
                } else if (dist <= 1e-5f) {
                    // Fallback radial nudge if center entered tile edge
                    for (i in 0 until 8) {
                        val px = sphere.wx + RADIAL_COS[i] * RADIUS
                        val py = sphere.wy + RADIAL_SIN[i] * RADIUS
                        val s = grid.sampleSurface(px, py, simTime)
                        if (s.solid && s.z <= sphere.wz + STEP_CLIMB_MAX) {
                            sphere.wx += RADIAL_COS[i] * 0.1f
                            sphere.wy += RADIAL_SIN[i] * 0.1f
                            break
                        }
                    }
                }
            }
        }
    }
}
