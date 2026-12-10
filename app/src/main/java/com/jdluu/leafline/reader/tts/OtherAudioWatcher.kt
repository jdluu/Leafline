package com.jdluu.leafline.reader.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper

/**
 * Whether another app's sound starting should pause read aloud: a ringtone, a call, an
 * alarm, a voice message, music, a navigation prompt or the assistant. Speech in the
 * media stream is read aloud itself (and the engine speaking it), and short notification
 * sounds, game audio and accessibility speech are left to play alongside.
 */
internal fun interruptsReadAloud(usage: Int, contentType: Int): Boolean = when (usage) {
    AudioAttributes.USAGE_MEDIA,
    AudioAttributes.USAGE_UNKNOWN -> contentType != AudioAttributes.CONTENT_TYPE_SPEECH
    AudioAttributes.USAGE_NOTIFICATION,
    AudioAttributes.USAGE_NOTIFICATION_EVENT,
    AudioAttributes.USAGE_ASSISTANCE_SONIFICATION,
    AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY,
    AudioAttributes.USAGE_GAME -> false
    else -> true
}

/**
 * Pauses read aloud when another app starts playing something that should interrupt it.
 *
 * Readium's TTS navigator holds audio focus but ignores a temporary loss of it, so a ringing
 * phone or a voice message would play over the book. Leafline cannot request focus beside
 * the navigator (the two requests take it from each other), so it watches what is playing
 * instead. Android lists only the players that are playing to an app like this one.
 */
internal class OtherAudioWatcher(
    context: Context,
    private val onInterrupted: () -> Unit
) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var callback: AudioManager.AudioPlaybackCallback? = null
    private var interrupters = 0

    fun start() {
        if (callback != null) return
        // Sound already playing when read aloud starts is what the reader chose to hear over.
        interrupters = countInterrupters(audioManager.activePlaybackConfigurations)
        val watching = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
                val now = countInterrupters(configs)
                if (now > interrupters) onInterrupted()
                interrupters = now
            }
        }
        callback = watching
        audioManager.registerAudioPlaybackCallback(watching, Handler(Looper.getMainLooper()))
    }

    fun stop() {
        callback?.let(audioManager::unregisterAudioPlaybackCallback)
        callback = null
    }

    private fun countInterrupters(configs: List<AudioPlaybackConfiguration>): Int =
        configs.count { config ->
            interruptsReadAloud(config.audioAttributes.usage, config.audioAttributes.contentType)
        }
}
