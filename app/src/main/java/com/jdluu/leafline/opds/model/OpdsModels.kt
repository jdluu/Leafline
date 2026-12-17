package com.jdluu.leafline.opds.model

import com.jdluu.leafline.library.LibraryBook

/**
 * Representation of an OPDS catalog feed source (built-in or user-added custom feed).
 */
data class OpdsFeedSource(
    val id: String,
    val title: String,
    val url: String,
    val isBuiltIn: Boolean = false,
    val description: String? = null,
    val username: String? = null,
    val password: String? = null,
    val authToken: String? = null
) {
    /**
     * Computes the Authorization header string (HTTP Basic or Bearer) if credentials are present.
     */
    fun authHeader(): String? {
        if (!authToken.isNullOrBlank()) {
            return "Bearer ${authToken.trim()}"
        }
        if (!username.isNullOrBlank() || !password.isNullOrBlank()) {
            val user = username.orEmpty()
            val pass = password.orEmpty()
            val credentials = "$user:$pass"
            val encoded = java.util.Base64.getEncoder().encodeToString(credentials.toByteArray(Charsets.UTF_8))
            return "Basic $encoded"
        }
        return null
    }

    val hasAuth: Boolean
        get() = !authToken.isNullOrBlank() || !username.isNullOrBlank() || !password.isNullOrBlank()
}

/**
 * An individual publication item available for download in an OPDS catalog.
 */
data class OpdsBook(
    val id: String,
    val title: String,
    val author: String? = null,
    val summary: String? = null,
    val coverUrl: String? = null,
    val downloadUrl: String? = null,
    val categories: List<String> = emptyList(),
    /** Each author on its own; [author] joins them for display. */
    val authors: List<String> = emptyList(),
    val series: String? = null,
    /** The book's number in [series], such as 2.0 or 8.5. */
    val seriesPosition: Double? = null,
    val publisher: String? = null,
    /** BCP 47 code, such as "en" or "pt-BR". */
    val language: String? = null,
    val publishedYear: Int? = null
) {
    /** "Blood and Ash #2", as the library writes it, or null outside a series. */
    fun formattedSeries(): String? {
        val name = series?.trim()?.ifEmpty { null } ?: return null
        val position = seriesPosition ?: return name
        val number = if (position % 1.0 == 0.0) position.toLong().toString() else position.toString()
        return "$name #$number"
    }
}

/**
 * A navigation link within an OPDS catalog (e.g. subcategory, author shelf, genre).
 */
data class OpdsNavigationLink(
    val title: String,
    val href: String,
    val subtitle: String? = null,
    val count: Int? = null
)

/**
 * A named group of publications or navigation links within an OPDS feed.
 */
data class OpdsGroup(
    val title: String,
    val books: List<OpdsBook> = emptyList(),
    val navigationLinks: List<OpdsNavigationLink> = emptyList()
)

/**
 * The parsed result of an OPDS feed (compatible with OPDS 1.x and OPDS 2.0).
 */
data class OpdsFeedResult(
    val title: String,
    val feedUrl: String,
    val books: List<OpdsBook> = emptyList(),
    val navigationLinks: List<OpdsNavigationLink> = emptyList(),
    val groups: List<OpdsGroup> = emptyList(),
    val searchTemplateUrl: String? = null,
    val nextPageUrl: String? = null,
    val previousPageUrl: String? = null,
    /** How many books the whole shelf holds across its pages, when the catalog says. */
    val totalBooks: Int? = null
) {
    /** The shelf's full count, only while it is more than the books already shown. */
    val unshownTotal: Int?
        get() = totalBooks?.takeIf { it > books.size }
}

/**
 * An item in the breadcrumb navigation stack for hierarchical catalog browsing.
 */
data class BreadcrumbItem(
    val title: String,
    val url: String
)

/**
 * Lifecycle state of a catalog book download and import.
 */
sealed interface DownloadStatus {
    object Idle : DownloadStatus
    data class Downloading(val progressFraction: Float) : DownloadStatus
    object Importing : DownloadStatus
    data class Success(val book: LibraryBook) : DownloadStatus
    /** [message] is the network's explanation, when it gave one. */
    data class Error(val reason: DownloadFailure, val message: String? = null) : DownloadStatus
}

/** Why a catalog download did not reach the library. The catalog screen puts it into words. */
enum class DownloadFailure { NO_LINK, NOT_EPUB, DRM_PROTECTED, FAILED
}
