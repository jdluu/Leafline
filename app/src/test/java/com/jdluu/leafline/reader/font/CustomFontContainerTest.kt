package com.jdluu.leafline.reader.font

import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.resource.StringResource
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CustomFontContainerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val chapter = Url("OEBPS/c1.xhtml")!!
    private val chapterResource = StringResource("<p>One</p>")

    private val inner = object : Container<Resource> {
        override val entries: Set<Url> = setOf(chapter)
        override fun get(url: Url): Resource? = if (url == chapter) chapterResource else null
        override fun close() {}
    }

    private fun container(fontsDir: File) = CustomFontContainer(inner, fontsDir)

    @Test
    fun anImportedFontIsServedFromTheFontsDirectory() = runTest {
        val fontsDir = tempFolder.newFolder("fonts")
        val bytes = byteArrayOf(0, 1, 0, 0, 42)
        File(fontsDir, "my_serif.ttf").writeBytes(bytes)

        val resource = container(fontsDir)[Url("leafline-fonts/my_serif.ttf")!!]

        assertArrayEquals(bytes, resource!!.read().getOrNull())
    }

    @Test
    fun aFontImportedAfterOpeningIsServedToo() = runTest {
        val fontsDir = tempFolder.newFolder("fonts")
        val container = container(fontsDir)
        File(fontsDir, "late.otf").writeBytes(byteArrayOf(9))

        assertArrayEquals(byteArrayOf(9), container[Url("leafline-fonts/late.otf")!!]!!.read().getOrNull())
    }

    @Test
    fun onlyAPlainFontFileNameIsLookedUp() {
        val fontsDir = tempFolder.newFolder("fonts")
        File(tempFolder.root, "secret.ttf").writeBytes(byteArrayOf(1))
        File(fontsDir, "fonts_metadata.json").writeText("{}")
        val container = container(fontsDir)

        assertNull(container[Url("leafline-fonts/..%2Fsecret.ttf")!!])
        assertNull(container[Url("leafline-fonts/fonts_metadata.json")!!])
        assertNull(container[Url("leafline-fonts/missing.ttf")!!])
    }

    @Test
    fun theBooksOwnResourcesPassThrough() {
        assertSame(chapterResource, container(tempFolder.newFolder("fonts"))[chapter])
    }
}
