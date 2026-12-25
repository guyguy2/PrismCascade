package com.happypuppy.prismcascade

import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherIconAssetTest {
    private val repoRoot: File by lazy {
        var dir: File = File(requireNotNull(System.getProperty("user.dir"))).canonicalFile
        while (dir.parentFile != null && !File(dir, "settings.gradle.kts").exists()) {
            dir = requireNotNull(dir.parentFile)
        }
        dir
    }

    private val appDir: File get() = File(repoRoot, "app")
    private val resDir: File get() = File(appDir, "src/main/res")

    @Test
    fun storeIcon512IsOpaqueRgbPngUnderOneMegabyte() {
        val iconFile = File(repoRoot, "docs/store-assets/icon_512.png")
        assertTrue("docs/store-assets/icon_512.png must exist", iconFile.exists())
        assertTrue("icon_512.png exceeds 1 MB limit (${iconFile.length()} bytes)", iconFile.length() <= 1_048_576L)
        assertOpaqueRgbPng(iconFile, expectedWidth = 512, expectedHeight = 512)
    }

    @Test
    fun iosIcon1024IsOpaqueRgbPng() {
        val iconFile = File(repoRoot, "ios/data/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png")
        assertTrue("AppIcon-1024.png must exist", iconFile.exists())
        assertOpaqueRgbPng(iconFile, expectedWidth = 1024, expectedHeight = 1024)
    }

    @Test
    fun adaptiveLauncherIconsWireAllThreeLayersAndDensityMipmaps() {
        for (fileName in listOf("ic_launcher.xml", "ic_launcher_round.xml")) {
            val xml = File(resDir, "mipmap-anydpi/$fileName").readText()
            assertTrue("$fileName must reference @drawable/ic_launcher_background", xml.contains("@drawable/ic_launcher_background"))
            assertTrue("$fileName must reference @mipmap/ic_launcher_foreground", xml.contains("@mipmap/ic_launcher_foreground"))
            assertTrue("$fileName must reference @drawable/ic_launcher_monochrome", xml.contains("@drawable/ic_launcher_monochrome"))
        }

        val expectedDensities = listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
        for (bucket in expectedDensities) {
            val fgFile = File(resDir, "mipmap-$bucket/ic_launcher_foreground.webp")
            assertTrue("Missing $bucket foreground mipmap: ${fgFile.path}", fgFile.exists())
            assertTrue("Foreground mipmap must be non-empty: ${fgFile.path}", fgFile.length() > 1_000L)
        }

        assertFalse(
            "Legacy flat vector drawable/ic_launcher_foreground.xml should be removed",
            File(resDir, "drawable/ic_launcher_foreground.xml").exists(),
        )
    }

    @Test
    fun backgroundAndMonochromeVectorsUse108dpViewportAndSplashWiresForeground() {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        for (name in listOf("ic_launcher_background.xml", "ic_launcher_monochrome.xml")) {
            val doc = factory.newDocumentBuilder().parse(File(resDir, "drawable/$name"))
            val root = doc.documentElement
            assertEquals("$name root tag", "vector", root.tagName)
            assertEquals("$name viewportWidth", "108", root.getAttributeNS(ANDROID_NS, "viewportWidth"))
            assertEquals("$name viewportHeight", "108", root.getAttributeNS(ANDROID_NS, "viewportHeight"))
        }

        val splashFile = File(resDir, "drawable/ic_splash.xml")
        assertTrue("ic_splash.xml must exist", splashFile.exists())
        val splashXml = splashFile.readText()
        assertTrue(
            "ic_splash.xml must reference @mipmap/ic_launcher_foreground",
            splashXml.contains("@mipmap/ic_launcher_foreground"),
        )
        assertTrue(
            "ic_splash.xml should keep 108dp sizing for Android 12+ splash safe zone",
            splashXml.contains("""android:width="108dp"""") && splashXml.contains("""android:height="108dp""""),
        )
    }

    @Test
    fun monochromeGeometryUsesSingleWhiteFillWithin66dpSafeZone() {
        val monoFile = File(resDir, "drawable/ic_launcher_monochrome.xml")
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val root = factory.newDocumentBuilder().parse(monoFile).documentElement
        val safeRadius = 33.0 // 66dp diameter centered inside 108dp canvas

        var maxRadius = 0.0
        var worstPoint = ""
        var vertexCount = 0

        val children = root.childNodes
        for (idx in 0 until children.length) {
            val node = children.item(idx) as? org.w3c.dom.Element ?: continue
            if (node.tagName != "path") continue

            val fill = node.getAttributeNS(ANDROID_NS, "fillColor")
            assertEquals("Monochrome paths must use single solid #FFFFFF fill", "#FFFFFF", fill.uppercase())

            val d = node.getAttributeNS(ANDROID_NS, "pathData")
            val tokens = PATH_TOKEN_REGEX.findAll(d).map { it.value }.toList()
            var i = 0
            var cmd = ""
            while (i < tokens.size) {
                val tok = tokens[i]
                if (tok.length == 1 && tok[0].isLetter()) {
                    cmd = tok
                    i++
                    continue
                }
                when (cmd) {
                    "M", "L", "T" -> {
                        val x = tokens[i].toDouble()
                        val y = tokens[i + 1].toDouble()
                        val r = hypot(x - 54.0, y - 54.0)
                        if (r > maxRadius) {
                            maxRadius = r
                            worstPoint = "($x, $y)"
                        }
                        vertexCount++
                        i += 2
                    }

                    "A" -> {
                        val x = tokens[i + 5].toDouble()
                        val y = tokens[i + 6].toDouble()
                        val r = hypot(x - 54.0, y - 54.0)
                        if (r > maxRadius) {
                            maxRadius = r
                            worstPoint = "($x, $y)"
                        }
                        vertexCount++
                        i += 7
                    }

                    else -> i++
                }
            }
        }

        assertTrue("ic_launcher_monochrome.xml must contain vector vertices", vertexCount > 0)
        assertTrue(
            "Monochrome vertex $worstPoint exceeds 66dp safe zone (r=${"%.2f".format(maxRadius)} > $safeRadius)",
            maxRadius <= safeRadius,
        )
        assertTrue(
            "Monochrome silhouette appears unexpectedly small (maxRadius=${"%.2f".format(maxRadius)})",
            maxRadius >= 26.0,
        )
    }

    @Test
    fun manifestAndThemesWireLauncherAndSplashResources() {
        val manifest = File(appDir, "src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("""android:icon="@mipmap/ic_launcher""""))
        assertTrue(manifest.contains("""android:roundIcon="@mipmap/ic_launcher_round""""))

        for (stylesPath in listOf("values/styles.xml", "values-v31/styles.xml")) {
            val stylesXml = File(resDir, stylesPath).readText()
            assertTrue(
                "$stylesPath must wire windowSplashScreenAnimatedIcon to @drawable/ic_splash",
                stylesXml.contains("@drawable/ic_splash"),
            )
        }
    }

    @Test
    fun splashBrandingUsesSingleHighContrastAssetForDarkCanvas() {
        val defaultBranding = File(resDir, "drawable-xxxhdpi/splash_branding_happy_puppy.webp")
        val nightBranding = File(resDir, "drawable-night-xxxhdpi/splash_branding_happy_puppy.webp")
        assertTrue("Default splash branding asset must exist", defaultBranding.exists())
        assertFalse(
            "F13: Redundant drawable-night-xxxhdpi splash branding must be removed after unifying to dark-canvas asset",
            nightBranding.exists(),
        )
        val bytes = defaultBranding.readBytes()
        assertTrue("Splash branding must be a valid RIFF/WEBP image", bytes.size > 1000 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP")
        val sha256 = java.security.MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }
        assertEquals(
            "F13: Default splash branding must use the light-on-dark wordmark for #0B1020 canvas",
            "8ae209d6abee553724c96cb7c361c99a2e4c26245345eb941a2712500c600d7a",
            sha256,
        )
    }

    private fun assertOpaqueRgbPng(file: File, expectedWidth: Int, expectedHeight: Int) {
        DataInputStream(FileInputStream(file)).use { input ->
            val signature = ByteArray(8)
            input.readFully(signature)
            val expectedSig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            assertTrue("${file.name} must have PNG magic signature", signature.contentEquals(expectedSig))

            val ihdrLength = input.readInt()
            assertEquals("${file.name} IHDR chunk length must be 13", 13, ihdrLength)
            val chunkType = ByteArray(4)
            input.readFully(chunkType)
            assertEquals("IHDR", String(chunkType, Charsets.US_ASCII))

            val width = input.readInt()
            val height = input.readInt()
            val bitDepth = input.readUnsignedByte()
            val colorType = input.readUnsignedByte()

            assertEquals("${file.name} width", expectedWidth, width)
            assertEquals("${file.name} height", expectedHeight, height)
            assertEquals("${file.name} bit depth", 8, bitDepth)
            assertEquals("${file.name} must be opaque RGB (colorType=2, no alpha)", 2, colorType)
        }
    }

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
        val PATH_TOKEN_REGEX = Regex("[A-Za-z]|[-+]?\\d*\\.?\\d+")
    }
}
