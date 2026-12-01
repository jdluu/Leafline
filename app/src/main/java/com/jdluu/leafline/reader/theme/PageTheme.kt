package com.jdluu.leafline.reader.theme

// Kept apart from ReaderTheme.kt, which maps onto Readium's Theme: that class cannot
// initialize on the plain JVM, and this decision needs to be unit tested there.
/**
 * The page theme actually shown. A reader who has not picked one ("Auto") gets the
 * page that matches the app: dark when the app is dark or OLED, e-ink when the app
 * is in e-ink mode, light otherwise. Before this, an unset theme was always light,
 * so a reader in dark mode opened every book on a white page under dark controls.
 */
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
