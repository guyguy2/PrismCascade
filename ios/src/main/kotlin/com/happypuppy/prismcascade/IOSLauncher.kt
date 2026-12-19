package com.happypuppy.prismcascade

import com.badlogic.gdx.backends.iosrobovm.IOSApplication
import com.badlogic.gdx.backends.iosrobovm.IOSApplicationConfiguration
import com.badlogic.gdx.graphics.glutils.HdpiMode
import org.robovm.apple.dispatch.DispatchQueue
import org.robovm.apple.foundation.NSAutoreleasePool
import org.robovm.apple.foundation.NSBundle
import org.robovm.apple.foundation.NSThread
import org.robovm.apple.foundation.NSURL
import org.robovm.apple.uikit.UIAccessibilityGlobals
import org.robovm.apple.uikit.UIApplication
import org.robovm.apple.uikit.UIApplicationOpenURLOptions
import org.robovm.objc.ObjCClass
import org.robovm.objc.block.VoidBooleanBlock

class IOSLauncher : IOSApplication.Delegate() {
    internal var iosApplication: IOSApplication? = null
        private set
    private var iosBridge: IosPlatformBridge? = null

    override fun createApplication(): IOSApplication {
        val config = IOSApplicationConfiguration().apply {
            // CoreMotion CMMotionManager in IosPlatformBridge replaces deprecated UIAccelerometer.
            useAccelerometer = false
            useCompass = false
            useHaptics = false
            allowIpod = true
            statusBarVisible = true
            orientationPortrait = true
            orientationLandscape = false
            hdpiMode = HdpiMode.Logical
        }
        val (versionName, versionCode) = readBundleVersion()
        val bridgeDriver = IosPlatformBridge().also { iosBridge = it }
        val bridge = PlatformBridge(
            hapticDriver = bridgeDriver,
            safeInsetsPxProvider = { readSafeAreaInsets() },
            systemReducedMotionProvider = { readSystemReducedMotion() },
            tiltVectorProvider = { bridgeDriver.readTiltSample() },
            appVersionName = versionName,
            appVersionCode = versionCode,
            rateAppSubtitle = "Rate Prism Cascade on the App Store",
            onRateApp = { openRateApp() },
            onOpenPrivacyPolicy = { openUrl("https://guyguy2.github.io/PrismCascade/privacy.html") },
        )
        return IOSApplication(PrismCascadeGdxGame(bridge = bridge), config).also { iosApplication = it }
    }

    override fun didBecomeActive(application: UIApplication?) {
        iosBridge?.resumeMotionIfNeeded()
        super.didBecomeActive(application)
    }

    override fun willResignActive(application: UIApplication?) {
        iosBridge?.stopMotionUpdates()
        super.willResignActive(application)
    }

    private fun openRateApp() {
        runOnMainThread {
            try {
                val scene = iosApplication?.uiWindow?.windowScene
                if (scene != null) {
                    org.robovm.apple.storekit.SKStoreReviewController.requestReviewInScene(scene)
                } else {
                    @Suppress("DEPRECATION")
                    org.robovm.apple.storekit.SKStoreReviewController.requestReview()
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun openUrl(url: String) {
        runOnMainThread {
            try {
                UIApplication.getSharedApplication().openURL(
                    NSURL(url),
                    UIApplicationOpenURLOptions(),
                    VoidBooleanBlock { },
                )
            } catch (_: Throwable) {
            }
        }
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (NSThread.isCurrentThreadMainThread()) block()
        else DispatchQueue.getMainQueue().async { block() }
    }

    private fun readBundleVersion(): Pair<String, Int> {
        return try {
            val bundle = NSBundle.getMainBundle()
            val vName = bundle.getInfoDictionaryObject("CFBundleShortVersionString")
                ?.toString()?.takeIf { it.isNotBlank() } ?: "1.0.0"
            val vCode = bundle.getInfoDictionaryObject("CFBundleVersion")
                ?.toString()?.toIntOrNull() ?: 1
            vName to vCode
        } catch (_: Throwable) {
            "1.0.0" to 1
        }
    }

    private fun readSafeAreaInsets(): Pair<Float, Float> {
        return try {
            val insets = iosApplication?.uiWindow?.safeAreaInsets ?: return 0f to 0f
            insets.top.toFloat() to insets.bottom.toFloat()
        } catch (_: Throwable) {
            0f to 0f
        }
    }

    private fun readSystemReducedMotion(): Boolean {
        return try {
            UIAccessibilityGlobals.isReduceMotionEnabled()
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        @JvmStatic
        fun main(argv: Array<String>) {
            val pool = NSAutoreleasePool()
            ObjCClass.getByType(IOSSceneDelegate::class.java)
            UIApplication.main<UIApplication, IOSLauncher>(argv, null, IOSLauncher::class.java)
            pool.close()
        }
    }
}
