package com.jdluu.leafline.reader.search

data class SearchDecorationSpec(
    val resultId: Int,
    val isActive: Boolean,
    val tint: Int
)

class SearchDecorationPlanner(
    private val maxDecorations: Int = MAX_SEARCH_DECORATIONS,
    private val matchTint: Int = SEARCH_MATCH_TINT,
    private val activeTint: Int = SEARCH_ACTIVE_TINT
) {

    fun planFor(state: BookSearchState, activeResultId: Int?): List<SearchDecorationSpec> {
        return state.results
            .take(maxDecorations)
            .map { result ->
                val active = result.id == activeResultId
                SearchDecorationSpec(
                    resultId = result.id,
                    isActive = active,
                    tint = if (active) activeTint else matchTint
                )
            }
    }

    companion object {
        const val SEARCH_MATCH_TINT = 0x55FFD54F.toInt()

        const val SEARCH_ACTIVE_TINT = 0xCCFF8F00.toInt()

        const val MAX_SEARCH_DECORATIONS = 200
    }
}
