package com.jdluu.leafline.reader.theme

// Kept apart from ReaderTheme.kt, which maps onto Readium's Theme: that class cannot
// initialize on the plain JVM, and this decision needs to be unit tested there.
fun resolvePageTheme(
    chosen: ReaderTheme?,
    appMode: com.jdluu.leafline.theme.ThemeMode,
    systemDark: Boolean
): ReaderTheme = chosen ?: when (appMode) {
    com.jdluu.leafline.theme.ThemeMode.LIGHT -> ReaderTheme.LIGHT
    com.jdluu.leafline.theme.ThemeMode.DARK,
    com.jdluu.leafline.theme.ThemeMode.OLED -> ReaderTheme.DARK
    com.jdluu.leafline.theme.ThemeMode.E_INK -> ReaderTheme.EINK
    com.jdluu.leafline.theme.ThemeMode.SYSTEM -> if (systemDark) ReaderTheme.DARK else ReaderTheme.LIGHT
}
