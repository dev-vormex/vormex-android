package com.kyant.backdrop.catalog.linkedin.groups

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupsCacheSnapshotTest {
    @Test
    fun cacheIsFreshInsideTheAllowedWindow() {
        val cached = GroupsCacheSnapshot(value = "groups", savedAtMillis = 1_000L)

        assertTrue(cached.isFresh(maxAgeMillis = 60_000L, nowMillis = 61_000L))
    }

    @Test
    fun cacheIsStaleAfterTheAllowedWindow() {
        val cached = GroupsCacheSnapshot(value = "groups", savedAtMillis = 1_000L)

        assertFalse(cached.isFresh(maxAgeMillis = 60_000L, nowMillis = 61_001L))
    }
}
