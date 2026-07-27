package com.kyant.backdrop.catalog.linkedin

import com.kyant.backdrop.catalog.network.models.PersonInfo

internal data class FindPageDecision(
    val newUserIds: Set<String>,
    val nextCursor: String?,
    val hasMore: Boolean
)

internal fun decideFindPage(
    existingUserIds: Set<String>,
    incomingUserIds: List<String>,
    previousCursor: String?,
    serverNextCursor: String?,
    serverHasMore: Boolean,
    isFirstPage: Boolean
): FindPageDecision {
    val newIds = incomingUserIds.toSet() - existingUserIds
    val safeCursor = serverNextCursor?.takeIf { it.isNotBlank() && it != previousCursor }
    return FindPageDecision(
        newUserIds = newIds,
        nextCursor = safeCursor,
        hasMore = serverHasMore && safeCursor != null && (isFirstPage || newIds.isNotEmpty())
    )
}

internal fun PersonInfo.productionDisplayName(): String =
    name?.trim().takeUnless { it.isNullOrBlank() }
        ?: username?.trim().takeUnless { it.isNullOrBlank() }
        ?: "Vormex user"
