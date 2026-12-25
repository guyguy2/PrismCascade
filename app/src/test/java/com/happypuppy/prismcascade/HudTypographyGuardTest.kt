package com.happypuppy.prismcascade

import com.happypuppy.prismcascade.sim.CourseCatalog
import com.happypuppy.prismcascade.sim.SphereType
import com.happypuppy.prismcascade.sim.profile
import com.happypuppy.prismcascade.ui.PrismHudAndModals
import com.happypuppy.prismcascade.ui.PrismUiControls
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test

class HudTypographyGuardTest {
    private data class GlyphMetric(val width: Int, val xOffset: Int, val xAdvance: Int)

    private val repoRoot: File by lazy {
        var dir: File = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = requireNotNull(dir.parentFile)
        }
        dir
    }

    private val glyphs: Map<Int, GlyphMetric> by lazy {
        val fntFile = File(repoRoot, "app/src/main/assets/fonts/arcade_ui.fnt")
        assertTrue("arcade_ui.fnt must exist", fntFile.exists())
        val map = HashMap<Int, GlyphMetric>(128)
        val kvRegex = Regex("""(\w+)=([-0-9]+)""")
        for (line in fntFile.readLines()) {
            if (!line.startsWith("char ")) continue
            val attrs = kvRegex.findAll(line).associate { it.groupValues[1] to it.groupValues[2].toInt() }
            val id = attrs["id"] ?: continue
            map[id] = GlyphMetric(
                width = attrs["width"] ?: 0,
                xOffset = attrs["xoffset"] ?: 0,
                xAdvance = attrs["xadvance"] ?: 0,
            )
        }
        assertTrue("arcade_ui.fnt must declare ASCII glyphs", map.size >= 90)
        map
    }

    private fun measureTextWidth(text: String, scale: Float): Float {
        if (text.isEmpty()) return 0f
        var x = 0
        var maxRight = 0
        for (ch in text) {
            val g = glyphs[ch.code] ?: error("Missing glyph '$ch' (${ch.code}) in arcade_ui.fnt")
            val right = x + g.xOffset + g.width
            if (right > maxRight) maxRight = right
            x += g.xAdvance
        }
        return maxOf(x, maxRight) * scale
    }

    private fun readRateAppSubtitle(): String {
        val stringsFile = File(repoRoot, "app/src/main/res/values/strings.xml")
        assertTrue("strings.xml must exist", stringsFile.exists())
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stringsFile)
        val nodes = doc.getElementsByTagName("string")
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            val name = node.attributes?.getNamedItem("name")?.nodeValue
            if (name == "rate_app_subtitle") return node.textContent.trim()
        }
        error("rate_app_subtitle not found in strings.xml")
    }

    @Test
    fun targetedScalesMeetReadabilityTargets() {
        assertTrue(
            "CourseSelect subtitle scale should be >= 0.42f (11.5 sp)",
            PrismHudAndModals.COURSE_SUBTITLE_TEXT_SCALE >= 0.42f,
        )
        assertTrue(
            "About Rate button scale should be >= 0.50f (13.7 sp)",
            PrismHudAndModals.ABOUT_RATE_BUTTON_TEXT_SCALE >= 0.50f,
        )
        assertTrue(
            "HUD status scale should be >= 0.40f (11.0 sp)",
            PrismHudAndModals.HUD_STATUS_TEXT_SCALE >= 0.40f,
        )
        assertTrue(
            "Title secondary button scale should be in 0.50f..0.52f (13.7-14.3 sp)",
            PrismHudAndModals.TITLE_SECONDARY_BUTTON_TEXT_SCALE in 0.50f..0.52f,
        )
        assertTrue(
            "Settings row scale should be in 0.50f..0.52f (13.7-14.3 sp)",
            PrismHudAndModals.SETTINGS_ROW_TEXT_SCALE in 0.50f..0.52f,
        )
    }

    @Test
    fun hudStatusLineClearsClockForWorstCaseSphereAndBuffs() {
        val worldW = 540f
        val statusLeft = 14f
        val clockCenterX = worldW * 0.62f
        val clockLeft = minOf(
            clockCenterX - measureTextWidth("099.9 s", 0.78f) * 0.5f,
            clockCenterX - measureTextWidth("PRACTICE", 0.56f) * 0.5f,
        )

        for (sphere in SphereType.entries) {
            val prefix = sphere.profile().displayName.substringBefore(' ')
            val worstStatus = "$prefix | SHIELD | BOOST"
            val statusRight = statusLeft + measureTextWidth(worstStatus, PrismHudAndModals.HUD_STATUS_TEXT_SCALE)
            assertTrue(
                "HUD status '$worstStatus' right ($statusRight) must clear clock left ($clockLeft)",
                statusRight + 16f <= clockLeft,
            )
        }
    }

    @Test
    fun courseSelectSubtitlesClearBestTimeOnNarrowestPortraitWidth() {
        val cardW = 504f
        val rowW = cardW - 32f
        val bestW = measureTextWidth("099.9 s", 0.44f)
        val bestLeft = rowW - 14f - bestW
        val subLeft = 14f

        for (course in CourseCatalog.courses) {
            val sub = "${course.subtitle} | PAR ${course.parSeconds.toInt()}s"
            val subRight = subLeft + measureTextWidth(sub, PrismHudAndModals.COURSE_SUBTITLE_TEXT_SCALE)
            assertTrue(
                "Course ${course.number} subtitle '$sub' right ($subRight) must clear best time left ($bestLeft)",
                subRight + 8f <= bestLeft,
            )
        }
    }

    @Test
    fun aboutRateTitleAndSettingsLabelsFitWithinButtonsWithMargin() {
        val rateLabel = readRateAppSubtitle().uppercase()
        val rateBtnW = 464f - 48f
        val rateTextW = measureTextWidth(rateLabel, PrismHudAndModals.ABOUT_RATE_BUTTON_TEXT_SCALE)
        assertTrue(
            "About Rate button text '$rateLabel' ($rateTextW) must fit inside $rateBtnW with margin",
            rateTextW + 24f <= rateBtnW,
        )

        val titleInnerW = 464f - 40f
        val titleColW = (titleInnerW - 12f) * 0.5f
        val titleScale = PrismHudAndModals.TITLE_SECONDARY_BUTTON_TEXT_SCALE
        assertTrue(measureTextWidth("SPHERE HANGAR", titleScale) + 24f <= titleColW)
        assertTrue(measureTextWidth("SETTINGS", titleScale) + 24f <= titleColW)
        assertTrue(measureTextWidth("ABOUT PRISM CASCADE", titleScale) + 24f <= titleInnerW)

        val settingsInnerW = 504f - 36f
        val settingsScale = PrismHudAndModals.SETTINGS_ROW_TEXT_SCALE
        val steeringW = measureTextWidth("STEERING MODE", settingsScale) + measureTextWidth("VIRTUAL STICK", settingsScale)
        assertTrue("STEERING MODE + VIRTUAL STICK ($steeringW) must leave clear gap", steeringW + 60f <= settingsInnerW - 28f)
        val highContrastW = measureTextWidth("HIGH-CONTRAST EDGES", settingsScale) + measureTextWidth("OFF", settingsScale)
        assertTrue("HIGH-CONTRAST EDGES + OFF ($highContrastW) must leave clear gap", highContrastW + 60f <= settingsInnerW - 28f)
        assertTrue(measureTextWidth("TRACKBALL SENS", settingsScale) + 24f <= settingsInnerW - PrismUiControls.STEPPER_GROUP_W - 14f)
        assertTrue(measureTextWidth("1.8x", settingsScale) + 12f <= PrismUiControls.STEPPER_GROUP_W - PrismUiControls.STEPPER_W * 2f)
        assertTrue(measureTextWidth("RECALIBRATE TILT BASELINE", settingsScale) + 24f <= settingsInnerW)
        val halfResetW = (settingsInnerW - 12f) * 0.5f
        assertTrue(measureTextWidth("CONFIRM RESET", settingsScale) + 24f <= halfResetW)
        assertTrue(measureTextWidth("RESET ALL RECORDS", settingsScale) + 24f <= settingsInnerW)
    }
}
