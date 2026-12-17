package com.jdluu.leafline.reader.theme

// Kept in its own file: these are the only ReaderTheme helpers that a plain JVM
// test can load. ReaderTheme.kt maps onto Readium's Theme, whose static
// initializer touches android.graphics.Color, so anything sharing that file's
// when-mappings cannot run outside an Android environment.

fun ReaderTheme?.backgroundColor(): Int {
    return when (this) {
        ReaderTheme.LIGHT, ReaderTheme.EINK -> 0xFFFFFFFF.toInt()
        ReaderTheme.DARK -> 0xFF000000.toInt()
        ReaderTheme.SEPIA -> 0xFFFAF4E8.toInt()
        null -> 0xFFFFFFFF.toInt()
    }
}

fun ReaderTheme?.chromeTextColor(): Int {
    return when (this) {
        ReaderTheme.LIGHT, ReaderTheme.EINK -> 0xFF4A4F4B.toInt()
        ReaderTheme.SEPIA -> 0xFF4A4034.toInt()
        ReaderTheme.DARK -> 0xFFB8BCB8.toInt()
        null -> 0xFF4A4F4B.toInt()
    }
}
