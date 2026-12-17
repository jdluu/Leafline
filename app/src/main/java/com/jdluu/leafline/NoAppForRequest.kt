package com.jdluu.leafline

import android.content.ActivityNotFoundException
import androidx.activity.result.ActivityResultLauncher

fun <I> ActivityResultLauncher<I>.launchOrElse(input: I, onNoApp: () -> Unit) {
    try {
        launch(input)
    } catch (e: ActivityNotFoundException) {
        onNoApp()
    }
}
