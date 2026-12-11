package com.jdluu.leafline.reader.font

import java.io.File
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.file.FileResource
import org.readium.r2.shared.util.resource.Resource

/**
 * A book's resources, plus the imported fonts in [fontsDir] at
 * [CustomFontInjector.FONT_PATH], so a page can load a font by URL. Only a plain font file
 * name is looked up, so no path can reach outside [fontsDir]. The directory is read on each
 * request, so a font imported while the book is open loads too.
 */
internal class CustomFontContainer(
    private val inner: Container<Resource>,
    private val fontsDir: File
) : Container<Resource> by inner {

    override fun get(url: Url): Resource? = fontFile(url)?.let(::FileResource) ?: inner[url]

    private fun fontFile(url: Url): File? {
        val path = url.removeQuery().removeFragment().path ?: return null
        val name = path.removePrefix("/").removePrefix(CustomFontInjector.FONT_PATH)
            .takeIf { it.length < path.removePrefix("/").length } ?: return null
        if (!FONT_FILE_NAME.matches(name)) return null
        return File(fontsDir, name).takeIf { it.isFile }
    }

    private companion object {
        val FONT_FILE_NAME = Regex("[A-Za-z0-9_-]+\\.(ttf|otf)", RegexOption.IGNORE_CASE)
    }
}
