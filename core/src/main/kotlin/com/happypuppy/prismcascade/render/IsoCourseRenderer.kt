package com.happypuppy.prismcascade.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.TextureData
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.utils.GdxRuntimeException
import com.happypuppy.prismcascade.sim.ActiveEnemy
import com.happypuppy.prismcascade.sim.ActivePickup
import com.happypuppy.prismcascade.sim.CourseDef
import com.happypuppy.prismcascade.sim.CourseRenderPlan
import com.happypuppy.prismcascade.sim.CourseTile
import com.happypuppy.prismcascade.sim.CrumbleStage
import com.happypuppy.prismcascade.sim.EnemyType
import com.happypuppy.prismcascade.sim.IsoProjection
import com.happypuppy.prismcascade.sim.PickupType
import com.happypuppy.prismcascade.sim.PrismEngine
import com.happypuppy.prismcascade.sim.SurfaceType
import com.happypuppy.prismcascade.ui.GameUiPalette
import com.happypuppy.prismcascade.ui.GameUiPrimitives
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private class BakedChunk(
    val minAbsX: Float,
    val minAbsY: Float,
    val texture: Texture,
    val yStart: Int,
    val yEnd: Int,
)

private class RenderBandEntry(
    val yStart: Int,
    val yEnd: Int,
    val isDynamic: Boolean,
    val chunk: BakedChunk? = null,
)

private class RenderEntitySlot {
    var depth: Float = 0f
    var kind: Int = 0 // 0=pickup, 1=enemy, 2=player, 3=gustFan, 4=checkpoint, 5=goalBeacon
    var index: Int = 0
    var wx: Float = 0f
    var wy: Float = 0f
    var wz: Float = 0f
}

class IsoCourseRenderer(
    private val sprites: PrismSprites,
) {
    private val chunks = mutableListOf<BakedChunk>()
    private val renderBands = mutableListOf<RenderBandEntry>()
    private var bakedCourseIndex: Int = -1
    private var bakedHighContrast: Boolean = false

    private val sortPool = Array(128) { RenderEntitySlot() }
    private var sortCount = 0

    private val scratchColor = Color()
    private val cTop = Color()
    private val cLeft = Color()
    private val cRight = Color()
    private val cEdge = Color()
    private val palTopA = Color()
    private val palTopB = Color()
    private val palLeft = Color()
    private val palRight = Color()

    fun hasBakedChunks(): Boolean = bakedCourseIndex != -1

    fun invalidateChunks() {
        disposeChunks()
    }

    fun ensureBaked(course: CourseDef, highContrastEdges: Boolean) {
        if (bakedCourseIndex == course.index && bakedHighContrast == highContrastEdges && renderBands.isNotEmpty()) {
            return
        }
        disposeChunks()
        bakedCourseIndex = course.index
        bakedHighContrast = highContrastEdges

        val pal = course.palette
        palTopA.set(Color.valueOf(pal.topLightHex))
        palTopB.set(Color.valueOf(pal.topMidHex))
        palLeft.set(Color.valueOf(pal.leftShadeHex))
        palRight.set(Color.valueOf(pal.rightShadeHex))

        val grid = course.grid
        val skirtBaseZ = max(0f, course.minCourseZ - 2.6f)
        val planBands = CourseRenderPlan.buildBands(grid)
        for (i in planBands.indices) {
            val band = planBands[i]
            if (band.isDynamic) {
                renderBands.add(RenderBandEntry(band.yStart, band.yEnd, isDynamic = true, chunk = null))
            } else {
                val chunk = bakeChunk(course, band.yStart, band.yEnd, skirtBaseZ, highContrastEdges)
                if (chunk != null) {
                    chunks.add(chunk)
                    renderBands.add(RenderBandEntry(band.yStart, band.yEnd, isDynamic = false, chunk = chunk))
                }
            }
        }
    }

    private fun bakeChunk(
        course: CourseDef,
        yStart: Int,
        yEnd: Int,
        skirtBaseZ: Float,
        highContrastEdges: Boolean,
    ): BakedChunk? {
        val grid = course.grid
        var minAbsX = Float.MAX_VALUE
        var maxAbsX = -Float.MAX_VALUE
        var minAbsY = Float.MAX_VALUE
        var maxAbsY = -Float.MAX_VALUE
        var hasStaticTile = false

        for (ty in yStart..yEnd) {
            for (tx in 0 until grid.width) {
                val tile = grid.getTile(tx, ty)
                if (tile.surface == SurfaceType.VOID || tile.surface == SurfaceType.CRUMBLE || tile.baseHeight <= 0f) continue
                hasStaticTile = true
                val cx = (tx - ty) * IsoProjection.HALF_TILE_W
                val maxZ = tile.baseHeight + abs(tile.slopeX) * 0.5f + abs(tile.slopeY) * 0.5f
                minAbsX = min(minAbsX, cx - IsoProjection.HALF_TILE_W - 2f)
                maxAbsX = max(maxAbsX, cx + IsoProjection.HALF_TILE_W + 2f)
                val topY = -(tx + ty) * IsoProjection.HALF_TILE_H + maxZ * IsoProjection.ELEV_PX + 2f
                val botY = -(tx + ty + 2) * IsoProjection.HALF_TILE_H + skirtBaseZ * IsoProjection.ELEV_PX - 2f
                minAbsY = min(minAbsY, botY)
                maxAbsY = max(maxAbsY, topY)
            }
        }
        if (!hasStaticTile) return null

        val pixW = (maxAbsX - minAbsX).toInt().coerceIn(4, 2048)
        val pixH = (maxAbsY - minAbsY).toInt().coerceIn(4, 2048)
        val data = ManagedChunkTextureData(
            course = course,
            yStart = yStart,
            yEnd = yEnd,
            skirtBaseZ = skirtBaseZ,
            highContrastEdges = highContrastEdges,
            minAbsX = minAbsX,
            minAbsY = minAbsY,
            pixW = pixW,
            pixH = pixH,
        )
        val tex = Texture(data)
        tex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        return BakedChunk(minAbsX, minAbsY, tex, yStart, yEnd)
    }

    /**
     * Managed TextureData so libGDX automatically re-rasterizes and re-uploads baked terrain chunks
     * whenever Android recreates the EGL context after backgrounding, without retaining CPU Pixmaps.
     */
    private inner class ManagedChunkTextureData(
        private val course: CourseDef,
        private val yStart: Int,
        private val yEnd: Int,
        private val skirtBaseZ: Float,
        private val highContrastEdges: Boolean,
        private val minAbsX: Float,
        private val minAbsY: Float,
        private val pixW: Int,
        private val pixH: Int,
    ) : TextureData {
        private var preparedPixmap: Pixmap? = null

        override fun getType(): TextureData.TextureDataType = TextureData.TextureDataType.Pixmap
        override fun isPrepared(): Boolean = preparedPixmap != null
        override fun disposePixmap(): Boolean = true
        override fun getWidth(): Int = pixW
        override fun getHeight(): Int = pixH
        override fun getFormat(): Pixmap.Format = Pixmap.Format.RGBA8888
        override fun useMipMaps(): Boolean = false
        override fun isManaged(): Boolean = true

        override fun prepare() {
            if (preparedPixmap != null) return
            val pixmap = Pixmap(pixW, pixH, Pixmap.Format.RGBA8888)
            try {
                rasterizeChunkPixmap(pixmap)
                preparedPixmap = pixmap
            } catch (t: Throwable) {
                pixmap.dispose()
                throw t
            }
        }

        override fun consumePixmap(): Pixmap {
            val p = preparedPixmap ?: throw GdxRuntimeException("Call prepare() before consumePixmap()")
            preparedPixmap = null
            return p
        }

        override fun consumeCustomData(target: Int) {
            throw GdxRuntimeException("This TextureData implementation does not upload data itself")
        }

        private fun rasterizeChunkPixmap(pixmap: Pixmap) {
            val grid = course.grid
            pixmap.setColor(0f, 0f, 0f, 0f)
            pixmap.fill()

            val pal = course.palette
            val topStoneA = Color.valueOf(pal.topLightHex)
            val topStoneB = Color.valueOf(pal.topMidHex)
            val leftStone = Color.valueOf(pal.leftShadeHex)
            val rightStone = Color.valueOf(pal.rightShadeHex)

            // Painter's order: ascending (tx + ty)
            val minSum = yStart
            val maxSum = (grid.width - 1) + yEnd
            for (sum in minSum..maxSum) {
                for (ty in yStart..yEnd) {
                    val tx = sum - ty
                    if (tx !in 0 until grid.width) continue
                    val tile = grid.getTile(tx, ty)
                    if (tile.surface == SurfaceType.VOID || tile.surface == SurfaceType.CRUMBLE || tile.baseHeight <= 0f) continue

                    val z00 = tile.baseHeight + tile.slopeX * -0.5f + tile.slopeY * -0.5f
                    val z10 = tile.baseHeight + tile.slopeX * 0.5f + tile.slopeY * -0.5f
                    val z11 = tile.baseHeight + tile.slopeX * 0.5f + tile.slopeY * 0.5f
                    val z01 = tile.baseHeight + tile.slopeX * -0.5f + tile.slopeY * 0.5f

                    // 4 corners in Pixmap coordinates (Y-down!)
                    fun pxX(wx: Float, wy: Float): Int = ((wx - wy) * IsoProjection.HALF_TILE_W - minAbsX).toInt()
                    fun pxY(wx: Float, wy: Float, wz: Float): Int {
                        val absY = -(wx + wy) * IsoProjection.HALF_TILE_H + wz * IsoProjection.ELEV_PX
                        return (pixH - 1 - (absY - minAbsY)).toInt()
                    }

                    val x00 = pxX(tx.toFloat(), ty.toFloat())
                    val y00 = pxY(tx.toFloat(), ty.toFloat(), z00)
                    val x10 = pxX(tx + 1f, ty.toFloat())
                    val y10 = pxY(tx + 1f, ty.toFloat(), z10)
                    val x11 = pxX(tx + 1f, ty + 1f)
                    val y11 = pxY(tx + 1f, ty + 1f, z11)
                    val x01 = pxX(tx.toFloat(), ty + 1f)
                    val y01 = pxY(tx.toFloat(), ty + 1f, z01)

                    val bx10 = x10
                    val by10 = pxY(tx + 1f, ty.toFloat(), skirtBaseZ)
                    val bx11 = x11
                    val by11 = pxY(tx + 1f, ty + 1f, skirtBaseZ)
                    val bx01 = x01
                    val by01 = pxY(tx.toFloat(), ty + 1f, skirtBaseZ)

                    resolveTileColors(tile, tx, ty, topStoneA, topStoneB, leftStone, rightStone, highContrastEdges)

                    // Left visible face (y01 -> y11 down to skirt)
                    pixmap.setColor(cLeft)
                    pixmap.fillTriangle(x01, y01, x11, y11, bx11, by11)
                    pixmap.fillTriangle(x01, y01, bx11, by11, bx01, by01)

                    // Right visible face (y11 -> y10 down to skirt)
                    pixmap.setColor(cRight)
                    pixmap.fillTriangle(x11, y11, x10, y10, bx10, by10)
                    pixmap.fillTriangle(x11, y11, bx10, by10, bx11, by11)

                    // Top face (quad split cleanly along 00 -> 11)
                    pixmap.setColor(cTop)
                    pixmap.fillTriangle(x00, y00, x10, y10, x11, y11)
                    pixmap.fillTriangle(x00, y00, x11, y11, x01, y01)

                    // Crisp 16-bit bevel edge lines
                    pixmap.setColor(cEdge)
                    pixmap.drawLine(x00, y00, x10, y10)
                    pixmap.drawLine(x00, y00, x01, y01)
                    pixmap.drawLine(x10, y10, x11, y11)
                    pixmap.drawLine(x01, y01, x11, y11)
                    if (highContrastEdges) {
                        pixmap.drawLine(x01, y01, bx01, by01)
                        pixmap.drawLine(x10, y10, bx10, by10)
                        pixmap.drawLine(x11, y11, bx11, by11)
                    }
                }
            }
        }
    }

    private fun resolveTileColors(
        tile: CourseTile,
        tx: Int,
        ty: Int,
        topA: Color,
        topB: Color,
        leftBase: Color,
        rightBase: Color,
        highContrast: Boolean,
    ) {
        val checker = ((tx + ty) and 1) == 0
        when (tile.surface) {
            SurfaceType.ICE -> {
                cTop.set(if (checker) 0.72f else 0.62f, 0.94f, 0.99f, 1f)
                cLeft.set(0.18f, 0.48f, 0.66f, 1f)
                cRight.set(0.10f, 0.30f, 0.48f, 1f)
            }
            SurfaceType.MUD -> {
                cTop.set(if (checker) 0.44f else 0.37f, 0.28f, 0.19f, 1f)
                cLeft.set(0.28f, 0.17f, 0.11f, 1f)
                cRight.set(0.19f, 0.11f, 0.07f, 1f)
            }
            SurfaceType.BOOST_PX, SurfaceType.BOOST_PY, SurfaceType.BOOST_NX, SurfaceType.BOOST_NY -> {
                cTop.set(0.08f, 0.78f, 0.88f, 1f)
                cLeft.set(leftBase)
                cRight.set(rightBase)
            }
            SurfaceType.CONVEYOR_PX, SurfaceType.CONVEYOR_PY, SurfaceType.CONVEYOR_NX, SurfaceType.CONVEYOR_NY -> {
                cTop.set(if (checker) 0.35f else 0.27f, 0.42f, 0.54f, 1f)
                cLeft.set(0.18f, 0.23f, 0.32f, 1f)
                cRight.set(0.11f, 0.15f, 0.22f, 1f)
            }
            SurfaceType.SLIME -> {
                cTop.set(if (checker) 0.20f else 0.14f, 0.82f, 0.46f, 1f)
                cLeft.set(0.08f, 0.44f, 0.24f, 1f)
                cRight.set(0.04f, 0.28f, 0.14f, 1f)
            }
            SurfaceType.CATAPULT -> {
                cTop.set(0.95f, 0.64f, 0.10f, 1f)
                cLeft.set(0.55f, 0.32f, 0.05f, 1f)
                cRight.set(0.36f, 0.20f, 0.03f, 1f)
            }
            SurfaceType.CHECKPOINT -> {
                cTop.set(0.22f, 0.84f, 0.96f, 1f)
                cLeft.set(leftBase)
                cRight.set(rightBase)
            }
            SurfaceType.GOAL_PAD -> {
                cTop.set(if (checker) 0.20f else 0.96f, if (checker) 0.83f else 0.68f, if (checker) 0.60f else 0.14f, 1f)
                cLeft.set(0.08f, 0.46f, 0.32f, 1f)
                cRight.set(0.05f, 0.30f, 0.20f, 1f)
            }
            else -> {
                val base = if (checker) topA else topB
                // Subtle directional slope shade boost
                val shade = (1f + tile.slopeX * -0.22f + tile.slopeY * -0.22f).coerceIn(0.76f, 1.18f)
                cTop.set((base.r * shade).coerceIn(0f, 1f), (base.g * shade).coerceIn(0f, 1f), (base.b * shade).coerceIn(0f, 1f), 1f)
                cLeft.set(leftBase)
                cRight.set(rightBase)
            }
        }
        if (highContrast) {
            cEdge.set(0.97f, 0.98f, 1f, 0.92f)
        } else {
            cEdge.set(0.04f, 0.06f, 0.13f, 0.65f)
        }
    }

    fun render(
        batch: SpriteBatch,
        shapes: ShapeRenderer,
        engine: PrismEngine,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        reducedMotion: Boolean,
    ) {
        val course = engine.currentCourse
        ensureBaked(course, engine.settings.highContrastEdges)

        val camCenterX = leftX + worldW * 0.5f
        val camCenterY = bottomY + worldH * 0.62f
        val camWx = engine.camWx
        val camWy = engine.camWy
        val camWz = engine.camWz
        val camAbsX = (camWx - camWy) * IsoProjection.HALF_TILE_W
        val camAbsY = -(camWx + camWy) * IsoProjection.HALF_TILE_H + camWz * IsoProjection.ELEV_PX

        // 1. Cover-aspect backdrop pass
        val bdTex = sprites.backdrops[course.palette.backdropKey] ?: sprites.backdrops.values.first()
        batch.begin()
        val scale = max(worldW / bdTex.width.toFloat(), worldH / bdTex.height.toFloat())
        val drawW = bdTex.width * scale
        val drawH = bdTex.height * scale
        val overhangX = (drawW - worldW) * 0.5f
        val overhangY = (drawH - worldH) * 0.5f
        val parX = ((camWx - camWy) * -1.4f).coerceIn(-overhangX, overhangX)
        val parY = ((camWx + camWy) * 0.8f).coerceIn(-overhangY, overhangY)
        batch.setColor(0.92f, 0.94f, 0.98f, 1f)
        batch.draw(bdTex, leftX + (worldW - drawW) * 0.5f + parX, bottomY + (worldH - drawH) * 0.5f + parY, drawW, drawH)

        // 2. Interleaved static chunks and dynamic crumble bands in exact painter's order
        batch.setColor(1f, 1f, 1f, 1f)
        var batchOpen = true
        val skirtBaseZ = max(0f, course.minCourseZ - 2.6f)
        for (i in renderBands.indices) {
            val band = renderBands[i]
            if (!band.isDynamic) {
                val ch = band.chunk ?: continue
                val sx = camCenterX + ch.minAbsX - camAbsX
                val sy = camCenterY + ch.minAbsY - camAbsY
                if (sx + ch.texture.width < leftX || sx > leftX + worldW || sy + ch.texture.height < bottomY || sy > bottomY + worldH) {
                    continue
                }
                if (!batchOpen) {
                    batch.begin()
                    batch.setColor(1f, 1f, 1f, 1f)
                    batchOpen = true
                }
                batch.draw(ch.texture, sx, sy)
            } else {
                if (batchOpen) {
                    batch.end()
                    batchOpen = false
                }
                GameUiPrimitives.enableAlphaBlend()
                shapes.begin(ShapeRenderer.ShapeType.Filled)
                renderDynamicRowBand(
                    shapes = shapes,
                    engine = engine,
                    yStart = band.yStart,
                    yEnd = band.yEnd,
                    skirtBaseZ = skirtBaseZ,
                    camWx = camWx,
                    camWy = camWy,
                    camWz = camWz,
                    camCenterX = camCenterX,
                    camCenterY = camCenterY,
                    reducedMotion = reducedMotion,
                )
                shapes.end()
            }
        }
        if (batchOpen) {
            batch.end()
        }

        // 3. Moving platforms + animated surface accents + shadows
        GameUiPrimitives.enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        renderMovingPlatforms(shapes, engine, camWx, camWy, camWz, camCenterX, camCenterY)
        renderAnimatedSurfaceMarkers(shapes, engine, camWx, camWy, camWz, camCenterX, camCenterY, reducedMotion)
        renderShadowsAndPlumbLines(shapes, engine, camWx, camWy, camWz, camCenterX, camCenterY)
        shapes.end()

        // 4. Painter-sorted dynamic sprites (Props, Pickups, Enemies, Player Sphere)
        batch.begin()
        renderSortedEntities(batch, engine, camWx, camWy, camWz, camCenterX, camCenterY, reducedMotion)
        batch.end()

        // 5. Sphere aura rings (Shield Prism, Overdrive, Active PULSE grip)
        if (!engine.sphere.shattered && (engine.sphere.hasShield || engine.sphere.shieldTimer > 0f || engine.sphere.overdriveTimer > 0f || engine.sphere.gripPulseTimer > 0f)) {
            GameUiPrimitives.enableAlphaBlend()
            shapes.begin(ShapeRenderer.ShapeType.Line)
            val spScreen = IsoProjection.worldToScreen(engine.sphere.wx, engine.sphere.wy, engine.sphere.wz + 0.35f, camWx, camWy, camWz, camCenterX, camCenterY)
            if (engine.sphere.hasShield || engine.sphere.shieldTimer > 0f) {
                shapes.color = GameUiPalette.ACCENT_SUCCESS
                shapes.circle(spScreen.sx, spScreen.sy, 22f, 24)
            }
            if (engine.sphere.overdriveTimer > 0f) {
                shapes.color = GameUiPalette.ACCENT_WARN
                shapes.circle(spScreen.sx, spScreen.sy, 26f, 24)
            }
            if (engine.sphere.gripPulseTimer > 0f) {
                shapes.color = GameUiPalette.ACCENT_PRIMARY
                shapes.circle(spScreen.sx, spScreen.sy, 20f, 20)
            }
            shapes.end()
        }
    }

    private fun renderDynamicRowBand(
        shapes: ShapeRenderer,
        engine: PrismEngine,
        yStart: Int,
        yEnd: Int,
        skirtBaseZ: Float,
        camWx: Float,
        camWy: Float,
        camWz: Float,
        camCenterX: Float,
        camCenterY: Float,
        reducedMotion: Boolean,
    ) {
        val grid = engine.currentCourse.grid
        val highContrast = engine.settings.highContrastEdges
        CourseRenderPlan.forEachTileInPainterOrder(grid, yStart, yEnd) { tx, ty, tile ->
            if (tile.surface == SurfaceType.CRUMBLE) {
                val st = grid.getCrumbleState(tx, ty)
                if (st != null && st.stage == CrumbleStage.COLLAPSED) return@forEachTileInPainterOrder
                val jitterX = if (st?.stage == CrumbleStage.SHAKING && !reducedMotion) sin(engine.simTime * 55f) * 2.5f else 0f
                val topCol = if (st?.stage == CrumbleStage.SHAKING) scratchColor.set(0.96f, 0.56f, 0.34f, 1f) else scratchColor.set(0.68f, 0.58f, 0.50f, 1f)
                drawIsoBox(
                    shapes, tx.toFloat(), ty.toFloat(), 1f, 1f, tile.baseHeight, skirtBaseZ,
                    camWx, camWy, camWz, camCenterX + jitterX, camCenterY,
                    topCol, cLeft.set(0.40f, 0.32f, 0.28f, 1f), cRight.set(0.26f, 0.20f, 0.18f, 1f),
                )
            } else {
                resolveTileColors(tile, tx, ty, palTopA, palTopB, palLeft, palRight, highContrast)
                drawIsoSlopedTile(
                    shapes, tx.toFloat(), ty.toFloat(), tile, skirtBaseZ,
                    camWx, camWy, camWz, camCenterX, camCenterY,
                    cTop, cLeft, cRight,
                )
            }
        }
    }

    private fun renderMovingPlatforms(
        shapes: ShapeRenderer,
        engine: PrismEngine,
        camWx: Float,
        camWy: Float,
        camWz: Float,
        camCenterX: Float,
        camCenterY: Float,
    ) {
        val grid = engine.currentCourse.grid
        for (i in grid.movingPlatforms.indices) {
            val plat = grid.movingPlatforms[i]
            val off = plat.currentOffset(engine.simTime)
            val px = plat.originTx + off.x
            val py = plat.originTy + off.y
            val pz = plat.baseZ + off.z
            drawIsoBox(
                shapes,
                px,
                py,
                plat.widthTiles.toFloat(),
                plat.lengthTiles.toFloat(),
                pz,
                pz - 0.85f,
                camWx,
                camWy,
                camWz,
                camCenterX,
                camCenterY,
                scratchColor.set(0.95f, 0.72f, 0.28f, 1f),
                cLeft.set(0.56f, 0.38f, 0.12f, 1f),
                cRight.set(0.36f, 0.24f, 0.08f, 1f),
            )
        }
    }

    private fun drawIsoSlopedTile(
        shapes: ShapeRenderer,
        wx: Float,
        wy: Float,
        tile: CourseTile,
        botZ: Float,
        camWx: Float,
        camWy: Float,
        camWz: Float,
        camCenterX: Float,
        camCenterY: Float,
        topCol: Color,
        leftCol: Color,
        rightCol: Color,
    ) {
        fun sx(x: Float, y: Float): Float = camCenterX + (x - y - (camWx - camWy)) * IsoProjection.HALF_TILE_W
        fun sy(x: Float, y: Float, z: Float): Float = camCenterY - (x + y - (camWx + camWy)) * IsoProjection.HALF_TILE_H + (z - camWz) * IsoProjection.ELEV_PX

        val z00 = tile.baseHeight + tile.slopeX * -0.5f + tile.slopeY * -0.5f
        val z10 = tile.baseHeight + tile.slopeX * 0.5f + tile.slopeY * -0.5f
        val z11 = tile.baseHeight + tile.slopeX * 0.5f + tile.slopeY * 0.5f
        val z01 = tile.baseHeight + tile.slopeX * -0.5f + tile.slopeY * 0.5f

        val x00 = sx(wx, wy); val y00 = sy(wx, wy, z00)
        val x10 = sx(wx + 1f, wy); val y10 = sy(wx + 1f, wy, z10)
        val x11 = sx(wx + 1f, wy + 1f); val y11 = sy(wx + 1f, wy + 1f, z11)
        val x01 = sx(wx, wy + 1f); val y01 = sy(wx, wy + 1f, z01)

        val bx10 = x10; val by10 = sy(wx + 1f, wy, botZ)
        val bx11 = x11; val by11 = sy(wx + 1f, wy + 1f, botZ)
        val bx01 = x01; val by01 = sy(wx, wy + 1f, botZ)

        shapes.color = leftCol
        shapes.triangle(x01, y01, x11, y11, bx11, by11)
        shapes.triangle(x01, y01, bx11, by11, bx01, by01)

        shapes.color = rightCol
        shapes.triangle(x11, y11, x10, y10, bx10, by10)
        shapes.triangle(x11, y11, bx10, by10, bx11, by11)

        shapes.color = topCol
        shapes.triangle(x00, y00, x10, y10, x11, y11)
        shapes.triangle(x00, y00, x11, y11, x01, y01)
    }

    private fun drawIsoBox(
        shapes: ShapeRenderer,
        wx: Float,
        wy: Float,
        w: Float,
        l: Float,
        topZ: Float,
        botZ: Float,
        camWx: Float,
        camWy: Float,
        camWz: Float,
        camCenterX: Float,
        camCenterY: Float,
        topCol: Color,
        leftCol: Color,
        rightCol: Color,
    ) {
        fun sx(x: Float, y: Float): Float = camCenterX + (x - y - (camWx - camWy)) * IsoProjection.HALF_TILE_W
        fun sy(x: Float, y: Float, z: Float): Float = camCenterY - (x + y - (camWx + camWy)) * IsoProjection.HALF_TILE_H + (z - camWz) * IsoProjection.ELEV_PX

        val x00 = sx(wx, wy); val y00 = sy(wx, wy, topZ)
        val x10 = sx(wx + w, wy); val y10 = sy(wx + w, wy, topZ)
        val x11 = sx(wx + w, wy + l); val y11 = sy(wx + w, wy + l, topZ)
        val x01 = sx(wx, wy + l); val y01 = sy(wx, wy + l, topZ)

        val bx10 = x10; val by10 = sy(wx + w, wy, botZ)
        val bx11 = x11; val by11 = sy(wx + w, wy + l, botZ)
        val bx01 = x01; val by01 = sy(wx, wy + l, botZ)

        shapes.color = leftCol
        shapes.triangle(x01, y01, x11, y11, bx11, by11)
        shapes.triangle(x01, y01, bx11, by11, bx01, by01)

        shapes.color = rightCol
        shapes.triangle(x11, y11, x10, y10, bx10, by10)
        shapes.triangle(x11, y11, bx10, by10, bx11, by11)

        shapes.color = topCol
        shapes.triangle(x00, y00, x10, y10, x11, y11)
        shapes.triangle(x00, y00, x11, y11, x01, y01)
    }

    private fun renderAnimatedSurfaceMarkers(
        shapes: ShapeRenderer,
        engine: PrismEngine,
        camWx: Float,
        camWy: Float,
        camWz: Float,
        camCenterX: Float,
        camCenterY: Float,
        reducedMotion: Boolean,
    ) {
        val course = engine.currentCourse
        val grid = course.grid
        val phase = if (reducedMotion) 0.5f else (engine.simTime * 2.4f) % 1f

        // Boost chevrons & conveyor stripes
        for (ty in 0 until grid.length) {
            for (tx in 0 until grid.width) {
                val t = grid.getTile(tx, ty)
                val isBoost = t.surface == SurfaceType.BOOST_PX || t.surface == SurfaceType.BOOST_PY || t.surface == SurfaceType.BOOST_NX || t.surface == SurfaceType.BOOST_NY
                val isConv = t.surface == SurfaceType.CONVEYOR_PX || t.surface == SurfaceType.CONVEYOR_PY || t.surface == SurfaceType.CONVEYOR_NX || t.surface == SurfaceType.CONVEYOR_NY
                if (!isBoost && !isConv) continue
                val cx = tx + 0.5f
                val cy = ty + 0.5f
                val sx = camCenterX + (cx - cy - (camWx - camWy)) * IsoProjection.HALF_TILE_W
                val sy = camCenterY - (cx + cy - (camWx + camWy)) * IsoProjection.HALF_TILE_H + (t.baseHeight - camWz) * IsoProjection.ELEV_PX
                val pulse = 0.55f + 0.45f * sin((phase + (tx + ty) * 0.1f) * 6.283f)
                shapes.color = if (isBoost) scratchColor.set(0.95f, 0.99f, 1f, 0.65f * pulse) else scratchColor.set(0.96f, 0.62f, 0.04f, 0.55f * pulse)
                shapes.circle(sx, sy, if (isBoost) 5f else 3.5f, 8)
            }
        }

        // Gust fan airstream streaks
        for (i in course.gustFans.indices) {
            val fan = course.gustFans[i]
            val streakT = if (reducedMotion) 0.5f else ((engine.simTime * 1.8f + i * 0.37f) % 1f)
            for (k in 0 until 3) {
                val frac = (streakT + k * 0.33f) % 1f
                val wx = fan.originX + fan.dirX * fan.lengthTiles * frac
                val wy = fan.originY + fan.dirY * fan.lengthTiles * frac
                val sx = camCenterX + (wx - wy - (camWx - camWy)) * IsoProjection.HALF_TILE_W
                val sy = camCenterY - (wx + wy - (camWx + camWy)) * IsoProjection.HALF_TILE_H + (fan.baseZ + 0.35f - camWz) * IsoProjection.ELEV_PX
                shapes.color = scratchColor.set(0.65f, 0.95f, 1f, 0.55f * (1f - frac))
                shapes.circle(sx, sy, 4.5f, 8)
            }
        }
    }

    private fun renderShadowsAndPlumbLines(
        shapes: ShapeRenderer,
        engine: PrismEngine,
        camWx: Float,
        camWy: Float,
        camWz: Float,
        camCenterX: Float,
        camCenterY: Float,
    ) {
        val grid = engine.currentCourse.grid
        // Player shadow + live plumb-line tick
        val sp = engine.sphere
        if (!sp.shattered) {
            val ground = grid.sampleSurface(sp.wx, sp.wy, engine.simTime)
            if (ground.solid) {
                val heightAbove = max(0f, sp.wz - ground.z)
                val gx = camCenterX + (sp.wx - sp.wy - (camWx - camWy)) * IsoProjection.HALF_TILE_W
                val gy = camCenterY - (sp.wx + sp.wy - (camWx + camWy)) * IsoProjection.HALF_TILE_H + (ground.z - camWz) * IsoProjection.ELEV_PX
                val shadowW = (24f - heightAbove * 2.2f).coerceIn(10f, 24f)
                val shadowH = shadowW * 0.5f
                shapes.color = scratchColor.set(0.03f, 0.05f, 0.10f, (0.55f - heightAbove * 0.06f).coerceIn(0.22f, 0.55f))
                shapes.ellipse(gx - shadowW * 0.5f, gy - shadowH * 0.5f, shadowW, shadowH, 14)

                // Live vertical plumb-line tick when airborne
                if (heightAbove > 0.10f) {
                    val topY = camCenterY - (sp.wx + sp.wy - (camWx + camWy)) * IsoProjection.HALF_TILE_H + (sp.wz - camWz) * IsoProjection.ELEV_PX
                    shapes.color = scratchColor.set(0.13f, 0.83f, 0.93f, 0.78f)
                    shapes.rectLine(gx, gy, gx, topY, 1.8f)
                    shapes.rect(gx - 5f, gy - 1f, 10f, 2f)
                }
            }
        }

        // Enemy contact shadows
        for (i in engine.enemies.indices) {
            val e = engine.enemies[i]
            val gx = camCenterX + (e.wx - e.wy - (camWx - camWy)) * IsoProjection.HALF_TILE_W
            val gy = camCenterY - (e.wx + e.wy - (camWx + camWy)) * IsoProjection.HALF_TILE_H + (e.wz - camWz) * IsoProjection.ELEV_PX
            shapes.color = scratchColor.set(0.03f, 0.05f, 0.10f, 0.48f)
            shapes.ellipse(gx - 11f, gy - 5.5f, 22f, 11f, 12)
        }
    }

    private fun renderSortedEntities(
        batch: SpriteBatch,
        engine: PrismEngine,
        camWx: Float,
        camWy: Float,
        camWz: Float,
        camCenterX: Float,
        camCenterY: Float,
        reducedMotion: Boolean,
    ) {
        val course = engine.currentCourse
        val grid = course.grid
        sortCount = 0

        fun addSlot(kind: Int, index: Int, wx: Float, wy: Float, wz: Float) {
            if (sortCount >= sortPool.size) return
            val s = sortPool[sortCount++]
            s.kind = kind
            s.index = index
            s.wx = wx
            s.wy = wy
            s.wz = wz
            s.depth = wx + wy
        }

        // Pickups
        for (i in engine.pickups.indices) {
            val p = engine.pickups[i]
            if (!p.collected) addSlot(0, i, p.spec.wx, p.spec.wy, p.spec.wz)
        }
        // Enemies
        for (i in engine.enemies.indices) {
            val e = engine.enemies[i]
            addSlot(1, i, e.wx, e.wy, e.wz)
        }
        // Player sphere
        if (!engine.sphere.shattered) {
            addSlot(2, 0, engine.sphere.wx, engine.sphere.wy, engine.sphere.wz)
        }
        // Gust fans
        for (i in course.gustFans.indices) {
            val f = course.gustFans[i]
            addSlot(3, i, f.originX, f.originY, f.baseZ)
        }
        // Tall checkpoint flags & goal beacon sort with dynamic entities
        for (i in course.checkpoints.indices) {
            val cp = course.checkpoints[i]
            addSlot(4, i, cp.wx, cp.wy, cp.wz)
        }
        val goalSample = grid.sampleSurface(course.goalX, course.goalY, engine.simTime)
        addSlot(5, 0, course.goalX, course.goalY, goalSample.z)

        // Draw flat ground catapult plates before sorted vertical entities
        for (ty in 0 until grid.length) {
            for (tx in 0 until grid.width) {
                val tile = grid.getTile(tx, ty)
                if (tile.surface == SurfaceType.CATAPULT) {
                    val cx = tx + 0.5f
                    val cy = ty + 0.5f
                    val sx = camCenterX + (cx - cy - (camWx - camWy)) * IsoProjection.HALF_TILE_W
                    val sy = camCenterY - (cx + cy - (camWx + camWy)) * IsoProjection.HALF_TILE_H + (tile.baseHeight - camWz) * IsoProjection.ELEV_PX
                    batch.draw(sprites.propCatapultPlate, sx - 18f, sy - 14f, 36f, 28f)
                }
            }
        }

        // Insertion sort small pool (zero GC!)
        for (i in 1 until sortCount) {
            val cur = sortPool[i]
            val cDepth = cur.depth
            val cKind = cur.kind
            val cIdx = cur.index
            val cWx = cur.wx
            val cWy = cur.wy
            val cWz = cur.wz
            var j = i - 1
            while (j >= 0 && sortPool[j].depth > cDepth) {
                val dst = sortPool[j + 1]
                val src = sortPool[j]
                dst.depth = src.depth; dst.kind = src.kind; dst.index = src.index
                dst.wx = src.wx; dst.wy = src.wy; dst.wz = src.wz
                j--
            }
            val tgt = sortPool[j + 1]
            tgt.depth = cDepth; tgt.kind = cKind; tgt.index = cIdx
            tgt.wx = cWx; tgt.wy = cWy; tgt.wz = cWz
        }

        for (i in 0 until sortCount) {
            val s = sortPool[i]
            val sx = camCenterX + (s.wx - s.wy - (camWx - camWy)) * IsoProjection.HALF_TILE_W
            val sy = camCenterY - (s.wx + s.wy - (camWx + camWy)) * IsoProjection.HALF_TILE_H + (s.wz - camWz) * IsoProjection.ELEV_PX
            when (s.kind) {
                0 -> {
                    val p: ActivePickup = engine.pickups[s.index]
                    val bob = if (reducedMotion) 0f else sin(engine.simTime * 4f + s.index) * 3.5f
                    val tex = when (p.spec.type) {
                        PickupType.CHRONO_SHARD -> sprites.propChronoShard
                        PickupType.SHIELD_PRISM -> sprites.propShieldPrism
                        PickupType.OVERDRIVE_RING -> sprites.propOverdriveRing
                    }
                    batch.draw(tex, sx - 16f, sy - 8f + bob, 32f, 32f)
                }
                1 -> {
                    val e: ActiveEnemy = engine.enemies[s.index]
                    val tex = when (e.spec.type) {
                        EnemyType.STEEL_RAM -> sprites.enemySteelRam
                        EnemyType.CORROSIVE_SLIME -> if (((engine.simTime * 4f).toInt() and 1) == 0) sprites.enemySlimeA else sprites.enemySlimeB
                        EnemyType.CHASER_ORB -> sprites.enemyChaser
                    }
                    batch.draw(tex, sx - 17f, sy - 2f, 34f, 34f)
                }
                2 -> {
                    val tex = sprites.sphereTexture(engine.settings.selectedSphere)
                    val flash = engine.sphere.shieldTimer > 0f && (((engine.simTime * 16f).toInt() and 1) == 0)
                    if (flash) batch.setColor(0.6f, 1f, 0.9f, 0.7f) else batch.setColor(1f, 1f, 1f, 1f)
                    val size = 32f
                    val rotDeg = if (reducedMotion) 0f else (-engine.sphere.rollAngleRad * 57.2958f) % 360f
                    batch.draw(tex, sx - size * 0.5f, sy - 2f, size * 0.5f, size * 0.5f, size, size, 1f, 1f, rotDeg, 0, 0, tex.width, tex.height, false, false)
                    batch.setColor(1f, 1f, 1f, 1f)
                }
                3 -> {
                    batch.draw(sprites.propGustFan, sx - 18f, sy - 4f, 36f, 36f)
                }
                4 -> {
                    val cp = course.checkpoints[s.index]
                    val active = engine.activeCheckpointIndex >= cp.index
                    batch.setColor(if (active) 0.45f else 1f, 1f, 1f, 1f)
                    batch.draw(sprites.propFlagCheckpoint, sx - 16f, sy - 4f, 32f, 36f)
                    batch.setColor(1f, 1f, 1f, 1f)
                }
                5 -> {
                    val bobGoal = if (reducedMotion) 0f else sin(engine.simTime * 3.5f) * 3f
                    batch.draw(sprites.propGoalBeacon, sx - 20f, sy + bobGoal, 40f, 40f)
                }
            }
        }
    }

    fun disposeChunks() {
        for (c in chunks) {
            c.texture.dispose()
        }
        chunks.clear()
        renderBands.clear()
        bakedCourseIndex = -1
    }

    fun dispose() {
        disposeChunks()
    }
}
