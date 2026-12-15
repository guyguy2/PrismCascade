package com.happypuppy.prismcascade.sim

enum class GameMode {
    ARCADE_GAUNTLET,
    TIME_TRIAL,
    PRACTICE,
}

enum class GamePhase {
    INTRO,
    READY,
    MODE_SELECT,
    SPHERE_HANGAR,
    COURSE_SELECT,
    PLAYING,
    PAUSED,
    COURSE_COMPLETE,
    GAUNTLET_OVER,
    SETTINGS,
    ABOUT,
}

enum class ControlMode {
    TRACKBALL,
    VIRTUAL_STICK,
    TILT,
}

enum class SurfaceType {
    VOID,
    STONE,
    ICE,
    MUD,
    BOOST_PX,
    BOOST_PY,
    BOOST_NX,
    BOOST_NY,
    CONVEYOR_PX,
    CONVEYOR_PY,
    CONVEYOR_NX,
    CONVEYOR_NY,
    CRUMBLE,
    SLIME,
    CATAPULT,
    CHECKPOINT,
    GOAL_PAD,
}

enum class SphereType {
    COBALT_CORE,
    QUARTZ_GLIDER,
    MAGNETITE_HEAVY,
    AERO_BRASS;
}
data class SphereProfile(
    val type: SphereType,
    val displayName: String,
    val roleTag: String,
    val unlockStars: Int,
    val accelMult: Float,
    val gripMult: Float,
    val airSteerMult: Float,
    val iceTractionMult: Float,
    val massMult: Float,
    val uphillMult: Float,
    val brakeDampingMult: Float,
    val shatterSpeed: Float,
    val pulseCooldown: Float,
)

fun SphereType.profile(): SphereProfile = when (this) {
    SphereType.COBALT_CORE -> SphereProfile(
        type = this,
        displayName = "Cobalt Core",
        roleTag = "Starter - Balanced",
        unlockStars = 0,
        accelMult = 1.00f,
        gripMult = 1.00f,
        airSteerMult = 1.00f,
        iceTractionMult = 1.00f,
        massMult = 1.00f,
        uphillMult = 1.00f,
        brakeDampingMult = 1.00f,
        shatterSpeed = 12.5f,
        pulseCooldown = 1.4f,
    )
    SphereType.QUARTZ_GLIDER -> SphereProfile(
        type = this,
        displayName = "Quartz Glider",
        roleTag = "Agile - High Ceiling",
        unlockStars = 4,
        accelMult = 1.15f,
        gripMult = 1.00f,
        airSteerMult = 1.3125f,
        iceTractionMult = 1.00f,
        massMult = 0.85f,
        uphillMult = 1.05f,
        brakeDampingMult = 1.00f,
        shatterSpeed = 14.4f,
        pulseCooldown = 1.4f,
    )
    SphereType.MAGNETITE_HEAVY -> SphereProfile(
        type = this,
        displayName = "Magnetite Heavy",
        roleTag = "Bruiser - Ice Traction",
        unlockStars = 8,
        accelMult = 0.96f,
        gripMult = 1.10f,
        airSteerMult = 0.90f,
        iceTractionMult = 1.30f,
        massMult = 1.25f,
        uphillMult = 0.90f,
        brakeDampingMult = 1.05f,
        shatterSpeed = 13.5f,
        pulseCooldown = 1.4f,
    )
    SphereType.AERO_BRASS -> SphereProfile(
        type = this,
        displayName = "Aero Brass",
        roleTag = "Precision - 1.0s Pulse",
        unlockStars = 12,
        accelMult = 1.05f,
        gripMult = 1.15f,
        airSteerMult = 1.10f,
        iceTractionMult = 1.10f,
        massMult = 1.00f,
        uphillMult = 1.00f,
        brakeDampingMult = 1.25f,
        shatterSpeed = 12.8f,
        pulseCooldown = 1.0f,
    )
}

enum class EnemyType {
    STEEL_RAM,
    CORROSIVE_SLIME,
    CHASER_ORB,
}

enum class PickupType {
    CHRONO_SHARD,
    SHIELD_PRISM,
    OVERDRIVE_RING,
}

data class TiltSample(
    val x: Float = 0f,
    val y: Float = 0f,
    val available: Boolean = false,
)

data class Vec2(
    val x: Float = 0f,
    val y: Float = 0f,
)

data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
)

enum class ShatterReason {
    DROP_IMPACT,
    SLIME_DISSOLVE,
    ABYSS_FALL,
}

sealed class SimEvent {
    data class WallClack(val speed: Float) : SimEvent()
    data class RamClang(val wx: Float, val wy: Float, val wz: Float) : SimEvent()
    data class BounceCatapult(val wx: Float, val wy: Float, val wz: Float) : SimEvent()
    data class BoostWhoosh(val wx: Float, val wy: Float) : SimEvent()
    data class CrumbleCrack(val tx: Int, val ty: Int) : SimEvent()
    data class SlimeDissolve(val wx: Float, val wy: Float, val wz: Float) : SimEvent()
    data class PulseHop(val wx: Float, val wy: Float, val wz: Float) : SimEvent()
    data class BrakeHum(val wx: Float, val wy: Float) : SimEvent()
    data class MarbleShatter(val wx: Float, val wy: Float, val wz: Float, val reason: ShatterReason) : SimEvent()
    data class AbyssFall(val wx: Float, val wy: Float, val wz: Float) : SimEvent()
    data class ShieldAbsorb(val wx: Float, val wy: Float, val wz: Float) : SimEvent()
    data class PickupCollected(val type: PickupType, val wx: Float, val wy: Float, val wz: Float) : SimEvent()
    data class CheckpointReached(val index: Int, val wx: Float, val wy: Float) : SimEvent()
    data class CourseClear(val courseIndex: Int, val clearTimeSec: Float, val starsEarned: Int, val timeBankAfter: Float) : SimEvent()
    data class GauntletOver(val finalScore: Int, val coursesCleared: Int, val isNewBest: Boolean) : SimEvent()
    data class ClockUrgentTick(val secondsLeft: Int) : SimEvent()
}
