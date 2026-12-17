package com.jdluu.leafline.reader.footnotes

data class FootnoteContent(
    val id: String,
    val title: String,
    val text: String,
    val targetLocatorJson: String? = null
)
