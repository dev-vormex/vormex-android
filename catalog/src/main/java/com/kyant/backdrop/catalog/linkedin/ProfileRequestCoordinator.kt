package com.kyant.backdrop.catalog.linkedin

import android.content.Context
import com.kyant.backdrop.catalog.data.VormexPerformancePolicy
import com.kyant.backdrop.catalog.network.ApiClient
import com.kyant.backdrop.catalog.network.models.FullProfileResponse
import com.kyant.backdrop.catalog.network.models.ProfileSectionsResponse
import com.kyant.backdrop.catalog.network.models.asFullProfile
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Coalesces navigation prefetch and screen loading into one viewer-scoped request. */
internal object ProfileRequestCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, Deferred<Result<FullProfileResponse>>>()
    private val sectionsInFlight = ConcurrentHashMap<String, Deferred<Result<ProfileSectionsResponse>>>()

    suspend fun request(
        context: Context,
        userId: String,
        includeAll: Boolean = false
    ): Result<FullProfileResponse> {
        val appContext = context.applicationContext
        val cacheOwnerId = ApiClient.getCurrentUserId(appContext) ?: "anonymous"
        val key = "$cacheOwnerId:${userId.trim().lowercase()}:$includeAll"
        val candidate = scope.async(start = CoroutineStart.LAZY) {
            if (includeAll) {
                ApiClient.getProfile(appContext, userId, includeAll = true)
            } else {
                ApiClient.getProfileCore(appContext, userId).map { it.asFullProfile() }
            }
        }
        val active = inFlight.putIfAbsent(key, candidate) ?: candidate
        if (active !== candidate) candidate.cancel()

        return try {
            active.await()
        } finally {
            inFlight.remove(key, active)
        }
    }

    suspend fun requestSections(
        context: Context,
        userId: String
    ): Result<ProfileSectionsResponse> {
        val appContext = context.applicationContext
        val cacheOwnerId = ApiClient.getCurrentUserId(appContext) ?: "anonymous"
        val key = "$cacheOwnerId:${userId.trim().lowercase()}:sections"
        val candidate = scope.async(start = CoroutineStart.LAZY) {
            ApiClient.getProfileSections(appContext, userId)
        }
        val active = sectionsInFlight.putIfAbsent(key, candidate) ?: candidate
        if (active !== candidate) candidate.cancel()
        return try {
            active.await()
        } finally {
            sectionsInFlight.remove(key, active)
        }
    }

    fun prefetch(context: Context, userId: String) {
        val normalizedUserId = userId.trim()
        if (normalizedUserId.isBlank()) return
        val appContext = context.applicationContext
        scope.launch {
            val cacheOwnerId = ApiClient.getCurrentUserId(appContext) ?: "anonymous"
            val cacheStore = ProfileCacheStore(appContext)
            if (
                cacheStore.get(
                    cacheOwnerId,
                    normalizedUserId,
                    VormexPerformancePolicy.ProfileCacheTtlMillis
                ) != null
            ) {
                return@launch
            }

            request(
                appContext,
                normalizedUserId,
                includeAll = !FindRemoteConfig.isEnabled(appContext)
            ).onSuccess { profile ->
                cacheStore.putAliases(
                    cacheOwnerId,
                    listOf(normalizedUserId, profile.user.id, profile.user.username, "@${profile.user.username}"),
                    profile
                )
            }
        }
    }
}
