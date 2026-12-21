package com.happypuppy.prismcascade.input

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.happypuppy.prismcascade.PlatformBridge
import com.happypuppy.prismcascade.sim.ControlMode
import com.happypuppy.prismcascade.sim.PulseAction
import com.happypuppy.prismcascade.sim.TiltCalibrationModel
import com.happypuppy.prismcascade.sim.TrackballModel
import com.happypuppy.prismcascade.sim.Vec2
import com.happypuppy.prismcascade.sim.VirtualStickModel
import com.happypuppy.prismcascade.ui.GameUiPalette
import com.happypuppy.prismcascade.ui.GameUiPrimitives
import com.happypuppy.prismcascade.ui.HitRect
import kotlin.math.hypot
import kotlin.math.roundToInt

class PrismInputController(
    private val bridge: PlatformBridge,
) {
    val pulseButtonRect = HitRect()
    val recalibrateButtonRect = HitRect()

    private val tiltModel = TiltCalibrationModel()
    private var steerPointerId: Int = -1
    private var pulsePointerId: Int = -1

    private var stickAnchorX: Float = 0f
    private var stickAnchorY: Float = 0f
    private var stickKnobX: Float = 0f
    private var stickKnobY: Float = 0f

    private var prevTrackX: Float = 0f
    private var prevTrackY: Float = 0f
    private var pendingTrackDx: Float = 0f
    private var pendingTrackDy: Float = 0f
    private var trackballActiveX: Float = 0f
    private var trackballActiveY: Float = 0f
    private var trackballImpulse = Vec2(0f, 0f)

    private var recalibrateToastTimer: Float = 0f
    private var pulseTriggerFlashTimer: Float = 0f
    private var pulseRejectedFlashTimer: Float = 0f
    private var controlHintTimer: Float = 6.5f
    private var controlHintDismissed: Boolean = false

    private var viewLeftX: Float = 0f
    private var viewBottomY: Float = 0f
    private var viewWorldW: Float = 540f
    private var viewTopHudBottomY: Float = 424f
    private var viewSafeBottom: Float = 0f
    private var leftHandedLayout: Boolean = false
    private val scratchColor = Color()
    private val hintRect = HitRect()

    fun layoutControls(
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        topHudBottomY: Float,
        safeBottom: Float,
        leftHandedHud: Boolean,
        controlMode: ControlMode,
    ) {
        viewLeftX = leftX
        viewBottomY = bottomY
        viewWorldW = worldW
        viewTopHudBottomY = topHudBottomY
        viewSafeBottom = safeBottom
        leftHandedLayout = leftHandedHud

        val margin = 22f
        val pulseSize = 86f
        val pulseY = bottomY + maxOf(safeBottom + 16f, 34f)
        val pulseX = if (leftHandedHud) leftX + margin else leftX + worldW - margin - pulseSize
        pulseButtonRect.set(pulseX, pulseY, pulseSize, pulseSize)

        if (controlMode == ControlMode.TILT) {
            val recW = 172f
            val recH = 48f
            val recX = if (leftHandedHud) leftX + 16f else leftX + worldW - 16f - recW
            val recY = topHudBottomY - recH - 10f
            recalibrateButtonRect.set(recX, recY, recW, recH)
        } else {
            recalibrateButtonRect.set(0f, 0f, 0f, 0f)
        }
    }

    fun resetTouchState() {
        steerPointerId = -1
        pulsePointerId = -1
        pendingTrackDx = 0f
        pendingTrackDy = 0f
        trackballImpulse = Vec2(0f, 0f)
    }

    fun notifyPulseResult(fired: Boolean, buffered: Boolean, blockedByCooldown: Boolean) {
        if (fired || buffered) {
            pulseTriggerFlashTimer = 0.22f
            controlHintDismissed = true
            controlHintTimer = 0f
        } else if (blockedByCooldown) {
            pulseRejectedFlashTimer = 0.18f
        }
    }

    fun recalibrateTilt(): Boolean {
        val sample = bridge.tiltVectorProvider()
        if (sample.available) {
            tiltModel.recalibrate(sample)
        }
        recalibrateToastTimer = 1.4f
        return true
    }

    fun onTouchDown(
        pointer: Int,
        wx: Float,
        wy: Float,
        controlMode: ControlMode,
        onPulsePressed: () -> Unit,
        onRecalibratePressed: () -> Unit,
    ): Boolean {
        if (controlMode == ControlMode.TILT && recalibrateButtonRect.w > 0f && recalibrateButtonRect.contains(wx, wy)) {
            onRecalibratePressed()
            return true
        }
        if (pulseButtonRect.contains(wx, wy)) {
            pulsePointerId = pointer
            onPulsePressed()
            return true
        }
        if (steerPointerId == -1 && (controlMode == ControlMode.TRACKBALL || controlMode == ControlMode.VIRTUAL_STICK)) {
            steerPointerId = pointer
            if (controlMode == ControlMode.TRACKBALL) {
                prevTrackX = wx
                prevTrackY = wy
                pendingTrackDx = 0f
                pendingTrackDy = 0f
                trackballActiveX = wx
                trackballActiveY = wy
            } else {
                val anchor = VirtualStickModel.clampAnchor(
                    wx = wx,
                    wy = wy,
                    leftX = viewLeftX,
                    bottomY = viewBottomY,
                    worldW = viewWorldW,
                    topHudBottomY = viewTopHudBottomY,
                    safeBottom = viewSafeBottom,
                )
                stickAnchorX = anchor.x
                stickAnchorY = anchor.y
                stickKnobX = wx
                stickKnobY = wy
            }
            return true
        }
        return false
    }

    fun onTouchDragged(
        pointer: Int,
        wx: Float,
        wy: Float,
        dt: Float,
        controlMode: ControlMode,
        sensitivity: Float,
    ): Boolean {
        if (pointer != steerPointerId) return false
        when (controlMode) {
            ControlMode.TRACKBALL -> {
                pendingTrackDx += (wx - prevTrackX)
                pendingTrackDy += (wy - prevTrackY)
                prevTrackX = wx
                prevTrackY = wy
                trackballActiveX = wx
                trackballActiveY = wy
            }
            ControlMode.VIRTUAL_STICK -> {
                stickKnobX = wx
                stickKnobY = wy
            }
            ControlMode.TILT -> Unit
        }
        return true
    }

    fun onTouchUp(pointer: Int): Boolean {
        if (pointer == pulsePointerId) {
            pulsePointerId = -1
            return true
        }
        if (pointer == steerPointerId) {
            steerPointerId = -1
            pendingTrackDx = 0f
            pendingTrackDy = 0f
            return true
        }
        return false
    }

    fun sampleSteeringVector(
        dt: Float,
        controlMode: ControlMode,
        sensitivity: Float = 1.0f,
    ): Vec2 {
        val safeDt = dt.coerceIn(1f / 240f, 0.05f)
        if (recalibrateToastTimer > 0f) {
            recalibrateToastTimer = maxOf(0f, recalibrateToastTimer - safeDt)
        }
        if (pulseTriggerFlashTimer > 0f) {
            pulseTriggerFlashTimer = maxOf(0f, pulseTriggerFlashTimer - safeDt)
        }
        if (pulseRejectedFlashTimer > 0f) {
            pulseRejectedFlashTimer = maxOf(0f, pulseRejectedFlashTimer - safeDt)
        }
        if (!controlHintDismissed && controlHintTimer > 0f) {
            controlHintTimer = maxOf(0f, controlHintTimer - safeDt)
        }

        // Keyboard / D-pad override parity
        var kx = 0f
        var ky = 0f
        if (Gdx.input.isKeyPressed(Input.Keys.LEFT) || Gdx.input.isKeyPressed(Input.Keys.A)) kx -= 1f
        if (Gdx.input.isKeyPressed(Input.Keys.RIGHT) || Gdx.input.isKeyPressed(Input.Keys.D)) kx += 1f
        if (Gdx.input.isKeyPressed(Input.Keys.UP) || Gdx.input.isKeyPressed(Input.Keys.W)) ky += 1f
        if (Gdx.input.isKeyPressed(Input.Keys.DOWN) || Gdx.input.isKeyPressed(Input.Keys.S)) ky -= 1f
        if (kx != 0f || ky != 0f) {
            val m = hypot(kx, ky)
            return Vec2(kx / m, ky / m)
        }

        return when (controlMode) {
            ControlMode.TRACKBALL -> {
                if (pendingTrackDx != 0f || pendingTrackDy != 0f) {
                    val v = TrackballModel.computeSteering(pendingTrackDx, pendingTrackDy, safeDt, sensitivity)
                    if (v.x != 0f || v.y != 0f) {
                        trackballImpulse = TrackballModel.blendImpulse(trackballImpulse, v)
                        pendingTrackDx = 0f
                        pendingTrackDy = 0f
                    }
                }
                val out = trackballImpulse
                trackballImpulse = TrackballModel.decayImpulse(trackballImpulse, safeDt, steerPointerId != -1)
                out
            }
            ControlMode.VIRTUAL_STICK -> {
                if (steerPointerId == -1) Vec2(0f, 0f)
                else VirtualStickModel.computeSteering(stickAnchorX, stickAnchorY, stickKnobX, stickKnobY)
            }
            ControlMode.TILT -> {
                tiltModel.computeSteering(bridge.tiltVectorProvider())
            }
        }
    }

    fun renderControls(
        shapes: ShapeRenderer,
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        fontScaleFactor: Float,
        controlMode: ControlMode,
        pulseCooldownRatio: Float,
        pulseCooldownSec: Float,
        pulseAction: PulseAction,
        pulseBuffered: Boolean,
        reducedMotion: Boolean,
    ) {
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // PULSE action button with dynamic HOP vs GRIP icon & state feedback
        val cx = pulseButtonRect.x + pulseButtonRect.w * 0.5f
        val cy = pulseButtonRect.y + pulseButtonRect.h * 0.5f
        val ready = pulseCooldownRatio <= 0.001f
        val baseRadius = pulseButtonRect.w * 0.5f
        val bounce = if (!reducedMotion && pulseTriggerFlashTimer > 0f) (pulseTriggerFlashTimer / 0.22f) * 4f else 0f
        val radius = baseRadius + bounce
        val modeAccent = if (pulseAction == PulseAction.HOP) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.ACCENT_WARN

        val borderCol = when {
            pulseRejectedFlashTimer > 0f -> GameUiPalette.ACCENT_DANGER
            ready -> modeAccent
            pulseBuffered -> scratchColor.set(modeAccent.r, modeAccent.g, modeAccent.b, 0.85f)
            else -> GameUiPalette.BORDER_SUBTLE
        }
        val contentCol = when {
            pulseRejectedFlashTimer > 0f -> GameUiPalette.ACCENT_DANGER
            ready -> modeAccent
            else -> GameUiPalette.TEXT_SECONDARY
        }

        if (!reducedMotion && pulseTriggerFlashTimer > 0f) {
            val haloAlpha = (pulseTriggerFlashTimer / 0.22f) * 0.35f
            shapes.color = scratchColor.set(modeAccent.r, modeAccent.g, modeAccent.b, haloAlpha)
            shapes.circle(cx, cy, radius + 9f, 32)
        }
        shapes.color = borderCol
        shapes.circle(cx, cy, radius, 32)
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.circle(cx, cy, radius - 4f, 32)
        if (!ready) {
            val fillAngle = (1f - pulseCooldownRatio.coerceIn(0f, 1f)) * 360f
            shapes.color = scratchColor.set(modeAccent.r, modeAccent.g, modeAccent.b, 0.30f)
            shapes.arc(cx, cy, radius - 6.5f, 90f, fillAngle, 28)
        }

        // Dynamic mode icon inside the top half of the Pulse button
        val iconY = cy + 12f
        shapes.color = contentCol
        if (pulseAction == PulseAction.HOP) {
            // Upward chevron (Hop)
            shapes.rectLine(cx - 11f, iconY - 4f, cx, iconY + 7f, 3.6f)
            shapes.rectLine(cx, iconY + 7f, cx + 11f, iconY - 4f, 3.6f)
            shapes.rectLine(cx - 8f, iconY - 10f, cx, iconY - 2f, 2.6f)
            shapes.rectLine(cx, iconY - 2f, cx + 8f, iconY - 10f, 2.6f)
        } else {
            // Downward clamp / brake bars (Grip)
            shapes.rectLine(cx - 10f, iconY + 7f, cx, iconY - 3f, 3.4f)
            shapes.rectLine(cx, iconY - 3f, cx + 10f, iconY + 7f, 3.4f)
            shapes.rect(cx - 12f, iconY - 9f, 24f, 4f)
        }

        // Brief bottom control hint pill (fades out after first Pulse or 6.5s)
        val hintAlpha = if (!controlHintDismissed && controlHintTimer > 0f) {
            (controlHintTimer / 1.5f).coerceIn(0f, 1f)
        } else 0f
        if (hintAlpha > 0.02f) {
            val pillW = minOf(336f, viewWorldW - pulseButtonRect.w - 56f)
            val pillH = 38f
            val pillX = if (leftHandedLayout) {
                pulseButtonRect.x + pulseButtonRect.w + 14f
            } else {
                viewLeftX + 18f
            }
            val pillY = pulseButtonRect.y + (pulseButtonRect.h - pillH) * 0.5f
            hintRect.set(pillX, pillY, pillW, pillH)
            shapes.color = scratchColor.set(GameUiPalette.SURFACE_HUD.r, GameUiPalette.SURFACE_HUD.g, GameUiPalette.SURFACE_HUD.b, 0.88f * hintAlpha)
            GameUiPrimitives.drawRoundedRectFilled(shapes, hintRect.x, hintRect.y, hintRect.w, hintRect.h, 19f, shapes.color)
        }

        // RECALIBRATE pill when Tilt active
        if (controlMode == ControlMode.TILT && recalibrateButtonRect.w > 0f) {
            GameUiPrimitives.drawButtonFilled(
                shapes,
                recalibrateButtonRect,
                GameUiPalette.SURFACE_HUD,
                border = GameUiPalette.ACCENT_PRIMARY,
                radius = 999f,
            )
        }

        // Virtual stick visual
        if (controlMode == ControlMode.VIRTUAL_STICK && steerPointerId != -1) {
            shapes.color = scratchColor.set(0.13f, 0.83f, 0.93f, 0.16f)
            shapes.circle(stickAnchorX, stickAnchorY, VirtualStickModel.MAX_RADIUS_U, 28)
            val dx = stickKnobX - stickAnchorX
            val dy = stickKnobY - stickAnchorY
            val dist = hypot(dx, dy)
            val clampDist = minOf(dist, VirtualStickModel.MAX_RADIUS_U)
            val kx = if (dist > 1e-4f) stickAnchorX + (dx / dist) * clampDist else stickAnchorX
            val ky = if (dist > 1e-4f) stickAnchorY + (dy / dist) * clampDist else stickAnchorY
            shapes.color = scratchColor.set(0.13f, 0.83f, 0.93f, 0.72f)
            shapes.circle(kx, ky, 22f, 20)
        }

        // Trackball thumb spin ring
        if (controlMode == ControlMode.TRACKBALL && steerPointerId != -1 && !reducedMotion) {
            val mag = hypot(trackballImpulse.x, trackballImpulse.y)
            shapes.color = scratchColor.set(0.13f, 0.83f, 0.93f, 0.22f + 0.35f * mag)
            shapes.circle(trackballActiveX, trackballActiveY, 34f, 24)
            shapes.color = GameUiPalette.ACCENT_PRIMARY
            shapes.circle(
                trackballActiveX + trackballImpulse.x * 20f,
                trackballActiveY + trackballImpulse.y * 20f,
                7f,
                12,
            )
        }
        shapes.end()

        batch.begin()
        val pulseLabel = if (ready || pulseCooldownSec <= 0.05f) {
            if (pulseAction == PulseAction.HOP) "HOP" else "GRIP"
        } else {
            val tenths = (pulseCooldownSec * 10f).roundToInt()
            "${tenths / 10}.${tenths % 10}s"
        }
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            layout,
            pulseLabel,
            cx,
            cy - 15f,
            scale = (if (pulseAction == PulseAction.HOP) 0.46f else 0.44f) * fontScaleFactor,
            color = contentCol,
        )
        if (hintAlpha > 0.02f) {
            val hintText = when (controlMode) {
                ControlMode.TRACKBALL -> "SWIPE: ROLL | HOP/GRIP"
                ControlMode.VIRTUAL_STICK -> "DRAG: ROLL | HOP/GRIP"
                ControlMode.TILT -> "TILT: ROLL | HOP/GRIP"
            }
            GameUiPrimitives.drawCenteredText(
                batch,
                font,
                layout,
                hintText,
                hintRect.x + hintRect.w * 0.5f,
                hintRect.y + hintRect.h * 0.5f,
                scale = 0.40f * fontScaleFactor,
                color = scratchColor.set(GameUiPalette.TEXT_PRIMARY.r, GameUiPalette.TEXT_PRIMARY.g, GameUiPalette.TEXT_PRIMARY.b, hintAlpha),
            )
        }
        if (controlMode == ControlMode.TILT && recalibrateButtonRect.w > 0f) {
            val recLabel = if (recalibrateToastTimer > 0f) "ZEROED!" else "RECALIBRATE"
            GameUiPrimitives.drawCenteredText(
                batch,
                font,
                layout,
                recLabel,
                recalibrateButtonRect.x + recalibrateButtonRect.w * 0.5f,
                recalibrateButtonRect.y + recalibrateButtonRect.h * 0.5f,
                scale = 0.46f * fontScaleFactor,
                color = if (recalibrateToastTimer > 0f) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_PRIMARY,
            )
        }
        batch.end()
    }
}
