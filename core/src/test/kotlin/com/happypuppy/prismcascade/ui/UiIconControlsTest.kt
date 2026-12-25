package com.happypuppy.prismcascade.ui

import com.happypuppy.prismcascade.sim.ControlMode
import com.happypuppy.prismcascade.sim.GameMode
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiIconControlsTest {
    @Test
    fun allControlsMeet64uPhysicalTouchFloorAndHaveAccessibleDescriptions() {
        assertTrue("F11: MIN_TOUCH_SIZE must be >= 64u (>= 48dp on Pixel_10)", PrismUiControls.MIN_TOUCH_SIZE >= 64f)
        val ids = HashSet<String>()
        for (c in PrismUiControls.all) {
            assertTrue("Duplicate control id: ${c.id}", ids.add(c.id))
            assertTrue("Blank contentDescription for ${c.id}", c.contentDescription.isNotBlank())
            assertTrue("${c.id} minW ${c.minW} < ${PrismUiControls.MIN_TOUCH_SIZE}", c.minW >= PrismUiControls.MIN_TOUCH_SIZE)
            assertTrue("${c.id} minH ${c.minH} < ${PrismUiControls.MIN_TOUCH_SIZE}", c.minH >= PrismUiControls.MIN_TOUCH_SIZE)
        }
    }

    @Test
    fun stepperButtonsHaveClearGapForSensitivityValue() {
        val innerW = 504f - 36f
        val minusX = innerW - PrismUiControls.STEPPER_GROUP_W
        val minusRight = minusX + PrismUiControls.STEPPER_W
        val plusX = innerW - PrismUiControls.STEPPER_W
        val gap = plusX - minusRight
        assertTrue("Sensitivity stepper gap $gap must leave room for readout (>= 60u)", gap >= 60f)
    }

    @Test
    fun practiceTiltHudHasZeroOverlapAcrossHandednessAndViewports() {
        val viewports = listOf(
            Triple(0f, 540f, 960f),   // 16:9 compact portrait
            Triple(0f, 540f, 1212f),  // Pixel_10 20:9
            Triple(-90f, 720f, 960f), // 4:3 iPad
        )
        for ((leftX, worldW, worldH) in viewports) {
            for (leftHanded in listOf(false, true)) {
                val layout = PrismUiControls.computePlayingHudLayout(
                    leftX = leftX,
                    bottomY = 0f,
                    worldW = worldW,
                    worldH = worldH,
                    safeTop = 48f,
                    safeBottom = 30f,
                    mode = GameMode.PRACTICE,
                    controlMode = ControlMode.TILT,
                    leftHandedHud = leftHanded,
                )
                val controls = listOf(
                    "pause" to layout.pauseBtn,
                    "resetCp" to layout.resetCpBtn,
                    "recalibrate" to layout.recalibrateBtn,
                    "pulse" to layout.pulseBtn,
                )
                for ((name, rect) in controls) {
                    assertTrue("F11: $name width ${rect.w} < 64u", rect.w >= 64f)
                    assertTrue("F11: $name height ${rect.h} < 64u", rect.h >= 64f)
                }
                for (i in controls.indices) {
                    for (j in i + 1 until controls.size) {
                        assertFalse(
                            "F10: ${controls[i].first} and ${controls[j].first} overlap (leftHanded=$leftHanded, world=${worldW}x$worldH)",
                            controls[i].second.intersects(controls[j].second),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun settingsLayoutKeepsAll64uControlsNonOverlappingInsideCard() {
        val viewports = listOf(
            Triple(0f, 540f, 960f),   // 16:9 shortest portrait
            Triple(0f, 540f, 1212f),  // Pixel_10 20:9
            Triple(-90f, 720f, 960f), // 4:3 iPad
        )
        for ((leftX, worldW, worldH) in viewports) {
            for (confirming in listOf(false, true)) {
                val sl = PrismUiControls.computeSettingsLayout(
                    leftX = leftX,
                    bottomY = 0f,
                    worldW = worldW,
                    worldH = worldH,
                    safeTop = 48f,
                    safeBottom = 30f,
                    confirmingReset = confirming,
                )
                val controls = buildList {
                    add("back" to sl.backBtn)
                    add("sound" to sl.soundBtn)
                    add("music" to sl.musicBtn)
                    add("haptics" to sl.hapticsBtn)
                    add("ctrl" to sl.ctrlBtn)
                    add("sensMinus" to sl.sensMinusBtn)
                    add("sensPlus" to sl.sensPlusBtn)
                    add("leftHand" to sl.leftHandBtn)
                    add("recalibrate" to sl.recalibrateBtn)
                    add("reducedMotion" to sl.reducedMotionBtn)
                    add("highContrast" to sl.highContrastBtn)
                    add("reset" to sl.resetBtn)
                    if (confirming) add("resetCancel" to sl.resetCancelBtn)
                }
                for ((name, r) in controls) {
                    assertTrue("F11: settings.$name w=${r.w} < 64u", r.w >= 64f)
                    assertTrue("F11: settings.$name h=${r.h} < 64u", r.h >= 64f)
                    assertTrue("settings.$name left inside card", r.x >= sl.card.x)
                    assertTrue("settings.$name right inside card", r.x + r.w <= sl.card.x + sl.card.w + 0.01f)
                    assertTrue("settings.$name bottom (${r.y}) inside card (${sl.card.y})", r.y >= sl.card.y)
                    assertTrue("settings.$name top inside card", r.y + r.h <= sl.card.y + sl.card.h + 0.01f)
                }
                for (i in controls.indices) {
                    for (j in i + 1 until controls.size) {
                        assertFalse(
                            "Settings ${controls[i].first} overlaps ${controls[j].first} on ${worldW}x$worldH",
                            controls[i].second.intersects(controls[j].second),
                        )
                    }
                }
            }
        }
    }

    @Test
    fun pureControlRegistryHasZeroFrameworkImports() {
        val candidates = listOf(
            File("src/main/kotlin/com/happypuppy/prismcascade/ui/PrismUiControls.kt"),
            File("core/src/main/kotlin/com/happypuppy/prismcascade/ui/PrismUiControls.kt"),
        )
        val src = (candidates.firstOrNull { it.exists() } ?: error("PrismUiControls.kt not found")).readText()
        assertFalse(src.contains("import com.badlogic.gdx."))
        assertFalse(src.contains("import android."))
        assertFalse(src.contains("import androidx."))
    }
}
