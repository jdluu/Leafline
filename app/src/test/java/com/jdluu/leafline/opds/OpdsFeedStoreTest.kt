package com.jdluu.leafline.opds

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OpdsFeedStoreTest {

    @Test
    fun aFreshStoreHasNoCatalogs() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = OpdsFeedStore.fromContext(context, TestSecretCipher())

        assertTrue("The app ships no catalog of its own", store.loadFeeds().isEmpty())
    }

    @Test
    fun addAndRemoveCustomFeed_persistsCorrectly() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = OpdsFeedStore.fromContext(context, TestSecretCipher())

        val custom = store.addCustomFeed("My Home Calibre", "http://192.168.1.50:8080/opds")
        assertNotNull(custom.id)
        assertFalse(custom.isBuiltIn)

        // Verify loaded in new store instance
        val store2 = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val loaded = store2.loadFeeds()
        val found = loaded.firstOrNull { it.id == custom.id }
        assertNotNull("Custom feed should be persisted", found)
        assertEquals("My Home Calibre", found!!.title)
        assertEquals("http://192.168.1.50:8080/opds", found.url)

        // Remove custom feed
        store2.removeCustomFeed(custom.id)
        val afterRemove = store2.loadFeeds()
        assertFalse("Custom feed should be removed", afterRemove.any { it.id == custom.id })
    }

    @Test
    fun addCustomFeed_withBasicAuth_computesHeaderAndPersists() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = OpdsFeedStore.fromContext(context, TestSecretCipher())

        val feed = store.addCustomFeed(
            title = "Calibre-Web Private",
            url = "https://calibre.example.com/opds",
            username = "admin",
            password = "secretpassword"
        )

        assertTrue(feed.hasAuth)
        assertEquals("Basic YWRtaW46c2VjcmV0cGFzc3dvcmQ=", feed.authHeader())

        val store2 = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val loaded = store2.loadFeeds().first { it.id == feed.id }
        assertEquals("admin", loaded.username)
        assertEquals("secretpassword", loaded.password)
        assertEquals("Basic YWRtaW46c2VjcmV0cGFzc3dvcmQ=", loaded.authHeader())
    }

    @Test
    fun addCustomFeed_withBearerToken_computesHeaderAndPersists() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = OpdsFeedStore.fromContext(context, TestSecretCipher())

        val feed = store.addCustomFeed(
            title = "Kavita Library",
            url = "https://kavita.example.com/api/opds/v1",
            authToken = "my-secret-api-token"
        )

        assertTrue(feed.hasAuth)
        assertEquals("Bearer my-secret-api-token", feed.authHeader())

        val store2 = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val loaded = store2.loadFeeds().first { it.id == feed.id }
        assertEquals("my-secret-api-token", loaded.authToken)
        assertEquals("Bearer my-secret-api-token", loaded.authHeader())
    }

    @Test
    fun removingAnUnknownCatalogChangesNothing() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = OpdsFeedStore.fromContext(context, TestSecretCipher())
        val saved = store.addCustomFeed("Calibre", "https://calibre.test/opds")

        // The ids older versions shipped are ordinary unknown ids now: nothing to remove,
        // and nothing resurrected in their place.
        assertFalse(store.removeCustomFeed("standard_ebooks"))
        assertEquals(listOf(saved.id), store.loadFeeds().map { it.id })
    }

    private fun freshStore(): OpdsFeedStore {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        return OpdsFeedStore.fromContext(context, TestSecretCipher())
    }

    @Test
    fun editingACatalogKeepsItsIdAndTheSavedPasswordOnTheSameServer() {
        val store = freshStore()
        val feed = store.addCustomFeed("Calibre", "https://books.example.com/opds", "reader", "s3cret")

        val edited = store.updateCustomFeed(feed.id, "Home library", "https://books.example.com/opds/v1.2/catalog")

        assertEquals(feed.id, edited!!.id)
        val loaded = store.loadFeeds().single()
        assertEquals("Home library", loaded.title)
        assertEquals("https://books.example.com/opds/v1.2/catalog", loaded.url)
        assertEquals(feed.authHeader(), loaded.authHeader())
    }

    @Test
    fun movingACatalogToAnotherServerDropsTheSavedAccount() {
        val store = freshStore()
        val feed = store.addCustomFeed("Kavita", "https://kavita.example.com/api/opds", authToken = "key-123")

        store.updateCustomFeed(feed.id, "Kavita", "https://elsewhere.example.net/api/opds")

        val loaded = store.loadFeeds().single()
        assertFalse("A token must not follow the catalog to another host", loaded.hasAuth)
    }

    @Test
    fun movingACatalogToAnotherServerTakesTheNewAccount() {
        val store = freshStore()
        val feed = store.addCustomFeed("Calibre", "http://192.168.1.10:8080/opds", "old", "old-pass")

        store.updateCustomFeed(feed.id, "Calibre", "https://calibre.example.com/opds", "new", "new-pass")

        assertEquals(
            "Basic " + java.util.Base64.getEncoder().encodeToString("new:new-pass".toByteArray()),
            store.loadFeeds().single().authHeader()
        )
    }

    @Test
    fun editingOntoAnotherSavedAddressLeavesOneRow() {
        val store = freshStore()
        val first = store.addCustomFeed("First", "https://one.example.com/opds")
        store.addCustomFeed("Second", "https://two.example.com/opds")

        store.updateCustomFeed(first.id, "First", "https://two.example.com/opds")

        val loaded = store.loadFeeds()
        assertEquals(listOf(first.id), loaded.map { it.id })
    }

    @Test
    fun editingAMissingCatalogChangesNothing() {
        val store = freshStore()
        store.addCustomFeed("Only", "https://one.example.com/opds")

        assertEquals(null, store.updateCustomFeed("gone", "X", "https://x.example.com/opds"))
        assertEquals(listOf("Only"), store.loadFeeds().map { it.title })
    }
}
