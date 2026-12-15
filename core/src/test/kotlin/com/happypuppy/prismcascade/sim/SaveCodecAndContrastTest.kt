package com.happypuppy.prismcascade.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveCodecAndContrastTest {

    @Test
    fun saveBundleRoundTripsAllSettingsAndRecords() {
        val original = SaveBundle(
            settings = GameSettings(
                soundEnabled = false,
                musicEnabled = true,
                hapticsEnabled = false,
                reducedMotion = true,
                highContrastEdges = true,
                controlMode = ControlMode.TILT,
                trackballSensitivity = 1.45f,
                leftHandedHud = true,
                selectedSphere = SphereType.MAGNETITE_HEAVY,
            ),
            records = PlayerRecords(
                bestGauntletScore = 24750,
                highestCourseUnlocked = 5,
                courseBestTimes = floatArrayOf(28.42f, 36.10f, 44.00f, 0f, 0f, 0f),
                courseStars = intArrayOf(3, 3, 2, 0, 0, 0),
            ),
        )
        val encoded = PrismSaveCodec.encode(original)
        val decoded = PrismSaveCodec.decode(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun corruptOrBlankSavePayloadsRecoverSafelyWithDefaults() {
        val empty = PrismSaveCodec.decode("")
        assertEquals(SaveBundle(), empty)

        val garbage = PrismSaveCodec.decode("v=99;ctrl=UNKNOWN;sph=BAD;sens=9999;score=-50;times=nan,bad;stars=9,-1")
        assertEquals(ControlMode.TRACKBALL, garbage.settings.controlMode)
        assertEquals(SphereType.COBALT_CORE, garbage.settings.selectedSphere)
        assertEquals(1.8f, garbage.settings.trackballSensitivity, 0.001f)
        assertEquals(0, garbage.records.bestGauntletScore)
        assertEquals(3, garbage.records.courseStars[0])
        assertEquals(0, garbage.records.courseStars[1])
        assertFalse(garbage.records.isSphereUnlocked(SphereType.AERO_BRASS))
    }

    @Test
    fun optionADarkFirstTokensMeetWcagContrastTargets() {
        val surfaceHud = "#11182C"
        val bgCanvas = "#0B1020"
        val textPrimary = "#F8FAFC"
        val textSecondary = "#94A3B8"
        val accentPrimary = "#22D3EE"
        val accentWarn = "#F59E0B"
        val accentDanger = "#FB7185"
        val accentSuccess = "#34D399"

        // Text >= 4.5:1
        assertTrue(WcagContrast.contrastRatio(textPrimary, surfaceHud) >= 12.0)
        assertTrue(WcagContrast.contrastRatio(textSecondary, surfaceHud) >= 5.5)
        assertTrue(WcagContrast.contrastRatio(textPrimary, bgCanvas) >= 14.0)

        // Accents / UI chrome >= 3.0:1 (actually >= 5.0:1 on #11182C)
        assertTrue(WcagContrast.contrastRatio(accentPrimary, surfaceHud) >= 7.0)
        assertTrue(WcagContrast.contrastRatio(accentWarn, surfaceHud) >= 6.0)
        assertTrue(WcagContrast.contrastRatio(accentDanger, surfaceHud) >= 5.0)
        assertTrue(WcagContrast.contrastRatio(accentSuccess, surfaceHud) >= 7.0)
    }

    @Test
    fun lockedSphereInSaveFallsBackToCobaltCoreSafely() {
        val raw = "v=1;sph=AERO_BRASS;stars=1,0,0,0,0,0"
        val decoded = PrismSaveCodec.decode(raw)
        assertEquals(SphereType.COBALT_CORE, decoded.settings.selectedSphere)
    }

    @Test
    fun resetRecordsClearsScoresAndResetsSelectedSphere() {
        val engine = PrismEngine(
            SaveBundle(
                settings = GameSettings(selectedSphere = SphereType.AERO_BRASS),
                records = PlayerRecords(bestGauntletScore = 15000, highestCourseUnlocked = 6, courseStars = intArrayOf(3, 3, 3, 3, 2, 1)),
            )
        )
        val reset = engine.resetRecords()
        assertEquals(0, reset.records.bestGauntletScore)
        assertEquals(1, reset.records.highestCourseUnlocked)
        assertEquals(SphereType.COBALT_CORE, reset.settings.selectedSphere)
    }
}
