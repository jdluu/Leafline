package com.jdluu.leafline.theme

import androidx.compose.ui.graphics.Color

data class HighlightTint(
    val label: String,
    val hex: String,
    val swatchColor: Color,
    val tintColor: Color
)

val HIGHLIGHT_TINTS: List<HighlightTint> = listOf(
    HighlightTint(
        label = "Amber",
        hex = "#55E65100",
        swatchColor = Color(0xFFE65100),
        tintColor = Color(0x55E65100)
    ),
    HighlightTint(
        label = "Yellow",
        hex = "#55FDD835",
        swatchColor = Color(0xFFFDD835),
        tintColor = Color(0x55FDD835)
    ),
    HighlightTint(
        label = "Green",
        hex = "#5543A047",
        swatchColor = Color(0xFF43A047),
        tintColor = Color(0x5543A047)
    ),
    HighlightTint(
        label = "Blue",
        hex = "#551E88E5",
        swatchColor = Color(0xFF1E88E5),
        tintColor = Color(0x551E88E5)
    ),
    HighlightTint(
        label = "Pink",
        hex = "#55E91E63",
        swatchColor = Color(0xFFE91E63),
        tintColor = Color(0x55E91E63)
    )
)

val DEFAULT_HIGHLIGHT_TINT: HighlightTint = HIGHLIGHT_TINTS.first()