package com.happypuppy.prismcascade.sim

import com.happypuppy.prismcascade.PreferencesStore
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class GameSettings(
    val soundEnabled: Boolean = true,
    val musicEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val highContrastEdges: Boolean = false,
    val controlMode: ControlMode = ControlMode.TRACKBALL,
    val trackballSensitivity: Float = 1.0f,
    val leftHandedHud: Boolean = false,
    val selectedSphere: SphereType = SphereType.COBALT_CORE,
)

data class PlayerRecords(
    val bestGauntletScore: Int = 0,
    val highestCourseUnlocked: Int = 1, // 1..6
    val courseBestTimes: FloatArray = FloatArray(CourseCatalog.COURSE_COUNT) { 0f },
    val courseStars: IntArray = IntArray(CourseCatalog.COURSE_COUNT) { 0 },
) {
    val totalStars: Int
        get() = courseStars.sum()

    fun isSphereUnlocked(type: SphereType): Boolean = totalStars >= type.profile().unlockStars

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PlayerRecords) return false
        return bestGauntletScore == other.bestGauntletScore &&
            highestCourseUnlocked == other.highestCourseUnlocked &&
            courseBestTimes.contentEquals(other.courseBestTimes) &&
            courseStars.contentEquals(other.courseStars)
    }

    override fun hashCode(): Int {
        var result = bestGauntletScore
        result = 31 * result + highestCourseUnlocked
        result = 31 * result + courseBestTimes.contentHashCode()
        result = 31 * result + courseStars.contentHashCode()
        return result
    }
}

data class SaveBundle(
    val settings: GameSettings = GameSettings(),
    val records: PlayerRecords = PlayerRecords(),
)

object PrismSaveCodec {
    private const val KEY_PAYLOAD = "prism_save_v1"

    fun encode(bundle: SaveBundle): String {
        val s = bundle.settings
        val r = bundle.records
        val timesStr = r.courseBestTimes.joinToString(",") {
            val hundredths = (it * 100f).roundToInt()
            "${hundredths / 100}.${(hundredths % 100).toString().padStart(2, '0')}"
        }
        val starsStr = r.courseStars.joinToString(",") { it.coerceIn(0, 3).toString() }
        val sensPct = (s.trackballSensitivity.coerceIn(0.6f, 1.8f) * 100f).roundToInt()
        return listOf(
            "v=1",
            "snd=${if (s.soundEnabled) 1 else 0}",
            "mus=${if (s.musicEnabled) 1 else 0}",
            "hap=${if (s.hapticsEnabled) 1 else 0}",
            "rm=${if (s.reducedMotion) 1 else 0}",
            "hc=${if (s.highContrastEdges) 1 else 0}",
            "ctrl=${s.controlMode.name}",
            "sens=$sensPct",
            "lh=${if (s.leftHandedHud) 1 else 0}",
            "sph=${s.selectedSphere.name}",
            "score=${max(0, r.bestGauntletScore)}",
            "unlock=${r.highestCourseUnlocked.coerceIn(1, CourseCatalog.COURSE_COUNT)}",
            "times=$timesStr",
            "stars=$starsStr",
        ).joinToString(";")
    }

    fun decode(raw: String?): SaveBundle {
        if (raw.isNullOrBlank()) return SaveBundle()
        return try {
            val map = HashMap<String, String>()
            for (part in raw.split(';')) {
                val eq = part.indexOf('=')
                if (eq > 0) {
                    map[part.substring(0, eq)] = part.substring(eq + 1)
                }
            }
            val controlMode = map["ctrl"]?.let { runCatching { ControlMode.valueOf(it) }.getOrNull() }
                ?: ControlMode.TRACKBALL
            val sphere = map["sph"]?.let { runCatching { SphereType.valueOf(it) }.getOrNull() }
                ?: SphereType.COBALT_CORE
            val sens = ((map["sens"]?.toIntOrNull() ?: 100) / 100f).coerceIn(0.6f, 1.8f)

            val times = FloatArray(CourseCatalog.COURSE_COUNT) { 0f }
            val rawTimes = map["times"]?.split(',') ?: emptyList()
            for (i in 0 until min(times.size, rawTimes.size)) {
                val v = rawTimes[i].toFloatOrNull() ?: 0f
                times[i] = if (v.isFinite() && v >= 0f) v else 0f
            }

            val stars = IntArray(CourseCatalog.COURSE_COUNT) { 0 }
            val rawStars = map["stars"]?.split(',') ?: emptyList()
            for (i in 0 until min(stars.size, rawStars.size)) {
                stars[i] = (rawStars[i].toIntOrNull() ?: 0).coerceIn(0, 3)
            }

            val records = PlayerRecords(
                bestGauntletScore = (map["score"]?.toIntOrNull() ?: 0).coerceAtLeast(0),
                highestCourseUnlocked = (map["unlock"]?.toIntOrNull() ?: 1).coerceIn(1, CourseCatalog.COURSE_COUNT),
                courseBestTimes = times,
                courseStars = stars,
            )
            val safeSphere = if (records.isSphereUnlocked(sphere)) sphere else SphereType.COBALT_CORE
            val settings = GameSettings(
                soundEnabled = map["snd"] != "0",
                musicEnabled = map["mus"] != "0",
                hapticsEnabled = map["hap"] != "0",
                reducedMotion = map["rm"] == "1",
                highContrastEdges = map["hc"] == "1",
                controlMode = controlMode,
                trackballSensitivity = sens,
                leftHandedHud = map["lh"] == "1",
                selectedSphere = safeSphere,
            )
            SaveBundle(settings = settings, records = records)
        } catch (_: Throwable) {
            SaveBundle()
        }
    }

    fun load(store: PreferencesStore): SaveBundle =
        decode(store.getString(KEY_PAYLOAD, ""))

    fun save(store: PreferencesStore, bundle: SaveBundle) {
        store.putString(KEY_PAYLOAD, encode(bundle))
        store.flush()
    }
}

/**
 * Pure-Kotlin WCAG 2.1 contrast helper to verify Option A dark-first UI tokens.
 */
object WcagContrast {
    fun relativeLuminance(hex: String): Double {
        val clean = hex.removePrefix("#")
        val r = clean.substring(0, 2).toInt(16) / 255.0
        val g = clean.substring(2, 4).toInt(16) / 255.0
        val b = clean.substring(4, 6).toInt(16) / 255.0
        fun linear(c: Double): Double = if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)
    }

    fun contrastRatio(hexA: String, hexB: String): Double {
        val l1 = relativeLuminance(hexA)
        val l2 = relativeLuminance(hexB)
        val hi = max(l1, l2)
        val lo = min(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }
}
