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
import com.happypuppy.prismcascade.sim.TiltCalibrationModel
import com.happypuppy.prismcascade.sim.TrackballModel
import com.happypuppy.prismcascade.sim.Vec2
import com.happypuppy.prismcascade.sim.VirtualStickModel
import com.happypuppy.prismcascade.ui.GameUiPalette
import com.happypuppy.prismcascade.ui.GameUiPrimitives
import com.happypuppy.prismcascade.ui.HitRect
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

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
    private var trackballActiveX: Float = 0f
    private var trackballActiveY: Float = 0f
    private var trackballImpulse = Vec2(0f, 0f)

    private var recalibrateToastTimer: Float = 0f
    private var viewLeftX: Float = 0f
    private var viewBottomY: Float = 0f
    private var viewWorldW: Float = 540f
    private var viewTopHudBottomY: Float = 424f
    private var viewSafeBottom: Float = 0f
    private val scratchColor = Color()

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

        val margin = 24f
        val pulseSize = 72f
        val pulseY = bottomY + maxOf(safeBottom + 16f, 36f)
        val pulseX = if (leftHandedHud) leftX + margin else leftX + worldW - margin - pulseSize
        pulseButtonRect.set(pulseX, pulseY, pulseSize, pulseSize)

        if (controlMode == ControlMode.TILT) {
            val recW = 148f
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
        trackballImpulse = Vec2(0f, 0f)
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
                val dx = wx - prevTrackX
                val dy = wy - prevTrackY
                prevTrackX = wx
                prevTrackY = wy
                trackballActiveX = wx
                trackballActiveY = wy
                val v = TrackballModel.computeSteering(dx, dy, maxOf(dt, 1f / 120f), sensitivity)
                trackballImpulse = Vec2(
                    (trackballImpulse.x * 0.45f + v.x * 0.85f).coerceIn(-1f, 1f),
                    (trackballImpulse.y * 0.45f + v.y * 0.85f).coerceIn(-1f, 1f),
                )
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
            return true
        }
        return false
    }

    fun sampleSteeringVector(dt: Float, controlMode: ControlMode): Vec2 {
        if (recalibrateToastTimer > 0f) {
            recalibrateToastTimer = maxOf(0f, recalibrateToastTimer - dt)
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
                val out = trackballImpulse
                // Natural trackball finger-lift decay
                val decay = kotlin.math.exp(-9.5f * dt)
                trackballImpulse = Vec2(trackballImpulse.x * decay, trackballImpulse.y * decay)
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
        reducedMotion: Boolean,
    ) {
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // PULSE action button
        val cx = pulseButtonRect.x + pulseButtonRect.w * 0.5f
        val cy = pulseButtonRect.y + pulseButtonRect.h * 0.5f
        val ready = pulseCooldownRatio <= 0.001f
        shapes.color = if (ready) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.BORDER_SUBTLE
        shapes.circle(cx, cy, pulseButtonRect.w * 0.5f, 28)
        shapes.color = GameUiPalette.SURFACE_HUD
        shapes.circle(cx, cy, pulseButtonRect.w * 0.5f - 3.5f, 28)
        if (!ready) {
            val fillAngle = (1f - pulseCooldownRatio.coerceIn(0f, 1f)) * 360f
            shapes.color = scratchColor.set(0.13f, 0.83f, 0.93f, 0.35f)
            shapes.arc(cx, cy, pulseButtonRect.w * 0.5f - 6f, 90f, fillAngle, 24)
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
        GameUiPrimitives.drawCenteredText(
            batch,
            font,
            layout,
            "PULSE",
            cx,
            cy,
            scale = 0.56f * fontScaleFactor,
            color = if (ready) GameUiPalette.ACCENT_PRIMARY else GameUiPalette.TEXT_SECONDARY,
        )
        if (controlMode == ControlMode.TILT && recalibrateButtonRect.w > 0f) {
            val recLabel = if (recalibrateToastTimer > 0f) "ZEROED!" else "RECALIBRATE"
            GameUiPrimitives.drawCenteredText(
                batch,
                font,
                layout,
                recLabel,
                recalibrateButtonRect.x + recalibrateButtonRect.w * 0.5f,
                recalibrateButtonRect.y + recalibrateButtonRect.h * 0.5f,
                scale = 0.48f * fontScaleFactor,
                color = if (recalibrateToastTimer > 0f) GameUiPalette.ACCENT_SUCCESS else GameUiPalette.TEXT_PRIMARY,
            )
        }
        batch.end()
    }
}
