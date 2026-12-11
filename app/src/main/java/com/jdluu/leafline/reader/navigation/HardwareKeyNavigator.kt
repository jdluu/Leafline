package com.jdluu.leafline.reader.navigation

import android.view.KeyEvent

/**
 * Direction of page navigation triggered by hardware keys or buttons.
 */
enum class PageNavigationDirection {
    FORWARD,
    BACKWARD
}

/**
 * Resolves hardware key events into page navigation actions.
 *
 * Supports dedicated e-reader hardware page turn keys (Onyx Boox, Meebook, PocketBook),
 * DPAD controllers, Bluetooth remotes/clickers, and volume rocker buttons.
 */
object HardwareKeyNavigator {

    /**
     * Resolves whether [keyCode] corresponds to a hardware page navigation action.
     * Returns the direction ([PageNavigationDirection.FORWARD] or [PageNavigationDirection.BACKWARD]),
     * or null if the key is not mapped to page navigation.
     *
     * @param keyCode The Android [KeyEvent] key code.
     * @param volumeKeyNavigation Whether volume rocker buttons should be used for page turning.
     * @param invertVolumeKeys When true, volume up advances forward and volume down goes backward.
     * @param isTtsSpeaking When true, volume keys are reserved for audio level adjustments.
     * @param rightToLeft When true, the left arrow turns forward, matching where the next page lies.
     */
    fun resolveDirection(
        keyCode: Int,
        volumeKeyNavigation: Boolean = true,
        invertVolumeKeys: Boolean = false,
        isTtsSpeaking: Boolean = false,
        rightToLeft: Boolean = false
    ): PageNavigationDirection? {
        val leftArrow = if (rightToLeft) PageNavigationDirection.FORWARD else PageNavigationDirection.BACKWARD
        val rightArrow = if (rightToLeft) PageNavigationDirection.BACKWARD else PageNavigationDirection.FORWARD
        // Dedicated page turn keys and remotes (always active in paginated mode)
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> return leftArrow
            KeyEvent.KEYCODE_DPAD_RIGHT -> return rightArrow

            KeyEvent.KEYCODE_PAGE_DOWN,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_BUTTON_R1 -> return PageNavigationDirection.FORWARD

            KeyEvent.KEYCODE_PAGE_UP,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_BUTTON_L1 -> return PageNavigationDirection.BACKWARD
        }

        // Volume buttons (only when enabled and TTS is not actively playing audio)
        if (volumeKeyNavigation && !isTtsSpeaking) {
            return when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    if (!invertVolumeKeys) PageNavigationDirection.FORWARD else PageNavigationDirection.BACKWARD
                }
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    if (!invertVolumeKeys) PageNavigationDirection.BACKWARD else PageNavigationDirection.FORWARD
                }
                else -> null
            }
        }

        return null
    }

    /**
     * Whether [keyCode] is a media button: play, pause, next, previous, stop, or a headset
     * button. The reader hands these straight to the media session, because the page view
     * otherwise takes them while it has focus and read aloud ignores the press.
     */
    fun isMediaButton(keyCode: Int): Boolean = keyCode in MEDIA_BUTTONS

    private val MEDIA_BUTTONS = setOf(
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_MEDIA_NEXT,
        KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_STOP
    )
}
