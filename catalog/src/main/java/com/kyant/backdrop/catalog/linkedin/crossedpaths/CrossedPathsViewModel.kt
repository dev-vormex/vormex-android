package com.kyant.backdrop.catalog.linkedin.crossedpaths

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kyant.backdrop.catalog.VormexApplication
import com.kyant.backdrop.catalog.data.CrossedPathsSessionStore
import com.kyant.backdrop.catalog.data.StoredCrossedPathsSession
import com.kyant.backdrop.catalog.location.CrossedPathsLocationSampler
import com.kyant.backdrop.catalog.location.CrossedPathsLocationService
import com.kyant.backdrop.catalog.network.ApiClient
import com.kyant.backdrop.catalog.network.models.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

data class CrossedPathsUiState(val loading: Boolean = true, val capabilities: ProximityCapabilities? = null,
    val settings: ProximitySettings? = null,
    val session: ProximitySessionState? = null, val live: ProximityLiveData = ProximityLiveData(),
    val history: ProximityHistoryData = ProximityHistoryData(), val summaries: List<ProximitySummary> = emptyList(),
    val eventServiceRunning: Boolean = false, val loadingMore: Boolean = false,
    val updatingNormalMode: Boolean = false, val error: String? = null,
    val actionMessage: String? = null)

class CrossedPathsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.applicationContext
    private val vormexApplication = application as? VormexApplication
    private val _state = MutableStateFlow(CrossedPathsUiState())
    val state: StateFlow<CrossedPathsUiState> = _state.asStateFlow()
    private var currentTab = "live"
    private var currentQuery = ""
    private var currentSort = "recent"
    private var currentFilters: Set<String> = emptySet()
    private var previewSample: ProximitySample? = null
    init { reconcile() }

    fun locationPermissionDenied() {
        _state.value = _state.value.copy(error = "Location permission is required to discover nearby people.")
    }

    fun setNormalModeEnabled(enabled: Boolean) = viewModelScope.launch {
        if (_state.value.updatingNormalMode) return@launch
        _state.value = _state.value.copy(updatingNormalMode = true, error = null, actionMessage = null)
        if (enabled) {
            val sample = CrossedPathsLocationSampler.sample(app).getOrElse {
                _state.value = _state.value.copy(updatingNormalMode = false, error = locationError(it))
                return@launch
            }
            previewSample = sample
            _state.value = _state.value.copy(live = withViewerLocation(_state.value.live, sample))
        }
        val current = _state.value.settings ?: ApiClient.getProximitySettings(app).getOrElse {
            _state.value = _state.value.copy(updatingNormalMode = false, error = apiError(it))
            return@launch
        }
        val desired = current.copy(
            crossedPathsDiscoverable = current.crossedPathsDiscoverable || enabled,
            publicForegroundPresenceEnabled = enabled,
        )
        ApiClient.updateProximitySettings(app, desired).fold(
            onSuccess = { updated ->
                _state.value = _state.value.copy(
                    settings = updated,
                    updatingNormalMode = false,
                    error = null,
                    actionMessage = if (enabled) "Normal mode is on while you use Vormex." else "Normal mode is off.",
                )
                vormexApplication?.refreshCrossedPathsPresence()
                refresh("live")
            },
            onFailure = { error ->
                _state.value = _state.value.copy(updatingNormalMode = false, error = apiError(error))
            },
        )
    }
    fun reconcile() = viewModelScope.launch {
        var stored = CrossedPathsSessionStore.read(app)
        if (stored?.stopPending == true) {
            if (ApiClient.stopProximitySession(app, stored.sessionId).isSuccess) {
                CrossedPathsSessionStore.clear(app)
                stored = null
            }
        }
        val capabilitiesResult = ApiClient.getProximityCapabilities(app)
        val settingsResult = ApiClient.getProximitySettings(app)
        val capabilities = capabilitiesResult.getOrNull()
        val settings = settingsResult.getOrNull()
        val sessionResult = ApiClient.getCurrentProximitySession(app)
        val serverSession = sessionResult.getOrNull()
        val storedExpired = stored?.expiresAt?.let {
            runCatching { Instant.parse(it).toEpochMilli() <= System.currentTimeMillis() }.getOrDefault(true)
        } ?: false
        if (storedExpired || (sessionResult.isSuccess && serverSession == null)) {
            CrossedPathsSessionStore.clear(app)
            stored = null
        }
        val recoverableStoredSession = stored?.takeIf { !it.stopPending }?.let {
            ProximitySessionState(it.sessionId, it.generation, "active", it.radiusM, it.expiresAt)
        }
        val session = serverSession ?: if (sessionResult.isFailure) recoverableStoredSession else null
        val summaries = ApiClient.getPendingProximitySummaries(app).getOrNull() ?: _state.value.summaries
        val serviceRunning = session != null && CrossedPathsLocationService.isRunning()
        _state.value = _state.value.copy(loading = false, capabilities = capabilities, settings = settings,
            session = session, eventServiceRunning = serviceRunning,
            summaries = summaries,
            error = capabilitiesResult.exceptionOrNull()?.let(::apiError)
                ?: settingsResult.exceptionOrNull()?.let(::apiError)
                ?: sessionResult.exceptionOrNull()?.let(::apiError),
            actionMessage = if (session != null && !serviceRunning) "An Event Mode session is waiting. Tap Resume to continue live sharing." else _state.value.actionMessage)
        refresh("live")
    }
    fun start(radiusM: Int = 500) = viewModelScope.launch {
        _state.value = _state.value.copy(loading = true, error = null)
        val sample = CrossedPathsLocationSampler.sample(app).getOrElse {
            _state.value = _state.value.copy(loading = false, error = locationError(it))
            return@launch
        }
        previewSample = sample
        _state.value = _state.value.copy(live = withViewerLocation(_state.value.live, sample))
        var settings = _state.value.settings ?: ApiClient.getProximitySettings(app).getOrElse {
            _state.value = _state.value.copy(loading = false, error = apiError(it))
            return@launch
        }
        if (!settings.crossedPathsDiscoverable) {
            settings = ApiClient.updateProximitySettings(app, settings.copy(crossedPathsDiscoverable = true)).getOrElse {
                _state.value = _state.value.copy(loading = false, error = apiError(it))
                return@launch
            }
            _state.value = _state.value.copy(settings = settings)
        }
        val clientStartId = UUID.randomUUID().toString()
        val started = ApiClient.startProximitySession(app, StartProximitySessionRequest(clientStartId, radiusM, sample.sampleId,
            sample.capturedAt, sample.latitude, sample.longitude, sample.accuracyM, sample.speedMps)).getOrElse {
            _state.value = _state.value.copy(loading = false, error = apiError(it))
            return@launch
        }
        CrossedPathsSessionStore.save(app, StoredCrossedPathsSession(started.sessionId, started.generation, 2, started.sessionExpiresAt, radiusM, clientStartId, false))
        vormexApplication?.refreshCrossedPathsPresence()
        val session = ProximitySessionState(started.sessionId, started.generation, started.status, radiusM, started.sessionExpiresAt)
        runCatching {
            ContextCompat.startForegroundService(app, Intent(app, CrossedPathsLocationService::class.java)
                .setAction(CrossedPathsLocationService.ACTION_START))
        }.onSuccess {
            _state.value = _state.value.copy(loading = false, session = session, eventServiceRunning = true,
                actionMessage = "Event Mode started")
        }.onFailure {
            _state.value = _state.value.copy(loading = false, session = session, eventServiceRunning = false,
                error = "Event Mode could not start on this device. Tap Resume to retry.")
        }
        refresh("live")
    }
    fun stop() = viewModelScope.launch {
        val stored = CrossedPathsSessionStore.read(app)
        val sessionId = stored?.sessionId ?: _state.value.session?.id ?: return@launch
        if (stored != null) CrossedPathsSessionStore.markStopPending(app, true)
        runCatching { app.stopService(Intent(app, CrossedPathsLocationService::class.java)) }
        val stopped = ApiClient.stopProximitySession(app, sessionId)
        if (stopped.isSuccess) CrossedPathsSessionStore.clear(app)
        _state.value = _state.value.copy(session = null, eventServiceRunning = false,
            actionMessage = if (stopped.isSuccess) "Event Mode stopped" else "Event Mode stopped on this device; server sync is pending",
            error = stopped.exceptionOrNull()?.let(::apiError))
        vormexApplication?.refreshCrossedPathsPresence()
    }
    fun resume() = viewModelScope.launch {
        val current = _state.value.session ?: return@launch
        val resumed = ApiClient.resumeProximitySession(app, current.id).getOrElse { _state.value = _state.value.copy(error = apiError(it)); return@launch }
        val stored = CrossedPathsSessionStore.read(app)
        CrossedPathsSessionStore.save(app, StoredCrossedPathsSession(resumed.id, resumed.generation, 1, resumed.expiresAt, resumed.radiusM, stored?.clientStartId.orEmpty(), false))
        vormexApplication?.refreshCrossedPathsPresence()
        runCatching {
            ContextCompat.startForegroundService(app, Intent(app, CrossedPathsLocationService::class.java)
                .setAction(CrossedPathsLocationService.ACTION_START))
        }.onSuccess {
            _state.value = _state.value.copy(session = resumed, eventServiceRunning = true, actionMessage = "Event Mode resumed")
        }.onFailure {
            _state.value = _state.value.copy(session = resumed, eventServiceRunning = false,
                error = "Event Mode could not resume on this device. You can retry or stop the session.")
        }
    }
    fun refresh(tab: String, query: String = "", sort: String = "recent", filters: Set<String> = emptySet()) = viewModelScope.launch {
        currentTab = tab
        currentQuery = query
        currentSort = sort
        currentFilters = filters
        if (tab == "live") {
            ApiClient.getLiveProximity(app).fold(
                onSuccess = { live -> _state.value = _state.value.copy(live = previewSample?.let { withViewerLocation(live, it) } ?: live, error = null) },
                onFailure = { _state.value = _state.value.copy(error = apiError(it)) },
            )
        } else {
            ApiClient.getProximityHistory(app, tab, query = query, sort = sort, filters = filters).fold(
                onSuccess = { history -> _state.value = _state.value.copy(history = history, error = null) },
                onFailure = { _state.value = _state.value.copy(error = apiError(it)) },
            )
        }
    }
    fun loadMore() = viewModelScope.launch {
        if (_state.value.loadingMore) return@launch
        val cursor = if (currentTab == "live") _state.value.live.nextCursor else _state.value.history.nextCursor
        if (cursor == null) return@launch
        _state.value = _state.value.copy(loadingMore = true)
        if (currentTab == "live") {
            ApiClient.getLiveProximity(app, cursor = cursor).onSuccess { next ->
                val current = _state.value.live
                _state.value = _state.value.copy(live = next.copy(
                    markers = (current.markers + next.markers).distinctBy { it.userId },
                    people = (current.people + next.people).distinctBy { it.id },
                ))
            }.onFailure { _state.value = _state.value.copy(error = apiError(it)) }
        } else {
            ApiClient.getProximityHistory(app, currentTab, cursor, currentQuery, currentSort, currentFilters).onSuccess { next ->
                val current = _state.value.history
                _state.value = _state.value.copy(history = next.copy(
                    items = (current.items + next.items).distinctBy { it.encounterId },
                ))
            }.onFailure { _state.value = _state.value.copy(error = apiError(it)) }
        }
        _state.value = _state.value.copy(loadingMore = false)
    }
    fun connect(userId: String) = viewModelScope.launch { _state.value = _state.value.copy(actionMessage = ApiClient.sendConnectionRequest(app, userId).fold({ "Connection request sent" }, { it.message })) }
    fun message(userId: String) = viewModelScope.launch { _state.value = _state.value.copy(actionMessage = ApiClient.getOrCreateConversation(app, userId).fold({ "Conversation is ready" }, { it.message })) }
    fun dismissSummary(sessionId: String) = viewModelScope.launch {
        ApiClient.markProximitySummaryViewed(app, sessionId).onSuccess {
            _state.value = _state.value.copy(summaries = _state.value.summaries.filterNot { it.id == sessionId })
        }.onFailure { _state.value = _state.value.copy(error = apiError(it)) }
    }
    fun hide(userId: String) = viewModelScope.launch { ApiClient.setProximityHidden(app, userId, true); refresh(currentTab, currentQuery, currentSort, currentFilters) }
    fun remove(userId: String) = viewModelScope.launch { ApiClient.removeProximityHistory(app, userId); refresh(currentTab, currentQuery, currentSort, currentFilters) }
    fun block(userId: String) = viewModelScope.launch { ApiClient.blockUser(app, userId, "Crossed Paths safety action"); refresh(currentTab, currentQuery, currentSort, currentFilters) }

    private fun withViewerLocation(live: ProximityLiveData, sample: ProximitySample): ProximityLiveData {
        return live.copy(
            markers = (listOf(ProximityMarker("__viewer__", sample.latitude, sample.longitude, mode = "viewer")) + live.markers)
                .distinctBy { it.userId },
        )
    }

    private fun locationError(error: Throwable): String = when (error) {
        is SecurityException -> "Location permission is required to discover nearby people."
        else -> error.message?.takeIf { it.isNotBlank() }
            ?: "A fresh location could not be obtained. Check Location Services and try again."
    }

    private fun apiError(error: Throwable): String = when (error) {
        is ProximityApiException -> when (error.details.code) {
            "PROXIMITY_REDIS_UNAVAILABLE", "PROXIMITY_SERVICE_DEGRADED" ->
                "Crossed Paths is temporarily unavailable. Please try again shortly."
            "PROXIMITY_PERMISSION_DISABLED" -> "Enable Crossed Paths before starting this mode."
            "PROXIMITY_SESSION_EXPIRED" -> "This Event Mode session expired. Start a new session."
            "PROXIMITY_FEATURE_DISABLED" -> "Crossed Paths is not enabled on the server yet."
            else -> error.details.message
        }
        else -> error.message?.takeIf { it.isNotBlank() } ?: "Crossed Paths could not connect. Please try again."
    }
}
