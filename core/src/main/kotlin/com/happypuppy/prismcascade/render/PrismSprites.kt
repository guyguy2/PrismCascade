package com.happypuppy.prismcascade.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.happypuppy.prismcascade.sim.SphereType

class PrismSprites {
    private val allTextures = mutableListOf<Texture>()

    val happyPuppyLogo: Texture = load("images/happy_puppy_logo.png", linear = true)

    val backdrops: Map<String, Texture> = mapOf(
        "bg_courtyard" to load("sprites/bg_courtyard.png", linear = true),
        "bg_canyon" to load("sprites/bg_canyon.png", linear = true),
        "bg_frostfang" to load("sprites/bg_frostfang.png", linear = true),
        "bg_skyforge" to load("sprites/bg_skyforge.png", linear = true),
        "bg_mire" to load("sprites/bg_mire.png", linear = true),
        "bg_citadel" to load("sprites/bg_citadel.png", linear = true),
    )

    val sphereCobalt: Texture = load("sprites/sphere_cobalt.png", linear = false)
    val sphereQuartz: Texture = load("sprites/sphere_quartz.png", linear = false)
    val sphereMagnetite: Texture = load("sprites/sphere_magnetite.png", linear = false)
    val sphereAero: Texture = load("sprites/sphere_aero.png", linear = false)

    val enemySteelRam: Texture = load("sprites/enemy_steel_ram.png", linear = false)
    val enemySlimeA: Texture = load("sprites/enemy_slime_a.png", linear = false)
    val enemySlimeB: Texture = load("sprites/enemy_slime_b.png", linear = false)
    val enemyChaser: Texture = load("sprites/enemy_chaser.png", linear = false)
    val propGustFan: Texture = load("sprites/prop_gust_fan.png", linear = false)

    val propChronoShard: Texture = load("sprites/prop_chrono_shard.png", linear = false)
    val propShieldPrism: Texture = load("sprites/prop_shield_prism.png", linear = false)
    val propOverdriveRing: Texture = load("sprites/prop_overdrive_ring.png", linear = false)
    val propGoalBeacon: Texture = load("sprites/prop_goal_beacon.png", linear = false)
    val propCatapultPlate: Texture = load("sprites/prop_catapult_plate.png", linear = false)
    val propFlagCheckpoint: Texture = load("sprites/prop_flag_checkpoint.png", linear = false)

    val fxShardBurst: Texture = load("sprites/fx_shard_burst.png", linear = false)
    val fxSplashSlime: Texture = load("sprites/fx_splash_slime.png", linear = false)
    val emblemTitleSphere: Texture = load("sprites/emblem_title_sphere.png", linear = false)
    val iconTrophyGauntlet: Texture = load("sprites/icon_trophy_gauntlet.png", linear = false)
    val iconStopwatchTrial: Texture = load("sprites/icon_stopwatch_trial.png", linear = false)

    fun sphereTexture(type: SphereType): Texture = when (type) {
        SphereType.COBALT_CORE -> sphereCobalt
        SphereType.QUARTZ_GLIDER -> sphereQuartz
        SphereType.MAGNETITE_HEAVY -> sphereMagnetite
        SphereType.AERO_BRASS -> sphereAero
    }

    private fun load(path: String, linear: Boolean): Texture {
        val tex = Texture(Gdx.files.internal(path))
        val filter = if (linear) Texture.TextureFilter.Linear else Texture.TextureFilter.Nearest
        tex.setFilter(filter, filter)
        allTextures.add(tex)
        return tex
    }

    fun dispose() {
        for (t in allTextures) {
            t.dispose()
        }
        allTextures.clear()
    }
}
