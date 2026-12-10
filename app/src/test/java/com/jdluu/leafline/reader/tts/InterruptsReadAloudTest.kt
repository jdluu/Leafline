package com.jdluu.leafline.reader.tts

import android.media.AudioAttributes
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterruptsReadAloudTest {

    @Test
    fun callsRingtonesAlarmsAndOtherMediaPauseReadAloud() {
        listOf(
            AudioAttributes.USAGE_NOTIFICATION_RINGTONE to AudioAttributes.CONTENT_TYPE_SONIFICATION,
            AudioAttributes.USAGE_VOICE_COMMUNICATION to AudioAttributes.CONTENT_TYPE_SPEECH,
            AudioAttributes.USAGE_ALARM to AudioAttributes.CONTENT_TYPE_SONIFICATION,
            AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE to AudioAttributes.CONTENT_TYPE_SPEECH,
            AudioAttributes.USAGE_ASSISTANT to AudioAttributes.CONTENT_TYPE_SPEECH,
            AudioAttributes.USAGE_MEDIA to AudioAttributes.CONTENT_TYPE_MUSIC,
            AudioAttributes.USAGE_MEDIA to AudioAttributes.CONTENT_TYPE_MOVIE,
            // A player that sets no attributes, such as a plain MediaPlayer preview.
            AudioAttributes.USAGE_UNKNOWN to AudioAttributes.CONTENT_TYPE_UNKNOWN
        ).forEach { (usage, content) ->
            assertTrue("usage $usage content $content", interruptsReadAloud(usage, content))
        }
    }

    @Test
    fun readAloudItselfNotificationsAndAccessibilityDoNot() {
        listOf(
            // The speech engine reading the book.
            AudioAttributes.USAGE_MEDIA to AudioAttributes.CONTENT_TYPE_SPEECH,
            AudioAttributes.USAGE_NOTIFICATION to AudioAttributes.CONTENT_TYPE_SONIFICATION,
            AudioAttributes.USAGE_NOTIFICATION_EVENT to AudioAttributes.CONTENT_TYPE_SONIFICATION,
            AudioAttributes.USAGE_ASSISTANCE_SONIFICATION to AudioAttributes.CONTENT_TYPE_SONIFICATION,
            AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY to AudioAttributes.CONTENT_TYPE_SPEECH,
            AudioAttributes.USAGE_GAME to AudioAttributes.CONTENT_TYPE_SONIFICATION
        ).forEach { (usage, content) ->
            assertFalse("usage $usage content $content", interruptsReadAloud(usage, content))
        }
    }
}
