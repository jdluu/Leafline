package com.jdluu.leafline.theme

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Keeps a bottom sheet below the status bar. Pass it as the `modifier` of every
 * `ModalBottomSheet`.
 *
 * By default Material pads the sheet's content as the sheet slides under the status bar, so
 * the sheet changes height during the drag. When that happens under a finger, Material 1.5.0
 * never marks the drag as settled and the sheet swallows every tap until it is reopened.
 * Taking the inset here keeps the height the same wherever the sheet is.
 */
@Composable
internal fun Modifier.sheetBelowStatusBar(): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
