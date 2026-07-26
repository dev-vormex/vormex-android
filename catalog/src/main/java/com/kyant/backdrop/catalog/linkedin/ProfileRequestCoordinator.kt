package com.kyant.backdrop.catalog.linkedin

import android.content.Context
import com.kyant.backdrop.catalog.data.VormexPerformancePolicy
import com.kyant.backdrop.catalog.network.ApiClient
import com.kyant.backdrop.catalog.network.models.FullProfileResponse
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

    suspend fun request(
        context: Context,
        userId: String,
        includeAll: Boolean = false
    ): Result<FullProfileResponse> {
        val appContext = context.applicationContext
        val cacheOwnerId = ApiClient.getCurrentUserId(appContext) ?: "anonymous"
        val key = "$cacheOwnerId:${userId.trim().lowercase()}:$includeAll"
        val candidate = scope.async(start = CoroutineStart.LAZY) {
            ApiClient.getProfile(appContext, userId, includeAll)
        }
        val active = inFlight.putIfAbsent(key, candidate) ?: candidate
        if (active !== candidate) candidate.cancel()

        return try {
            active.await()
        } finally {
            inFlight.remove(key, active)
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

            request(appContext, normalizedUserId).onSuccess { profile ->
                cacheStore.putAliases(
                    cacheOwnerId,
                    listOf(normalizedUserId, profile.user.id, profile.user.username, "@${profile.user.username}"),
                    profile
                )
            }
        }
    }
}
