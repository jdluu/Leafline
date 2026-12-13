package com.jdluu.leafline

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.jdluu.leafline.di.appContainer
import com.jdluu.leafline.library.LibraryBook
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The chapter buttons and the progress slider in a book like those from Project Gutenberg:
 * a cover that is not in the contents, then one file that holds every chapter. The second
 * chapter is a single paragraph, so it starts on the same page as the third.
 */
@RunWith(AndroidJUnit4::class)
class ReaderChapterControlsTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val book = File(context.filesDir, "chapter-controls-test.epub")

    @Before
    fun setUp() {
        ReaderTestHelper.prepareDevice(uiDevice)
        writeBook()
    }

    @After
    fun tearDown() = ReaderTestHelper.cleanupFile(book)

    @Test
    fun nextChapterReachesEveryChapterFromTheCoverAndPreviousComesBack() = inReader {
        for (chapter in NAMES) {
            press("Next chapter")
            assertShown(chapter)
        }
        press("Previous chapter")
        assertShown(NAMES[2])
        assertTrue("The way back should name the chapter left", uiDevice.hasObject(By.text("Back to ${NAMES[3]}")))
        press("Previous chapter")
        assertShown(NAMES[1])
        press("Previous chapter")
        assertShown(NAMES[0])
    }

    @Test
    fun theSliderGoesToThatPointInTheBook() = inReader {
        showControls()
        val slider = uiDevice.wait(Until.findObject(By.descStartsWith("Reading progress:")), 5000L)
        assertNotNull(slider)
        val bounds = slider.visibleBounds
        uiDevice.click(bounds.left + bounds.width() / 2, bounds.centerY())

        val halfway = ReaderTestHelper.waitUntil(8000L) {
            showControls()
            // The label is redrawn as the page moves, so the object found can go stale.
            val text = runCatching { uiDevice.findObject(By.text(PERCENT_READ))?.text }.getOrNull()
                ?: return@waitUntil false
            PERCENT_READ.matcher(text).let { it.matches() && it.group(1)!!.toInt() in 35..65 }
        }
        assertTrue("Half of the slider should be about half of the book", halfway)
    }

    @Test
    fun aBookReopenedInsideAChapterKnowsWhichOne() {
        val saved = LibraryBook(
            stableId = "hash:chapter-controls-test",
            title = "Chapter Controls",
            filePath = book.absolutePath,
            fileHash = "chapter-controls-test",
            lastLocatorJson = """{"href":"all.xhtml","type":"application/xhtml+xml","locations":{"progression":0.5}}"""
        )
        val library = context.appContainer.libraryRepository
        runBlocking { library.addBook(saved) }
        try {
            ActivityScenario.launch<ReaderActivity>(ReaderActivity.newIntent(context, book.absolutePath)).use {
                assertShown(NAMES[2])
                it.recreate()
                assertShown(NAMES[2])
            }
        } finally {
            runBlocking { library.deleteBook(saved.stableId) }
        }
    }

    private fun inReader(block: () -> Unit) {
        ActivityScenario.launch<ReaderActivity>(ReaderActivity.newIntent(context, book.absolutePath)).use { reader ->
            val opened = ReaderTestHelper.waitUntil(20000L) {
                ReaderTestHelper.askPage(reader, "document.body.textContent").orEmpty().contains("The cover page")
            }
            assertTrue("The book should open on its cover page", opened)
            block()
        }
    }

    private fun showControls() {
        if (uiDevice.hasObject(By.desc("Next chapter"))) return
        uiDevice.click(uiDevice.displayWidth / 2, uiDevice.displayHeight / 2)
        assertTrue(uiDevice.wait(Until.hasObject(By.desc("Next chapter")), 5000L))
    }

    private fun press(button: String) {
        showControls()
        uiDevice.findObject(By.desc(button)).click()
        assertTrue(uiDevice.wait(Until.gone(By.desc(button)), 5000L))
    }

    /** The reader's own chapter name, which comes from where the page is. */
    private fun assertShown(chapter: String) {
        val label = By.descStartsWith("Reading status: $chapter")
        val found = uiDevice.wait(Until.hasObject(label), 8000L)
        val shown = uiDevice.findObject(By.descStartsWith("Reading status:"))?.contentDescription
        assertTrue("Expected to be in $chapter, the reader shows: $shown", found)
    }

    private fun writeBook() {
        val paragraph = "<p>The lamp was lit and the long road lay ahead of them all that night.</p>"
        val chapters = NAMES.mapIndexed { index, name ->
            "<h2 id=\"c$index\">$name</h2>" + paragraph.repeat(if (index == 1) 1 else 60)
        }.joinToString("")
        val contents = NAMES.mapIndexed { index, name ->
            "<li><a href=\"all.xhtml#c$index\">$name</a></li>"
        }.joinToString("")
        ZipOutputStream(book.outputStream()).use { zip ->
            fun add(path: String, text: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray())
                zip.closeEntry()
            }
            add("mimetype", "application/epub+zip")
            add(
                "META-INF/container.xml",
                """<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles>""" +
                    """<rootfile full-path="content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""
            )
            add(
                "content.opf",
                """<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">""" +
                    """<metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">chapter-controls</dc:identifier>""" +
                    """<dc:title>Chapter Controls</dc:title><dc:language>en</dc:language></metadata><manifest>""" +
                    """<item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>""" +
                    """<item id="cover" href="cover.xhtml" media-type="application/xhtml+xml"/>""" +
                    """<item id="all" href="all.xhtml" media-type="application/xhtml+xml"/></manifest>""" +
                    """<spine><itemref idref="cover"/><itemref idref="all"/></spine></package>"""
            )
            add("nav.xhtml", page("<nav epub:type=\"toc\"><ol>$contents</ol></nav>"))
            add("cover.xhtml", page("<p>The cover page</p>"))
            add("all.xhtml", page(chapters))
        }
    }

    private fun page(body: String) =
        """<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">""" +
            "<head><title>Test</title></head><body>$body</body></html>"

    private companion object {
        val NAMES = listOf("Alder", "Birch", "Cedar", "Damson")
        val PERCENT_READ: Pattern = Pattern.compile(".*?(\\d+)% read.*")
    }
}
