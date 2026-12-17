package com.jdluu.leafline.reader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import java.util.concurrent.ConcurrentHashMap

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

    fun contains(x: Float, y: Float): Boolean = regions.values.any { it.contains(x, y) }
}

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
