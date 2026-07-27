package com.kyant.backdrop.catalog.data.discovery

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction

@Entity(
    tableName = "discovery_people",
    primaryKeys = ["cacheOwnerId", "userId"],
    indices = [Index(value = ["cacheOwnerId", "lastAccessedAtMillis"])]
)
data class CachedPersonEntity(
    val cacheOwnerId: String,
    val userId: String,
    val payload: String,
    val updatedAtMillis: Long,
    val lastAccessedAtMillis: Long
)

@Entity(
    tableName = "discovery_queries",
    primaryKeys = ["cacheOwnerId", "queryKey"],
    indices = [Index(value = ["cacheOwnerId", "lastAccessedAtMillis"])]
)
data class CachedDiscoveryQueryEntity(
    val cacheOwnerId: String,
    val queryKey: String,
    val total: Int,
    val hasMore: Boolean,
    val page: Int,
    val nextCursor: String?,
    val cachedAtMillis: Long,
    val lastAccessedAtMillis: Long
)

@Entity(
    tableName = "discovery_query_people",
    primaryKeys = ["cacheOwnerId", "queryKey", "userId"],
    indices = [
        Index(value = ["cacheOwnerId", "queryKey", "position"], unique = true),
        Index(value = ["cacheOwnerId", "userId"])
    ]
)
data class CachedDiscoveryQueryPersonEntity(
    val cacheOwnerId: String,
    val queryKey: String,
    val userId: String,
    val position: Int
)

data class CachedPersonPayloadRow(val payload: String)

@Entity(
    tableName = "discovery_profiles",
    primaryKeys = ["cacheOwnerId", "profileId"],
    indices = [Index(value = ["cacheOwnerId", "lastAccessedAtMillis"])]
)
data class CachedProfileEntity(
    val cacheOwnerId: String,
    val profileId: String,
    val payload: String,
    val cachedAtMillis: Long,
    val lastAccessedAtMillis: Long
)

@Entity(
    tableName = "discovery_profile_aliases",
    primaryKeys = ["cacheOwnerId", "targetKey"],
    indices = [Index(value = ["cacheOwnerId", "profileId"])]
)
data class CachedProfileAliasEntity(
    val cacheOwnerId: String,
    val targetKey: String,
    val profileId: String
)

@Entity(
    tableName = "discovery_profile_sections",
    primaryKeys = ["cacheOwnerId", "profileId"],
    indices = [Index(value = ["cacheOwnerId", "lastAccessedAtMillis"])]
)
data class CachedProfileSectionsEntity(
    val cacheOwnerId: String,
    val profileId: String,
    val payload: String,
    val cachedAtMillis: Long,
    val lastAccessedAtMillis: Long
)

@Entity(
    tableName = "discovery_recent_searches",
    primaryKeys = ["cacheOwnerId", "normalizedQuery"],
    indices = [Index(value = ["cacheOwnerId", "searchedAtMillis"])]
)
data class CachedRecentSearchEntity(
    val cacheOwnerId: String,
    val normalizedQuery: String,
    val displayQuery: String,
    val searchedAtMillis: Long
)

@Dao
abstract class DiscoveryCacheDao {
    @Query("SELECT * FROM discovery_queries WHERE cacheOwnerId = :ownerId AND queryKey = :queryKey LIMIT 1")
    abstract fun getQuery(ownerId: String, queryKey: String): CachedDiscoveryQueryEntity?

    @Query(
        """
        SELECT p.payload
        FROM discovery_query_people qp
        INNER JOIN discovery_people p
          ON p.cacheOwnerId = qp.cacheOwnerId AND p.userId = qp.userId
        WHERE qp.cacheOwnerId = :ownerId AND qp.queryKey = :queryKey
        ORDER BY qp.position ASC
        """
    )
    abstract fun getQueryPeople(ownerId: String, queryKey: String): List<CachedPersonPayloadRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun upsertPeople(people: List<CachedPersonEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun upsertQuery(query: CachedDiscoveryQueryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun upsertQueryPeople(people: List<CachedDiscoveryQueryPersonEntity>)

    @Query("DELETE FROM discovery_query_people WHERE cacheOwnerId = :ownerId AND queryKey = :queryKey")
    abstract fun deleteQueryPeople(ownerId: String, queryKey: String)

    @Query("DELETE FROM discovery_queries WHERE cacheOwnerId = :ownerId AND queryKey = :queryKey")
    abstract fun deleteQuery(ownerId: String, queryKey: String)

    @Query("UPDATE discovery_queries SET lastAccessedAtMillis = :now WHERE cacheOwnerId = :ownerId AND queryKey = :queryKey")
    abstract fun touchQuery(ownerId: String, queryKey: String, now: Long)

    @Query(
        """
        UPDATE discovery_people SET lastAccessedAtMillis = :now
        WHERE cacheOwnerId = :ownerId AND userId IN (
          SELECT userId FROM discovery_query_people
          WHERE cacheOwnerId = :ownerId AND queryKey = :queryKey
        )
        """
    )
    abstract fun touchQueryPeople(ownerId: String, queryKey: String, now: Long)

    @Query(
        """
        SELECT p.* FROM discovery_profile_aliases a
        INNER JOIN discovery_profiles p
          ON p.cacheOwnerId = a.cacheOwnerId AND p.profileId = a.profileId
        WHERE a.cacheOwnerId = :ownerId AND a.targetKey = :targetKey LIMIT 1
        """
    )
    abstract fun getProfile(ownerId: String, targetKey: String): CachedProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun upsertProfile(profile: CachedProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun upsertProfileAliases(aliases: List<CachedProfileAliasEntity>)

    @Query("DELETE FROM discovery_profile_aliases WHERE cacheOwnerId = :ownerId AND targetKey = :targetKey")
    abstract fun deleteProfileAlias(ownerId: String, targetKey: String)

    @Query("UPDATE discovery_profiles SET lastAccessedAtMillis = :now WHERE cacheOwnerId = :ownerId AND profileId = :profileId")
    abstract fun touchProfile(ownerId: String, profileId: String, now: Long)

    @Query("SELECT * FROM discovery_profile_sections WHERE cacheOwnerId = :ownerId AND profileId = :profileId LIMIT 1")
    abstract fun getProfileSections(ownerId: String, profileId: String): CachedProfileSectionsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun upsertProfileSections(sections: CachedProfileSectionsEntity)

    @Query("DELETE FROM discovery_profile_sections WHERE cacheOwnerId = :ownerId AND profileId = :profileId")
    abstract fun deleteProfileSections(ownerId: String, profileId: String)

    @Query("UPDATE discovery_profile_sections SET lastAccessedAtMillis = :now WHERE cacheOwnerId = :ownerId AND profileId = :profileId")
    abstract fun touchProfileSections(ownerId: String, profileId: String, now: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract fun upsertRecentSearch(search: CachedRecentSearchEntity)

    @Query("SELECT * FROM discovery_recent_searches WHERE cacheOwnerId = :ownerId ORDER BY searchedAtMillis DESC LIMIT :limit")
    abstract fun getRecentSearches(ownerId: String, limit: Int): List<CachedRecentSearchEntity>

    @Query("DELETE FROM discovery_people WHERE cacheOwnerId = :ownerId AND userId NOT IN (SELECT userId FROM discovery_people WHERE cacheOwnerId = :ownerId ORDER BY lastAccessedAtMillis DESC LIMIT :limit)")
    abstract fun trimPeople(ownerId: String, limit: Int)

    @Query("DELETE FROM discovery_profiles WHERE cacheOwnerId = :ownerId AND profileId NOT IN (SELECT profileId FROM discovery_profiles WHERE cacheOwnerId = :ownerId ORDER BY lastAccessedAtMillis DESC LIMIT :limit)")
    abstract fun trimProfiles(ownerId: String, limit: Int)

    @Query("DELETE FROM discovery_profile_aliases WHERE cacheOwnerId = :ownerId AND profileId NOT IN (SELECT profileId FROM discovery_profiles WHERE cacheOwnerId = :ownerId)")
    abstract fun deleteOrphanedProfileAliases(ownerId: String)

    @Query("DELETE FROM discovery_profile_sections WHERE cacheOwnerId = :ownerId AND profileId NOT IN (SELECT profileId FROM discovery_profiles WHERE cacheOwnerId = :ownerId)")
    abstract fun deleteOrphanedProfileSections(ownerId: String)

    @Query("DELETE FROM discovery_queries WHERE cacheOwnerId = :ownerId AND queryKey NOT IN (SELECT queryKey FROM discovery_queries WHERE cacheOwnerId = :ownerId ORDER BY lastAccessedAtMillis DESC LIMIT :limit)")
    abstract fun trimQueries(ownerId: String, limit: Int)

    @Query("DELETE FROM discovery_recent_searches WHERE cacheOwnerId = :ownerId AND normalizedQuery NOT IN (SELECT normalizedQuery FROM discovery_recent_searches WHERE cacheOwnerId = :ownerId ORDER BY searchedAtMillis DESC LIMIT :limit)")
    abstract fun trimRecentSearches(ownerId: String, limit: Int)

    @Query("DELETE FROM discovery_query_people WHERE cacheOwnerId = :ownerId AND queryKey NOT IN (SELECT queryKey FROM discovery_queries WHERE cacheOwnerId = :ownerId)")
    abstract fun deleteOrphanedQueryPeople(ownerId: String)

    @Query("DELETE FROM discovery_people WHERE cacheOwnerId = :ownerId AND userId NOT IN (SELECT userId FROM discovery_query_people WHERE cacheOwnerId = :ownerId)")
    abstract fun deleteOrphanedPeople(ownerId: String)

    @Query("DELETE FROM discovery_people WHERE cacheOwnerId = :ownerId")
    abstract fun clearPeople(ownerId: String)

    @Query("DELETE FROM discovery_query_people WHERE cacheOwnerId = :ownerId")
    abstract fun clearQueryPeople(ownerId: String)

    @Query("DELETE FROM discovery_queries WHERE cacheOwnerId = :ownerId")
    abstract fun clearQueries(ownerId: String)

    @Query("DELETE FROM discovery_profiles WHERE cacheOwnerId = :ownerId")
    abstract fun clearProfiles(ownerId: String)

    @Query("DELETE FROM discovery_profile_aliases WHERE cacheOwnerId = :ownerId")
    abstract fun clearProfileAliases(ownerId: String)

    @Query("DELETE FROM discovery_profile_sections WHERE cacheOwnerId = :ownerId")
    abstract fun clearProfileSections(ownerId: String)

    @Query("DELETE FROM discovery_recent_searches WHERE cacheOwnerId = :ownerId")
    abstract fun clearRecentSearches(ownerId: String)

    @Transaction
    open fun replaceQuery(
        query: CachedDiscoveryQueryEntity,
        people: List<CachedPersonEntity>,
        orderedPeople: List<CachedDiscoveryQueryPersonEntity>
    ) {
        if (people.isNotEmpty()) upsertPeople(people)
        upsertQuery(query)
        deleteQueryPeople(query.cacheOwnerId, query.queryKey)
        if (orderedPeople.isNotEmpty()) upsertQueryPeople(orderedPeople)
        trimQueries(query.cacheOwnerId, 50)
        deleteOrphanedQueryPeople(query.cacheOwnerId)
        trimPeople(query.cacheOwnerId, 1_000)
    }

    @Transaction
    open fun replaceProfile(
        profile: CachedProfileEntity,
        aliases: List<CachedProfileAliasEntity>,
        sections: CachedProfileSectionsEntity? = null
    ) {
        upsertProfile(profile)
        if (aliases.isNotEmpty()) upsertProfileAliases(aliases)
        if (sections != null) upsertProfileSections(sections)
        trimProfiles(profile.cacheOwnerId, 100)
        deleteOrphanedProfileAliases(profile.cacheOwnerId)
        deleteOrphanedProfileSections(profile.cacheOwnerId)
    }

    @Transaction
    open fun clearOwner(ownerId: String) {
        clearQueryPeople(ownerId)
        clearQueries(ownerId)
        clearPeople(ownerId)
        clearProfileAliases(ownerId)
        clearProfileSections(ownerId)
        clearProfiles(ownerId)
        clearRecentSearches(ownerId)
    }
}

@Database(
    entities = [
        CachedPersonEntity::class,
        CachedDiscoveryQueryEntity::class,
        CachedDiscoveryQueryPersonEntity::class,
        CachedProfileEntity::class,
        CachedProfileAliasEntity::class,
        CachedProfileSectionsEntity::class,
        CachedRecentSearchEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class DiscoveryCacheDatabase : RoomDatabase() {
    abstract fun discoveryCacheDao(): DiscoveryCacheDao

    companion object {
        @Volatile private var instance: DiscoveryCacheDatabase? = null

        fun getInstance(context: Context): DiscoveryCacheDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DiscoveryCacheDatabase::class.java,
                    "discovery_cache.db"
                ).build().also { instance = it }
            }
    }
}
