package com.happypuppy.prismcascade.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.happypuppy.prismcascade.HapticDriver
import com.happypuppy.prismcascade.HapticKind
import com.happypuppy.prismcascade.sim.GameSettings
import com.happypuppy.prismcascade.sim.ShatterReason
import com.happypuppy.prismcascade.sim.SimEvent

class PrismAudioController(
    private val haptics: HapticDriver,
) {
    private val sfxMap = mutableMapOf<String, Sound>()
    private val lastPlayedMs = mutableMapOf<String, Long>()
    private val musicMap = mutableMapOf<String, Music>()

    private var rollLoop: Sound? = null
    private var rollLoopId: Long = -1L
    private var gustLoop: Sound? = null
    private var gustLoopId: Long = -1L

    private var activeMusicKey: String? = null
    private var soundEnabled = true
    private var musicEnabled = true
    private var hapticsEnabled = true

    init {
        val sfxNames = listOf(
            "wall_clack",
            "ram_clang",
            "bounce_catapult",
            "boost_whoosh",
            "crumble_crack",
            "slime_dissolve",
            "pulse_hop",
            "brake_hum",
            "marble_shatter",
            "abyss_fall_whistle",
            "shield_absorb",
            "shard_pickup",
            "goal_fanfare",
            "clock_tick_urgent",
            "course_clear_chime",
            "ui_tap",
        )
        for (name in sfxNames) {
            val file = Gdx.files.internal("sfx/$name.wav")
            if (file.exists()) {
                sfxMap[name] = Gdx.audio.newSound(file)
            }
        }
        val rollFile = Gdx.files.internal("sfx/marble_roll_loop.wav")
        if (rollFile.exists()) rollLoop = Gdx.audio.newSound(rollFile)

        val gustFile = Gdx.files.internal("sfx/gust_wind_loop.wav")
        if (gustFile.exists()) gustLoop = Gdx.audio.newSound(gustFile)

        for (track in listOf("title_cascade", "course_velocity", "course_citadel", "gauntlet_clear")) {
            val f = Gdx.files.internal("music/$track.wav")
            if (f.exists()) {
                musicMap[track] = Gdx.audio.newMusic(f).apply {
                    isLooping = track != "gauntlet_clear"
                    volume = 0.55f
                }
            }
        }
    }

    fun applySettings(settings: GameSettings) {
        soundEnabled = settings.soundEnabled
        musicEnabled = settings.musicEnabled
        hapticsEnabled = settings.hapticsEnabled
        if (!soundEnabled) {
            stopLoops()
        }
        if (!musicEnabled) {
            stopMusic()
        } else {
            activeMusicKey?.let { key ->
                val m = musicMap[key]
                if (m != null && !m.isPlaying) m.play()
            }
        }
    }

    fun playMusic(key: String) {
        if (activeMusicKey == key) {
            if (musicEnabled) {
                val m = musicMap[key]
                if (m != null && !m.isPlaying) m.play()
            }
            return
        }
        stopMusic()
        activeMusicKey = key
        if (musicEnabled) {
            musicMap[key]?.apply {
                position = 0f
                play()
            }
        }
    }

    fun stopMusic() {
        for (m in musicMap.values) {
            if (m.isPlaying) m.stop()
        }
    }

    fun updateLoops(isPlaying: Boolean, grounded: Boolean, speed: Float, inGust: Boolean) {
        if (!soundEnabled || !isPlaying) {
            stopLoops()
            return
        }
        val roll = rollLoop
        if (roll != null) {
            if (grounded && speed > 0.45f) {
                val vol = ((speed - 0.45f) / 14f).coerceIn(0.06f, 0.48f)
                val pitch = (0.75f + (speed / 18f) * 0.70f).coerceIn(0.75f, 1.45f)
                if (rollLoopId == -1L) {
                    rollLoopId = roll.loop(vol, pitch, 0f)
                } else {
                    roll.setVolume(rollLoopId, vol)
                    roll.setPitch(rollLoopId, pitch)
                }
            } else if (rollLoopId != -1L) {
                roll.stop(rollLoopId)
                rollLoopId = -1L
            }
        }

        val gust = gustLoop
        if (gust != null) {
            if (inGust) {
                if (gustLoopId == -1L) {
                    gustLoopId = gust.loop(0.32f, 1.0f, 0f)
                }
            } else if (gustLoopId != -1L) {
                gust.stop(gustLoopId)
                gustLoopId = -1L
            }
        }
    }

    fun stopLoops() {
        if (rollLoopId != -1L) {
            rollLoop?.stop(rollLoopId)
            rollLoopId = -1L
        }
        if (gustLoopId != -1L) {
            gustLoop?.stop(gustLoopId)
            gustLoopId = -1L
        }
    }

    fun playUiTap() {
        playSfx("ui_tap", 0.7f, 1f)
        triggerHaptic(HapticKind.UI_TAP)
    }

    fun processEvents(events: List<SimEvent>) {
        for (i in events.indices) {
            when (val ev = events[i]) {
                is SimEvent.WallClack -> {
                    playSfx("wall_clack", (ev.speed / 12f).coerceIn(0.35f, 0.9f), 1f)
                    triggerHaptic(HapticKind.WALL_CLACK)
                }
                is SimEvent.RamClang -> {
                    playSfx("ram_clang", 0.95f, 1f)
                    triggerHaptic(HapticKind.RAM_CLANG)
                }
                is SimEvent.BounceCatapult -> playSfx("bounce_catapult", 0.95f, 1f)
                is SimEvent.BoostWhoosh -> playSfx("boost_whoosh", 0.85f, 1f)
                is SimEvent.CrumbleCrack -> playSfx("crumble_crack", 0.85f, 1f)
                is SimEvent.SlimeDissolve -> playSfx("slime_dissolve", 0.95f, 1f)
                is SimEvent.PulseHop -> {
                    playSfx("pulse_hop", 0.9f, 1f)
                    triggerHaptic(HapticKind.PULSE_HOP)
                }
                is SimEvent.BrakeHum -> {
                    playSfx("brake_hum", 0.85f, 1f)
                    triggerHaptic(HapticKind.PULSE_GRIP)
                }
                is SimEvent.MarbleShatter -> {
                    if (ev.reason == ShatterReason.ABYSS_FALL) {
                        playSfx("abyss_fall_whistle", 0.95f, 1f)
                    } else if (ev.reason == ShatterReason.DROP_IMPACT) {
                        playSfx("marble_shatter", 0.95f, 1f)
                    }
                    triggerHaptic(HapticKind.SHATTER)
                }
                is SimEvent.ShieldAbsorb -> {
                    playSfx("shield_absorb", 0.95f, 1f)
                    triggerHaptic(HapticKind.PICKUP)
                }
                is SimEvent.PickupCollected -> {
                    playSfx("shard_pickup", 0.95f, 1f)
                    triggerHaptic(HapticKind.PICKUP)
                }
                is SimEvent.CheckpointReached -> {
                    playSfx("course_clear_chime", 0.65f, 1.15f)
                    triggerHaptic(HapticKind.CHECKPOINT)
                }
                is SimEvent.CourseClear -> {
                    playSfx("goal_fanfare", 0.95f, 1f)
                    triggerHaptic(HapticKind.GOAL_CLEAR)
                }
                is SimEvent.GauntletOver -> {
                    playSfx("course_clear_chime", 0.9f, 0.95f)
                }
                is SimEvent.ClockUrgentTick -> playSfx("clock_tick_urgent", 0.85f, 1f)
                else -> Unit
            }
        }
    }

    private fun playSfx(name: String, volume: Float, pitch: Float) {
        if (!soundEnabled) return
        val now = System.currentTimeMillis()
        val last = lastPlayedMs[name] ?: 0L
        if (now - last < 45L) return
        lastPlayedMs[name] = now
        sfxMap[name]?.play(volume, pitch, 0f)
    }

    private fun triggerHaptic(kind: HapticKind) {
        if (hapticsEnabled) haptics.trigger(kind)
    }

    fun dispose() {
        stopLoops()
        stopMusic()
        for (s in sfxMap.values) s.dispose()
        sfxMap.clear()
        rollLoop?.dispose()
        gustLoop?.dispose()
        for (m in musicMap.values) m.dispose()
        musicMap.clear()
    }
}
