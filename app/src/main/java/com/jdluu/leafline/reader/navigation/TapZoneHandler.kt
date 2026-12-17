package com.jdluu.leafline.reader.navigation

import android.content.Context
import androidx.lifecycle.LifecycleCoroutineScope
import com.jdluu.leafline.reader.PageTurnAnimation
import com.jdluu.leafline.reader.ReaderSettings
import com.jdluu.leafline.reader.TapZoneAction
import com.jdluu.leafline.reader.effectiveTapZoneAction
import com.jdluu.leafline.reader.pageTurnIsAnimated
import com.jdluu.leafline.reader.tapZoneAt
import com.jdluu.leafline.sync.ReadingProgressMath
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.ReadingProgression
import org.readium.r2.shared.publication.Locator
import kotlin.math.abs
import kotlin.math.roundToInt
import com.jdluu.leafline.R

class TapZoneHandler(
    private val context: Context,
    private val scope: LifecycleCoroutineScope,
    private val navigatorProvider: () -> EpubNavigatorFragment?,
    private val settingsProvider: () -> ReaderSettings,
    private val onToggleMenu: () -> Unit,
    private val onAnnouncement: (String) -> Unit,
) {

    var announcement: String? = null
        private set

    private var announceJob: Job? = null
    private var primed = false
    private var lastHref: String? = null
    private var lastPercent = -1

    val inputListener = object : InputListener {
        override fun onTap(event: TapEvent): Boolean {
            val navigator = navigatorProvider() ?: return false
            val width = navigator.publicationView.width
            if (width <= 0) return false
            val settings = settingsProvider()
            val ratio = event.point.x / width
            val action = effectiveTapZoneAction(
                tapZoneAt(ratio),
                settings.tapZoneConfig,
                settings.epub.scroll == true,
                rightToLeft = isRightToLeft()
            )
            return when (action) {
                TapZoneAction.NONE -> false
                TapZoneAction.TOGGLE_MENU -> {
                    onToggleMenu()
                    true
                }
                TapZoneAction.NEXT_PAGE -> {
                    val handled = navigatorProvider()?.goForward(pageTurnAnimated(settings)) ?: false
                    if (handled && settings.hapticFeedback) {
                        performHapticFeedback()
                    }
                    handled
                }
                TapZoneAction.PREVIOUS_PAGE -> {
                    val handled = navigatorProvider()?.goBackward(pageTurnAnimated(settings)) ?: false
                    if (handled && settings.hapticFeedback) {
                        performHapticFeedback()
                    }
                    handled
                }
            }
        }
    }

    fun isRightToLeft(): Boolean =
        navigatorProvider()?.overflow?.value?.readingProgression == ReadingProgression.RTL

    fun performHapticFeedback() {
        navigatorProvider()?.publicationView?.performHapticFeedback(
            android.view.HapticFeedbackConstants.KEYBOARD_TAP
        )
    }

    fun pageTurnAnimated(settings: ReaderSettings): Boolean {
        val animatorScale = android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        return pageTurnIsAnimated(settings.pageTurnAnimation, animatorScale)
    }

    fun onReadingPositionChanged(locator: Locator) {
        val percent = try {
            announcedPercent(locator.toJSON().toString())
        } catch (_: Exception) {
            -1
        }
        val href = locator.href.toString()

        if (!primed) {
            primed = true
            lastHref = href
            lastPercent = percent
            return
        }

        val hrefChanged = href != lastHref
        val percentChanged = percent >= 0 && (lastPercent < 0 || abs(percent - lastPercent) >= 1)

        if (!hrefChanged && !percentChanged) return

        lastHref = href
        lastPercent = percent

        val message = when {
            percent >= 0 -> context.getString(R.string.reader_announce_percent, percent)
            locator.title?.isNotBlank() == true -> locator.title!!
            else -> context.getString(R.string.reader_announce_page_changed)
        }

        announceJob?.cancel()
        announceJob = scope.launch {
            delay(DEBOUNCE_MILLIS)
            announcement = message
            onAnnouncement(message)
        }
    }

    companion object {
        private const val DEBOUNCE_MILLIS = 300L
    }
}

internal fun announcedPercent(locatorJson: String?): Int =
    ReadingProgressMath.percentageFromLocator(locatorJson)?.roundToInt() ?: -1
