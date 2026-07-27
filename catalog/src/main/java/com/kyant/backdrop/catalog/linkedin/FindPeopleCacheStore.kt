package com.kyant.backdrop.catalog.linkedin

import android.content.Context
import com.kyant.backdrop.catalog.data.discovery.CachedDiscoveryQueryEntity
import com.kyant.backdrop.catalog.data.discovery.CachedDiscoveryQueryPersonEntity
import com.kyant.backdrop.catalog.data.discovery.CachedPersonEntity
import com.kyant.backdrop.catalog.data.discovery.CachedRecentSearchEntity
import com.kyant.backdrop.catalog.data.discovery.DiscoveryCacheDatabase
import com.kyant.backdrop.catalog.network.models.PersonInfo
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class CachedFindPeopleResult(
    val people: List<PersonInfo>,
    val total: Int,
    val hasMore: Boolean,
    val page: Int,
    val nextCursor: String?,
    val cachedAtMillis: Long
)

internal object FindPeopleCacheStore {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun readAllPeople(
        context: Context,
        cacheOwnerId: String?,
        queryKey: String,
        maxAgeMillis: Long
    ): CachedFindPeopleResult? {
        val ownerId = cacheOwnerId?.takeIf { it.isNotBlank() } ?: return null
        val dao = DiscoveryCacheDatabase.getInstance(context).discoveryCacheDao()
        val query = dao.getQuery(ownerId, queryKey) ?: return null
        val now = System.currentTimeMillis()
        if (now - query.cachedAtMillis > maxAgeMillis) {
            dao.deleteQueryPeople(ownerId, queryKey)
            dao.deleteQuery(ownerId, queryKey)
            return null
        }
        val people = dao.getQueryPeople(ownerId, queryKey).mapNotNull { row ->
            runCatching { json.decodeFromString<PersonInfo>(row.payload) }.getOrNull()
        }
        dao.touchQuery(ownerId, queryKey, now)
        dao.touchQueryPeople(ownerId, queryKey, now)
        return CachedFindPeopleResult(
            people = people,
            total = query.total,
            hasMore = query.hasMore,
            page = query.page,
            nextCursor = query.nextCursor,
            cachedAtMillis = query.cachedAtMillis
        )
    }

    fun writeAllPeople(
        context: Context,
        cacheOwnerId: String?,
        queryKey: String,
        people: List<PersonInfo>,
        total: Int,
        hasMore: Boolean,
        page: Int,
        nextCursor: String?
    ) {
        val ownerId = cacheOwnerId?.takeIf { it.isNotBlank() } ?: return
        val now = System.currentTimeMillis()
        val personEntities = people.map { person ->
            CachedPersonEntity(
                cacheOwnerId = ownerId,
                userId = person.id,
                payload = json.encodeToString(person),
                updatedAtMillis = now,
                lastAccessedAtMillis = now
            )
        }
        val ordering = people.mapIndexed { index, person ->
            CachedDiscoveryQueryPersonEntity(ownerId, queryKey, person.id, index)
        }
        DiscoveryCacheDatabase.getInstance(context).discoveryCacheDao().replaceQuery(
            query = CachedDiscoveryQueryEntity(
                cacheOwnerId = ownerId,
                queryKey = queryKey,
                total = total,
                hasMore = hasMore,
                page = page,
                nextCursor = nextCursor,
                cachedAtMillis = now,
                lastAccessedAtMillis = now
            ),
            people = personEntities,
            orderedPeople = ordering
        )
    }

    fun recordRecentSearch(context: Context, cacheOwnerId: String?, query: String) {
        val ownerId = cacheOwnerId?.takeIf { it.isNotBlank() } ?: return
        val displayQuery = query.trim().replace(Regex("\\s+"), " ").take(80)
        if (displayQuery.length < 2) return
        val dao = DiscoveryCacheDatabase.getInstance(context).discoveryCacheDao()
        dao.upsertRecentSearch(
            CachedRecentSearchEntity(
                cacheOwnerId = ownerId,
                normalizedQuery = displayQuery.lowercase(),
                displayQuery = displayQuery,
                searchedAtMillis = System.currentTimeMillis()
            )
        )
        dao.trimRecentSearches(ownerId, 50)
    }

    fun readRecentSearches(context: Context, cacheOwnerId: String?, limit: Int = 8): List<String> {
        val ownerId = cacheOwnerId?.takeIf { it.isNotBlank() } ?: return emptyList()
        return DiscoveryCacheDatabase.getInstance(context).discoveryCacheDao()
            .getRecentSearches(ownerId, limit.coerceIn(1, 50))
            .map { it.displayQuery }
    }
}
