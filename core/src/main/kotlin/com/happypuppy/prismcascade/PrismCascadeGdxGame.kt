package com.happypuppy.prismcascade

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.happypuppy.prismcascade.audio.PrismAudioController
import com.happypuppy.prismcascade.input.PrismInputController
import com.happypuppy.prismcascade.render.IsoCourseRenderer
import com.happypuppy.prismcascade.render.ParticleAndFxRenderer
import com.happypuppy.prismcascade.render.PrismSprites
import com.happypuppy.prismcascade.sim.ControlMode
import com.happypuppy.prismcascade.sim.GameMode
import com.happypuppy.prismcascade.sim.GamePhase
import com.happypuppy.prismcascade.sim.HazardSystem
import com.happypuppy.prismcascade.sim.PrismEngine
import com.happypuppy.prismcascade.sim.PrismSaveCodec
import com.happypuppy.prismcascade.sim.SaveBundle
import com.happypuppy.prismcascade.sim.SimEvent
import com.happypuppy.prismcascade.sim.profile
import com.happypuppy.prismcascade.ui.GameUiPalette
import com.happypuppy.prismcascade.ui.GameUiPrimitives
import com.happypuppy.prismcascade.ui.PrismHudAndModals
import com.happypuppy.prismcascade.ui.StartupSplashController
import com.happypuppy.prismcascade.ui.UiAction
import kotlin.math.abs

class PrismCascadeGdxGame(
    private val bridge: PlatformBridge = PlatformBridge(),
    private val storeFactory: () -> PreferencesStore = { GdxPreferencesStore() },
) : ApplicationAdapter() {

    private lateinit var camera: OrthographicCamera
    private lateinit var viewport: ExtendViewport
    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private var fontScaleFactor: Float = 1f

    private lateinit var store: PreferencesStore
    private lateinit var engine: PrismEngine
    private lateinit var sprites: PrismSprites
    private lateinit var courseRenderer: IsoCourseRenderer
    private lateinit var particles: ParticleAndFxRenderer
    private lateinit var audio: PrismAudioController
    private lateinit var inputController: PrismInputController
    private lateinit var hudAndModals: PrismHudAndModals

    private val startupSplash = StartupSplashController()
    private val touchWorld = Vector2()
    private val layout = GlyphLayout()
    private val scratchColor = Color()
    private val frameEvents = ArrayList<SimEvent>(16)

    private var firstFrameNotified = false
    private var systemReducedMotion = false
    private var lastCatchBackKey: Boolean? = null

    override fun create() {
        camera = OrthographicCamera()
        viewport = ExtendViewport(WORLD_BASE_W, WORLD_BASE_H, camera)
        viewport.apply(true)

        batch = SpriteBatch()
        shapes = ShapeRenderer()

        val fontFile = Gdx.files.internal("fonts/arcade_ui.fnt")
        if (fontFile.exists()) {
            font = BitmapFont(fontFile).apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                setUseIntegerPositions(false)
                setFixedWidthGlyphs("0123456789")
            }
            fontScaleFactor = 1.0f
        } else {
            font = BitmapFont().apply {
                region.texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                setFixedWidthGlyphs("0123456789")
            }
            fontScaleFactor = 1.0f
        }

        store = storeFactory()
        val bundle = PrismSaveCodec.load(store)
        systemReducedMotion = bridge.systemReducedMotionProvider()

        engine = PrismEngine(bundle)
        sprites = PrismSprites()
        courseRenderer = IsoCourseRenderer(sprites)
        particles = ParticleAndFxRenderer()
        audio = PrismAudioController(bridge.hapticDriver).apply {
            applySettings(engine.settings)
        }
        inputController = PrismInputController(bridge)
        hudAndModals = PrismHudAndModals(sprites, bridge, fontScaleFactor)
        courseRenderer.ensureBaked(engine.currentCourse, engine.settings.highContrastEdges)

        Gdx.input.inputProcessor = object : InputAdapter() {
            override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (startupSplash.isActive) {
                    if (startupSplash.skip()) {
                        audio.playUiTap()
                        audio.playMusic("title_cascade")
                    }
                    return true
                }
                viewport.unproject(touchWorld.set(screenX.toFloat(), screenY.toFloat()))
                val action = hudAndModals.handleTouchDown(touchWorld.x, touchWorld.y, engine)
                if (action != null) {
                    audio.playUiTap()
                    handleUiAction(action)
                    return true
                }
                if (engine.phase == GamePhase.PLAYING) {
                    return inputController.onTouchDown(
                        pointer = pointer,
                        wx = touchWorld.x,
                        wy = touchWorld.y,
                        controlMode = engine.settings.controlMode,
                        onPulsePressed = {
                            val fired = engine.triggerPulse()
                            val buffered = !fired && engine.sphere.pulseBufferTimer > 0f
                            inputController.notifyPulseResult(
                                fired = fired,
                                buffered = buffered,
                                blockedByCooldown = !fired && engine.sphere.pulseCooldownTimer > 0.15f,
                            )
                        },
                        onRecalibratePressed = {
                            audio.playUiTap()
                            inputController.recalibrateTilt()
                        },
                    )
                }
                return true
            }

            override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
                if (startupSplash.isActive || engine.phase != GamePhase.PLAYING) return true
                viewport.unproject(touchWorld.set(screenX.toFloat(), screenY.toFloat()))
                return inputController.onTouchDragged(
                    pointer = pointer,
                    wx = touchWorld.x,
                    wy = touchWorld.y,
                    dt = Gdx.graphics.deltaTime,
                    controlMode = engine.settings.controlMode,
                    sensitivity = engine.settings.trackballSensitivity,
                )
            }

            override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (startupSplash.isActive) return true
                return inputController.onTouchUp(pointer)
            }

            override fun keyDown(keycode: Int): Boolean {
                if (startupSplash.isActive) {
                    if (keycode == Input.Keys.ENTER || keycode == Input.Keys.SPACE) {
                        startupSplash.skip()
                        audio.playMusic("title_cascade")
                    }
                    return true
                }
                when (keycode) {
                    Input.Keys.BACK, Input.Keys.ESCAPE, Input.Keys.P -> {
                        handleBackKey()
                        return true
                    }
                    Input.Keys.SPACE -> {
                        if (engine.phase == GamePhase.PLAYING) {
                            val fired = engine.triggerPulse()
                            val buffered = !fired && engine.sphere.pulseBufferTimer > 0f
                            inputController.notifyPulseResult(
                                fired = fired,
                                buffered = buffered,
                                blockedByCooldown = !fired && engine.sphere.pulseCooldownTimer > 0.15f,
                            )
                        }
                        return true
                    }
                    Input.Keys.R -> {
                        if (engine.phase == GamePhase.PLAYING) {
                            if (engine.settings.controlMode == ControlMode.TILT) {
                                inputController.recalibrateTilt()
                            } else if (engine.mode == GameMode.PRACTICE) {
                                engine.resetToCheckpointInPractice()
                            }
                        }
                        return true
                    }
                }
                return false
            }
        }
    }

    private fun handleBackKey() {
        when (engine.phase) {
            GamePhase.PLAYING -> {
                engine.pauseGame()
                audio.stopLoops()
                inputController.resetTouchState()
            }
            GamePhase.PAUSED -> engine.resumeGame()
            GamePhase.SETTINGS -> {
                hudAndModals.confirmingReset = false
                if (hudAndModals.settingsReturnToPause) engine.returnToPauseFromSettings()
                else engine.setPhase(GamePhase.READY)
            }
            GamePhase.COURSE_SELECT, GamePhase.SPHERE_HANGAR, GamePhase.ABOUT -> {
                engine.setPhase(GamePhase.READY)
            }
            else -> Unit
        }
    }

    private fun handleUiAction(action: UiAction) {
        when (action) {
            UiAction.StartGauntlet -> {
                particles.clear()
                inputController.resetTouchState()
                engine.startGauntlet()
                audio.playMusic(musicForCourse(engine.currentCourseIndex))
            }
            is UiAction.OpenCourseSelect -> {
                hudAndModals.pendingCourseMode = action.mode
                engine.setPhase(GamePhase.COURSE_SELECT)
            }
            is UiAction.StartCourse -> {
                particles.clear()
                inputController.resetTouchState()
                engine.startCourseMode(action.courseIndex, action.mode)
                audio.playMusic(musicForCourse(engine.currentCourseIndex))
            }
            UiAction.OpenHangar -> engine.setPhase(GamePhase.SPHERE_HANGAR)
            is UiAction.SelectSphere -> {
                val bundle = engine.updateSettings { it.copy(selectedSphere = action.sphere) }
                PrismSaveCodec.save(store, bundle)
            }
            UiAction.OpenSettings -> engine.openSettings(fromPause = hudAndModals.settingsReturnToPause)
            UiAction.OpenAbout -> engine.setPhase(GamePhase.ABOUT)
            UiAction.BackToTitle -> {
                audio.stopLoops()
                inputController.resetTouchState()
                engine.setPhase(GamePhase.READY)
                audio.playMusic("title_cascade")
            }
            UiAction.PauseGame -> {
                engine.pauseGame()
                audio.stopLoops()
                inputController.resetTouchState()
            }
            UiAction.ReturnToPause -> engine.returnToPauseFromSettings()
            UiAction.ResumeGame -> engine.resumeGame()
            UiAction.RestartCourse -> {
                particles.clear()
                inputController.resetTouchState()
                engine.restartCurrentCourse()
                audio.playMusic(musicForCourse(engine.currentCourseIndex))
            }
            UiAction.ResetCheckpoint -> engine.resetToCheckpointInPractice()
            UiAction.NextCourse -> {
                particles.clear()
                inputController.resetTouchState()
                engine.advanceToNextCourseFromComplete()
                audio.playMusic(musicForCourse(engine.currentCourseIndex))
            }
            UiAction.RecalibrateTilt -> inputController.recalibrateTilt()
            UiAction.ToggleSound -> saveSettings { it.copy(soundEnabled = !it.soundEnabled) }
            UiAction.ToggleMusic -> saveSettings { it.copy(musicEnabled = !it.musicEnabled) }
            UiAction.ToggleHaptics -> saveSettings { it.copy(hapticsEnabled = !it.hapticsEnabled) }
            UiAction.CycleControlMode -> {
                val next = when (engine.settings.controlMode) {
                    ControlMode.TRACKBALL -> ControlMode.VIRTUAL_STICK
                    ControlMode.VIRTUAL_STICK -> ControlMode.TILT
                    ControlMode.TILT -> ControlMode.TRACKBALL
                }
                saveSettings { it.copy(controlMode = next) }
                if (next == ControlMode.TILT) inputController.recalibrateTilt()
            }
            is UiAction.AdjustSensitivity -> {
                saveSettings { it.copy(trackballSensitivity = (it.trackballSensitivity + action.delta).coerceIn(0.6f, 1.8f)) }
            }
            UiAction.ToggleLeftHanded -> saveSettings { it.copy(leftHandedHud = !it.leftHandedHud) }
            UiAction.ToggleReducedMotion -> saveSettings { it.copy(reducedMotion = !it.reducedMotion) }
            UiAction.ToggleHighContrast -> saveSettings { it.copy(highContrastEdges = !it.highContrastEdges) }
            UiAction.RequestResetRecords -> hudAndModals.confirmingReset = true
            UiAction.CancelResetRecords -> hudAndModals.confirmingReset = false
            UiAction.ConfirmResetRecords -> {
                hudAndModals.confirmingReset = false
                val bundle = engine.resetRecords()
                PrismSaveCodec.save(store, bundle)
            }
            UiAction.OpenPrivacyPolicy -> bridge.onOpenPrivacyPolicy()
            UiAction.RateApp -> bridge.onRateApp()
        }
    }

    private fun saveSettings(transform: (com.happypuppy.prismcascade.sim.GameSettings) -> com.happypuppy.prismcascade.sim.GameSettings) {
        val bundle = engine.updateSettings(transform)
        audio.applySettings(bundle.settings)
        PrismSaveCodec.save(store, bundle)
    }

    private fun musicForCourse(index: Int): String =
        if (index < 3) "course_velocity" else "course_citadel"

    override fun render() {
        val rawDt = Gdx.graphics.deltaTime
        val reducedMotion = engine.settings.reducedMotion || systemReducedMotion

        val shouldCatchBack = engine.phase != GamePhase.READY
        if (lastCatchBackKey != shouldCatchBack) {
            Gdx.input.setCatchKey(Input.Keys.BACK, shouldCatchBack)
            lastCatchBackKey = shouldCatchBack
        }

        if (startupSplash.isActive) {
            val wasActive = startupSplash.isActive
            startupSplash.step(rawDt, reducedMotion)
            if (wasActive && !startupSplash.isActive) {
                audio.playMusic("title_cascade")
            }
        }

        val worldW = viewport.worldWidth
        val worldH = viewport.worldHeight
        val leftX = camera.position.x - worldW * 0.5f
        val bottomY = camera.position.y - worldH * 0.5f
        val (safeTop, safeBottom) = computeSafeWorldInsets(worldH)

        if (!startupSplash.isActive && engine.phase == GamePhase.PLAYING) {
            val steer = inputController.sampleSteeringVector(rawDt, engine.settings.controlMode, engine.settings.trackballSensitivity)
            engine.setScreenSteering(steer.x, steer.y)
        } else {
            engine.setScreenSteering(0f, 0f)
        }

        val prevPhase = engine.phase
        engine.stepFrame(rawDt, frameEvents)
        particles.spawnFromEvents(frameEvents, reducedMotion)
        particles.update(rawDt.coerceIn(0f, 0.05f))
        audio.processEvents(frameEvents)

        if (prevPhase == GamePhase.PLAYING && (engine.phase == GamePhase.COURSE_COMPLETE || engine.phase == GamePhase.GAUNTLET_OVER)) {
            audio.stopLoops()
            PrismSaveCodec.save(store, SaveBundle(engine.settings, engine.records))
            if (engine.phase == GamePhase.GAUNTLET_OVER && engine.coursesClearedInRun >= 6) {
                audio.playMusic("gauntlet_clear")
            }
        }

        val inGust = if (engine.phase == GamePhase.PLAYING && !engine.sphere.shattered) {
            val g = HazardSystem.computeGustForce(engine.currentCourse.gustFans, engine.sphere.wx, engine.sphere.wy, engine.sphere.wz)
            abs(g.x) + abs(g.y) > 0.1f
        } else false
        audio.updateLoops(
            isPlaying = engine.phase == GamePhase.PLAYING && !engine.sphere.shattered,
            grounded = engine.sphere.grounded,
            speed = engine.sphere.horizSpeed(),
            inGust = inGust,
        )

        Gdx.gl.glClearColor(GameUiPalette.BG_CANVAS.r, GameUiPalette.BG_CANVAS.g, GameUiPalette.BG_CANVAS.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        camera.update()
        batch.projectionMatrix = camera.combined
        shapes.projectionMatrix = camera.combined

        if (!startupSplash.isActive || startupSplash.isRevealingUnderlying) {
            courseRenderer.render(batch, shapes, engine, leftX, bottomY, worldW, worldH, reducedMotion)
            particles.render(shapes, engine.camWx, engine.camWy, engine.camWz, leftX + worldW * 0.5f, bottomY + worldH * 0.62f)
            val hudBottomY = hudAndModals.render(shapes, batch, font, layout, engine, leftX, bottomY, worldW, worldH, safeTop, safeBottom)
            if (engine.phase == GamePhase.PLAYING) {
                inputController.layoutControls(leftX, bottomY, worldW, hudBottomY, safeBottom, engine.settings.leftHandedHud, engine.settings.controlMode)
                val cdMax = engine.settings.selectedSphere.profile().pulseCooldown
                val cdRatio = (engine.sphere.pulseCooldownTimer / cdMax).coerceIn(0f, 1f)
                val pulseAction = com.happypuppy.prismcascade.sim.SpherePhysics.predictPulseAction(engine.sphere)
                inputController.renderControls(
                    shapes = shapes,
                    batch = batch,
                    font = font,
                    layout = layout,
                    fontScaleFactor = fontScaleFactor,
                    controlMode = engine.settings.controlMode,
                    pulseCooldownRatio = cdRatio,
                    pulseCooldownSec = engine.sphere.pulseCooldownTimer,
                    pulseAction = pulseAction,
                    pulseBuffered = engine.sphere.pulseBufferTimer > 0f,
                    reducedMotion = reducedMotion,
                )
            }
        }

        if (startupSplash.isActive) {
            renderStartupSplash(leftX, bottomY, worldW, worldH)
        }

        if (!firstFrameNotified) {
            firstFrameNotified = true
            bridge.onFirstFrameRendered()
        }
    }

    private fun renderStartupSplash(leftX: Float, bottomY: Float, worldW: Float, worldH: Float) {
        val bdAlpha = startupSplash.backdropAlpha
        val fgAlpha = startupSplash.contentAlpha
        val scale = startupSplash.contentScale
        val cx = leftX + worldW * 0.5f
        val cy = bottomY + worldH * 0.5f

        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = scratchColor.set(GameUiPalette.BG_CANVAS.r, GameUiPalette.BG_CANVAS.g, GameUiPalette.BG_CANVAS.b, bdAlpha)
        shapes.rect(leftX, bottomY, worldW, worldH)

        if (fgAlpha > 0.01f) {
            val barW = 200f
            val barH = 5f
            val barX = cx - barW * 0.5f
            val barY = cy - 150f
            shapes.color = scratchColor.set(0.17f, 0.23f, 0.36f, fgAlpha)
            shapes.rect(barX, barY, barW, barH)
            shapes.color = scratchColor.set(0.13f, 0.83f, 0.93f, fgAlpha)
            shapes.rect(barX, barY, barW * startupSplash.progress, barH)
        }
        shapes.end()

        if (fgAlpha > 0.01f) {
            batch.begin()
            batch.setColor(1f, 1f, 1f, fgAlpha)
            val logoW = 190f * scale
            val logoH = logoW * (sprites.happyPuppyLogo.height.toFloat() / sprites.happyPuppyLogo.width.toFloat())
            batch.draw(sprites.happyPuppyLogo, cx - logoW * 0.5f, cy + 54f, logoW, logoH)

            val emSize = 76f * scale
            batch.draw(sprites.emblemTitleSphere, cx - emSize * 0.5f, cy - 52f, emSize, emSize)
            batch.setColor(1f, 1f, 1f, 1f)

            GameUiPrimitives.drawCenteredText(
                batch, font, layout,
                "HAPPY PUPPY APPS PRESENTS",
                cx, cy + 34f,
                scale = 0.46f * fontScaleFactor,
                color = scratchColor.set(GameUiPalette.TEXT_SECONDARY.r, GameUiPalette.TEXT_SECONDARY.g, GameUiPalette.TEXT_SECONDARY.b, fgAlpha),
            )
            GameUiPrimitives.drawCenteredText(
                batch, font, layout,
                "PRISM CASCADE",
                cx, cy - 88f,
                scale = 0.88f * fontScaleFactor,
                color = scratchColor.set(GameUiPalette.TEXT_PRIMARY.r, GameUiPalette.TEXT_PRIMARY.g, GameUiPalette.TEXT_PRIMARY.b, fgAlpha),
            )
            GameUiPrimitives.drawCenteredText(
                batch, font, layout,
                "TAP TO SKIP",
                cx, cy - 184f,
                scale = 0.46f * fontScaleFactor,
                color = scratchColor.set(GameUiPalette.TEXT_SECONDARY.r, GameUiPalette.TEXT_SECONDARY.g, GameUiPalette.TEXT_SECONDARY.b, fgAlpha * 0.85f),
            )
            batch.end()
        }
    }

    private fun computeSafeWorldInsets(worldH: Float): Pair<Float, Float> {
        val screenH = Gdx.graphics.height.toFloat().coerceAtLeast(1f)
        val (topPx, bottomPx) = bridge.safeInsetsPxProvider()
        val gdxTop = maxOf(topPx, Gdx.graphics.safeInsetTop.toFloat())
        val gdxBottom = maxOf(bottomPx, Gdx.graphics.safeInsetBottom.toFloat())
        return (gdxTop * (worldH / screenH)).coerceAtLeast(0f) to (gdxBottom * (worldH / screenH)).coerceAtLeast(0f)
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
    }

    override fun pause() {
        audio.stopLoops()
        audio.stopMusic()
        if (engine.phase == GamePhase.PLAYING) {
            engine.pauseGame()
            inputController.resetTouchState()
        }
        PrismSaveCodec.save(store, SaveBundle(engine.settings, engine.records))
    }

    override fun resume() {
        systemReducedMotion = bridge.systemReducedMotionProvider()
        if (engine.phase == GamePhase.READY || engine.phase == GamePhase.COURSE_SELECT || engine.phase == GamePhase.SPHERE_HANGAR || engine.phase == GamePhase.SETTINGS || engine.phase == GamePhase.ABOUT) {
            audio.playMusic("title_cascade")
        } else if (engine.phase == GamePhase.PLAYING || engine.phase == GamePhase.PAUSED) {
            audio.playMusic(musicForCourse(engine.currentCourseIndex))
        }
    }

    override fun dispose() {
        PrismSaveCodec.save(store, SaveBundle(engine.settings, engine.records))
        audio.dispose()
        courseRenderer.dispose()
        sprites.dispose()
        font.dispose()
        shapes.dispose()
        batch.dispose()
    }

    companion object {
        const val WORLD_BASE_W = 540f
        const val WORLD_BASE_H = 960f
    }
}
