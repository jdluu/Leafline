package com.jdluu.leafline.reader.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics

@Composable
internal fun KeptComposedSlide(
    visible: Boolean,
    fromTop: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible, reduceMotion) {
        val target = if (visible) 1f else 0f
        if (reduceMotion) {
            progress.snapTo(target)
        } else {
            progress.animateTo(
                target,
                tween(durationMillis = if (visible) 250 else 200, easing = FastOutSlowInEasing)
            )
        }
    }
    val direction = if (fromTop) -1f else 1f
    val semantics = if (visible) Modifier else Modifier.clearAndSetSemantics {}
    Box(
        modifier = modifier
            .then(semantics)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    if (visible || progress.value > 0f) {
                        placeable.placeWithLayer(0, 0) {
                            val p = progress.value
                            alpha = p
                            translationY = direction * (1f - p) * size.height
                        }
                    }
                }
            }
    ) {
        content()
    }
}
