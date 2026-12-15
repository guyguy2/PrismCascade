package com.happypuppy.prismcascade

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration

class AndroidLauncher : AndroidApplication() {
    @Volatile
    private var cachedTopInsetPx: Float = 0f

    @Volatile
    private var cachedBottomInsetPx: Float = 0f

    @Volatile
    private var hasAppliedInsets: Boolean = false

    @Volatile
    private var firstFrameRendered: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartMs = SystemClock.uptimeMillis()
        splashScreen.setKeepOnScreenCondition {
            !firstFrameRendered && (SystemClock.uptimeMillis() - splashStartMs) < SPLASH_MAX_HOLD_MS
        }
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                @Suppress("DEPRECATION")
                window.setDecorFitsSystemWindows(false)
            }
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
        }

        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = true
            useCompass = false
            useImmersiveMode = false
        }

        val androidBridge = AndroidPlatformBridge(applicationContext)
        val bridge = PlatformBridge(
            hapticDriver = androidBridge,
            safeInsetsPxProvider = { readWindowSafeInsetsPx() },
            systemReducedMotionProvider = { readSystemReducedMotion() },
            tiltVectorProvider = { androidBridge.readTiltSample() },
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            rateAppSubtitle = getString(R.string.rate_app_subtitle),
            onRateApp = { openPlayStore() },
            onOpenPrivacyPolicy = { openBrowserUrl(getString(R.string.privacy_policy_url)) },
            onFirstFrameRendered = { firstFrameRendered = true },
        )

        initialize(PrismCascadeGdxGame(bridge = bridge), config)

        val decorView = window.decorView
        decorView.setOnApplyWindowInsetsListener { view, windowInsets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val insets = windowInsets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                cachedTopInsetPx = insets.top.toFloat()
                cachedBottomInsetPx = insets.bottom.toFloat()
            } else {
                @Suppress("DEPRECATION")
                cachedTopInsetPx = windowInsets.systemWindowInsetTop.toFloat()
                @Suppress("DEPRECATION")
                cachedBottomInsetPx = windowInsets.systemWindowInsetBottom.toFloat()
            }
            hasAppliedInsets = true
            view.onApplyWindowInsets(windowInsets)
        }
        decorView.requestApplyInsets()
    }

    private fun openPlayStore() {
        runOnUiThread {
            val marketIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=$packageName"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(marketIntent)
            } catch (_: ActivityNotFoundException) {
                openBrowserUrl("https://play.google.com/store/apps/details?id=$packageName")
            }
        }
    }

    private fun openBrowserUrl(url: String) {
        runOnUiThread {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(webIntent)
            } catch (_: ActivityNotFoundException) {
            }
        }
    }

    private fun readWindowSafeInsetsPx(): Pair<Float, Float> {
        if (hasAppliedInsets) {
            return cachedTopInsetPx to cachedBottomInsetPx
        }
        val rootInsets = window?.decorView?.rootWindowInsets ?: return 0f to 0f
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val insets = rootInsets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            insets.top.toFloat() to insets.bottom.toFloat()
        } else {
            @Suppress("DEPRECATION")
            rootInsets.systemWindowInsetTop.toFloat() to rootInsets.systemWindowInsetBottom.toFloat()
        }
    }

    private fun readSystemReducedMotion(): Boolean {
        val animScale = try {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f,
            )
        } catch (_: Exception) {
            1.0f
        }
        return animScale == 0f
    }

    companion object {
        private const val SPLASH_MAX_HOLD_MS = 1_200L
    }
}
