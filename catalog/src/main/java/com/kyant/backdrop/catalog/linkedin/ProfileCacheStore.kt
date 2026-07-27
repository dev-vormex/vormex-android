package com.kyant.backdrop.catalog.linkedin

import android.content.Context
import com.kyant.backdrop.catalog.data.BoundedFreshCache
import com.kyant.backdrop.catalog.data.discovery.CachedProfileAliasEntity
import com.kyant.backdrop.catalog.data.discovery.CachedProfileEntity
import com.kyant.backdrop.catalog.data.discovery.CachedProfileSectionsEntity
import com.kyant.backdrop.catalog.data.discovery.DiscoveryCacheDatabase
import com.kyant.backdrop.catalog.network.models.FullProfileResponse
import com.kyant.backdrop.catalog.network.models.GitHubProfile
import com.kyant.backdrop.catalog.network.models.ProfileSectionsResponse
import com.kyant.backdrop.catalog.network.models.withSections
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal data class CachedProfileSnapshot(
    val profile: FullProfileResponse,
    val cachedAtMillis: Long
)

internal class ProfileCacheStore(context: Context) {
    private companion object {
        const val MemoryEntryLimit = 32
        val memory = BoundedFreshCache<FullProfileResponse>(MemoryEntryLimit)
    }

    private val dao = DiscoveryCacheDatabase.getInstance(context).discoveryCacheDao()
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun get(
        cacheOwnerId: String,
        targetUserKey: String,
        maxAgeMillis: Long
    ): CachedProfileSnapshot? {
        val prefix = keyPrefix(cacheOwnerId, targetUserKey)
        memory.get(prefix, maxAgeMillis)?.let { cached ->
            return CachedProfileSnapshot(cached.value, cached.cachedAtMillis)
        }
        val entity = dao.getProfile(cacheOwnerId, targetUserKey.normalizedCacheKey()) ?: return null
        if (entity.cachedAtMillis <= 0L || System.currentTimeMillis() - entity.cachedAtMillis > maxAgeMillis) {
            dao.deleteProfileAlias(cacheOwnerId, targetUserKey.normalizedCacheKey())
            return null
        }

        return runCatching {
            val core = json.decodeFromString<FullProfileResponse>(entity.payload)
            val sectionsEntity = dao.getProfileSections(cacheOwnerId, entity.profileId)
                ?.takeIf { System.currentTimeMillis() - it.cachedAtMillis <= maxAgeMillis }
            val profile = sectionsEntity?.let {
                core.withSections(json.decodeFromString<ProfileSectionsResponse>(it.payload))
            } ?: core
            CachedProfileSnapshot(
                profile = profile,
                cachedAtMillis = entity.cachedAtMillis
            )
        }.getOrNull()?.also { snapshot ->
            memory.put(prefix, snapshot.profile, snapshot.cachedAtMillis)
            dao.touchProfile(cacheOwnerId, entity.profileId, System.currentTimeMillis())
            dao.touchProfileSections(cacheOwnerId, entity.profileId, System.currentTimeMillis())
        }
    }

    fun put(
        cacheOwnerId: String,
        targetUserKey: String,
        profile: FullProfileResponse
    ) {
        putAliases(cacheOwnerId, listOf(targetUserKey), profile)
    }

    fun putAliases(
        cacheOwnerId: String,
        targetUserKeys: Collection<String>,
        profile: FullProfileResponse
    ) {
        val uniqueKeys = targetUserKeys.filter { it.isNotBlank() }.distinct()
        if (uniqueKeys.isEmpty()) return

        runCatching {
            val coreProfile = profile.copy(
                github = GitHubProfile(),
                skills = emptyList(),
                experiences = emptyList(),
                education = emptyList(),
                projects = emptyList(),
                certificates = emptyList(),
                achievements = emptyList()
            )
            val encodedProfile = json.encodeToString(coreProfile)
            val cachedAtMillis = System.currentTimeMillis()
            uniqueKeys.forEach { targetUserKey ->
                val prefix = keyPrefix(cacheOwnerId, targetUserKey)
                memory.put(prefix, profile, cachedAtMillis)
            }
            dao.replaceProfile(
                profile = CachedProfileEntity(
                    cacheOwnerId = cacheOwnerId,
                    profileId = profile.user.id,
                    payload = encodedProfile,
                    cachedAtMillis = cachedAtMillis,
                    lastAccessedAtMillis = cachedAtMillis
                ),
                aliases = (uniqueKeys + profile.user.id + profile.user.username + "@${profile.user.username}")
                    .filter { it.isNotBlank() }
                    .distinct()
                    .map { targetKey ->
                        CachedProfileAliasEntity(
                            cacheOwnerId = cacheOwnerId,
                            targetKey = targetKey.normalizedCacheKey(),
                            profileId = profile.user.id
                        )
                    },
                sections = if (
                    profile.github.connected || profile.skills.isNotEmpty() ||
                    profile.experiences.isNotEmpty() || profile.education.isNotEmpty() ||
                    profile.projects.isNotEmpty() || profile.certificates.isNotEmpty() ||
                    profile.achievements.isNotEmpty()
                ) {
                    CachedProfileSectionsEntity(
                        cacheOwnerId = cacheOwnerId,
                        profileId = profile.user.id,
                        payload = json.encodeToString(
                            ProfileSectionsResponse(
                                github = profile.github,
                                skills = profile.skills,
                                experiences = profile.experiences,
                                education = profile.education,
                                projects = profile.projects,
                                certificates = profile.certificates,
                                achievements = profile.achievements
                            )
                        ),
                        cachedAtMillis = cachedAtMillis,
                        lastAccessedAtMillis = cachedAtMillis
                    )
                } else null
            )
        }
    }

    fun remove(cacheOwnerId: String, targetUserKey: String) {
        val prefix = keyPrefix(cacheOwnerId, targetUserKey)
        memory.remove(prefix)
        dao.deleteProfileAlias(cacheOwnerId, targetUserKey.normalizedCacheKey())
    }

    fun clearOwner(cacheOwnerId: String) {
        memory.removePrefix("profile:${cacheOwnerId.safeCacheKey()}:")
        dao.clearOwner(cacheOwnerId)
    }

    private fun keyPrefix(cacheOwnerId: String, targetUserKey: String): String {
        return "profile:${cacheOwnerId.safeCacheKey()}:${targetUserKey.normalizedCacheKey()}"
    }

    private fun String.safeCacheKey(): String = replace(Regex("[^A-Za-z0-9_.-]"), "_")
    private fun String.normalizedCacheKey(): String = trim().lowercase().safeCacheKey()
}
