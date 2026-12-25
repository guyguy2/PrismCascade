package com.happypuppy.prismcascade

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class R8AndEdgeToEdgeGuardTest {
    private fun resolveAppDir(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return if (File(cwd, "proguard-rules.pro").exists()) cwd else File(cwd, "app")
    }

    @Test
    fun proguardRulesAvoidBlanketLibgdxKeepWildcards() {
        val proguardRules = File(resolveAppDir(), "proguard-rules.pro").readText()
        val activeLines = proguardRules.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .joinToString("\n")

        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.backends.android.**",
            !activeLines.contains("com.badlogic.gdx.backends.android.**"),
        )
        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.graphics.**",
            !activeLines.contains("com.badlogic.gdx.graphics.**"),
        )
        assertTrue(
            "proguard-rules.pro must not keep com.badlogic.gdx.utils.**",
            !activeLines.contains("com.badlogic.gdx.utils.**"),
        )
        assertTrue(
            "proguard-rules.pro must not suppress all libGDX warnings with -dontwarn com.badlogic.gdx.**",
            !activeLines.contains("-dontwarn com.badlogic.gdx.**"),
        )
        assertTrue(
            "proguard-rules.pro must preserve JNI native methods and descriptors",
            activeLines.contains("-keepclasseswithmembernames,includedescriptorclasses") &&
                activeLines.contains("native <methods>;"),
        )
    }

    @Test
    fun api35StylesOmitDeprecatedBarColorsAndUseAlwaysCutout() {
        val stylesV35File = File(resolveAppDir(), "src/main/res/values-v35/styles.xml")
        assertTrue("values-v35/styles.xml must exist", stylesV35File.exists())
        val stylesV35Xml = stylesV35File.readText()

        assertTrue(
            "values-v35/styles.xml must define Theme.PrismCascade",
            stylesV35Xml.contains("Theme.PrismCascade"),
        )
        assertTrue(
            "values-v35/styles.xml must set windowBackground",
            stylesV35Xml.contains("android:windowBackground"),
        )
        assertTrue(
            "values-v35/styles.xml must set always cutout mode",
            stylesV35Xml.contains("always"),
        )
        assertTrue(
            "values-v35/styles.xml must omit deprecated statusBarColor",
            !stylesV35Xml.contains("android:statusBarColor"),
        )
        assertTrue(
            "values-v35/styles.xml must omit deprecated navigationBarColor",
            !stylesV35Xml.contains("android:navigationBarColor"),
        )
    }

    @Test
    fun manifestOmitsInternetAndBuildTargetsApi36OrHigher() {
        val appDir = resolveAppDir()
        val manifestXml = File(appDir, "src/main/AndroidManifest.xml").readText()
        assertTrue(
            "Prism Cascade must remain offline-first with zero INTERNET permission",
            !manifestXml.contains("android.permission.INTERNET"),
        )
        assertTrue(
            "F12: AndroidManifest.xml must declare android:appCategory=\"game\" for Android 16 large screens",
            manifestXml.contains("""android:appCategory="game""""),
        )
        assertTrue(
            "F12: AndroidManifest.xml configChanges must include smallestScreenSize, uiMode, and density",
            manifestXml.contains("smallestScreenSize") &&
                manifestXml.contains("uiMode") &&
                manifestXml.contains("density"),
        )

        val buildGradle = File(appDir, "build.gradle.kts").readText()
        val targetMatch = Regex("""targetSdk\s*=\s*(\d+)""").find(buildGradle)
        assertTrue("targetSdk must be declared in app/build.gradle.kts", targetMatch != null)
        val targetSdk = targetMatch!!.groupValues[1].toInt()
        assertTrue("targetSdk ($targetSdk) must be >= 36", targetSdk >= 36)
    }
}
