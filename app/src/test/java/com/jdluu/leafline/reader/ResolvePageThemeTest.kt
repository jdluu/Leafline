package com.jdluu.leafline.reader

import com.jdluu.leafline.reader.theme.ReaderTheme
import com.jdluu.leafline.reader.theme.resolvePageTheme
import com.jdluu.leafline.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ResolvePageThemeTest {

    @Test
    fun chosenThemeAlwaysWins() {
        for (mode in ThemeMode.entries) {
            assertEquals(ReaderTheme.SEPIA, resolvePageTheme(ReaderTheme.SEPIA, mode, systemDark = true))
        }
    }

    @Test
    fun autoFollowsSystemWhenAppFollowsSystem() {
        assertEquals(ReaderTheme.DARK, resolvePageTheme(null, ThemeMode.SYSTEM, systemDark = true))
        assertEquals(ReaderTheme.LIGHT, resolvePageTheme(null, ThemeMode.SYSTEM, systemDark = false))
    }

    @Test
    fun autoFollowsAFixedAppMode() {
        assertEquals(ReaderTheme.LIGHT, resolvePageTheme(null, ThemeMode.LIGHT, systemDark = true))
        assertEquals(ReaderTheme.DARK, resolvePageTheme(null, ThemeMode.DARK, systemDark = false))
        assertEquals(ReaderTheme.DARK, resolvePageTheme(null, ThemeMode.OLED, systemDark = false))
        assertEquals(ReaderTheme.EINK, resolvePageTheme(null, ThemeMode.E_INK, systemDark = true))
    }
}
