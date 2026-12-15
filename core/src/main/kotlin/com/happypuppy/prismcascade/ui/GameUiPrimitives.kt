package com.happypuppy.prismcascade.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer

object GameUiPalette {
    val BG_CANVAS: Color = Color.valueOf("0B1020")
    val SURFACE_HUD: Color = Color(0.067f, 0.094f, 0.173f, 0.95f)
    val SURFACE_CARD: Color = Color(0.067f, 0.094f, 0.173f, 0.96f)
    val SURFACE_ELEVATED: Color = Color.valueOf("18223D")
    val BORDER_SUBTLE: Color = Color.valueOf("2B3A5C")
    val SCRIM_MODAL: Color = Color(0.027f, 0.043f, 0.086f, 0.72f)

    val TEXT_PRIMARY: Color = Color.valueOf("F8FAFC")
    val TEXT_SECONDARY: Color = Color.valueOf("94A3B8")

    val ACCENT_PRIMARY: Color = Color.valueOf("22D3EE")
    val ACCENT_WARN: Color = Color.valueOf("F59E0B")
    val ACCENT_DANGER: Color = Color.valueOf("FB7185")
    val ACCENT_SUCCESS: Color = Color.valueOf("34D399")
}

data class HitRect(
    var x: Float = 0f,
    var y: Float = 0f,
    var w: Float = 0f,
    var h: Float = 0f,
) {
    fun set(nx: Float, ny: Float, nw: Float, nh: Float): HitRect {
        x = nx
        y = ny
        w = nw
        h = nh
        return this
    }

    fun contains(px: Float, py: Float): Boolean =
        px >= x && px <= x + w && py >= y && py <= y + h
}

object GameUiPrimitives {
    fun enableAlphaBlend() {
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
    }

    fun drawRoundedRectFilled(
        shapes: ShapeRenderer,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        radius: Float,
        color: Color,
    ) {
        val r = radius.coerceAtMost(minOf(w, h) * 0.5f)
        shapes.color = color
        shapes.rect(x + r, y, w - 2f * r, h)
        shapes.rect(x, y + r, r, h - 2f * r)
        shapes.rect(x + w - r, y + r, r, h - 2f * r)
        shapes.arc(x + r, y + r, r, 180f, 90f, 10)
        shapes.arc(x + w - r, y + r, r, 270f, 90f, 10)
        shapes.arc(x + w - r, y + h - r, r, 0f, 90f, 10)
        shapes.arc(x + r, y + h - r, r, 90f, 90f, 10)
    }

    fun drawCard(
        shapes: ShapeRenderer,
        rect: HitRect,
        fill: Color = GameUiPalette.SURFACE_CARD,
        border: Color = GameUiPalette.BORDER_SUBTLE,
        radius: Float = 16f,
        borderWidth: Float = 2f,
    ) {
        drawRoundedRectFilled(shapes, rect.x - borderWidth, rect.y - borderWidth, rect.w + borderWidth * 2f, rect.h + borderWidth * 2f, radius + borderWidth, border)
        drawRoundedRectFilled(shapes, rect.x, rect.y, rect.w, rect.h, radius, fill)
    }

    fun drawModalBackdropAndCard(
        shapes: ShapeRenderer,
        leftX: Float,
        bottomY: Float,
        worldW: Float,
        worldH: Float,
        card: HitRect,
        accentBorder: Color = GameUiPalette.ACCENT_PRIMARY,
    ) {
        enableAlphaBlend()
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = GameUiPalette.SCRIM_MODAL
        shapes.rect(leftX, bottomY, worldW, worldH)
        drawCard(shapes, card, GameUiPalette.SURFACE_CARD, accentBorder, radius = 16f, borderWidth = 2f)
        shapes.end()
    }

    fun drawButtonFilled(
        shapes: ShapeRenderer,
        rect: HitRect,
        bg: Color,
        border: Color? = null,
        radius: Float = 12f,
    ) {
        if (border != null) {
            drawRoundedRectFilled(shapes, rect.x - 1.5f, rect.y - 1.5f, rect.w + 3f, rect.h + 3f, radius + 1.5f, border)
        }
        drawRoundedRectFilled(shapes, rect.x, rect.y, rect.w, rect.h, radius, bg)
    }

    fun drawCenteredText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        centerX: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale)
        font.color = color
        layout.setText(font, text)
        font.draw(batch, layout, centerX - layout.width * 0.5f, centerY + layout.height * 0.5f)
    }

    fun drawLeftText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        leftX: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale)
        font.color = color
        layout.setText(font, text)
        font.draw(batch, layout, leftX, centerY + layout.height * 0.5f)
    }

    fun drawRightText(
        batch: SpriteBatch,
        font: BitmapFont,
        layout: GlyphLayout,
        text: String,
        rightX: Float,
        centerY: Float,
        scale: Float = 1f,
        color: Color = GameUiPalette.TEXT_PRIMARY,
    ) {
        font.data.setScale(scale)
        font.color = color
        layout.setText(font, text)
        font.draw(batch, layout, rightX - layout.width, centerY + layout.height * 0.5f)
    }
}
