package com.happypuppy.prismcascade.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.prismcascade.PlatformBridge
import com.happypuppy.prismcascade.render.PrismSprites
import com.happypuppy.prismcascade.sim.ControlMode
import com.happypuppy.prismcascade.sim.CourseCatalog
import com.happypuppy.prismcascade.sim.GameMode
import com.happypuppy.prismcascade.sim.GamePhase
import com.happypuppy.prismcascade.sim.PrismEngine
import com.happypuppy.prismcascade.sim.SphereType
import com.happypuppy.prismcascade.sim.profile
import kotlin.math.abs
import kotlin.math.roundToInt

sealed class UiAction {
    data object StartGauntlet : UiAction()
    data class OpenCourseSelect(val mode: GameMode) : UiAction()
    data class StartCourse(val courseIndex: Int, val mode: GameMode) : UiAction()
    data object OpenHangar : UiAction()
    data class SelectSphere(val sphere: SphereType) : UiAction()
    data object OpenSettings : UiAction()
    data object OpenAbout : UiAction()
    data object BackToTitle : UiAction()
    data object PauseGame : UiAction()
    data object ReturnToPause : UiAction()
    data object ResumeGame : UiAction()
    data object RestartCourse : UiAction()
    data object ResetCheckpoint : UiAction()
    data object NextCourse : UiAction()
    data object RecalibrateTilt : UiAction()
    data object ToggleSound : UiAction()
    data object ToggleMusic : UiAction()
    data object ToggleHaptics : UiAction()
    data object CycleControlMode : UiAction()
    data class AdjustSensitivity(val delta: Float) : UiAction()
    data object ToggleLeftHanded : UiAction()
    data object ToggleReducedMotion : UiAction()
    data object ToggleHighContrast : UiAction()
    data object RequestResetRecords : UiAction()
    data object ConfirmResetRecords : UiAction()
    data object CancelResetRecords : UiAction()
    data object OpenPrivacyPolicy : UiAction()
    data object RateApp : UiAction()
}

class PrismHudAndModals(
    private val sprites: PrismSprites,
    private val bridge: PlatformBridge,
    private val fontScaleFactor: Float,
) {
    var pendingCourseMode: GameMode = GameMode.TIME_TRIAL
    var confirmingReset: Boolean = false
    var settingsReturnToPause: Boolean = false

    private val cardRect = HitRect()
    private val btnPause = HitRect()
    private val btnResetCp = HitRect()

    // Title buttons
    private val btnGauntlet = HitRect()
    private val btnTrial = HitRect()
    private val btnPractice = HitRect()
    private val btnHangar = HitRect()
    private val btnSettings = HitRect()
    private val btnAbout = HitRect()

    // Back / modal CTAs
    private val btnBack = HitRect()
    private val btnModalPrimary = HitRect()
    private val btnModalSecondary = HitRect()
    private val btnModalTertiary = HitRect()
    private val btnModalQuaternary = HitRect()
    private val btnModalFifth = HitRect()

    // Hangar & course cards
    private val sphereRects = Array(4) { HitRect() }
    private val courseRects = Array(CourseCatalog.COURSE_COUNT) { HitRect() }

    // Settings controls
    private val btnSetSound = HitRect()
    private val btnSetMusic = HitRect()
    private val btnSetHaptics = HitRect()
    private val btnSetCtrl = HitRect()
    private val btnSetSensMinus = HitRect()
    private val btnSetSensPlus = HitRect()
    private val btnSetLeftHand = HitRect()
    private val btnSetRecalibrate = HitRect()
    private val btnSetReducedMotion = HitRect()
    private val btnSetHighContrast = HitRect()
    private val btnSetReset = HitRect()
    private val btnSetResetCancel = HitRect()

    // About buttons
    private val btnAboutPrivacy = HitRect()
    private val btnAboutRate = HitRect()

    private val scratchColor = Color()

    fun formatTimeSec(sec: Float): String {
        val tenths = (sec.coerceAtLeast(0f) * 10f).roundToInt()
        val whole = tenths / 10
        val frac = tenths % 10
        return "${whole.toString().padStart(3, '0')}.$frac s"
    }

    fun formatSplit(delta: Float): String {
        val hundredths = (abs(delta) * 100f).roundToInt()
        val sign = if (delta <= 0f) "-" else "+"
        return "$sign${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')} s"
    }

    fun render(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: PrismEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
    ): Float {
        val topY = bottomY + worldH - safeTop
        val hudBottomY = topY - PrismUiControls.HUD_BAR_H
        val centerX = leftX + worldW * 0.5f

        when (engine.phase) {
            GamePhase.PLAYING -> {
                renderPlayingHud(shapes, batch, font, layout, engine, leftX, topY, hudBottomY, worldW)
            }
            GamePhase.READY -> {
                renderTitleScreen(shapes, batch, font, layout, engine, leftX, bottomY, worldW, worldH, safeTop, safeBottom)
            }
            GamePhase.COURSE_SELECT -> {
                renderCourseSelect(shapes, batch, font, layout, engine, leftX, bottomY, worldW, worldH, safeTop, safeBottom)
            }
            GamePhase.SPHERE_HANGAR -> {
                renderSphereHangar(shapes, batch, font, layout, engine, leftX, bottomY, worldW, worldH, safeTop, safeBottom)
            }
            GamePhase.PAUSED -> {
                renderPlayingHud(shapes, batch, font, layout, engine, leftX, topY, hudBottomY, worldW)
                renderPauseModal(shapes, batch, font, layout, engine, leftX, bottomY, worldW, worldH, centerX)
            }
            GamePhase.COURSE_COMPLETE -> {
                renderPlayingHud(shapes, batch, font, layout, engine, leftX, topY, hudBottomY, worldW)
                renderCourseCompleteModal(shapes, batch, font, layout, engine, leftX, bottomY, worldW, worldH, centerX)
            }
            GamePhase.GAUNTLET_OVER -> {
                renderPlayingHud(shapes, batch, font, layout, engine, leftX, topY, hudBottomY, worldW)
                renderGauntletOverModal(shapes, batch, font, layout, engine, leftX, bottomY, worldW, worldH, centerX)
            }
            GamePhase.SETTINGS -> {
                renderSettingsScreen(shapes, batch, font, layout, engine, leftX, bottomY, worldW, worldH, safeTop, safeBottom)
            }
            GamePhase.ABOUT -> {
                renderAboutScreen(shapes, batch, font, layout, leftX, bottomY, worldW, worldH, safeTop, safeBottom)
            }
            else -> Unit
        }
        return hudBottomY
    }

    private fun renderPlayingHud(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: PrismEngine,
        leftX: Float,
        topY: Float,
        hudBottomY: Float,
        worldW: Float,
    ) {
        val barH = PrismUiControls.HUD_BAR_H
        val barY = topY - barH
        btnPause.set(
            leftX + worldW - 74f,
            barY + (barH - PrismUiControls.MIN_TOUCH_SIZE) * 0.5f,
            PrismUiControls.MIN_TOUCH_SIZE,
            PrismUiControls.MIN_TOUCH_SIZE,
        )
        if (engine.mode == GameMode.PRACTICE) {
            val resetX = if (engine.settings.leftHandedHud && engine.settings.controlMode == ControlMode.TILT) {
                leftX + worldW - 12f - PrismUiControls.CP_RESET_W
            } else {
                leftX + 12f
            }
            btnResetCp.set(resetX, hudBottomY - PrismUiControls.CP_RESET_H - 10f, PrismUiControls.CP_RESET_W, PrismUiControls.CP_RESET_H)
        } else {
            btnResetCp.set(0f, 0f, 0f, 0f)
        }

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.rect(leftX, barY, worldW, barH)
        shapes.color = GameUiPalette.BORDER_SUBTLE
        shapes.rect(leftX, barY, worldW, 2f)

        GameUiPrimitives.drawButtonFilled(shapes, btnPause, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f)
        // Crisp pause icon (||) per icons-over-text HUD standard
        PrismUiIcons.drawPauseIcon(shapes, btnPause.x + btnPause.w * 0.5f, btnPause.y + btnPause.h * 0.5f, GameUiPalette.TEXT_PRIMARY)
        if (btnResetCp.w > 0f) {
            GameUiPrimitives.drawButtonFilled(shapes, btnResetCp, GameUiPalette.SURFACE_HUD, GameUiPalette.BORDER_SUBTLE, 999f)
        }
        shapes.end()

        batch.begin()
        val cy = barY + barH * 0.5f
        GameUiPrimitives.drawLeftText(
            batch, font, layout,
            engine.currentCourse.shortCode,
            leftX + 14f, cy + 12f,
            scale = 0.45f * fontScaleFactor,
            color = GameUiPalette.ACCENT_PRIMARY,
        )
        val statusStr = buildString {
            append(engine.settings.selectedSphere.profile().displayName.substringBefore(' '))
            if (engine.sphere.hasShield) append(" | SHIELD")
            if (engine.sphere.overdriveTimer > 0f) append(" | BOOST")
        }
        GameUiPrimitives.drawLeftText(
            batch, font, layout,
            statusStr,
            leftX + 14f, cy - 12f,
            scale = HUD_STATUS_TEXT_SCALE * fontScaleFactor,
            color = if (engine.sphere.hasShield) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_SECONDARY,
        )

        val centerText = when (engine.mode) {
            GameMode.ARCADE_GAUNTLET -> formatTimeSec(engine.timeRemainingSec)
            GameMode.TIME_TRIAL -> formatTimeSec(engine.courseElapsedSec)
            GameMode.PRACTICE -> "PRACTICE"
        }
        val clockColor = when {
            engine.mode == GameMode.ARCADE_GAUNTLET && engine.timeRemainingSec < 10f -> GameUiPalette.ACCENT_DANGER
            engine.mode == GameMode.ARCADE_GAUNTLET && engine.timeRemainingSec < 16f -> GameUiPalette.ACCENT_WARN
            engine.mode == GameMode.PRACTICE -> GameUiPalette.ACCENT_SUCCESS
            else -> GameUiPalette.TEXT_PRIMARY
        }
        val clockScale = if (engine.mode == GameMode.PRACTICE) 0.56f else 0.78f
        GameUiPrimitives.drawCenteredText(
            batch, font, layout,
            centerText,
            leftX + worldW * 0.62f, cy,
            scale = clockScale * fontScaleFactor,
            color = clockColor,
        )

        if (btnResetCp.w > 0f) {
            GameUiPrimitives.drawCenteredText(
                batch, font, layout,
                "CP RESET",
                btnResetCp.x + btnResetCp.w * 0.5f, btnResetCp.y + btnResetCp.h * 0.5f,
                scale = 0.46f * fontScaleFactor,
                color = GameUiPalette.TEXT_PRIMARY,
            )
        }
        batch.end()
    }

    private fun renderTitleScreen(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: PrismEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
    ) {
        val centerX = leftX + worldW * 0.5f
        val cardW = minOf(464f, worldW - 28f)
        val cardH = 512f
        val cardY = bottomY + maxOf(safeBottom + 24f, (worldH - cardH) * 0.16f)
        cardRect.set(centerX - cardW * 0.5f, cardY, cardW, cardH)

        val pad = 20f
        val innerW = cardW - pad * 2f
        val colW = (innerW - 12f) * 0.5f
        val btnH = PrismUiControls.MIN_TOUCH_SIZE
        val btnGap = 10f
        val topHeaderY = cardY + cardH - 182f
        btnGauntlet.set(cardRect.x + pad, topHeaderY - btnH - 2f, innerW, btnH)
        btnTrial.set(cardRect.x + pad, btnGauntlet.y - btnH - btnGap, colW, btnH)
        btnPractice.set(cardRect.x + pad + colW + 12f, btnGauntlet.y - btnH - btnGap, colW, btnH)
        btnHangar.set(cardRect.x + pad, btnTrial.y - btnH - btnGap, colW, btnH)
        btnSettings.set(cardRect.x + pad + colW + 12f, btnTrial.y - btnH - btnGap, colW, btnH)
        btnAbout.set(cardRect.x + pad, btnHangar.y - btnH - btnGap, innerW, btnH)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = scratchColor.set(0.027f, 0.043f, 0.086f, 0.45f)
        shapes.rect(leftX, bottomY, worldW, worldH)
        GameUiPrimitives.drawCard(shapes, cardRect, GameUiPalette.SURFACE_CARD, GameUiPalette.ACCENT_PRIMARY, 16f, 2f)
        GameUiPrimitives.drawButtonFilled(shapes, btnGauntlet, GameUiPalette.ACCENT_PRIMARY, null, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btnTrial, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_PRIMARY, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btnPractice, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btnHangar, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_WARN, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btnSettings, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f)
        PrismUiIcons.drawSettingsGearIcon(shapes, btnSettings.x + 28f, btnSettings.y + btnSettings.h * 0.5f, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.78f)
        GameUiPrimitives.drawButtonFilled(shapes, btnAbout, GameUiPalette.SURFACE_HUD, GameUiPalette.BORDER_SUBTLE, 12f)
        PrismUiIcons.drawInfoIcon(shapes, btnAbout.x + 28f, btnAbout.y + btnAbout.h * 0.5f, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.SURFACE_HUD, 0.78f)
        shapes.end()

        batch.begin()
        val emblemSize = 84f
        val emblemY = topHeaderY + 74f
        batch.draw(sprites.emblemTitleSphere, centerX - emblemSize * 0.5f, emblemY, emblemSize, emblemSize)

        GameUiPrimitives.drawCenteredText(
            batch, font, layout,
            "PRISM CASCADE",
            centerX, emblemY - 14f,
            scale = 0.96f * fontScaleFactor,
            color = GameUiPalette.TEXT_PRIMARY,
        )
        val summaryStr = "BEST ${engine.records.bestGauntletScore}  |  STARS ${engine.records.totalStars}/18"
        GameUiPrimitives.drawCenteredText(
            batch, font, layout,
            summaryStr,
            centerX, emblemY - 48f,
            scale = 0.48f * fontScaleFactor,
            color = GameUiPalette.ACCENT_WARN,
        )

        GameUiPrimitives.drawCenteredText(
            batch, font, layout,
            "ARCADE GAUNTLET",
            btnGauntlet.x + btnGauntlet.w * 0.5f, btnGauntlet.y + btnGauntlet.h * 0.5f,
            scale = 0.66f * fontScaleFactor,
            color = GameUiPalette.BG_CANVAS,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout,
            "TIME-TRIAL",
            btnTrial.x + btnTrial.w * 0.5f, btnTrial.y + btnTrial.h * 0.5f,
            scale = 0.54f * fontScaleFactor,
            color = GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout,
            "PRACTICE",
            btnPractice.x + btnPractice.w * 0.5f, btnPractice.y + btnPractice.h * 0.5f,
            scale = 0.54f * fontScaleFactor,
            color = GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout,
            "SPHERE HANGAR",
            btnHangar.x + btnHangar.w * 0.5f, btnHangar.y + btnHangar.h * 0.5f,
            scale = TITLE_SECONDARY_BUTTON_TEXT_SCALE * fontScaleFactor,
            color = GameUiPalette.ACCENT_WARN,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout,
            "SETTINGS",
            btnSettings.x + btnSettings.w * 0.5f + 12f, btnSettings.y + btnSettings.h * 0.5f,
            scale = TITLE_SECONDARY_BUTTON_TEXT_SCALE * fontScaleFactor,
            color = GameUiPalette.TEXT_PRIMARY,
        )
        GameUiPrimitives.drawCenteredText(
            batch, font, layout,
            "ABOUT PRISM CASCADE",
            btnAbout.x + btnAbout.w * 0.5f + 10f, btnAbout.y + btnAbout.h * 0.5f,
            scale = TITLE_SECONDARY_BUTTON_TEXT_SCALE * fontScaleFactor,
            color = GameUiPalette.TEXT_SECONDARY,
        )
        batch.end()
    }

    private fun renderCourseSelect(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: PrismEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
    ) {
        val centerX = leftX + worldW * 0.5f
        val cardW = minOf(504f, worldW - 20f)
        val topY = bottomY + worldH - safeTop - 16f
        val cardBottom = bottomY + safeBottom + 16f
        cardRect.set(centerX - cardW * 0.5f, cardBottom, cardW, topY - cardBottom)

        btnBack.set(cardRect.x + 16f, cardRect.y + cardRect.h - 76f, PrismUiControls.BACK_BUTTON_W, PrismUiControls.BACK_BUTTON_H)
        val listTop = btnBack.y - 16f
        val rowH = 84f
        val gap = 12f
        for (i in 0 until CourseCatalog.COURSE_COUNT) {
            courseRects[i].set(cardRect.x + 16f, listTop - (i + 1) * rowH - i * gap, cardW - 32f, rowH)
        }

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btnBack, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        PrismUiIcons.drawBackArrowIcon(shapes, btnBack.x + btnBack.w * 0.5f, btnBack.y + btnBack.h * 0.5f, GameUiPalette.TEXT_PRIMARY, 0.90f)
        for (i in 0 until CourseCatalog.COURSE_COUNT) {
            val c = CourseCatalog.get(i)
            val unlocked = c.number <= engine.records.highestCourseUnlocked
            val border = if (unlocked) Color.valueOf(c.palette.accentHex) else GameUiPalette.BORDER_SUBTLE
            GameUiPrimitives.drawButtonFilled(shapes, courseRects[i], GameUiPalette.SURFACE_ELEVATED, border, 12f)
        }
        shapes.end()

        batch.begin()
        val heading = if (pendingCourseMode == GameMode.PRACTICE) "PRACTICE MODE" else "COURSE TIME-TRIAL"
        GameUiPrimitives.drawLeftText(
            batch, font, layout, heading,
            btnBack.x + btnBack.w + 16f, btnBack.y + btnBack.h * 0.5f,
            scale = 0.62f * fontScaleFactor, color = GameUiPalette.ACCENT_PRIMARY,
        )

        for (i in 0 until CourseCatalog.COURSE_COUNT) {
            val c = CourseCatalog.get(i)
            val r = courseRects[i]
            val unlocked = c.number <= engine.records.highestCourseUnlocked
            val best = engine.records.courseBestTimes[i]
            val stars = engine.records.courseStars[i]
            GameUiPrimitives.drawLeftText(
                batch, font, layout, "${c.number}. ${c.title}",
                r.x + 14f, r.y + r.h * 0.69f,
                scale = 0.52f * fontScaleFactor,
                color = if (unlocked) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
            )
            val sub = if (unlocked) "${c.subtitle} | PAR ${c.parSeconds.toInt()}s" else "LOCKED - CLEAR COURSE ${c.number - 1}"
            GameUiPrimitives.drawLeftText(
                batch, font, layout, sub,
                r.x + 14f, r.y + r.h * 0.28f,
                scale = COURSE_SUBTITLE_TEXT_SCALE * fontScaleFactor, color = GameUiPalette.TEXT_SECONDARY,
            )
            if (unlocked) {
                val starText = "*".repeat(stars) + "-".repeat(3 - stars)
                GameUiPrimitives.drawRightText(
                    batch, font, layout, starText,
                    r.x + r.w - 14f, r.y + r.h * 0.69f,
                    scale = 0.54f * fontScaleFactor, color = GameUiPalette.ACCENT_WARN,
                )
                val bestStr = if (best > 0f) formatTimeSec(best) else "--.- s"
                GameUiPrimitives.drawRightText(
                    batch, font, layout, bestStr,
                    r.x + r.w - 14f, r.y + r.h * 0.28f,
                    scale = 0.44f * fontScaleFactor, color = GameUiPalette.ACCENT_SUCCESS,
                )
            }
        }
        batch.end()
    }

    private fun renderSphereHangar(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: PrismEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
    ) {
        val centerX = leftX + worldW * 0.5f
        val cardW = minOf(504f, worldW - 20f)
        val topY = bottomY + worldH - safeTop - 16f
        val cardBottom = bottomY + safeBottom + 16f
        cardRect.set(centerX - cardW * 0.5f, cardBottom, cardW, topY - cardBottom)

        btnBack.set(cardRect.x + 16f, cardRect.y + cardRect.h - 76f, PrismUiControls.BACK_BUTTON_W, PrismUiControls.BACK_BUTTON_H)
        val listTop = btnBack.y - 16f
        val rowH = 132f
        val gap = 14f
        val allTypes = SphereType.entries
        for (i in allTypes.indices) {
            sphereRects[i].set(cardRect.x + 16f, listTop - (i + 1) * rowH - i * gap, cardW - 32f, rowH)
        }

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_WARN)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btnBack, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        PrismUiIcons.drawBackArrowIcon(shapes, btnBack.x + btnBack.w * 0.5f, btnBack.y + btnBack.h * 0.5f, GameUiPalette.TEXT_PRIMARY, 0.90f)
        for (i in allTypes.indices) {
            val st = allTypes[i]
            val unlocked = engine.records.isSphereUnlocked(st)
            val selected = engine.settings.selectedSphere == st
            val border = when {
                selected -> GameUiPalette.ACCENT_PRIMARY
                unlocked -> GameUiPalette.BORDER_SUBTLE
                else -> GameUiPalette.SURFACE_HUD
            }
            GameUiPrimitives.drawButtonFilled(shapes, sphereRects[i], GameUiPalette.SURFACE_ELEVATED, border, 12f)
            // Mini stat bars (Accel, Grip, Toughness)
            val p = st.profile()
            val r = sphereRects[i]
            val barX = r.x + 82f
            val barMaxW = 190f
            val values = floatArrayOf((p.accelMult / 1.25f), (p.gripMult / 1.25f), (p.shatterSpeed / 15f))
            for (b in 0 until 3) {
                val by = r.y + 52f - b * 20f
                shapes.color = GameUiPalette.BG_CANVAS
                shapes.rect(barX + 92f, by - 2f, barMaxW, 9f)
                shapes.color = if (unlocked) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.TEXT_SECONDARY
                shapes.rect(barX + 92f, by - 2f, barMaxW * values[b].coerceIn(0.2f, 1f), 9f)
            }
        }
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawLeftText(
            batch, font, layout, "SPHERE HANGAR (${engine.records.totalStars} STARS)",
            btnBack.x + btnBack.w + 14f, btnBack.y + btnBack.h * 0.5f,
            scale = 0.52f * fontScaleFactor, color = GameUiPalette.ACCENT_WARN,
        )

        for (i in allTypes.indices) {
            val st = allTypes[i]
            val p = st.profile()
            val r = sphereRects[i]
            val unlocked = engine.records.isSphereUnlocked(st)
            val selected = engine.settings.selectedSphere == st

            val tex = sprites.sphereTexture(st)
            if (!unlocked) batch.setColor(0.45f, 0.45f, 0.55f, 0.7f) else batch.setColor(1f, 1f, 1f, 1f)
            batch.draw(tex, r.x + 14f, r.y + (r.h - 54f) * 0.5f, 54f, 54f)
            batch.setColor(1f, 1f, 1f, 1f)

            GameUiPrimitives.drawLeftText(
                batch, font, layout, p.displayName,
                r.x + 82f, r.y + r.h - 24f,
                scale = 0.56f * fontScaleFactor,
                color = if (unlocked) GameUiPalette.TEXT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
            )
            GameUiPrimitives.drawLeftText(
                batch, font, layout, p.roleTag,
                r.x + 82f, r.y + r.h - 50f,
                scale = 0.44f * fontScaleFactor,
                color = GameUiPalette.TEXT_SECONDARY,
            )

            val labels = arrayOf("ACCEL", "GRIP", "TOUGH")
            for (b in 0 until 3) {
                GameUiPrimitives.drawLeftText(
                    batch, font, layout, labels[b],
                    r.x + 82f, r.y + 54f - b * 20f,
                    scale = 0.42f * fontScaleFactor,
                    color = GameUiPalette.TEXT_SECONDARY,
                )
            }

            val badgeText = when {
                selected -> "EQUIPPED"
                unlocked -> "SELECT"
                else -> "NEED ${p.unlockStars} STARS"
            }
            val badgeCol = when {
                selected -> GameUiPalette.ACCENT_PRIMARY
                unlocked -> GameUiPalette.ACCENT_SUCCESS
                else -> GameUiPalette.ACCENT_WARN
            }
            GameUiPrimitives.drawRightText(
                batch, font, layout, badgeText,
                r.x + r.w - 14f, r.y + r.h - 24f,
                scale = 0.44f * fontScaleFactor,
                color = badgeCol,
            )
        }
        batch.end()
    }

    private fun renderPauseModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: PrismEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        centerX: Float,
    ) {
        val showRecal = engine.settings.controlMode == ControlMode.TILT
        val btnH = PrismUiControls.MIN_TOUCH_SIZE
        val btnGap = 10f
        val cardW = minOf(440f, worldW - 32f)
        val cardH = if (showRecal) 510f else 436f
        val cardY = bottomY + (worldH - cardH) * 0.5f
        cardRect.set(centerX - cardW * 0.5f, cardY, cardW, cardH)
        val bw = cardW - 48f
        val bx = cardRect.x + 24f
        btnModalPrimary.set(bx, cardY + cardH - 124f - btnH, bw, btnH)
        btnModalSecondary.set(bx, btnModalPrimary.y - btnH - btnGap, bw, btnH)
        var nextY = btnModalSecondary.y - btnH - btnGap
        if (showRecal) {
            btnModalFifth.set(bx, nextY, bw, btnH)
            nextY -= (btnH + btnGap)
        } else {
            btnModalFifth.set(0f, 0f, 0f, 0f)
        }
        btnModalTertiary.set(bx, nextY, bw, btnH)
        btnModalQuaternary.set(bx, btnModalTertiary.y - btnH - btnGap, bw, btnH)

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btnModalPrimary, GameUiPalette.ACCENT_PRIMARY)
        GameUiPrimitives.drawButtonFilled(shapes, btnModalSecondary, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE)
        PrismUiIcons.drawRestartIcon(shapes, btnModalSecondary.x + 30f, btnModalSecondary.y + btnModalSecondary.h * 0.5f, GameUiPalette.ACCENT_PRIMARY, 0.80f)
        if (showRecal) {
            GameUiPrimitives.drawButtonFilled(shapes, btnModalFifth, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_PRIMARY)
            PrismUiIcons.drawCrosshairIcon(shapes, btnModalFifth.x + 30f, btnModalFifth.y + btnModalFifth.h * 0.5f, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.78f)
        }
        GameUiPrimitives.drawButtonFilled(shapes, btnModalTertiary, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE)
        PrismUiIcons.drawSettingsGearIcon(shapes, btnModalTertiary.x + 30f, btnModalTertiary.y + btnModalTertiary.h * 0.5f, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.78f)
        GameUiPrimitives.drawButtonFilled(shapes, btnModalQuaternary, GameUiPalette.SURFACE_HUD, GameUiPalette.BORDER_SUBTLE)
        PrismUiIcons.drawHomeIcon(shapes, btnModalQuaternary.x + 30f, btnModalQuaternary.y + btnModalQuaternary.h * 0.5f, GameUiPalette.TEXT_SECONDARY, GameUiPalette.SURFACE_HUD, 0.78f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PAUSED", centerX, cardY + cardH - 36f, 0.78f * fontScaleFactor)
        GameUiPrimitives.drawCenteredText(batch, font, layout, engine.currentCourse.title, centerX, cardY + cardH - 72f, 0.50f * fontScaleFactor, GameUiPalette.TEXT_SECONDARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PULSE: MOVING = HOP, SLOW = GRIP", centerX, cardY + cardH - 102f, 0.42f * fontScaleFactor, GameUiPalette.ACCENT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESUME", centerX, btnModalPrimary.y + btnModalPrimary.h * 0.5f, 0.62f * fontScaleFactor, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RESTART COURSE", centerX + 10f, btnModalSecondary.y + btnModalSecondary.h * 0.5f, 0.54f * fontScaleFactor)
        if (showRecal) GameUiPrimitives.drawCenteredText(batch, font, layout, "RECALIBRATE TILT", centerX + 10f, btnModalFifth.y + btnModalFifth.h * 0.5f, 0.50f * fontScaleFactor, GameUiPalette.ACCENT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "SETTINGS", centerX + 10f, btnModalTertiary.y + btnModalTertiary.h * 0.5f, 0.50f * fontScaleFactor)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "MAIN MENU", centerX + 10f, btnModalQuaternary.y + btnModalQuaternary.h * 0.5f, 0.50f * fontScaleFactor, GameUiPalette.TEXT_SECONDARY)
        batch.end()
    }

    private fun renderCourseCompleteModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: PrismEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        centerX: Float,
    ) {
        val cardW = minOf(440f, worldW - 32f)
        val cardH = 394f
        val cardY = bottomY + (worldH - cardH) * 0.5f
        cardRect.set(centerX - cardW * 0.5f, cardY, cardW, cardH)
        val bw = cardW - 48f
        val bx = cardRect.x + 24f
        val btnH = PrismUiControls.MIN_TOUCH_SIZE
        btnModalPrimary.set(bx, cardY + 98f, bw, btnH)
        btnModalSecondary.set(bx, cardY + 24f, bw, btnH)

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btnModalPrimary, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawButtonFilled(shapes, btnModalSecondary, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE)
        PrismUiIcons.drawHomeIcon(shapes, btnModalSecondary.x + 30f, btnModalSecondary.y + btnModalSecondary.h * 0.5f, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.78f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "COURSE CLEAR!", centerX, cardY + cardH - 40f, 0.72f * fontScaleFactor, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, engine.currentCourse.title, centerX, cardY + cardH - 76f, 0.50f * fontScaleFactor)

        val starsStr = "STARS: ${"*".repeat(engine.lastCourseStarsEarned)}  (${engine.lastCourseStarsEarned}/3)"
        GameUiPrimitives.drawCenteredText(batch, font, layout, starsStr, centerX, cardY + cardH - 114f, 0.54f * fontScaleFactor, GameUiPalette.ACCENT_WARN)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "CLEAR TIME: ${formatTimeSec(engine.courseElapsedSec)}", centerX, cardY + cardH - 148f, 0.50f * fontScaleFactor)

        val subLine = when {
            engine.mode == GameMode.ARCADE_GAUNTLET -> "TIME BANK: ${formatTimeSec(engine.timeRemainingSec)}"
            engine.lastClearSplitDeltaSec != null -> "SPLIT VS BEST: ${formatSplit(engine.lastClearSplitDeltaSec!!)}"
            engine.lastClearWasNewBest -> "NEW PERSONAL BEST!"
            else -> "PAR: ${engine.currentCourse.parSeconds.toInt()}.0 s"
        }
        val subCol = if (engine.lastClearWasNewBest) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_SECONDARY
        GameUiPrimitives.drawCenteredText(batch, font, layout, subLine, centerX, cardY + cardH - 180f, 0.48f * fontScaleFactor, subCol)

        val primaryLabel = if (engine.mode == GameMode.ARCADE_GAUNTLET) "NEXT COURSE" else "PLAY AGAIN"
        GameUiPrimitives.drawCenteredText(batch, font, layout, primaryLabel, centerX, btnModalPrimary.y + btnModalPrimary.h * 0.5f, 0.60f * fontScaleFactor, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "MAIN MENU", centerX + 10f, btnModalSecondary.y + btnModalSecondary.h * 0.5f, 0.50f * fontScaleFactor)
        batch.end()
    }

    private fun renderGauntletOverModal(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: PrismEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        centerX: Float,
    ) {
        val clearedAll = engine.coursesClearedInRun >= CourseCatalog.COURSE_COUNT
        val accent = if (clearedAll) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.ACCENT_DANGER
        val cardW = minOf(440f, worldW - 32f)
        val cardH = 394f
        val cardY = bottomY + (worldH - cardH) * 0.5f
        cardRect.set(centerX - cardW * 0.5f, cardY, cardW, cardH)
        val bw = cardW - 48f
        val bx = cardRect.x + 24f
        val btnH = PrismUiControls.MIN_TOUCH_SIZE
        btnModalPrimary.set(bx, cardY + 98f, bw, btnH)
        btnModalSecondary.set(bx, cardY + 24f, bw, btnH)

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, accent)
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btnModalPrimary, GameUiPalette.ACCENT_PRIMARY)
        GameUiPrimitives.drawButtonFilled(shapes, btnModalSecondary, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE)
        PrismUiIcons.drawHomeIcon(shapes, btnModalSecondary.x + 30f, btnModalSecondary.y + btnModalSecondary.h * 0.5f, GameUiPalette.TEXT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.78f)
        shapes.end()

        batch.begin()
        val title = if (clearedAll) "CITADEL CONQUERED!" else "TIME EXPIRED"
        GameUiPrimitives.drawCenteredText(batch, font, layout, title, centerX, cardY + cardH - 42f, 0.64f * fontScaleFactor, accent)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "SCORE: ${engine.gauntletScore}", centerX, cardY + cardH - 92f, 0.68f * fontScaleFactor)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "COURSES CLEARED: ${engine.coursesClearedInRun}/6", centerX, cardY + cardH - 134f, 0.50f * fontScaleFactor, GameUiPalette.TEXT_SECONDARY)
        val bestTag = if (engine.gauntletScore > 0 && engine.gauntletScore >= engine.records.bestGauntletScore) "NEW HIGH SCORE!" else "BEST: ${engine.records.bestGauntletScore}"
        GameUiPrimitives.drawCenteredText(batch, font, layout, bestTag, centerX, cardY + cardH - 168f, 0.48f * fontScaleFactor, GameUiPalette.ACCENT_WARN)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PLAY AGAIN", centerX, btnModalPrimary.y + btnModalPrimary.h * 0.5f, 0.60f * fontScaleFactor, GameUiPalette.BG_CANVAS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "MAIN MENU", centerX + 10f, btnModalSecondary.y + btnModalSecondary.h * 0.5f, 0.50f * fontScaleFactor)
        batch.end()
    }

    private fun renderSettingsScreen(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        engine: PrismEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
    ) {
        val s = engine.settings
        val sl = PrismUiControls.computeSettingsLayout(
            leftX = leftX,
            bottomY = bottomY,
            worldW = worldW,
            worldH = worldH,
            safeTop = safeTop,
            safeBottom = safeBottom,
            confirmingReset = confirmingReset,
        )
        fun HitRect.copyFrom(r: UiRect) = set(r.x, r.y, r.w, r.h)
        cardRect.copyFrom(sl.card)
        btnBack.copyFrom(sl.backBtn)
        btnSetSound.copyFrom(sl.soundBtn)
        btnSetMusic.copyFrom(sl.musicBtn)
        btnSetHaptics.copyFrom(sl.hapticsBtn)
        btnSetCtrl.copyFrom(sl.ctrlBtn)
        btnSetSensMinus.copyFrom(sl.sensMinusBtn)
        btnSetSensPlus.copyFrom(sl.sensPlusBtn)
        btnSetLeftHand.copyFrom(sl.leftHandBtn)
        btnSetRecalibrate.copyFrom(sl.recalibrateBtn)
        btnSetReducedMotion.copyFrom(sl.reducedMotionBtn)
        btnSetHighContrast.copyFrom(sl.highContrastBtn)
        btnSetReset.copyFrom(sl.resetBtn)
        btnSetResetCancel.copyFrom(sl.resetCancelBtn)
        val innerX = sl.soundBtn.x
        val innerW = sl.soundBtn.w
        val pulseTipY = sl.pulseTipY
        val pulseTipH = sl.pulseTipH

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btnBack, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        PrismUiIcons.drawBackArrowIcon(shapes, btnBack.x + btnBack.w * 0.5f, btnBack.y + btnBack.h * 0.5f, GameUiPalette.TEXT_PRIMARY, 0.90f)
        for (rect in arrayOf(btnSetSound, btnSetMusic, btnSetHaptics, btnSetCtrl, btnSetLeftHand, btnSetRecalibrate, btnSetReducedMotion, btnSetHighContrast)) {
            GameUiPrimitives.drawButtonFilled(shapes, rect, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        }
        PrismUiIcons.drawSpeakerIcon(shapes, btnSetSound.x + 26f, btnSetSound.y + btnSetSound.h * 0.5f, if (s.soundEnabled) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_SECONDARY, muted = !s.soundEnabled, scale = 0.85f)
        PrismUiIcons.drawMusicIcon(shapes, btnSetMusic.x + 26f, btnSetMusic.y + btnSetMusic.h * 0.5f, if (s.musicEnabled) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_SECONDARY, muted = !s.musicEnabled, scale = 0.85f)
        PrismUiIcons.drawHapticsIcon(shapes, btnSetHaptics.x + 26f, btnSetHaptics.y + btnSetHaptics.h * 0.5f, if (s.hapticsEnabled) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_SECONDARY, GameUiPalette.SURFACE_ELEVATED, muted = !s.hapticsEnabled, scale = 0.85f)
        PrismUiIcons.drawCrosshairIcon(shapes, btnSetRecalibrate.x + 26f, btnSetRecalibrate.y + btnSetRecalibrate.h * 0.5f, GameUiPalette.ACCENT_PRIMARY, GameUiPalette.SURFACE_ELEVATED, 0.78f)
        PrismUiIcons.drawMotionIcon(shapes, btnSetReducedMotion.x + 26f, btnSetReducedMotion.y + btnSetReducedMotion.h * 0.5f, if (s.reducedMotion) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_SECONDARY, reduced = s.reducedMotion, scale = 0.85f)
        GameUiPrimitives.drawRoundedRectFilled(shapes, innerX, pulseTipY - pulseTipH * 0.5f, innerW, pulseTipH, 10f, GameUiPalette.SURFACE_HUD)
        GameUiPrimitives.drawButtonFilled(shapes, btnSetSensMinus, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_PRIMARY, 10f)
        PrismUiIcons.drawMinusIcon(shapes, btnSetSensMinus.x + btnSetSensMinus.w * 0.5f, btnSetSensMinus.y + btnSetSensMinus.h * 0.5f, GameUiPalette.ACCENT_PRIMARY, 0.95f)
        GameUiPrimitives.drawButtonFilled(shapes, btnSetSensPlus, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_PRIMARY, 10f)
        PrismUiIcons.drawPlusIcon(shapes, btnSetSensPlus.x + btnSetSensPlus.w * 0.5f, btnSetSensPlus.y + btnSetSensPlus.h * 0.5f, GameUiPalette.ACCENT_PRIMARY, 0.95f)
        if (confirmingReset) {
            GameUiPrimitives.drawButtonFilled(shapes, btnSetResetCancel, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.ACCENT_PRIMARY, 10f)
            GameUiPrimitives.drawButtonFilled(shapes, btnSetReset, GameUiPalette.ACCENT_DANGER, null, 10f)
        } else {
            GameUiPrimitives.drawButtonFilled(shapes, btnSetReset, GameUiPalette.SURFACE_HUD, GameUiPalette.ACCENT_DANGER, 10f)
        }
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawLeftText(batch, font, layout, "SETTINGS", btnBack.x + btnBack.w + 16f, btnBack.y + btnBack.h * 0.5f, 0.64f * fontScaleFactor, GameUiPalette.ACCENT_PRIMARY)

        fun drawToggleRow(r: HitRect, label: String, on: Boolean, leftOffset: Float = 14f) {
            GameUiPrimitives.drawLeftText(batch, font, layout, label, r.x + leftOffset, r.y + r.h * 0.5f, SETTINGS_ROW_TEXT_SCALE * fontScaleFactor)
            GameUiPrimitives.drawRightText(
                batch, font, layout, if (on) "ON" else "OFF",
                r.x + r.w - 14f, r.y + r.h * 0.5f, SETTINGS_ROW_TEXT_SCALE * fontScaleFactor,
                if (on) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_SECONDARY,
            )
        }
        drawToggleRow(btnSetSound, "SOUND EFFECTS", s.soundEnabled, leftOffset = 46f)
        drawToggleRow(btnSetMusic, "MUSIC", s.musicEnabled, leftOffset = 46f)
        drawToggleRow(btnSetHaptics, "HAPTICS", s.hapticsEnabled, leftOffset = 46f)

        val ctrlLabel = when (s.controlMode) {
            ControlMode.TRACKBALL -> "TRACKBALL"
            ControlMode.VIRTUAL_STICK -> "VIRTUAL STICK"
            ControlMode.TILT -> "TILT SENSOR"
        }
        GameUiPrimitives.drawLeftText(batch, font, layout, "STEERING MODE", btnSetCtrl.x + 14f, btnSetCtrl.y + btnSetCtrl.h * 0.5f, SETTINGS_ROW_TEXT_SCALE * fontScaleFactor)
        GameUiPrimitives.drawRightText(batch, font, layout, ctrlLabel, btnSetCtrl.x + btnSetCtrl.w - 14f, btnSetCtrl.y + btnSetCtrl.h * 0.5f, SETTINGS_ROW_TEXT_SCALE * fontScaleFactor, GameUiPalette.ACCENT_PRIMARY)

        val sensY = btnSetSensMinus.y + btnSetSensMinus.h * 0.5f
        val sensReadoutCenterX = (btnSetSensMinus.x + btnSetSensMinus.w + btnSetSensPlus.x) * 0.5f
        GameUiPrimitives.drawLeftText(batch, font, layout, "TRACKBALL SENS", innerX + 14f, sensY, SETTINGS_ROW_TEXT_SCALE * fontScaleFactor)
        val sensPct = (s.trackballSensitivity * 100f).roundToInt()
        GameUiPrimitives.drawCenteredText(batch, font, layout, "${sensPct / 100}.${(sensPct % 100) / 10}x", sensReadoutCenterX, sensY, SETTINGS_ROW_TEXT_SCALE * fontScaleFactor)

        drawToggleRow(btnSetLeftHand, "LEFT-HANDED HUD", s.leftHandedHud)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "RECALIBRATE TILT BASELINE", btnSetRecalibrate.x + btnSetRecalibrate.w * 0.5f + 12f, btnSetRecalibrate.y + btnSetRecalibrate.h * 0.5f, SETTINGS_ROW_TEXT_SCALE * fontScaleFactor, GameUiPalette.ACCENT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "PULSE: HOP (MOVING) / GRIP (SLOW)", innerX + innerW * 0.5f, pulseTipY, 0.42f * fontScaleFactor, GameUiPalette.ACCENT_WARN)
        drawToggleRow(btnSetReducedMotion, "REDUCED MOTION", s.reducedMotion, leftOffset = 46f)
        drawToggleRow(btnSetHighContrast, "HIGH-CONTRAST EDGES", s.highContrastEdges)

        if (confirmingReset) {
            GameUiPrimitives.drawCenteredText(batch, font, layout, "CANCEL", btnSetResetCancel.x + btnSetResetCancel.w * 0.5f, btnSetResetCancel.y + btnSetResetCancel.h * 0.5f, SETTINGS_ROW_TEXT_SCALE * fontScaleFactor, GameUiPalette.ACCENT_PRIMARY)
            GameUiPrimitives.drawCenteredText(batch, font, layout, "CONFIRM RESET", btnSetReset.x + btnSetReset.w * 0.5f, btnSetReset.y + btnSetReset.h * 0.5f, SETTINGS_ROW_TEXT_SCALE * fontScaleFactor, GameUiPalette.BG_CANVAS)
        } else {
            GameUiPrimitives.drawCenteredText(batch, font, layout, "RESET ALL RECORDS", btnSetReset.x + btnSetReset.w * 0.5f, btnSetReset.y + btnSetReset.h * 0.5f, SETTINGS_ROW_TEXT_SCALE * fontScaleFactor, GameUiPalette.ACCENT_DANGER)
        }
        batch.end()
    }

    private fun renderAboutScreen(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        safeTop: Float,
        safeBottom: Float,
    ) {
        val centerX = leftX + worldW * 0.5f
        val cardW = minOf(464f, worldW - 28f)
        val cardH = 626f
        val cardY = bottomY + maxOf(safeBottom + 24f, (worldH - cardH) * 0.5f)
        cardRect.set(centerX - cardW * 0.5f, cardY, cardW, cardH)
        val btnH = PrismUiControls.MIN_TOUCH_SIZE
        btnBack.set(cardRect.x + 16f, cardRect.y + cardRect.h - 74f, PrismUiControls.BACK_BUTTON_W, PrismUiControls.BACK_BUTTON_H)
        btnAboutPrivacy.set(cardRect.x + 24f, cardY + 98f, cardW - 48f, btnH)
        btnAboutRate.set(cardRect.x + 24f, cardY + 24f, cardW - 48f, btnH)

        val logoW = 190f
        val logoH = logoW * (sprites.happyPuppyLogo.height.toFloat() / sprites.happyPuppyLogo.width.toFloat())
        val textY = cardY + cardH - 118f - logoH
        val trustPillW = cardW - 56f
        val trustPillH = 30f

        GameUiPrimitives.drawModalBackdropAndCard(shapes, leftX, bottomY, worldW, worldH, cardRect, GameUiPalette.ACCENT_PRIMARY)
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        GameUiPrimitives.drawButtonFilled(shapes, btnBack, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 10f)
        PrismUiIcons.drawBackArrowIcon(shapes, btnBack.x + btnBack.w * 0.5f, btnBack.y + btnBack.h * 0.5f, GameUiPalette.TEXT_PRIMARY, 0.90f)
        GameUiPrimitives.drawRoundedRectFilled(shapes, centerX - trustPillW * 0.5f, textY - 100f - trustPillH * 0.5f, trustPillW, trustPillH, 15f, GameUiPalette.SURFACE_ELEVATED)
        GameUiPrimitives.drawButtonFilled(shapes, btnAboutPrivacy, GameUiPalette.SURFACE_ELEVATED, GameUiPalette.BORDER_SUBTLE, 12f)
        GameUiPrimitives.drawButtonFilled(shapes, btnAboutRate, GameUiPalette.ACCENT_PRIMARY, null, 12f)
        shapes.end()

        batch.begin()
        GameUiPrimitives.drawLeftText(batch, font, layout, "ABOUT", btnBack.x + btnBack.w + 16f, btnBack.y + btnBack.h * 0.5f, 0.64f * fontScaleFactor, GameUiPalette.ACCENT_PRIMARY)

        batch.draw(sprites.happyPuppyLogo, centerX - logoW * 0.5f, cardY + cardH - 94f - logoH, logoW, logoH)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "PRISM CASCADE", centerX, textY, 0.74f * fontScaleFactor)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "v${bridge.appVersionName} (${bridge.appVersionCode})", centerX, textY - 36f, 0.48f * fontScaleFactor, GameUiPalette.ACCENT_PRIMARY)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "16-Bit Isometric Kinetic Arcade", centerX, textY - 68f, 0.46f * fontScaleFactor, GameUiPalette.TEXT_SECONDARY)
        val trustText = "Offline - Ad-free - No data collected"
        val baseTrustScale = 0.43f * fontScaleFactor
        val trustMaxW = trustPillW - 24f
        font.data.setScale(baseTrustScale)
        layout.setText(font, trustText)
        val trustScale = if (layout.width > trustMaxW && layout.width > 0f) baseTrustScale * (trustMaxW / layout.width) else baseTrustScale
        GameUiPrimitives.drawCenteredText(batch, font, layout, trustText, centerX, textY - 100f, trustScale, GameUiPalette.ACCENT_SUCCESS)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "Pulse: Hop when rolling, Grip when slow", centerX, textY - 134f, 0.42f * fontScaleFactor, GameUiPalette.ACCENT_WARN)
        GameUiPrimitives.drawCenteredText(batch, font, layout, "MIT License - Happy Puppy Apps", centerX, textY - 166f, 0.44f * fontScaleFactor, GameUiPalette.TEXT_SECONDARY)

        GameUiPrimitives.drawCenteredText(batch, font, layout, "PRIVACY POLICY", centerX, btnAboutPrivacy.y + btnAboutPrivacy.h * 0.5f, 0.50f * fontScaleFactor)
        GameUiPrimitives.drawCenteredText(batch, font, layout, bridge.rateAppSubtitle.uppercase(), centerX, btnAboutRate.y + btnAboutRate.h * 0.5f, ABOUT_RATE_BUTTON_TEXT_SCALE * fontScaleFactor, GameUiPalette.BG_CANVAS)
        batch.end()
    }

    fun handleTouchDown(wx: Float, wy: Float, engine: PrismEngine): UiAction? {
        return when (engine.phase) {
            GamePhase.PLAYING -> {
                if (btnPause.contains(wx, wy)) return UiAction.PauseGame
                if (btnResetCp.w > 0f && btnResetCp.contains(wx, wy)) return UiAction.ResetCheckpoint
                null
            }
            GamePhase.READY -> when {
                btnGauntlet.contains(wx, wy) -> UiAction.StartGauntlet
                btnTrial.contains(wx, wy) -> UiAction.OpenCourseSelect(GameMode.TIME_TRIAL)
                btnPractice.contains(wx, wy) -> UiAction.OpenCourseSelect(GameMode.PRACTICE)
                btnHangar.contains(wx, wy) -> UiAction.OpenHangar
                btnSettings.contains(wx, wy) -> { settingsReturnToPause = false; UiAction.OpenSettings }
                btnAbout.contains(wx, wy) -> UiAction.OpenAbout
                else -> null
            }
            GamePhase.COURSE_SELECT -> {
                if (btnBack.contains(wx, wy)) return UiAction.BackToTitle
                for (i in courseRects.indices) {
                    if (courseRects[i].contains(wx, wy)) {
                        val c = CourseCatalog.get(i)
                        if (c.number <= engine.records.highestCourseUnlocked) {
                            return UiAction.StartCourse(i, pendingCourseMode)
                        }
                        return null
                    }
                }
                null
            }
            GamePhase.SPHERE_HANGAR -> {
                if (btnBack.contains(wx, wy)) return UiAction.BackToTitle
                val all = SphereType.entries
                for (i in sphereRects.indices) {
                    if (sphereRects[i].contains(wx, wy)) {
                        val st = all[i]
                        if (engine.records.isSphereUnlocked(st)) return UiAction.SelectSphere(st)
                        return null
                    }
                }
                null
            }
            GamePhase.PAUSED -> when {
                btnModalPrimary.contains(wx, wy) -> UiAction.ResumeGame
                btnModalSecondary.contains(wx, wy) -> UiAction.RestartCourse
                btnModalFifth.w > 0f && btnModalFifth.contains(wx, wy) -> UiAction.RecalibrateTilt
                btnModalTertiary.contains(wx, wy) -> { settingsReturnToPause = true; UiAction.OpenSettings }
                btnModalQuaternary.contains(wx, wy) -> UiAction.BackToTitle
                else -> null
            }
            GamePhase.COURSE_COMPLETE -> when {
                btnModalPrimary.contains(wx, wy) -> {
                    if (engine.mode == GameMode.ARCADE_GAUNTLET) UiAction.NextCourse else UiAction.RestartCourse
                }
                btnModalSecondary.contains(wx, wy) -> UiAction.BackToTitle
                else -> null
            }
            GamePhase.GAUNTLET_OVER -> when {
                btnModalPrimary.contains(wx, wy) -> UiAction.StartGauntlet
                btnModalSecondary.contains(wx, wy) -> UiAction.BackToTitle
                else -> null
            }
            GamePhase.SETTINGS -> when {
                btnBack.contains(wx, wy) -> {
                    confirmingReset = false
                    if (settingsReturnToPause) UiAction.ReturnToPause else UiAction.BackToTitle
                }
                btnSetSound.contains(wx, wy) -> UiAction.ToggleSound
                btnSetMusic.contains(wx, wy) -> UiAction.ToggleMusic
                btnSetHaptics.contains(wx, wy) -> UiAction.ToggleHaptics
                btnSetCtrl.contains(wx, wy) -> UiAction.CycleControlMode
                btnSetSensMinus.contains(wx, wy) -> UiAction.AdjustSensitivity(-0.15f)
                btnSetSensPlus.contains(wx, wy) -> UiAction.AdjustSensitivity(0.15f)
                btnSetLeftHand.contains(wx, wy) -> UiAction.ToggleLeftHanded
                btnSetRecalibrate.contains(wx, wy) -> UiAction.RecalibrateTilt
                btnSetReducedMotion.contains(wx, wy) -> UiAction.ToggleReducedMotion
                btnSetHighContrast.contains(wx, wy) -> UiAction.ToggleHighContrast
                confirmingReset && btnSetResetCancel.contains(wx, wy) -> UiAction.CancelResetRecords
                confirmingReset && btnSetReset.contains(wx, wy) -> UiAction.ConfirmResetRecords
                !confirmingReset && btnSetReset.contains(wx, wy) -> UiAction.RequestResetRecords
                else -> null
            }
            GamePhase.ABOUT -> when {
                btnBack.contains(wx, wy) -> UiAction.BackToTitle
                btnAboutPrivacy.contains(wx, wy) -> UiAction.OpenPrivacyPolicy
                btnAboutRate.contains(wx, wy) -> UiAction.RateApp
                else -> null
            }
            else -> null
        }
    }

    companion object {
        const val HUD_STATUS_TEXT_SCALE = 0.40f
        const val TITLE_SECONDARY_BUTTON_TEXT_SCALE = 0.50f
        const val COURSE_SUBTITLE_TEXT_SCALE = 0.42f
        const val SETTINGS_ROW_TEXT_SCALE = 0.50f
        const val ABOUT_RATE_BUTTON_TEXT_SCALE = 0.50f
    }
}
