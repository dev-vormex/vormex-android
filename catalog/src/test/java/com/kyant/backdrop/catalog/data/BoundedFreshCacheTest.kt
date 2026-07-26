package com.kyant.backdrop.catalog.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoundedFreshCacheTest {
    @Test
    fun cacheEvictsLeastRecentlyUsedEntryAtItsBound() {
        var now = 1_000L
        val cache = BoundedFreshCache<String>(maxEntries = 2) { now }
        cache.put("one", "1")
        cache.put("two", "2")
        cache.get("one", maxAgeMillis = 10_000)
        cache.put("three", "3")

        assertNull(cache.get("two", maxAgeMillis = 10_000))
        assertEquals("1", cache.get("one", maxAgeMillis = 10_000)?.value)
        assertEquals(2, cache.sizeForTest())
    }

    @Test
    fun staleEntryIsRemovedInsteadOfRendered() {
        var now = 1_000L
        val cache = BoundedFreshCache<String>(maxEntries = 2) { now }
        cache.put("profile", "cached")
        now = 5_001L

        assertNull(cache.get("profile", maxAgeMillis = 4_000L))
        assertEquals(0, cache.sizeForTest())
    }
}
