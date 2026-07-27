package com.kyant.backdrop.catalog.linkedin

import com.kyant.backdrop.catalog.network.models.ConnectionMutationPayload
import com.kyant.backdrop.catalog.network.models.ConnectionResponse
import com.kyant.backdrop.catalog.network.models.PersonInfo
import com.kyant.backdrop.catalog.network.models.PersonRelationship
import com.kyant.backdrop.catalog.network.models.canonicalRelationship
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FindProductionPolicyTest {
    @Test
    fun paginationStopsOnRepeatedCursorOrPageWithNoNewUsers() {
        val repeated = decideFindPage(
            existingUserIds = setOf("a"),
            incomingUserIds = listOf("b"),
            previousCursor = "cursor-1",
            serverNextCursor = "cursor-1",
            serverHasMore = true,
            isFirstPage = false
        )
        assertFalse(repeated.hasMore)
        assertNull(repeated.nextCursor)

        val duplicateOnly = decideFindPage(
            existingUserIds = setOf("a", "b"),
            incomingUserIds = listOf("a", "b"),
            previousCursor = "cursor-1",
            serverNextCursor = "cursor-2",
            serverHasMore = true,
            isFirstPage = false
        )
        assertFalse(duplicateOnly.hasMore)
        assertEquals(emptySet<String>(), duplicateOnly.newUserIds)
    }

    @Test
    fun paginationContinuesWithUniqueUsersAndNewCursor() {
        val decision = decideFindPage(
            existingUserIds = setOf("a"),
            incomingUserIds = listOf("a", "b", "b"),
            previousCursor = "cursor-1",
            serverNextCursor = "cursor-2",
            serverHasMore = true,
            isFirstPage = false
        )
        assertTrue(decision.hasMore)
        assertEquals(setOf("b"), decision.newUserIds)
        assertEquals("cursor-2", decision.nextCursor)
    }

    @Test
    fun displayNameNeverDisappearsForBlankData() {
        assertEquals("Ada", PersonInfo(id = "1", name = " Ada ", username = "ada").productionDisplayName())
        assertEquals("ada", PersonInfo(id = "2", name = "  ", username = "ada").productionDisplayName())
        assertEquals("Vormex user", PersonInfo(id = "3", name = "", username = " ").productionDisplayName())
    }

    @Test
    fun connectionResponsePrefersCanonicalRelationshipAndFallsBackToNestedId() {
        val canonical = ConnectionResponse(
            relationship = PersonRelationship("connected", "c1"),
            connection = ConnectionMutationPayload("legacy", "ACCEPTED")
        ).canonicalRelationship("none")
        assertEquals(PersonRelationship("connected", "c1"), canonical)

        val fallback = ConnectionResponse(
            connection = ConnectionMutationPayload("c2", "PENDING")
        ).canonicalRelationship("pending_sent")
        assertEquals(PersonRelationship("pending_sent", "c2"), fallback)
    }
}
