package com.jdluu.leafline

import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.jdluu.leafline.library.LibraryBook
import com.jdluu.leafline.reader.search.SearchHistoryStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/**
 * Validates TalkBack accessibility semantics and contracts across key screens (#155):
 * - Switch roles and toggle states (KOReader Sync, Reduce Motion)
 * - Disambiguated filter chips and tap-zone action labels
 * - Content descriptions on typography knobs (margins, line height)
 * - Custom accessibility actions on bookmark lists
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class AccessibilitySemanticsTest {

    private lateinit var uiDevice: UiDevice
    private val timeout = 15000L
    private var epubPath: String? = null
    private val testBookStableId = "a11y-test-book"

    @Before
    fun setUp() {
        uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        if (!uiDevice.isScreenOn) {
            uiDevice.wakeUp()
        }
        uiDevice.executeShellCommand("wm dismiss-keyguard")

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.filesDir, "a11y-test-book.epub")
        InstrumentationRegistry.getInstrumentation().context.assets.open("test-book.epub").use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        epubPath = file.absolutePath
        val absPath = file.absolutePath
        val canPath = file.canonicalPath

        val app = context.applicationContext as LeaflineApplication
        val book = LibraryBook(
            stableId = testBookStableId,
            title = "A11y Test Book",
            authors = listOf("Leafline"),
            language = "en",
            description = null,
            publisher = null,
            publishedAtEpochMillis = null,
            filePath = absPath,
            fileHash = "a11y-hash-${System.currentTimeMillis()}",
            addedAtEpochMillis = System.currentTimeMillis(),
            pageCount = 10
        )
        runBlocking {
            app.appContainer.libraryRepository.addBook(book)
            if (canPath != absPath) {
                app.appContainer.libraryRepository.addBook(
                    book.copy(stableId = "$testBookStableId-can", filePath = canPath)
                )
            }
            app.appContainer.bookmarkRepository.toggleBookmark(
                bookId = testBookStableId,
                locatorJson = """{"href":"chapter1.xhtml","type":"application/xhtml+xml","locations":{"progression":0.5}}""",
                label = "Chapter 1 Test Bookmark"
            )
            if (canPath != absPath) {
                app.appContainer.bookmarkRepository.toggleBookmark(
                    bookId = "$testBookStableId-can",
                    locatorJson = """{"href":"chapter1.xhtml","type":"application/xhtml+xml","locations":{"progression":0.5}}""",
                    label = "Chapter 1 Test Bookmark"
                )
            }
        }
    }

    @After
    fun tearDown() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = context.applicationContext as LeaflineApplication
        runBlocking {
            app.appContainer.libraryRepository.deleteBook(testBookStableId)
            app.appContainer.libraryRepository.deleteBook("$testBookStableId-can")
        }
        epubPath?.let { path ->
            context.getFileStreamPath(File(path).name)?.delete()
        }
        for (i in 0 until 3) {
            uiDevice.pressBack()
            uiDevice.waitForIdle()
        }
    }

    private fun waitForAny(timeoutMillis: Long, vararg selectors: BySelector): UiObject2? =
        ReaderTestHelper.waitForAny(uiDevice, timeoutMillis, *selectors)

    private fun scrollSheetDownSmall() {
        val scrollable = uiDevice.findObject(By.clazz("android.widget.ScrollView").scrollable(true))
            ?: uiDevice.findObject(By.scrollable(true))
        if (scrollable != null) {
            scrollable.scroll(Direction.DOWN, 0.7f)
        } else {
            uiDevice.swipe(
                uiDevice.displayWidth / 2,
                (uiDevice.displayHeight * 0.75).toInt(),
                uiDevice.displayWidth / 2,
                (uiDevice.displayHeight * 0.45).toInt(),
                60
            )
        }
        uiDevice.waitForIdle()
    }

    private fun dumpActiveWindow(): String {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val roots = mutableListOf<AccessibilityNodeInfo>()
        uiAutomation.rootInActiveWindow?.let { roots.add(it) }
        for (window in uiAutomation.windows) {
            window.root?.let { roots.add(it) }
        }
        if (roots.isEmpty()) return "No roots"
        val nodes = mutableListOf<String>()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null) return
            val desc = node.contentDescription
            val text = node.text
            val actions = node.actionList?.mapNotNull { it.label }
            if (desc != null || text != null || !actions.isNullOrEmpty()) {
                val rect = android.graphics.Rect()
                node.getBoundsInScreen(rect)
                nodes.add("class=${node.className}, text=$text, desc=$desc, bounds=$rect, visible=${node.isVisibleToUser}, actions=$actions")
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i))
            }
        }
        for (root in roots) {
            walk(root)
        }
        return nodes.joinToString("\n")
    }

    private fun launchMainActivity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        val libraryLoaded = waitForAny(
            timeout,
            By.text("Leafline"),
            By.text("Import EPUB"),
            By.desc("Import EPUB")
        ) != null
        assertTrue("Library screen should settle after launch", libraryLoaded)
    }

    private fun launchReader(showToolbar: Boolean = true) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = ReaderActivity.newIntent(context, epubPath!!, showToolbar = showToolbar)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)

        assertNotNull(
            "Reader navigator WebView should mount",
            uiDevice.wait(Until.findObject(By.clazz(Pattern.compile(".*WebView.*"))), 20000L)
        )
        assertTrue(
            "Reader should display chapter text",
            uiDevice.wait(Until.hasObject(By.textContains("Chapter One")), 20000L)
        )
    }

    private fun findAccessibilityNode(
        root: AccessibilityNodeInfo?,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        if (predicate(root)) return root
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            val match = findAccessibilityNode(child, predicate)
            if (match != null) return match
        }
        return null
    }

    private fun findAccessibilityNodeInAllWindows(
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val roots = mutableListOf<AccessibilityNodeInfo>()
        uiAutomation.rootInActiveWindow?.let { roots.add(it) }
        for (window in uiAutomation.windows) {
            window.root?.let { roots.add(it) }
        }
        for (root in roots) {
            val match = findAccessibilityNode(root, predicate)
            if (match != null) return match
        }
        return null
    }

    private fun clickNode(predicate: (AccessibilityNodeInfo) -> Boolean): Boolean {
        val leaf = findAccessibilityNodeInAllWindows(predicate) ?: return false
        var target: AccessibilityNodeInfo? = leaf
        while (target != null) {
            val hasClick = target.isClickable || target.actionList?.any { it.id == AccessibilityNodeInfo.ACTION_CLICK } == true
            if (hasClick) {
                target.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
                val success = target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                if (success) return true
            }
            target = target.parent
        }
        return false
    }

    private fun expandBottomSheetIfPossible(): Boolean {
        val sheetNode = findAccessibilityNodeInAllWindows { node ->
            node.actionList?.any { it.label?.toString() == "Expand bottom sheet" } == true
        } ?: return false
        val action = sheetNode.actionList.first { it.label?.toString() == "Expand bottom sheet" }
        val result = sheetNode.performAction(action.id)
        uiDevice.waitForIdle()
        return result
    }

    @Test
    fun settingsScreen_koreaderSyncSwitch_hasSwitchRoleAndToggles() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = context.applicationContext as LeaflineApplication
        val previousConfig = app.appContainer.koreaderSyncConfigStore.load()
        val testConfig = com.jdluu.leafline.sync.KoreaderSyncConfig(
            serverUrl = "http://server.local:6061",
            username = "",
            password = "",
            enabled = false
        )
        app.appContainer.koreaderSyncConfigStore.save(testConfig)
        com.jdluu.leafline.sync.KoreaderSyncConfigStore.config = testConfig
        try {
            launchMainActivity()

            val settingsTab = checkNotNull(waitForAny(timeout, By.text("Settings"), By.desc("Settings"))) {
                "Settings tab should be visible in bottom navigation"
            }
            settingsTab.click()
            uiDevice.waitForIdle()

            assertTrue("Settings screen should display Progress sync",
                uiDevice.wait(Until.hasObject(By.text("Progress sync")), 5000L))

            // Scroll once before expanding so the expanded form opens in the visible viewport.
            scrollSheetDownSmall()

            // Expand the collapsible KOReader-compatible server form if needed
            var syncRow = uiDevice.findObject(By.text("Sync reading position"))
            if (syncRow == null) {
                val serverRow = waitForAny(5000L, By.text("KOReader-compatible server"))
                checkNotNull(serverRow) { "KOReader-compatible server row should exist. Dump:\n${dumpActiveWindow()}" }
                serverRow.click()
                SystemClock.sleep(500)
                uiDevice.waitForIdle()
                syncRow = waitForAny(3000L, By.text("Sync reading position"))
            }

            // Scroll down until "Sync reading position" is in view if still below the fold
            for (i in 0 until 5) {
                if (syncRow != null) break
                scrollSheetDownSmall()
                syncRow = waitForAny(1500L, By.text("Sync reading position"))
            }
            checkNotNull(syncRow) { "Sync reading position row should exist. Dump:\n${dumpActiveWindow()}" }

            // The toggleable row container exposes checkable state
            val switchContainer = syncRow.parent ?: syncRow
            assertTrue("Progress sync row should be checkable", switchContainer.isCheckable)

            val beforeState = switchContainer.isChecked
            switchContainer.click()
            uiDevice.waitForIdle()

            val toggled = waitForAny(
                3000L,
                By.text("Sync reading position")
            )?.let { row ->
                val container = row.parent ?: row
                if (container.isChecked == !beforeState) container else null
            } ?: run {
                SystemClock.sleep(300)
                val row = checkNotNull(uiDevice.findObject(By.text("Sync reading position")))
                row.parent ?: row
            }
            assertEquals("Switch state should invert after click", !beforeState, toggled.isChecked)

            // Restore original state
            toggled.click()
            uiDevice.waitForIdle()
        } finally {
            com.jdluu.leafline.sync.KoreaderSyncConfigStore.config = previousConfig
            if (previousConfig == null) {
                app.appContainer.koreaderSyncConfigStore.clear()
            } else {
                app.appContainer.koreaderSyncConfigStore.save(previousConfig)
            }
            com.jdluu.leafline.sync.SyncWorker.cancel(context)
        }
    }

    @Test
    fun readerSettings_switchesAndKnobsHaveAccessibleSemantics() {
        launchReader(showToolbar = true)

        val settingsBtn = checkNotNull(
            uiDevice.wait(Until.findObject(By.desc("Reader settings")), 10000L)
        ) { "Reader settings button should be visible in toolbar" }
        settingsBtn.click()
        uiDevice.waitForIdle()

        assertTrue(
            "Reader settings sheet should appear",
            uiDevice.wait(Until.hasObject(By.text("Reader settings")), 5000L)
        )

        expandBottomSheetIfPossible()

        // 1. Page margin and Line height value text
        var marginNode: UiObject2? = null
        var lineHeightNode: UiObject2? = null
        for (i in 0 until 6) {
            marginNode = uiDevice.findObject(By.descContains("Page margin"))
            lineHeightNode = uiDevice.findObject(By.descContains("Line height"))
            if (marginNode != null && lineHeightNode != null) break
            scrollSheetDownSmall()
        }

        assertNotNull(
            "Page margins value text should expose contentDescription. Dump:\n${dumpActiveWindow()}",
            marginNode
        )
        assertNotNull(
            "Line height value text should expose contentDescription. Dump:\n${dumpActiveWindow()}",
            lineHeightNode
        )

        // 2. Tap zones live on the Controls tab.
        val onControls = ReaderTestHelper.waitUntil(10000L) {
            uiDevice.findObject(By.text("Controls"))?.click()
            uiDevice.wait(Until.hasObject(By.text("Tap zones")), 1500L)
        }
        assertTrue("Controls tab should show the tap zones. Dump:\n${dumpActiveWindow()}", onControls)
        var leftZoneChip: UiObject2? = null
        for (i in 0 until 10) {
            leftZoneChip = uiDevice.findObject(By.desc("Left zone: Previous page"))
            if (leftZoneChip != null) break
            scrollSheetDownSmall()
        }

        assertNotNull(
            "Left zone option should have disambiguated description. Dump:\n${dumpActiveWindow()}",
            leftZoneChip
        )
        assertNotNull(
            "Center zone option should have disambiguated description",
            uiDevice.findObject(By.desc("Center zone: Toggle menu"))
        )
        assertNotNull(
            "Right zone option should have disambiguated description",
            uiDevice.findObject(By.desc("Right zone: Next page"))
        )

        // 3. Scroll down further to reach the footnote preview switch
        var footnoteRow: UiObject2? = null
        for (i in 0 until 10) {
            footnoteRow = uiDevice.findObject(By.text("Preview footnotes & notes"))
            if (footnoteRow != null) break
            scrollSheetDownSmall()
        }

        checkNotNull(footnoteRow) { "Footnote preview row should exist. Dump:\n${dumpActiveWindow()}" }
        val switchContainer = footnoteRow.parent ?: footnoteRow
        assertTrue("Footnote preview switch should be checkable", switchContainer.isCheckable)
    }

    @Test
    fun readerSettings_tabsRespondAfterDraggingTheSheetOpen() {
        launchReader(showToolbar = true)
        checkNotNull(
            uiDevice.wait(Until.findObject(By.desc("Reader settings")), 10000L)
        ) { "Reader settings button should be visible in toolbar" }.click()
        val handle = checkNotNull(
            uiDevice.wait(Until.findObject(By.desc("Drag handle")), 5000L)
        ) { "Reader settings sheet should show its drag handle" }
        uiDevice.waitForIdle()

        // A finger drag, not the expand action: only a drag left the sheet swallowing taps.
        val start = handle.visibleCenter
        uiDevice.swipe(start.x, start.y, start.x, uiDevice.displayHeight / 10, 40)
        uiDevice.waitForIdle()
        assertTrue(
            "The drag should have moved the sheet up from y=${start.y}",
            checkNotNull(uiDevice.findObject(By.desc("Drag handle"))).visibleCenter.y < start.y / 2
        )

        uiDevice.findObject(By.text("Controls")).click()
        assertTrue(
            "Controls tab should open after dragging the sheet. Dump:\n${dumpActiveWindow()}",
            uiDevice.wait(Until.hasObject(By.text("Tap zones")), 5000L)
        )
    }

    @Test
    fun readerSearch_hasContentDescription() {
        launchReader(showToolbar = true)

        val searchBtn = checkNotNull(
            uiDevice.wait(Until.findObject(By.desc("Search in book")), 10000L)
        ) { "Search in book button should be visible in toolbar" }
        searchBtn.click()
        uiDevice.waitForIdle()

        // Search text field should expose "Search in book"
        val searchField = checkNotNull(
            uiDevice.wait(Until.findObject(By.desc("Search in book")), 5000L)
        ) { "Search text field should mount with contentDescription 'Search in book'" }
        assertNotNull(searchField)
    }

    @Test
    fun readerSearch_recentSearchesRepeatAndRemoveWithFullSizeTargets() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val history = SearchHistoryStore.create(context)
        history.clear()
        history.recordQuery("chapter")
        history.recordQuery("lantern")
        try {
            launchReader(showToolbar = true)
            checkNotNull(uiDevice.wait(Until.findObject(By.desc("Search in book")), 10000L)).click()

            val remove = checkNotNull(
                uiDevice.wait(Until.findObject(By.desc("Remove lantern from history")), 5000L)
            ) { "Recent searches should be listed. Dump:\n${dumpActiveWindow()}" }
            // A pixel of rounding is not a small target.
            val minimum = (48 * context.resources.displayMetrics.density).toInt() - 1
            listOf(remove, uiDevice.findObject(By.text("chapter"))).forEach { target ->
                // The label can sit on the icon inside the button that takes the tap.
                val bounds = generateSequence(target) { it.parent }.first { it.isClickable }.visibleBounds
                assertTrue("$bounds is under 48dp", bounds.height() >= minimum && bounds.width() >= minimum)
            }

            // The sheet may still be sliding up when the button first appears, and a tap
            // on a moving target can miss. waitForIdle does not wait for Compose motion,
            // so wait until the button stops moving, and tap again if the first one missed.
            val removed = (1..2).any {
                tapOnceSettled(By.desc("Remove lantern from history"))
                uiDevice.wait(Until.gone(By.text("lantern")), 2500L)
            }
            assertTrue(
                "Removing a recent search should drop it from the list. Dump:\n${dumpActiveWindow()}",
                removed
            )
            val chapter = uiDevice.wait(Until.findObject(By.text("chapter")), 5000L)
            assertNotNull("The other recent search should stay. Dump:\n${dumpActiveWindow()}", chapter)
            chapter.click()
            assertTrue(
                "Choosing a recent search should search for it. Dump:\n${dumpActiveWindow()}",
                uiDevice.wait(Until.hasObject(By.textContains(" match")), 10000L)
            )
        } finally {
            history.clear()
        }
    }

    /** Taps [selector] once its bounds hold still for two reads in a row, or after 3 seconds. */
    private fun tapOnceSettled(selector: BySelector) {
        var previous: android.graphics.Rect? = null
        val deadline = android.os.SystemClock.uptimeMillis() + 3000L
        while (android.os.SystemClock.uptimeMillis() < deadline) {
            val bounds = uiDevice.findObject(selector)?.visibleBounds ?: return
            if (bounds == previous) break
            previous = bounds
            Thread.sleep(150L)
        }
        uiDevice.findObject(selector)?.click()
    }

    @Test
    fun readerControls_everyTapTargetHasALabelAndABarTapKeepsThemOpen() {
        launchReader(showToolbar = true)
        val title = checkNotNull(uiDevice.wait(Until.findObject(By.desc("Reader settings")), 10000L))
        val dismiss = checkNotNull(uiDevice.findObject(By.desc("Hide reader controls"))) {
            "The layer that closes the controls should say so. Dump:\n${dumpActiveWindow()}"
        }

        // Between the buttons of the top bar and the row below it nothing is tappable.
        uiDevice.click(2, title.visibleBounds.bottom)
        uiDevice.waitForIdle()
        assertTrue("A tap on the bar should not close it", uiDevice.hasObject(By.desc("Reader settings")))

        dismiss.click()
        assertTrue(uiDevice.wait(Until.gone(By.desc("Reader settings")), 5000L))
    }
}
