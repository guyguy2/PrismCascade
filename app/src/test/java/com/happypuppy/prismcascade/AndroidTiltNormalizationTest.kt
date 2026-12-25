package com.happypuppy.prismcascade

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidTiltNormalizationTest {
    private fun resolveAppDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (File(cwd, "proguard-rules.pro").exists()) cwd else File(cwd, "app")
    }

    @Test
    fun normalizeTiltHandlesAllFourRotationsAndClampsToUnitRange() {
        val r0 = AndroidPlatformBridge.normalizeTilt(rawX = -4.905f, rawY = 2.4525f, rotationDegrees = 0)
        assertTrue(r0.available)
        assertEquals(0.5f, r0.x, 0.001f)
        assertEquals(-0.25f, r0.y, 0.001f)

        val r90 = AndroidPlatformBridge.normalizeTilt(rawX = -4.905f, rawY = 2.4525f, rotationDegrees = 90)
        assertTrue(r90.available)
        assertEquals(-0.25f, r90.x, 0.001f)
        assertEquals(-0.5f, r90.y, 0.001f)

        val r180 = AndroidPlatformBridge.normalizeTilt(rawX = -4.905f, rawY = 2.4525f, rotationDegrees = 180)
        assertTrue(r180.available)
        assertEquals(-0.5f, r180.x, 0.001f)
        assertEquals(0.25f, r180.y, 0.001f)

        val r270 = AndroidPlatformBridge.normalizeTilt(rawX = -4.905f, rawY = 2.4525f, rotationDegrees = 270)
        assertTrue(r270.available)
        assertEquals(0.25f, r270.x, 0.001f)
        assertEquals(0.5f, r270.y, 0.001f)

        val clamped = AndroidPlatformBridge.normalizeTilt(rawX = -30f, rawY = 30f, rotationDegrees = 0)
        assertEquals(1.0f, clamped.x, 0.001f)
        assertEquals(-1.0f, clamped.y, 0.001f)
    }

    @Test
    fun platformBridgeUsesGdxRotationInsteadOfNonVisualContextDisplay() {
        val src = File(resolveAppDir(), "src/main/java/com/happypuppy/prismcascade/AndroidPlatformBridge.kt").readText()
        assertTrue("F2: AndroidPlatformBridge must read Gdx.input.rotation", src.contains("Gdx.input.rotation"))
        assertFalse("F2: AndroidPlatformBridge must not call context.display on applicationContext", src.contains("context.display"))
        assertFalse("F2: AndroidPlatformBridge must not call deprecated defaultDisplay", src.contains("defaultDisplay"))
    }
}
