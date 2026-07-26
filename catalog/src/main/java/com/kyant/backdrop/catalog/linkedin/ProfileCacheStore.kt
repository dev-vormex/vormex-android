package com.kyant.backdrop.catalog.linkedin

import android.content.Context
import com.kyant.backdrop.catalog.data.BoundedFreshCache
import com.kyant.backdrop.catalog.network.models.FullProfileResponse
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

    private val prefs = context.applicationContext.getSharedPreferences(
        "vormex_profile_cache",
        Context.MODE_PRIVATE
    )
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
        val cachedAt = prefs.getLong("${prefix}:cachedAt", 0L)
        if (cachedAt <= 0L || System.currentTimeMillis() - cachedAt > maxAgeMillis) {
            return null
        }

        val rawProfile = prefs.getString("${prefix}:profile", null) ?: return null
        return runCatching {
            CachedProfileSnapshot(
                profile = json.decodeFromString(rawProfile),
                cachedAtMillis = cachedAt
            )
        }.getOrNull()?.also { snapshot ->
            memory.put(prefix, snapshot.profile, snapshot.cachedAtMillis)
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
            val encodedProfile = json.encodeToString(profile)
            val cachedAtMillis = System.currentTimeMillis()
            val editor = prefs.edit()
            uniqueKeys.forEach { targetUserKey ->
                val prefix = keyPrefix(cacheOwnerId, targetUserKey)
                memory.put(prefix, profile, cachedAtMillis)
                editor
                    .putString("${prefix}:profile", encodedProfile)
                    .putLong("${prefix}:cachedAt", cachedAtMillis)
            }
            editor.apply()
        }
    }

    fun remove(cacheOwnerId: String, targetUserKey: String) {
        val prefix = keyPrefix(cacheOwnerId, targetUserKey)
        memory.remove(prefix)
        prefs.edit()
            .remove("${prefix}:profile")
            .remove("${prefix}:cachedAt")
            .apply()
    }

    private fun keyPrefix(cacheOwnerId: String, targetUserKey: String): String {
        return "profile:${cacheOwnerId.safeCacheKey()}:${targetUserKey.safeCacheKey()}"
    }

    private fun String.safeCacheKey(): String = replace(Regex("[^A-Za-z0-9_.-]"), "_")
}
