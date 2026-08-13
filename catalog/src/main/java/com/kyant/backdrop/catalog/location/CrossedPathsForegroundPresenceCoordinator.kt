package com.kyant.backdrop.catalog.location

import android.content.Context
import com.kyant.backdrop.catalog.data.CrossedPathsSessionStore
import com.kyant.backdrop.catalog.network.ApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.kyant.backdrop.catalog.network.models.ProximityHeartbeatRequest
import java.time.Instant
import java.util.UUID

class CrossedPathsForegroundPresenceCoordinator(private val context: Context, private val scope: CoroutineScope) {
    private var job: Job? = null
    private var sequence = 1L
    private var pending: ProximityHeartbeatRequest? = null
    private val foregroundSessionId = UUID.randomUUID().toString()
    fun onForeground() { if (job?.isActive == true) return; job = scope.launch {
        // Event Mode owns the same live-presence slot while it is active.
        if (hasActiveEventSession()) return@launch
        // Public presence remains opt-in. The capability/settings check prevents accidental publication.
        val capabilities = ApiClient.getProximityCapabilities(context).getOrNull()
        if (capabilities?.flags?.publicPresence != true) {
            ApiClient.clearProximityPresence(context)
            return@launch
        }
        val settings = ApiClient.getProximitySettings(context).getOrNull()
        if (settings?.crossedPathsDiscoverable != true || !settings.publicForegroundPresenceEnabled) {
            ApiClient.clearProximityPresence(context)
            return@launch
        }
        while (isActive) {
            pending?.let { request ->
                val capturedAt = runCatching { Instant.parse(request.capturedAt).toEpochMilli() }.getOrDefault(0)
                if (capturedAt < System.currentTimeMillis() - 5 * 60_000L) pending = null
            }
            if (pending == null) {
                CrossedPathsLocationSampler.sample(context).getOrNull()?.let { sample ->
                    pending = ProximityHeartbeatRequest(foregroundSessionId, 1, sequence,
                        sample.sampleId, sample.capturedAt, sample.latitude, sample.longitude, sample.accuracyM, sample.speedMps)
                }
            }
            pending?.let { request ->
                ApiClient.publishProximityPresence(context, request).onSuccess {
                    sequence += 1
                    pending = null
                }
            }
            delay(120_000)
        }
    } }
    fun refresh() {
        job?.cancel()
        job = null
        pending = null
        onForeground()
    }
    fun onBackground() {
        job?.cancel()
        job = null
        pending = null
        scope.launch {
            if (!hasActiveEventSession()) ApiClient.clearProximityPresence(context)
        }
    }

    private suspend fun hasActiveEventSession(): Boolean {
        val eventSession = CrossedPathsSessionStore.read(context) ?: return false
        return !eventSession.stopPending && runCatching {
            Instant.parse(eventSession.expiresAt).toEpochMilli() > System.currentTimeMillis()
        }.getOrDefault(false)
    }
}
