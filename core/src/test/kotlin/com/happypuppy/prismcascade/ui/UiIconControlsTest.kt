package com.happypuppy.prismcascade.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UiIconControlsTest {
    @Test
    fun allControlsMeetTouchFloorAndHaveAccessibleDescriptions() {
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
        val minusX = innerW - 172f
        val minusRight = minusX + PrismUiControls.STEPPER_W
        val plusX = innerW - PrismUiControls.STEPPER_W
        val gap = plusX - minusRight
        assertTrue("Sensitivity stepper gap $gap must leave room for readout (>= 60u)", gap >= 60f)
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
