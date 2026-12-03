package com.jdluu.leafline.sync

/**
 * The position format KOReader understands. Its renderer turns each spine item into a
 * numbered DocFragment, so the start of a chapter can be named without laying out the
 * book. Anything finer depends on KOReader's own copy of the page.
 */
object KoreaderPosition {

    /** The start of the chapter at [index] in the reading order, counted from zero. */
    fun chapterStart(index: Int): String = "/body/DocFragment[${index + 1}].0"
}
