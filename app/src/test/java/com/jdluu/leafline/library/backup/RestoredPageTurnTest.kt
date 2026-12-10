package com.jdluu.leafline.library.backup

import com.jdluu.leafline.reader.PageTurnAnimation
import org.junit.Assert.assertEquals
import org.junit.Test

class RestoredPageTurnTest {

    @Test
    fun anOldBackupWithReduceMotionOnRestoresInstantTurns() {
        val backup = ReaderPreferencesBackup(pageTurnAnimation = "SLIDE", reduceMotion = true)
        assertEquals(PageTurnAnimation.NONE, restoredPageTurnAnimation(backup, PageTurnAnimation.SLIDE))
    }

    @Test
    fun otherwiseTheStoredTurnOrTheCurrentOneIsKept() {
        assertEquals(
            PageTurnAnimation.NONE,
            restoredPageTurnAnimation(ReaderPreferencesBackup(pageTurnAnimation = "NONE", reduceMotion = false), PageTurnAnimation.SLIDE)
        )
        assertEquals(
            PageTurnAnimation.SLIDE,
            restoredPageTurnAnimation(ReaderPreferencesBackup(pageTurnAnimation = "UNKNOWN"), PageTurnAnimation.SLIDE)
        )
    }
}
