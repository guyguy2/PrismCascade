package com.happypuppy.prismcascade

import com.happypuppy.prismcascade.sim.TiltSample

enum class HapticKind {
    UI_TAP,
    PULSE_GRIP,
    PULSE_HOP,
    WALL_CLACK,
    RAM_CLANG,
    PICKUP,
    CHECKPOINT,
    GOAL_CLEAR,
    SHATTER,
}

interface HapticDriver {
    fun trigger(kind: HapticKind)
}

object NoOpHapticDriver : HapticDriver {
    override fun trigger(kind: HapticKind) = Unit
}

interface PreferencesStore {
    fun getString(key: String, defaultValue: String): String
    fun putString(key: String, value: String)
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun flush()
}

data class PlatformBridge(
    val hapticDriver: HapticDriver = NoOpHapticDriver,
    val safeInsetsPxProvider: () -> Pair<Float, Float> = { 0f to 0f },
    val systemReducedMotionProvider: () -> Boolean = { false },
    val tiltVectorProvider: () -> TiltSample = { TiltSample() },
    val appVersionName: String = "1.0.0",
    val appVersionCode: Int = 1,
    val rateAppSubtitle: String = "Rate Prism Cascade on Google Play",
    val onRateApp: () -> Unit = {},
    val onOpenPrivacyPolicy: () -> Unit = {},
    val onFirstFrameRendered: () -> Unit = {},
)
