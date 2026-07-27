package com.kyant.backdrop.catalog.linkedin

import com.kyant.backdrop.catalog.network.models.PersonInfo

internal const val FindPersonCardMinWidthDp = 136
internal const val FindPersonCardAspectRatio = 0.70f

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

internal data class ProductionPersonCardContent(
    val headline: String,
    val education: String,
    val visibleTags: List<String>,
    val remainingTags: Int
)

internal fun PersonInfo.productionCardContent(): ProductionPersonCardContent {
    val tags = skills.ifEmpty { interests }
        .map { it.trim() }
        .filter { it.isNotBlank() }
    val visibleTags = tags.take(3)
    val descriptions = listOfNotNull(
        headline?.trim().takeUnless { it.isNullOrBlank() },
        bio?.trim().takeUnless { it.isNullOrBlank() }
    ).distinct()
    return ProductionPersonCardContent(
        headline = descriptions.joinToString(" \u00B7 "),
        education = listOfNotNull(
            college?.trim().takeUnless { it.isNullOrBlank() },
            branch?.trim().takeUnless { it.isNullOrBlank() }
        ).joinToString(" \u00B7 "),
        visibleTags = visibleTags,
        remainingTags = (tags.size - visibleTags.size).coerceAtLeast(0)
    )
}
