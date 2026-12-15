package com.happypuppy.prismcascade

import com.badlogic.gdx.Gdx
import com.happypuppy.prismcascade.sim.TiltSample
import org.robovm.apple.dispatch.DispatchQueue
import org.robovm.apple.foundation.NSThread
import org.robovm.apple.uikit.UIImpactFeedbackGenerator
import org.robovm.apple.uikit.UIImpactFeedbackStyle
import org.robovm.apple.uikit.UINotificationFeedbackGenerator
import org.robovm.apple.uikit.UINotificationFeedbackType

class IosPlatformBridge : HapticDriver {
    private var lightImpact: UIImpactFeedbackGenerator? = null
    private var softImpact: UIImpactFeedbackGenerator? = null
    private var mediumImpact: UIImpactFeedbackGenerator? = null
    private var rigidImpact: UIImpactFeedbackGenerator? = null
    private var notificationGenerator: UINotificationFeedbackGenerator? = null

    override fun trigger(kind: HapticKind) {
        if (NSThread.isCurrentThreadMainThread()) {
            triggerOnMainThread(kind)
        } else {
            try {
                DispatchQueue.getMainQueue().async {
                    triggerOnMainThread(kind)
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun readTiltSample(): TiltSample {
        return try {
            // libGDX iOS backend maps CoreMotion accelerometer in G units (-1..1 for 90 deg)
            val gx = (-Gdx.input.accelerometerX / 9.81f).coerceIn(-1f, 1f)
            val gy = (-Gdx.input.accelerometerY / 9.81f).coerceIn(-1f, 1f)
            TiltSample(x = gx, y = gy, available = true)
        } catch (_: Throwable) {
            TiltSample()
        }
    }

    private fun triggerOnMainThread(kind: HapticKind) {
        try {
            when (kind) {
                HapticKind.UI_TAP -> {
                    val g = lightImpact ?: createImpactGenerator(UIImpactFeedbackStyle.Light).also { lightImpact = it }
                    g.prepare()
                    g.impactOccurred()
                }
                HapticKind.PULSE_GRIP, HapticKind.PICKUP -> {
                    val g = softImpact ?: createImpactGenerator(UIImpactFeedbackStyle.Soft).also { softImpact = it }
                    g.prepare()
                    g.impactOccurred(0.7)
                }
                HapticKind.PULSE_HOP, HapticKind.WALL_CLACK, HapticKind.CHECKPOINT -> {
                    val g = mediumImpact ?: createImpactGenerator(UIImpactFeedbackStyle.Medium).also { mediumImpact = it }
                    g.prepare()
                    g.impactOccurred()
                }
                HapticKind.RAM_CLANG -> {
                    val g = rigidImpact ?: createImpactGenerator(UIImpactFeedbackStyle.Rigid).also { rigidImpact = it }
                    g.prepare()
                    g.impactOccurred()
                }
                HapticKind.GOAL_CLEAR -> {
                    val g = notificationGenerator ?: UINotificationFeedbackGenerator().also { notificationGenerator = it }
                    g.prepare()
                    g.notificationOccurred(UINotificationFeedbackType.Success)
                }
                HapticKind.SHATTER -> {
                    val g = notificationGenerator ?: UINotificationFeedbackGenerator().also { notificationGenerator = it }
                    g.prepare()
                    g.notificationOccurred(UINotificationFeedbackType.Error)
                }
            }
        } catch (_: Throwable) {
        }
    }

    @Suppress("DEPRECATION")
    private fun createImpactGenerator(style: UIImpactFeedbackStyle): UIImpactFeedbackGenerator =
        UIImpactFeedbackGenerator(style)
}
