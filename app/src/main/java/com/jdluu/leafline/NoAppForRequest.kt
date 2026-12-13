package com.jdluu.leafline

import android.content.ActivityNotFoundException
import androidx.activity.result.ActivityResultLauncher

/**
 * Starts [input], or calls [onNoApp] when no app on the phone can take the request.
 *
 * The system file picker can be missing or turned off, as on some e-ink readers and
 * locked-down phones, and launching it then throws instead of returning nothing.
 */
fun <I> ActivityResultLauncher<I>.launchOrElse(input: I, onNoApp: () -> Unit) {
    try {
        launch(input)
    } catch (e: ActivityNotFoundException) {
        onNoApp()
    }
}
