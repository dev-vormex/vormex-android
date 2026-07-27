package com.kyant.backdrop.catalog.data

internal data class FreshCacheValue<T>(
    val value: T,
    val cachedAtMillis: Long
)

/** Small access-ordered LRU used for hot navigation data, never an unbounded app cache. */
internal class BoundedFreshCache<T>(
    private val maxEntries: Int,
    private val clock: () -> Long = System::currentTimeMillis
) {
    init {
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    private val entries = object : LinkedHashMap<String, FreshCacheValue<T>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FreshCacheValue<T>>?): Boolean {
            return size > maxEntries
        }
    }

    @Synchronized
    fun get(key: String, maxAgeMillis: Long): FreshCacheValue<T>? {
        val entry = entries[key] ?: return null
        if (maxAgeMillis <= 0L || clock() - entry.cachedAtMillis > maxAgeMillis) {
            entries.remove(key)
            return null
        }
        return entry
    }

    @Synchronized
    fun put(key: String, value: T, cachedAtMillis: Long = clock()) {
        entries[key] = FreshCacheValue(value, cachedAtMillis)
    }

    @Synchronized
    fun remove(key: String) {
        entries.remove(key)
    }

    @Synchronized
    fun removePrefix(prefix: String) {
        entries.keys.removeAll { it.startsWith(prefix) }
    }

    @Synchronized
    internal fun sizeForTest(): Int = entries.size
}
