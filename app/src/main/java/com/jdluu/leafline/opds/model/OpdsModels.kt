package com.jdluu.leafline.opds.model

import com.jdluu.leafline.library.LibraryBook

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

data class OpdsBook(
    val id: String,
    val title: String,
    val author: String? = null,
    val summary: String? = null,
    val coverUrl: String? = null,
    val downloadUrl: String? = null,
    val categories: List<String> = emptyList(),
    val authors: List<String> = emptyList(),
    val series: String? = null,
    val seriesPosition: Double? = null,
    val publisher: String? = null,
    val language: String? = null,
    val publishedYear: Int? = null,
    val sizeBytes: Long? = null
) {
    fun formattedSeries(): String? {
        val name = series?.trim()?.ifEmpty { null } ?: return null
        val position = seriesPosition ?: return name
        val number = if (position % 1.0 == 0.0) position.toLong().toString() else position.toString()
        return "$name #$number"
    }
}

data class OpdsNavigationLink(
    val title: String,
    val href: String,
    val subtitle: String? = null,
    val count: Int? = null
)

data class OpdsGroup(
    val title: String,
    val books: List<OpdsBook> = emptyList(),
    val navigationLinks: List<OpdsNavigationLink> = emptyList()
)

data class OpdsFeedResult(
    val title: String,
    val feedUrl: String,
    val books: List<OpdsBook> = emptyList(),
    val navigationLinks: List<OpdsNavigationLink> = emptyList(),
    val groups: List<OpdsGroup> = emptyList(),
    val searchTemplateUrl: String? = null,
    val nextPageUrl: String? = null,
    val previousPageUrl: String? = null,
    val totalBooks: Int? = null
) {
    val unshownTotal: Int?
        get() = totalBooks?.takeIf { it > books.size }
}

data class BreadcrumbItem(
    val title: String,
    val url: String
)

sealed interface DownloadStatus {
    object Idle : DownloadStatus
    object Waiting : DownloadStatus
    data class Downloading(val progressFraction: Float) : DownloadStatus
    object Importing : DownloadStatus
    data class Success(val bookStableId: String) : DownloadStatus
    data class Error(val reason: DownloadFailure, val message: String? = null) : DownloadStatus

    val isActive: Boolean
        get() = this === Waiting || this is Downloading || this === Importing
}

enum class DownloadFailure { NO_LINK, NOT_EPUB, DRM_PROTECTED, FAILED }
