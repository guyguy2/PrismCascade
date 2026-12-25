package com.happypuppy.prismcascade.render

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseRendererLifecycleGuardTest {
    private fun resolveCoreSource(relativePath: String): File {
        val candidates = listOf(
            File("src/main/kotlin/com/happypuppy/prismcascade/$relativePath"),
            File("core/src/main/kotlin/com/happypuppy/prismcascade/$relativePath"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate $relativePath from ${System.getProperty("user.dir")}")
    }

    @Test
    fun terrainChunksUseManagedTextureDataForEglContextRecovery() {
        val src = resolveCoreSource("render/IsoCourseRenderer.kt").readText()
        assertFalse(
            "F7: IsoCourseRenderer must not create unmanaged Texture(pixmap) chunks",
            src.contains("Texture(pixmap)"),
        )
        assertTrue(
            "F7: IsoCourseRenderer must implement TextureData with isManaged() = true",
            src.contains("TextureData") && src.contains("override fun isManaged(): Boolean = true"),
        )
    }

    @Test
    fun initialCoursePreBakesDuringCreateBeforeSplashReveal() {
        val src = resolveCoreSource("PrismCascadeGdxGame.kt").readText()
        val createIdx = src.indexOf("override fun create()")
        val renderIdx = src.indexOf("override fun render()")
        assertTrue("Expected create() before render()", createIdx in 0 until renderIdx)
        val createBody = src.substring(createIdx, renderIdx)
        assertTrue(
            "F8: create() must call courseRenderer.ensureBaked(...) to avoid hitching splash reveal",
            createBody.contains("courseRenderer.ensureBaked("),
        )
    }

    @Test
    fun tallPropsSortWithDynamicEntitiesInPainterPool() {
        val src = resolveCoreSource("render/IsoCourseRenderer.kt").readText()
        assertTrue(
            "F9: Checkpoint flags and goal beacon must be inserted into sortPool for painter depth sorting",
            src.contains("propFlagCheckpoint") &&
                src.contains("propGoalBeacon") &&
                src.indexOf("for (i in 1 until sortCount)") < src.indexOf("sprites.propFlagCheckpoint") &&
                src.indexOf("for (i in 1 until sortCount)") < src.indexOf("sprites.propGoalBeacon"),
        )
    }
}
