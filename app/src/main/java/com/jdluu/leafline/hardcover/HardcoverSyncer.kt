package com.jdluu.leafline.hardcover

import com.jdluu.leafline.knownNetworkFailure
import com.jdluu.leafline.library.ReadingStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface HardcoverPushOutcome {
    data object Disabled : HardcoverPushOutcome

    data object SkippedNoIsbn : HardcoverPushOutcome

    data object NoMatchingEdition : HardcoverPushOutcome

    data object StatusOnly : HardcoverPushOutcome

    data object FinishedRemote : HardcoverPushOutcome

    data object Pushed : HardcoverPushOutcome

    data object KeptRead : HardcoverPushOutcome

    data object Unauthorized : HardcoverPushOutcome

    data object RateLimited : HardcoverPushOutcome

    data class Failure(val message: String) : HardcoverPushOutcome

    val isSettled: Boolean
        get() = this == Pushed || this == StatusOnly || this == FinishedRemote || this == KeptRead
}

class HardcoverSyncer(
    private val api: HardcoverApi,
    private val config: () -> HardcoverConfig?,
    private val accessToken: suspend () -> String?,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    suspend fun push(
        identifier: String?,
        status: ReadingStatus,
        progression: Double?
    ): HardcoverPushOutcome = withContext(dispatcher) {
        val current = config()
        if (current == null || !current.enabled) {
            return@withContext HardcoverPushOutcome.Disabled
        }
        val token = accessToken()
        if (token.isNullOrBlank()) {
            return@withContext HardcoverPushOutcome.Disabled
        }

        val isbn = HardcoverIsbn.isbn13From(identifier)
            ?: return@withContext HardcoverPushOutcome.SkippedNoIsbn

        try {
            val userId = current.userId ?: api.userId(token)
            val edition = api.editionByIsbn13(token, isbn)
                ?: return@withContext HardcoverPushOutcome.NoMatchingEdition

            val statusId = HardcoverStatus.idFor(status)
            val existing = api.userBookRead(token, userId, edition.bookId)

            if (existing?.statusId == HardcoverStatus.READ && status != ReadingStatus.FINISHED) {
                return@withContext HardcoverPushOutcome.KeptRead
            }

            val read = existing
                ?: api.insertUserBook(token, edition.bookId, statusId)
                ?: return@withContext HardcoverPushOutcome.Failure("Hardcover did not return the new library entry")

            if (existing != null && HardcoverStatus.shouldChange(existing.statusId, status)) {
                api.updateStatus(token, read.userBookId, statusId)
            }

            if (status == ReadingStatus.FINISHED) {
                return@withContext HardcoverPushOutcome.FinishedRemote
            }

            val pages = HardcoverProgress.pages(progression, read.edition?.pages ?: edition.pages)
                ?: return@withContext HardcoverPushOutcome.StatusOnly
            val readId = read.openReadId
                ?: return@withContext HardcoverPushOutcome.StatusOnly

            api.updateProgress(token, readId, pages)
            HardcoverPushOutcome.Pushed
        } catch (e: HardcoverException) {
            when {
                e.isUnauthorized -> HardcoverPushOutcome.Unauthorized
                e.isRateLimited -> HardcoverPushOutcome.RateLimited
                else -> HardcoverPushOutcome.Failure(e.message ?: "Hardcover request failed")
            }
        } catch (e: Exception) {
            HardcoverPushOutcome.Failure(knownNetworkFailure(e) ?: e.message ?: "Hardcover request failed")
        }
    }
}
