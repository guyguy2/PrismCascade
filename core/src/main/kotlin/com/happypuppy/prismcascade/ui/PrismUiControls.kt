package com.happypuppy.prismcascade.ui

import com.happypuppy.prismcascade.sim.ControlMode
import com.happypuppy.prismcascade.sim.GameMode

/**
 * Pure-Kotlin registry and geometry helpers for UI controls in Prism Cascade
 * (zero libGDX/Android imports).
 * Tracks unique ID, screen group, presentation tier, accessible contentDescription,
 * and >= 64u physical touch floors (>= 48dp on 411dp Pixel_10 under ExtendViewport(540, 960)).
 */
enum class PrismControlTier {
    ICON_ONLY,
    ICON_AND_LABEL,
    TEXT_CTA,
}

data class UiRect(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
) {
    fun intersects(other: UiRect): Boolean {
        if (w <= 0f || h <= 0f || other.w <= 0f || other.h <= 0f) return false
        return x < other.x + other.w &&
            x + w > other.x &&
            y < other.y + other.h &&
            y + h > other.y
    }
}

data class PlayingHudLayout(
    val barY: Float,
    val barH: Float,
    val hudBottomY: Float,
    val pauseBtn: UiRect,
    val resetCpBtn: UiRect,
    val recalibrateBtn: UiRect,
    val pulseBtn: UiRect,
)

data class SettingsLayout(
    val card: UiRect,
    val backBtn: UiRect,
    val soundBtn: UiRect,
    val musicBtn: UiRect,
    val hapticsBtn: UiRect,
    val ctrlBtn: UiRect,
    val sensMinusBtn: UiRect,
    val sensPlusBtn: UiRect,
    val leftHandBtn: UiRect,
    val recalibrateBtn: UiRect,
    val pulseTipY: Float,
    val pulseTipH: Float,
    val reducedMotionBtn: UiRect,
    val highContrastBtn: UiRect,
    val resetBtn: UiRect,
    val resetCancelBtn: UiRect,
)

data class PrismUiControlSpec(
    val id: String,
    val group: String,
    val tier: PrismControlTier,
    val contentDescription: String,
    val minW: Float,
    val minH: Float,
)

object PrismUiControls {
    // 64u maps to 48.7dp on Pixel_10 (411dp / 540u) and 46.2pt on iPhone 15 (390pt / 540u)
    const val MIN_TOUCH_SIZE = 64f
    const val MIN_GAP = 6f
    const val HUD_BAR_H = 76f
    const val BACK_BUTTON_W = 64f
    const val BACK_BUTTON_H = 64f
    const val STEPPER_W = 64f
    const val STEPPER_H = 64f
    const val STEPPER_GROUP_W = 196f // 64 (minus) + 68 (readout) + 64 (plus)
    const val CP_RESET_W = 148f
    const val CP_RESET_H = 64f
    const val RECALIBRATE_W = 176f
    const val RECALIBRATE_H = 64f
    const val PULSE_SIZE = 86f

    fun computePlayingHudLayout(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        mode: GameMode,
        controlMode: ControlMode,
        leftHandedHud: Boolean,
    ): PlayingHudLayout {
        val topY = bottomY + worldH - safeTop
        val barH = HUD_BAR_H
        val barY = topY - barH
        val hudBottomY = barY

        val pauseBtn = UiRect(leftX + worldW - 74f, barY + (barH - MIN_TOUCH_SIZE) * 0.5f, MIN_TOUCH_SIZE, MIN_TOUCH_SIZE)

        val resetCpBtn = if (mode == GameMode.PRACTICE) {
            val resetX = if (leftHandedHud && controlMode == ControlMode.TILT) {
                leftX + worldW - 12f - CP_RESET_W
            } else {
                leftX + 12f
            }
            UiRect(resetX, hudBottomY - CP_RESET_H - 10f, CP_RESET_W, CP_RESET_H)
        } else {
            UiRect(0f, 0f, 0f, 0f)
        }

        val recalibrateBtn = if (controlMode == ControlMode.TILT) {
            val recX = if (leftHandedHud) leftX + 16f else leftX + worldW - 16f - RECALIBRATE_W
            UiRect(recX, hudBottomY - RECALIBRATE_H - 10f, RECALIBRATE_W, RECALIBRATE_H)
        } else {
            UiRect(0f, 0f, 0f, 0f)
        }

        val margin = 22f
        val pulseY = bottomY + maxOf(safeBottom + 16f, 34f)
        val pulseX = if (leftHandedHud) leftX + margin else leftX + worldW - margin - PULSE_SIZE
        val pulseBtn = UiRect(pulseX, pulseY, PULSE_SIZE, PULSE_SIZE)

        return PlayingHudLayout(
            barY = barY,
            barH = barH,
            hudBottomY = hudBottomY,
            pauseBtn = pauseBtn,
            resetCpBtn = resetCpBtn,
            recalibrateBtn = recalibrateBtn,
            pulseBtn = pulseBtn,
        )
    }

    fun computeSettingsLayout(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
        confirmingReset: Boolean,
    ): SettingsLayout {
        val centerX = leftX + worldW * 0.5f
        val cardW = minOf(504f, worldW - 20f)
        val topY = bottomY + worldH - safeTop - 16f
        val cardBottom = bottomY + safeBottom + 16f
        val cardH = topY - cardBottom
        val card = UiRect(centerX - cardW * 0.5f, cardBottom, cardW, cardH)

        val backBtn = UiRect(card.x + 16f, card.y + card.h - 74f, BACK_BUTTON_W, BACK_BUTTON_H)
        val innerX = card.x + 18f
        val innerW = cardW - 36f
        val rowH = MIN_TOUCH_SIZE
        val spacious = cardH >= 960f
        val gap = if (spacious) 10f else 6f
        val secGap = if (spacious) 16f else 8f
        val pulseTipH = if (spacious) 34f else 28f

        var y = backBtn.y - (if (spacious) 16f else 10f) - rowH
        val soundBtn = UiRect(innerX, y, innerW, rowH); y -= (rowH + gap)
        val musicBtn = UiRect(innerX, y, innerW, rowH); y -= (rowH + gap)
        val hapticsBtn = UiRect(innerX, y, innerW, rowH); y -= (rowH + secGap)

        val ctrlBtn = UiRect(innerX, y, innerW, rowH); y -= (rowH + gap)
        val sensMinusBtn = UiRect(innerX + innerW - STEPPER_GROUP_W, y, STEPPER_W, STEPPER_H)
        val sensPlusBtn = UiRect(innerX + innerW - STEPPER_W, y, STEPPER_W, STEPPER_H); y -= (rowH + gap)
        val leftHandBtn = UiRect(innerX, y, innerW, rowH); y -= (rowH + gap)
        val recalibrateBtn = UiRect(innerX, y, innerW, rowH)

        val pulseTipY = y - gap - pulseTipH * 0.5f
        y = y - gap - pulseTipH - gap - rowH

        val reducedMotionBtn = UiRect(innerX, y, innerW, rowH); y -= (rowH + gap)
        val highContrastBtn = UiRect(innerX, y, innerW, rowH); y -= (rowH + secGap)

        val resetBtn: UiRect
        val resetCancelBtn: UiRect
        if (confirmingReset) {
            val half = (innerW - 12f) * 0.5f
            resetCancelBtn = UiRect(innerX, y, half, rowH)
            resetBtn = UiRect(innerX + half + 12f, y, half, rowH)
        } else {
            resetBtn = UiRect(innerX, y, innerW, rowH)
            resetCancelBtn = UiRect(0f, 0f, 0f, 0f)
        }

        return SettingsLayout(
            card = card,
            backBtn = backBtn,
            soundBtn = soundBtn,
            musicBtn = musicBtn,
            hapticsBtn = hapticsBtn,
            ctrlBtn = ctrlBtn,
            sensMinusBtn = sensMinusBtn,
            sensPlusBtn = sensPlusBtn,
            leftHandBtn = leftHandBtn,
            recalibrateBtn = recalibrateBtn,
            pulseTipY = pulseTipY,
            pulseTipH = pulseTipH,
            reducedMotionBtn = reducedMotionBtn,
            highContrastBtn = highContrastBtn,
            resetBtn = resetBtn,
            resetCancelBtn = resetCancelBtn,
        )
    }

    // HUD
    val PAUSE = PrismUiControlSpec("hud_pause", "hud", PrismControlTier.ICON_ONLY, "Pause game", MIN_TOUCH_SIZE, MIN_TOUCH_SIZE)
    val CP_RESET = PrismUiControlSpec("hud_cp_reset", "hud", PrismControlTier.TEXT_CTA, "Reset to active checkpoint", CP_RESET_W, CP_RESET_H)
    val RECALIBRATE = PrismUiControlSpec("hud_recalibrate", "hud", PrismControlTier.TEXT_CTA, "Recalibrate tilt sensor", RECALIBRATE_W, RECALIBRATE_H)
    val PULSE = PrismUiControlSpec("hud_pulse", "hud", PrismControlTier.ICON_AND_LABEL, "Pulse hop or grip", PULSE_SIZE, PULSE_SIZE)

    // Back navigation icon button (shared across Course Select, Hangar, Settings, About)
    val COURSE_SELECT_BACK = PrismUiControlSpec("course_select_back", "course_select", PrismControlTier.ICON_ONLY, "Back to title", BACK_BUTTON_W, BACK_BUTTON_H)
    val HANGAR_BACK = PrismUiControlSpec("hangar_back", "hangar", PrismControlTier.ICON_ONLY, "Back to title", BACK_BUTTON_W, BACK_BUTTON_H)
    val SETTINGS_BACK = PrismUiControlSpec("settings_back", "settings", PrismControlTier.ICON_ONLY, "Back", BACK_BUTTON_W, BACK_BUTTON_H)
    val ABOUT_BACK = PrismUiControlSpec("about_back", "about", PrismControlTier.ICON_ONLY, "Back to title", BACK_BUTTON_W, BACK_BUTTON_H)

    // Title buttons
    val TITLE_GAUNTLET = PrismUiControlSpec("title_gauntlet", "title", PrismControlTier.TEXT_CTA, "Start Arcade Gauntlet", 424f, MIN_TOUCH_SIZE)
    val TITLE_TRIAL = PrismUiControlSpec("title_trial", "title", PrismControlTier.TEXT_CTA, "Course Time-Trial", 206f, MIN_TOUCH_SIZE)
    val TITLE_PRACTICE = PrismUiControlSpec("title_practice", "title", PrismControlTier.TEXT_CTA, "Practice Mode", 206f, MIN_TOUCH_SIZE)
    val TITLE_HANGAR = PrismUiControlSpec("title_hangar", "title", PrismControlTier.TEXT_CTA, "Sphere Hangar", 206f, MIN_TOUCH_SIZE)
    val TITLE_SETTINGS = PrismUiControlSpec("title_settings", "title", PrismControlTier.ICON_AND_LABEL, "Settings", 206f, MIN_TOUCH_SIZE)
    val TITLE_ABOUT = PrismUiControlSpec("title_about", "title", PrismControlTier.ICON_AND_LABEL, "About Prism Cascade", 424f, MIN_TOUCH_SIZE)

    // Pause modal buttons
    val PAUSE_RESUME = PrismUiControlSpec("pause_resume", "pause", PrismControlTier.TEXT_CTA, "Resume game", 392f, MIN_TOUCH_SIZE)
    val PAUSE_RESTART = PrismUiControlSpec("pause_restart", "pause", PrismControlTier.ICON_AND_LABEL, "Restart course", 392f, MIN_TOUCH_SIZE)
    val PAUSE_RECALIBRATE = PrismUiControlSpec("pause_recalibrate", "pause", PrismControlTier.ICON_AND_LABEL, "Recalibrate tilt", 392f, MIN_TOUCH_SIZE)
    val PAUSE_SETTINGS = PrismUiControlSpec("pause_settings", "pause", PrismControlTier.ICON_AND_LABEL, "Settings", 392f, MIN_TOUCH_SIZE)
    val PAUSE_MAIN_MENU = PrismUiControlSpec("pause_main_menu", "pause", PrismControlTier.ICON_AND_LABEL, "Main menu", 392f, MIN_TOUCH_SIZE)

    // End modal buttons
    val COURSE_COMPLETE_PRIMARY = PrismUiControlSpec("course_complete_primary", "course_complete", PrismControlTier.TEXT_CTA, "Next course or play again", 392f, MIN_TOUCH_SIZE)
    val COURSE_COMPLETE_MAIN_MENU = PrismUiControlSpec("course_complete_main_menu", "course_complete", PrismControlTier.ICON_AND_LABEL, "Main menu", 392f, MIN_TOUCH_SIZE)
    val GAUNTLET_OVER_PRIMARY = PrismUiControlSpec("gauntlet_over_primary", "gauntlet_over", PrismControlTier.TEXT_CTA, "Play again", 392f, MIN_TOUCH_SIZE)
    val GAUNTLET_OVER_MAIN_MENU = PrismUiControlSpec("gauntlet_over_main_menu", "gauntlet_over", PrismControlTier.ICON_AND_LABEL, "Main menu", 392f, MIN_TOUCH_SIZE)

    // Settings rows & steppers
    val SETTINGS_SOUND = PrismUiControlSpec("settings_sound", "settings", PrismControlTier.ICON_AND_LABEL, "Toggle sound effects", 468f, MIN_TOUCH_SIZE)
    val SETTINGS_MUSIC = PrismUiControlSpec("settings_music", "settings", PrismControlTier.ICON_AND_LABEL, "Toggle music", 468f, MIN_TOUCH_SIZE)
    val SETTINGS_HAPTICS = PrismUiControlSpec("settings_haptics", "settings", PrismControlTier.ICON_AND_LABEL, "Toggle haptics", 468f, MIN_TOUCH_SIZE)
    val SETTINGS_CTRL = PrismUiControlSpec("settings_ctrl", "settings", PrismControlTier.TEXT_CTA, "Cycle steering mode", 468f, MIN_TOUCH_SIZE)
    val SETTINGS_SENS_MINUS = PrismUiControlSpec("settings_sens_minus", "settings", PrismControlTier.ICON_ONLY, "Decrease trackball sensitivity", STEPPER_W, STEPPER_H)
    val SETTINGS_SENS_PLUS = PrismUiControlSpec("settings_sens_plus", "settings", PrismControlTier.ICON_ONLY, "Increase trackball sensitivity", STEPPER_W, STEPPER_H)
    val SETTINGS_LEFT_HAND = PrismUiControlSpec("settings_left_hand", "settings", PrismControlTier.TEXT_CTA, "Toggle left-handed HUD", 468f, MIN_TOUCH_SIZE)
    val SETTINGS_RECALIBRATE = PrismUiControlSpec("settings_recalibrate", "settings", PrismControlTier.ICON_AND_LABEL, "Recalibrate tilt baseline", 468f, MIN_TOUCH_SIZE)
    val SETTINGS_REDUCED_MOTION = PrismUiControlSpec("settings_reduced_motion", "settings", PrismControlTier.ICON_AND_LABEL, "Toggle reduced motion", 468f, MIN_TOUCH_SIZE)
    val SETTINGS_HIGH_CONTRAST = PrismUiControlSpec("settings_high_contrast", "settings", PrismControlTier.TEXT_CTA, "Toggle high-contrast edges", 468f, MIN_TOUCH_SIZE)
    val SETTINGS_RESET = PrismUiControlSpec("settings_reset", "settings", PrismControlTier.TEXT_CTA, "Reset all records", 228f, MIN_TOUCH_SIZE)

    // About buttons
    val ABOUT_PRIVACY = PrismUiControlSpec("about_privacy", "about", PrismControlTier.TEXT_CTA, "Open privacy policy", 416f, MIN_TOUCH_SIZE)
    val ABOUT_RATE = PrismUiControlSpec("about_rate", "about", PrismControlTier.TEXT_CTA, "Rate app", 416f, MIN_TOUCH_SIZE)

    val all: List<PrismUiControlSpec> = listOf(
        PAUSE,
        CP_RESET,
        RECALIBRATE,
        PULSE,
        COURSE_SELECT_BACK,
        HANGAR_BACK,
        SETTINGS_BACK,
        ABOUT_BACK,
        TITLE_GAUNTLET,
        TITLE_TRIAL,
        TITLE_PRACTICE,
        TITLE_HANGAR,
        TITLE_SETTINGS,
        TITLE_ABOUT,
        PAUSE_RESUME,
        PAUSE_RESTART,
        PAUSE_RECALIBRATE,
        PAUSE_SETTINGS,
        PAUSE_MAIN_MENU,
        COURSE_COMPLETE_PRIMARY,
        COURSE_COMPLETE_MAIN_MENU,
        GAUNTLET_OVER_PRIMARY,
        GAUNTLET_OVER_MAIN_MENU,
        SETTINGS_SOUND,
        SETTINGS_MUSIC,
        SETTINGS_HAPTICS,
        SETTINGS_CTRL,
        SETTINGS_SENS_MINUS,
        SETTINGS_SENS_PLUS,
        SETTINGS_LEFT_HAND,
        SETTINGS_RECALIBRATE,
        SETTINGS_REDUCED_MOTION,
        SETTINGS_HIGH_CONTRAST,
        SETTINGS_RESET,
        ABOUT_PRIVACY,
        ABOUT_RATE,
    )
}
