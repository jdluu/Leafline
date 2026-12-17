package com.jdluu.leafline.reader.navigation

import android.view.KeyEvent

enum class PageNavigationDirection {
    FORWARD,
    BACKWARD
}

object HardwareKeyNavigator {

    fun resolveDirection(
        keyCode: Int,
        volumeKeyNavigation: Boolean = true,
        invertVolumeKeys: Boolean = false,
        isTtsSpeaking: Boolean = false,
        rightToLeft: Boolean = false
    ): PageNavigationDirection? {
        val leftArrow = if (rightToLeft) PageNavigationDirection.FORWARD else PageNavigationDirection.BACKWARD
        val rightArrow = if (rightToLeft) PageNavigationDirection.BACKWARD else PageNavigationDirection.FORWARD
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
