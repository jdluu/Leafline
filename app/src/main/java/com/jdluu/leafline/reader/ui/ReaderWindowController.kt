package com.jdluu.leafline.reader.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.core.view.WindowInsetsCompat
import com.jdluu.leafline.R
import com.jdluu.leafline.reader.ReaderOrientation
import com.jdluu.leafline.reader.theme.ReaderTheme
import com.jdluu.leafline.reader.theme.backgroundColor
import com.jdluu.leafline.reader.theme.resolvePageTheme
import com.jdluu.leafline.theme.AppearanceStore
import com.jdluu.leafline.theme.readAnimatorDurationScale
import com.jdluu.leafline.theme.resolveReduceMotion
import kotlin.math.roundToInt

/**
 * The reader's window: brightness, keeping the screen on, full screen and the system bars,
 * orientation, and the page colour around the page.
 */
class ReaderWindowController(private val activity: Activity) {

    /**
     * Applies a brightness override to this activity's activity.window.
     * A null value restores the system default; the system-wide brightness
     * setting is never modified.
     */
    fun applyBrightnessToWindow(brightness: Float?) {
        val attributes = activity.window.attributes
        attributes.screenBrightness =
            brightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        activity.window.attributes = attributes
    }

    fun applyKeepScreenOn(keepOn: Boolean) {
        if (keepOn) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    /**
     * Lays the page out behind the system bars and the camera cutout, so the bars can come
     * and go over the page without moving its text. Android 15 and newer always do this.
     */
    fun applyFullScreenLayout(fullScreen: Boolean) {
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(activity.window, !fullScreen)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            activity.window.attributes = activity.window.attributes.apply {
                layoutInDisplayCutoutMode = if (fullScreen) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
            }
        }
    }

    /**
     * Stops window insets at the page container through Android 10. There, with the page laid
     * out behind the bars, each inset pass reaches the pages twice with different values, and
     * androidx.core answers every mismatch with another pass, so the reader never goes idle.
     * The pages read the camera cutout from the window directly, so they lose nothing.
     */
    fun keepInsetsFromPages() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return
        val consumed = WindowInsetsCompat.CONSUMED.toWindowInsets() ?: return
        activity.findViewById<View>(R.id.navigator_container)
            ?.setOnApplyWindowInsetsListener { _, _ -> consumed }
    }

    fun applySystemBars(hidden: Boolean) {
        val bars = androidx.core.view.WindowInsetsCompat.Type.systemBars()
        androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (hidden) hide(bars) else show(bars)
        }
    }

    private var themeBgAnimator: android.animation.ValueAnimator? = null
    private var currentThemeBgColor: Int? = null

    /** The page theme for a chosen [theme], resolving Auto (null) against the app's mode. */
    fun pageThemeFor(theme: ReaderTheme?): ReaderTheme {
        val systemDark = (activity.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return resolvePageTheme(theme, AppearanceStore.fromContext(activity).load(), systemDark)
    }

    fun applyThemeBackground(theme: ReaderTheme?, animate: Boolean = true) {
        // The page's own field, so the area around the page matches the page.
        val pageTheme = pageThemeFor(theme)
        val targetColor = pageTheme.backgroundColor()
        // System bar icons sit on the page, so they take the page's contrast: dark
        // icons on a dark page were invisible.
        androidx.core.view.WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = pageTheme != ReaderTheme.DARK
            isAppearanceLightNavigationBars = pageTheme != ReaderTheme.DARK
        }
        val fromColor = currentThemeBgColor ?: targetColor
        currentThemeBgColor = targetColor

        themeBgAnimator?.cancel()
        val container = activity.findViewById<View>(R.id.navigator_container)
        val decorView = activity.window.decorView

        val reduceMotion = resolveReduceMotion(readAnimatorDurationScale(activity.contentResolver))
        if (!animate || reduceMotion || fromColor == targetColor) {
            paintPageColor(decorView, container, targetColor)
            return
        }

        themeBgAnimator = android.animation.ValueAnimator.ofObject(
            android.animation.ArgbEvaluator(),
            fromColor,
            targetColor
        ).apply {
            duration = 250L
            addUpdateListener { animator ->
                paintPageColor(decorView, container, animator.animatedValue as Int)
            }
            start()
        }
    }

    /**
     * Paints the page colour around the page and, through Android 14, into the system bars.
     * Those versions give the bars their own colour, black on Android 8 and on three-button
     * navigation, so the dark icons a light page asks for vanished against it. Android 15 and
     * newer draw the bars over the page and ignore a bar colour.
     */
    @Suppress("DEPRECATION")
    private fun paintPageColor(decorView: View, container: View?, color: Int) {
        decorView.setBackgroundColor(color)
        container?.setBackgroundColor(color)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            activity.window.statusBarColor = color
            activity.window.navigationBarColor = color
        }
    }

    /**
     * Reserves space for the minimal reading footer so page text never renders underneath it.
     * The height is [READER_FOOTER_INSET_DP]: the footer's 48dp touch target plus its margin.
     */
    fun applyReadingFooterInset(showFooter: Boolean) {
        val container = activity.findViewById<View>(R.id.navigator_container) ?: return
        val bottom = if (showFooter) {
            (READER_FOOTER_INSET_DP * activity.resources.displayMetrics.density).roundToInt()
        } else {
            0
        }
        if (container.paddingBottom != bottom) {
            container.setPadding(
                container.paddingLeft,
                container.paddingTop,
                container.paddingRight,
                bottom
            )
        }
    }

    fun applyOrientation(orientation: ReaderOrientation) {
        activity.requestedOrientation = when (orientation) {
            ReaderOrientation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ReaderOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            ReaderOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }

    /** Stops a page colour change still in progress. */
    fun release() {
        themeBgAnimator?.cancel()
        themeBgAnimator = null
    }
}
