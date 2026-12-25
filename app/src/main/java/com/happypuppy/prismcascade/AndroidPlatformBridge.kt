package com.happypuppy.prismcascade

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.badlogic.gdx.Gdx
import com.happypuppy.prismcascade.sim.TiltSample

class AndroidPlatformBridge(
    private val context: Context,
) : HapticDriver {

    private val vibrator: Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.takeIf { it.hasVibrator() }
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.takeIf { it.hasVibrator() }
        }
    } catch (_: Throwable) {
        null
    }

    override fun trigger(kind: HapticKind) {
        val vib = vibrator ?: return
        val (durationMs, amplitude) = when (kind) {
            HapticKind.UI_TAP -> 12L to 80
            HapticKind.PULSE_GRIP -> 16L to 110
            HapticKind.PULSE_HOP -> 20L to 140
            HapticKind.WALL_CLACK -> 14L to 95
            HapticKind.RAM_CLANG -> 30L to 200
            HapticKind.PICKUP -> 22L to 150
            HapticKind.CHECKPOINT -> 28L to 175
            HapticKind.GOAL_CLEAR -> 42L to 225
            HapticKind.SHATTER -> 55L to 255
        }
        try {
            vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        } catch (_: Throwable) {
        }
    }

    fun readTiltSample(): TiltSample {
        return try {
            normalizeTilt(
                rawX = Gdx.input.accelerometerX,
                rawY = Gdx.input.accelerometerY,
                rotationDegrees = Gdx.input.rotation,
            )
        } catch (_: Throwable) {
            TiltSample()
        }
    }

    companion object {
        internal fun normalizeTilt(rawX: Float, rawY: Float, rotationDegrees: Int): TiltSample {
            val (adjX, adjY) = when (rotationDegrees) {
                90 -> rawY to -rawX
                180 -> -rawX to -rawY
                270 -> -rawY to rawX
                else -> rawX to rawY
            }
            // Android accelerometer: tilting right yields negative X; normalize to +X = right, +Y = up
            return TiltSample(
                x = (-adjX / 9.81f).coerceIn(-1f, 1f),
                y = (-adjY / 9.81f).coerceIn(-1f, 1f),
                available = true,
            )
        }
    }
}
