package com.happypuppy.prismcascade.ui

/**
 * Pure-Kotlin registry of icon-based UI controls for Prism Cascade (zero libGDX/Android imports).
 * Tracks unique ID, screen group, presentation tier, accessible contentDescription, and minimum bounds.
 */
enum class PrismControlTier {
    ICON_ONLY,
    ICON_AND_LABEL,
}

data class PrismUiControlSpec(
    val id: String,
    val group: String,
    val tier: PrismControlTier,
    val contentDescription: String,
    val minW: Float,
    val minH: Float,
)

object PrismUiControls {
    const val MIN_TOUCH_SIZE = 48f
    const val MIN_GAP = 8f
    const val BACK_BUTTON_W = 56f
    const val BACK_BUTTON_H = 48f
    const val STEPPER_W = 52f
    const val STEPPER_H = 50f

    // HUD
    val PAUSE = PrismUiControlSpec("hud_pause", "hud", PrismControlTier.ICON_ONLY, "Pause game", 56f, 52f)

    // Back navigation icon button (shared across Course Select, Hangar, Settings, About)
    val COURSE_SELECT_BACK = PrismUiControlSpec("course_select_back", "course_select", PrismControlTier.ICON_ONLY, "Back to title", BACK_BUTTON_W, BACK_BUTTON_H)
    val HANGAR_BACK = PrismUiControlSpec("hangar_back", "hangar", PrismControlTier.ICON_ONLY, "Back to title", BACK_BUTTON_W, BACK_BUTTON_H)
    val SETTINGS_BACK = PrismUiControlSpec("settings_back", "settings", PrismControlTier.ICON_ONLY, "Back", BACK_BUTTON_W, BACK_BUTTON_H)
    val ABOUT_BACK = PrismUiControlSpec("about_back", "about", PrismControlTier.ICON_ONLY, "Back to title", BACK_BUTTON_W, BACK_BUTTON_H)

    // Title buttons
    val TITLE_SETTINGS = PrismUiControlSpec("title_settings", "title", PrismControlTier.ICON_AND_LABEL, "Settings", 206f, 50f)
    val TITLE_ABOUT = PrismUiControlSpec("title_about", "title", PrismControlTier.ICON_AND_LABEL, "About Prism Cascade", 424f, 48f)

    // Pause modal buttons
    val PAUSE_RESTART = PrismUiControlSpec("pause_restart", "pause", PrismControlTier.ICON_AND_LABEL, "Restart course", 392f, 52f)
    val PAUSE_RECALIBRATE = PrismUiControlSpec("pause_recalibrate", "pause", PrismControlTier.ICON_AND_LABEL, "Recalibrate tilt", 392f, 48f)
    val PAUSE_SETTINGS = PrismUiControlSpec("pause_settings", "pause", PrismControlTier.ICON_AND_LABEL, "Settings", 392f, 48f)
    val PAUSE_MAIN_MENU = PrismUiControlSpec("pause_main_menu", "pause", PrismControlTier.ICON_AND_LABEL, "Main menu", 392f, 48f)

    // End modal buttons
    val COURSE_COMPLETE_MAIN_MENU = PrismUiControlSpec("course_complete_main_menu", "course_complete", PrismControlTier.ICON_AND_LABEL, "Main menu", 392f, 50f)
    val GAUNTLET_OVER_MAIN_MENU = PrismUiControlSpec("gauntlet_over_main_menu", "gauntlet_over", PrismControlTier.ICON_AND_LABEL, "Main menu", 392f, 50f)

    // Settings rows & steppers
    val SETTINGS_SOUND = PrismUiControlSpec("settings_sound", "settings", PrismControlTier.ICON_AND_LABEL, "Toggle sound effects", 468f, 50f)
    val SETTINGS_MUSIC = PrismUiControlSpec("settings_music", "settings", PrismControlTier.ICON_AND_LABEL, "Toggle music", 468f, 50f)
    val SETTINGS_HAPTICS = PrismUiControlSpec("settings_haptics", "settings", PrismControlTier.ICON_AND_LABEL, "Toggle haptics", 468f, 50f)
    val SETTINGS_SENS_MINUS = PrismUiControlSpec("settings_sens_minus", "settings", PrismControlTier.ICON_ONLY, "Decrease trackball sensitivity", STEPPER_W, STEPPER_H)
    val SETTINGS_SENS_PLUS = PrismUiControlSpec("settings_sens_plus", "settings", PrismControlTier.ICON_ONLY, "Increase trackball sensitivity", STEPPER_W, STEPPER_H)
    val SETTINGS_RECALIBRATE = PrismUiControlSpec("settings_recalibrate", "settings", PrismControlTier.ICON_AND_LABEL, "Recalibrate tilt baseline", 468f, 50f)
    val SETTINGS_REDUCED_MOTION = PrismUiControlSpec("settings_reduced_motion", "settings", PrismControlTier.ICON_AND_LABEL, "Toggle reduced motion", 468f, 50f)

    val all: List<PrismUiControlSpec> = listOf(
        PAUSE,
        COURSE_SELECT_BACK,
        HANGAR_BACK,
        SETTINGS_BACK,
        ABOUT_BACK,
        TITLE_SETTINGS,
        TITLE_ABOUT,
        PAUSE_RESTART,
        PAUSE_RECALIBRATE,
        PAUSE_SETTINGS,
        PAUSE_MAIN_MENU,
        COURSE_COMPLETE_MAIN_MENU,
        GAUNTLET_OVER_MAIN_MENU,
        SETTINGS_SOUND,
        SETTINGS_MUSIC,
        SETTINGS_HAPTICS,
        SETTINGS_SENS_MINUS,
        SETTINGS_SENS_PLUS,
        SETTINGS_RECALIBRATE,
        SETTINGS_REDUCED_MOTION,
    )
}
