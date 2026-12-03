package com.jdluu.leafline.reader.navigation

import com.jdluu.leafline.reader.ui.matchesChapter
import com.jdluu.leafline.reader.ui.resolveActiveTocIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TocChapterMatchingTest {

    @Test
    fun matchesExactHrefs() {
        assertTrue(matchesChapter("chapter1.xhtml", "chapter1.xhtml"))
    }

    @Test
    fun matchesWithLeadingSlashDifferences() {
        assertTrue(matchesChapter("/EPUB/ch01.xhtml", "EPUB/ch01.xhtml"))
        assertTrue(matchesChapter("EPUB/ch01.xhtml", "/EPUB/ch01.xhtml"))
    }

    @Test
    fun matchesWhenLinkContainsHashFragment() {
        assertTrue(matchesChapter("ch02.xhtml#heading-1", "ch02.xhtml"))
        assertTrue(matchesChapter("ch02.xhtml", "ch02.xhtml#part-2"))
    }

    @Test
    fun matchesRelativeSubpaths() {
        assertTrue(matchesChapter("text/ch03.xhtml", "ch03.xhtml"))
        assertTrue(matchesChapter("ch03.xhtml", "text/ch03.xhtml"))
    }

    @Test
    fun returnsFalseWhenDifferentOrNull() {
        assertFalse(matchesChapter("chapter1.xhtml", null))
        assertFalse(matchesChapter("chapter1.xhtml", "chapter2.xhtml"))
        assertFalse(matchesChapter("", "chapter1.xhtml"))
        assertFalse(matchesChapter("chapter1.xhtml", ""))
    }

    @Test
    fun fileNameSuffixIsNotAMatch() {
        assertFalse(matchesChapter("1.xhtml", "ch01.xhtml"))
        assertFalse(matchesChapter("ch11.xhtml", "11.xhtml"))
    }

    private val gutenberg = listOf(
        "book.xhtml#chap33" to "CHAPTER 33. The Specksnyder.",
        "book.xhtml#chap34" to "CHAPTER 34. The Cabin-Table.",
        "book.xhtml#chap35" to "CHAPTER 35. The Mast-Head.",
        "book2.xhtml#chap36" to "CHAPTER 36. The Quarter-Deck."
    )

    @Test
    fun severalChaptersInOneFileResolveToTheTitledOne() {
        assertEquals(2, resolveActiveTocIndex(gutenberg, "book.xhtml", "CHAPTER 35. The Mast-Head."))
    }

    @Test
    fun withoutAMatchingTitleTheFirstEntryForTheFileWins() {
        assertEquals(0, resolveActiveTocIndex(gutenberg, "book.xhtml", null))
    }

    @Test
    fun theAnchorThePageReachedBeatsTheTitleAndAnUnknownOneIsIgnored() {
        assertEquals(1, resolveActiveTocIndex(gutenberg, "book.xhtml", "CHAPTER 35. The Mast-Head.", "chap34"))
        assertEquals(2, resolveActiveTocIndex(gutenberg, "book.xhtml", "CHAPTER 35. The Mast-Head.", "gone"))
    }

    @Test
    fun singleEntryFileNeedsNoTitle() {
        assertEquals(3, resolveActiveTocIndex(gutenberg, "book2.xhtml", "something else"))
    }

    @Test
    fun noMatchIsMinusOne() {
        assertEquals(-1, resolveActiveTocIndex(gutenberg, "other.xhtml", null))
    }
}
