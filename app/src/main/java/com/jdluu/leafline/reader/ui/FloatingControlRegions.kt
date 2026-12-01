package com.jdluu.leafline.reader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import java.util.concurrent.ConcurrentHashMap

/**
 * Window-space areas of reader controls that float over the page without opening the
 * toolbar: the Return capsule after a link jump, and snackbar actions such as marking a
 * book finished.
 *
 * The overlay passes touches through to the page unless the toolbar, a sheet, or the
 * drawer is open, so without these regions a tap on those controls turned the page
 * instead of pressing the button.
 */
class FloatingControlRegions {

    data class Region(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val isEmpty: Boolean get() = right <= left || bottom <= top

        fun contains(x: Float, y: Float): Boolean =
            !isEmpty && x >= left && x < right && y >= top && y < bottom
    }

    private val regions = ConcurrentHashMap<String, Region>()

    fun update(key: String, region: Region) {
        regions[key] = region
    }

    fun remove(key: String) {
        regions.remove(key)
    }

    /** True when the window point ([x], [y]) lands on a floating control. */
    fun contains(x: Float, y: Float): Boolean = regions.values.any { it.contains(x, y) }
}

/** Registers this element's window bounds under [key] while it is in composition. */
@Composable
fun Modifier.floatingControlRegion(regions: FloatingControlRegions?, key: String): Modifier {
    if (regions == null) return this
    DisposableEffect(regions, key) {
        onDispose { regions.remove(key) }
    }
    return onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        regions.update(
            key,
            FloatingControlRegions.Region(bounds.left, bounds.top, bounds.right, bounds.bottom)
        )
    }
}
