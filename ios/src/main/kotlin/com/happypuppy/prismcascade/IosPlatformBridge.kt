package com.happypuppy.prismcascade

import com.happypuppy.prismcascade.sim.TiltSample
import org.robovm.apple.coremotion.CMMotionManager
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

    private var motionRequested = false

    private val motionManager: CMMotionManager? = try {
        CMMotionManager().takeIf { it.isAccelerometerAvailable }?.apply {
            accelerometerUpdateInterval = 1.0 / 60.0
        }
    } catch (_: Throwable) {
        null
    }

    fun resumeMotionIfNeeded() {
        if (!motionRequested) return
        startMotionUpdates()
    }

    private fun startMotionUpdates() {
        try {
            val manager = motionManager ?: return
            if (!manager.isAccelerometerActive) {
                manager.startAccelerometerUpdates()
            }
        } catch (_: Throwable) {
        }
    }

    fun stopMotionUpdates() {
        try {
            val manager = motionManager ?: return
            if (manager.isAccelerometerActive) {
                manager.stopAccelerometerUpdates()
            }
        } catch (_: Throwable) {
        }
    }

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
        motionRequested = true
        return try {
            val manager = motionManager ?: return TiltSample()
            if (!manager.isAccelerometerActive) {
                manager.startAccelerometerUpdates()
            }
            val data = manager.accelerometerData ?: return TiltSample()
            val accel = data.acceleration
            // CoreMotion reports acceleration in G units: in portrait, tilting right gives +X
            // and tilting forward (top edge down) gives more negative Y, matching AndroidPlatformBridge
            // and TiltCalibrationModel.neutralY.
            TiltSample(
                x = accel.x.toFloat().coerceIn(-1f, 1f),
                y = accel.y.toFloat().coerceIn(-1f, 1f),
                available = true,
            )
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
