package com.kyant.backdrop.catalog.linkedin

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kyant.backdrop.catalog.data.VormexPerformancePolicy
import com.kyant.backdrop.catalog.data.SettingsPreferences
import com.kyant.backdrop.catalog.network.ApiClient
import com.kyant.backdrop.catalog.network.ChatSocketManager
import com.kyant.backdrop.catalog.network.PostsApiService
import com.kyant.backdrop.catalog.network.models.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ProfilePeopleSheetKind(
    val title: String,
    val emptyTitle: String,
    val emptyBody: String
) {
    CONNECTIONS(
        title = "Connections",
        emptyTitle = "No connections yet",
        emptyBody = ""
    ),
    FOLLOWERS(
        title = "Followers",
        emptyTitle = "No followers yet",
        emptyBody = ""
    )
}

data class ProfilePeopleListItem(
    val id: String,
    val username: String? = null,
    val name: String? = null,
    val profileImage: String? = null,
    val headline: String? = null,
    val college: String? = null,
    val isOnline: Boolean = false,
    val verified: Boolean = false,
    val isVerified: Boolean = false,
    val profileBadgeStyle: String? = null,
    val isPremium: Boolean = false
)

data class ProfilePeopleSheetState(
    val kind: ProfilePeopleSheetKind? = null,
    val people: List<ProfilePeopleListItem> = emptyList(),
    val total: Int = 0,
    val page: Int = 1,
    val hasMore: Boolean = false,
    val isVisible: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null
)

data class ProfileEditDraft(
    val name: String = "",
    val headline: String = "",
    val bio: String = "",
    val location: String = "",
    val college: String = "",
    val branch: String = "",
    val degree: String = "",
    val currentYear: String = "",
    val graduationYear: String = "",
    val portfolioUrl: String = "",
    val linkedinUrl: String = "",
    val githubProfileUrl: String = "",
    val isOpenToOpportunities: Boolean = false
)

data class ProfileTarget(
    val userId: String,
    val preview: PersonInfo? = null
)

data class ProfileUiState(
    // Profile data
    val profile: FullProfileResponse? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    
    // Relationship status
    val connectionStatus: String = "none", // none, pending_sent, pending_received, connected
    val connectionId: String? = null,
    val isFollowing: Boolean = false,
    val isFollowedBy: Boolean = false,
    
    // Mutual info
    val mutualConnections: List<MutualConnection> = emptyList(),
    val mutualFollowers: List<MutualConnection> = emptyList(),
    val mutualConnectionsCount: Int = 0,
    val mutualFollowersCount: Int = 0,
    
    // Activity heatmap
    val activityHeatmap: List<ActivityHeatmapDay> = emptyList(),
    val activityStats: ActivityHeatmapStats? = null,
    val availableYears: List<Int> = emptyList(),
    val selectedYear: Int? = null,
    
    // Feed
    val feedItems: List<FeedItem> = emptyList(),
    val feedFilter: String = "all", // all, posts, articles, forum, videos
    val feedPage: Int = 1,
    val feedHasMore: Boolean = false,
    val isLoadingFeed: Boolean = false,
    val deferredSectionsVersion: Int = 0,
    val isLoadingDeferredSections: Boolean = false,
    val deferredSectionsError: String? = null,

    // Connections / followers sheet
    val peopleSheet: ProfilePeopleSheetState = ProfilePeopleSheetState(),
    
    // Is current user
    val isOwner: Boolean = false,
    val currentUserId: String? = null,
    
    // Action in progress
    val connectionActionInProgress: Boolean = false,
    val followActionInProgress: Boolean = false,
    val profileSaveActionInProgress: Boolean = false,
    
    // Edit mode
    val isEditingBio: Boolean = false,
    val editedBio: String = "",
    val isSavingBio: Boolean = false,
    val bioEditError: String? = null,
    val isEditingInterests: Boolean = false,
    val editedInterests: List<String> = emptyList(),
    val isSavingInterests: Boolean = false,
    val interestsEditError: String? = null,
    val isEditingProfile: Boolean = false,
    val profileEditDraft: ProfileEditDraft? = null,
    val isSavingProfile: Boolean = false,
    val profileEditError: String? = null,
    
    // Avatar/Banner upload
    val isUploadingAvatar: Boolean = false,
    val isUploadingBanner: Boolean = false,
    val uploadError: String? = null,

    // GitHub integration
    val isGitHubConnecting: Boolean = false,
    val isGitHubSyncing: Boolean = false,
    val isGitHubDisconnecting: Boolean = false,
    val githubActionError: String? = null,

    /** Loader gift id to show while profile is fetching (from prefs, memory, or merged profile). */
    val visitLoaderGiftIdHint: String? = null
)

private fun ProfileUser.toProfileEditDraft(): ProfileEditDraft =
    ProfileEditDraft(
        name = name,
        headline = headline.orEmpty(),
        bio = bio.orEmpty(),
        location = location.orEmpty(),
        college = college.orEmpty(),
        branch = branch.orEmpty(),
        degree = degree.orEmpty(),
        currentYear = currentYear?.toString().orEmpty(),
        graduationYear = graduationYear?.toString().orEmpty(),
        portfolioUrl = portfolioUrl.orEmpty(),
        linkedinUrl = linkedinUrl.orEmpty(),
        githubProfileUrl = githubProfileUrl.orEmpty(),
        isOpenToOpportunities = isOpenToOpportunities
    )

class ProfileViewModel(private val context: Context) : ViewModel() {
    
    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()
    
    private var targetUserId: String? = null
    private var lastLoadedUserId: String? = null
    private var lastLoadedAtMillis: Long = 0L
    private var isProfileRequestInFlight: Boolean = false
    private val cacheTtlMillis: Long = VormexPerformancePolicy.ProfileCacheTtlMillis
    private val persistentCacheMaxAgeMillis: Long = VormexPerformancePolicy.PersistentProfileCacheMaxAgeMillis
    private val profileCacheStore = ProfileCacheStore(context)
    private var lastCacheOwnerId: String? = null
    private var lastCacheTargetKey: String? = null
    private var feedRequestVersion: Int = 0
    private val feedItemsByFilter = mutableMapOf<String, List<FeedItem>>()
    private var deferredSectionsLoadedUserId: String? = null
    private var isDeferredSectionsRequestInFlight: Boolean = false

    init {
        viewModelScope.launch {
            RelationshipStore.relationships.collect { relationships ->
                val userId = _uiState.value.profile?.user?.id ?: return@collect
                relationships[userId]?.let { relationship ->
                    applyRelationship(relationship, publish = false)
                }
            }
        }
        viewModelScope.launch {
            ChatSocketManager.safetyStateFlow.collect {
                targetUserId?.let { userId -> loadProfile(userId, forceRefresh = true) }
            }
        }
    }

    private fun applyRelationship(
        relationship: PersonRelationship,
        publish: Boolean = true
    ) {
        val state = _uiState.value
        val profile = state.profile
        val unchanged = state.connectionStatus == relationship.status &&
            state.connectionId == relationship.connectionId
        if (!unchanged) {
            _uiState.value = state.copy(
                profile = profile?.copy(
                    viewerContext = profile.viewerContext.copy(
                        connectionStatus = relationship.status,
                        connectionId = relationship.connectionId
                    )
                ),
                connectionStatus = relationship.status,
                connectionId = relationship.connectionId
            )
        }
        if (publish && profile != null) {
            RelationshipStore.update(profile.user.id, relationship)
        }
        /*
         * The persisted snapshot is what a revisit paints from before the network
         * answers. Leaving it on the old relationship is why a cancelled request
         * came back as "Pending" — and it came back carrying the connection id of
         * a row that had already been deleted, so cancelling again could not work.
         */
        if (!unchanged && profile != null) {
            persistCurrentProfileSnapshot()
        }
    }

    fun seedPreview(preview: PersonInfo?) {
        if (preview == null || preview.id.isBlank()) return
        val current = _uiState.value.profile
        if (current?.user?.id == preview.id) return
        val previewTrace = FindProfileTrace.start("profile_preview")
        val username = preview.username?.trim().orEmpty()
        val displayName = preview.name?.trim().takeUnless { it.isNullOrBlank() }
            ?: username.takeIf { it.isNotBlank() }
            ?: "Vormex user"
        val relationshipStatus = preview.relationship?.status ?: preview.connectionStatus
        val relationshipId = preview.relationship?.connectionId ?: preview.connectionId
        _uiState.value = _uiState.value.copy(
            profile = FullProfileResponse(
                user = ProfileUser(
                    id = preview.id,
                    username = username,
                    name = displayName,
                    avatar = preview.profileImage,
                    profileImage = preview.profileImage,
                    bannerImageUrl = preview.bannerImageUrl,
                    headline = preview.headline,
                    bio = preview.bio,
                    college = preview.college,
                    branch = preview.branch,
                    isOnline = preview.isOnline,
                    verified = preview.verified || preview.isVerified,
                    isVerified = preview.verified || preview.isVerified,
                    profileBadgeStyle = preview.profileBadgeStyle,
                    isPremium = preview.isPremium,
                    interests = preview.interests
                ),
                stats = ProfileStats(),
                viewerContext = ProfileViewerContext(
                    connectionStatus = relationshipStatus,
                    connectionId = relationshipId
                )
            ),
            isLoading = true,
            error = null,
            connectionStatus = relationshipStatus,
            connectionId = relationshipId
        )
        previewTrace.stop("success", "navigation_preview", 1)
    }
    
    fun loadProfile(userId: String? = null, forceRefresh: Boolean = false) {
        val effectiveUserId = userId ?: "me"
        if (targetUserId != effectiveUserId) {
            // Deferred data belongs to one profile only; never reuse it across navigation.
            deferredSectionsLoadedUserId = null
            isDeferredSectionsRequestInFlight = false
            feedRequestVersion += 1
            feedItemsByFilter.clear()
        }
        targetUserId = effectiveUserId

        val now = System.currentTimeMillis()
        val isCacheFresh =
            !forceRefresh &&
            _uiState.value.profile != null &&
            lastLoadedUserId == effectiveUserId &&
            (now - lastLoadedAtMillis) < cacheTtlMillis

        // Keep aggressive caching for the owner's own profile, but always refresh
        // viewed profiles in the background so recent cosmetic changes like frames
        // show up when another user opens the profile again.
        if (isCacheFresh && effectiveUserId == "me") {
            return
        }

        if (isProfileRequestInFlight && lastLoadedUserId == effectiveUserId && !forceRefresh) {
            return
        }

        // If we already have profile data for this user, keep showing it while refreshing (no blocking load).
        val hasStaleContentToShow =
            _uiState.value.profile != null &&
                lastLoadedUserId == effectiveUserId &&
                (effectiveUserId == "me" || _uiState.value.profile!!.user.id == effectiveUserId)
        
        viewModelScope.launch {
            isProfileRequestInFlight = true
            val currentUserId = ApiClient.getCurrentUserId(context)
            val isOwner = effectiveUserId == "me" || effectiveUserId == currentUserId
            val cacheOwnerId = currentUserId ?: "anonymous"
            val cacheTargetKey = profileCacheTargetKey(effectiveUserId, currentUserId)
            lastCacheOwnerId = cacheOwnerId
            lastCacheTargetKey = cacheTargetKey
            val cachedSnapshot = if (!forceRefresh) {
                withContext(Dispatchers.IO) {
                    profileCacheStore.get(cacheOwnerId, cacheTargetKey, persistentCacheMaxAgeMillis)
                }
            } else {
                null
            }
            val cachedProfile = cachedSnapshot?.profile
            val hasCachedContentToShow = hasStaleContentToShow || cachedProfile != null
            if (!hasStaleContentToShow && cachedProfile != null) {
                feedItemsByFilter["all"] = cachedProfile.recentActivity.items
                _uiState.value = _uiState.value.copy(
                    profile = cachedProfile,
                    isLoading = false,
                    error = null,
                    activityHeatmap = cachedProfile.activityHeatmap,
                    feedItems = cachedProfile.recentActivity.items,
                    feedHasMore = cachedProfile.recentActivity.hasMore,
                    connectionStatus = cachedProfile.viewerContext.connectionStatus,
                    connectionId = cachedProfile.viewerContext.connectionId,
                    isFollowing = cachedProfile.viewerContext.isFollowing,
                    isFollowedBy = cachedProfile.viewerContext.isFollowedBy,
                    isOwner = isOwner,
                    currentUserId = currentUserId,
                    visitLoaderGiftIdHint = cachedProfile.user.visitLoaderGiftId
                )
                lastLoadedUserId = effectiveUserId
                lastLoadedAtMillis = cachedSnapshot.cachedAtMillis
            }
            val equippedLoader = SettingsPreferences.equippedProfileLoaderGiftId(context).first()
            val localProfileFrameEnabled = SettingsPreferences.profileFrameEnabled(context).first()
            val visitHint = when {
                isOwner -> equippedLoader
                else -> ProfileLoaderGiftMemory.get(effectiveUserId)
            }
            _uiState.value = _uiState.value.copy(
                isLoading = !hasCachedContentToShow,
                error = null,
                peopleSheet = ProfilePeopleSheetState(),
                isOwner = isOwner,
                currentUserId = currentUserId,
                visitLoaderGiftIdHint = cachedProfile?.user?.visitLoaderGiftId ?: visitHint
            )

            if (
                cachedSnapshot != null &&
                isOwner &&
                !forceRefresh &&
                (System.currentTimeMillis() - cachedSnapshot.cachedAtMillis) < cacheTtlMillis
            ) {
                isProfileRequestInFlight = false
                return@launch
            }
            
            // Load only the header/core on v2. The remote flag retains the compatibility path.
            val useProfileV2 = FindRemoteConfig.isEnabled(context)
            val coreTrace = FindProfileTrace.start(
                "profile_core",
                mapOf("path" to if (useProfileV2) "v2" else "compat")
            )
            ProfileRequestCoordinator.request(
                context,
                effectiveUserId,
                includeAll = !useProfileV2
            )
                .onSuccess { coreProfile ->
                    coreTrace.stop("success", "network", 1)
                    val profile = cachedProfile?.let { cached ->
                        coreProfile.withSections(
                            ProfileSectionsResponse(
                                github = cached.github,
                                skills = cached.skills,
                                experiences = cached.experiences,
                                education = cached.education,
                                projects = cached.projects,
                                certificates = cached.certificates,
                                achievements = cached.achievements
                            )
                        )
                    } ?: coreProfile
                    lastLoadedUserId = effectiveUserId
                    lastLoadedAtMillis = System.currentTimeMillis()
                    // A refreshed core payload invalidates any older deferred bundle.
                    deferredSectionsLoadedUserId = if (useProfileV2) null else coreProfile.user.id
                    val mergedUser = if (isOwner) {
                        val v = profile.user.visitLoaderGiftId ?: equippedLoader
                        profile.user.copy(visitLoaderGiftId = v?.takeIf { it.isNotBlank() })
                    } else {
                        profile.user.copy(visitLoaderGiftId = profile.user.visitLoaderGiftId?.takeIf { it.isNotBlank() })
                    }
                    val serverProfileFrameEnabled = isAnimatedProfileFrame(mergedUser.profileRing)
                    val serverVisitLoaderGiftId = profile.user.visitLoaderGiftId?.takeIf { it.isNotBlank() }
                    val mergedProfile = profile.copy(
                        user = when {
                            isOwner && localProfileFrameEnabled && !serverProfileFrameEnabled -> {
                                mergedUser.copy(profileRing = PROFILE_FRAME_RING_ID)
                            }
                            isOwner && !equippedLoader.isNullOrBlank() && serverVisitLoaderGiftId.isNullOrBlank() -> {
                                mergedUser.copy(visitLoaderGiftId = equippedLoader)
                            }
                            else -> {
                                mergedUser
                            }
                        }
                    )
                    if (isOwner) {
                        when {
                            localProfileFrameEnabled && !serverProfileFrameEnabled -> {
                                ApiClient.updateProfile(
                                    context,
                                    ProfileUpdateRequest(profileRing = PROFILE_FRAME_RING_ID)
                                )
                            }
                            !localProfileFrameEnabled && serverProfileFrameEnabled -> {
                                SettingsPreferences.setProfileFrameEnabled(context, true)
                            }
                        }
                        when {
                            !equippedLoader.isNullOrBlank() && serverVisitLoaderGiftId.isNullOrBlank() -> {
                                ApiClient.updateProfile(
                                    context,
                                    ProfileUpdateRequest(visitLoaderGiftId = equippedLoader)
                                )
                            }
                            equippedLoader.isNullOrBlank() && !serverVisitLoaderGiftId.isNullOrBlank() -> {
                                SettingsPreferences.setEquippedProfileLoaderGiftId(
                                    context,
                                    serverVisitLoaderGiftId
                                )
                            }
                        }
                    }
                    ProfileLoaderGiftMemory.put(mergedProfile.user.id, mergedProfile.user.visitLoaderGiftId)
                    if (isOwner) {
                        SettingsPreferences.setProfileTheme(
                            context,
                            normalizeProfileThemeKey(mergedProfile.user.profileTheme)
                        )
                    }
                    persistProfileSnapshot(
                        cacheOwnerId = cacheOwnerId,
                        requestedTargetKey = cacheTargetKey,
                        profile = mergedProfile
                    )
                    _uiState.value = _uiState.value.copy(
                        profile = mergedProfile,
                        isLoading = false,
                        activityHeatmap = mergedProfile.activityHeatmap,
                        feedItems = mergedProfile.recentActivity.items,
                        feedHasMore = mergedProfile.recentActivity.hasMore,
                        connectionStatus = mergedProfile.viewerContext.connectionStatus,
                        connectionId = mergedProfile.viewerContext.connectionId,
                        isFollowing = mergedProfile.viewerContext.isFollowing,
                        isFollowedBy = mergedProfile.viewerContext.isFollowedBy,
                        deferredSectionsVersion = _uiState.value.deferredSectionsVersion + 1,
                        visitLoaderGiftIdHint = mergedProfile.user.visitLoaderGiftId
                    )
                    feedItemsByFilter["all"] = mergedProfile.recentActivity.items
                    
                    if (!isOwner) {
                        HomeFeedInteractionMemory.recordProfileVisit(
                            context = context,
                            profileUserId = profile.user.id,
                            currentUserId = currentUserId
                        )
                    }

                    isProfileRequestInFlight = false
                }
                .onFailure { e ->
                    coreTrace.stop("error")
                    val terminalSafetyFailure =
                        (e as? ApiClient.ApiRequestException)?.isTerminalSafetyFailure == true
                    _uiState.value = _uiState.value.copy(
                        profile = if (terminalSafetyFailure) null else _uiState.value.profile,
                        isLoading = false,
                        error = if (terminalSafetyFailure) {
                            "This profile is unavailable."
                        } else if (_uiState.value.profile == null) {
                            e.message ?: "Failed to load profile"
                        } else {
                            null
                        }
                    )
                    isProfileRequestInFlight = false
                }
        }
    }

    private fun profileCacheTargetKey(effectiveUserId: String, currentUserId: String?): String {
        return if (effectiveUserId == "me") currentUserId ?: "me" else effectiveUserId
    }

    private fun persistProfileSnapshot(
        cacheOwnerId: String,
        requestedTargetKey: String,
        profile: FullProfileResponse
    ) {
        val keys = buildSet {
            add(requestedTargetKey)
            add(profile.user.id)
            add(profile.user.username)
            add("@${profile.user.username}")
        }.filter { it.isNotBlank() }

        // Encodes the full profile JSON per key; keep it off the main thread.
        viewModelScope.launch(Dispatchers.IO) {
            profileCacheStore.putAliases(cacheOwnerId, keys, profile)
        }
    }

    private fun persistCurrentProfileSnapshot() {
        val profile = _uiState.value.profile ?: return
        val cacheOwnerId = lastCacheOwnerId ?: _uiState.value.currentUserId ?: "anonymous"
        val targetKey = lastCacheTargetKey ?: profile.user.id
        persistProfileSnapshot(cacheOwnerId, targetKey, profile)
    }

    fun prefetchOwnProfile() {
        loadProfile(userId = null, forceRefresh = false)
    }
    
    /** Load only lower profile collections when their content approaches the viewport. */
    fun loadDeferredProfileSections() {
        val visibleProfile = _uiState.value.profile ?: return
        if (!FindRemoteConfig.isEnabled(context)) return
        if (deferredSectionsLoadedUserId == visibleProfile.user.id || isDeferredSectionsRequestInFlight) return

        isDeferredSectionsRequestInFlight = true
        _uiState.value = _uiState.value.copy(
            isLoadingDeferredSections = true,
            deferredSectionsError = null
        )
        viewModelScope.launch {
            val requestedProfileId = visibleProfile.user.id
            val requestTarget = targetUserId ?: requestedProfileId
            val sectionsTrace = FindProfileTrace.start("profile_sections")
            val sectionsResult = ProfileRequestCoordinator.requestSections(
                context = context,
                userId = requestTarget
            )
            val sections = sectionsResult.getOrNull()
            sectionsTrace.stop(
                outcome = if (sectionsResult.isSuccess) "success" else "error",
                cacheOutcome = "repository"
            )

            if (sections != null && _uiState.value.profile?.user?.id == requestedProfileId) {
                val currentState = _uiState.value
                val currentProfile = currentState.profile ?: visibleProfile
                val mergedProfile = currentProfile.withSections(sections)

                _uiState.value = currentState.copy(
                    profile = mergedProfile,
                    deferredSectionsVersion = currentState.deferredSectionsVersion + 1,
                    isLoadingDeferredSections = false,
                    deferredSectionsError = null
                )
                deferredSectionsLoadedUserId = requestedProfileId
                persistCurrentProfileSnapshot()

                // These deferred metadata reads are deliberately sequential.
                ApiClient.getActivityYears(context, requestedProfileId)
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        availableYears = response.years
                    )
                }
                if (!_uiState.value.isOwner) {
                    ApiClient.getMutualInfo(context, requestedProfileId)
                        .onSuccess { info ->
                            _uiState.value = _uiState.value.copy(
                                mutualConnections = info.mutualConnections,
                                mutualFollowers = info.mutualFollowers,
                                mutualConnectionsCount = info.mutualConnectionsCount,
                                mutualFollowersCount = info.mutualFollowersCount
                            )
                        }
                }
            } else if (_uiState.value.profile?.user?.id == requestedProfileId) {
                _uiState.value = _uiState.value.copy(
                    isLoadingDeferredSections = false,
                    deferredSectionsError = sectionsResult.exceptionOrNull()?.message
                        ?: "Could not load profile details"
                )
            }
            isDeferredSectionsRequestInFlight = false
        }
    }

    fun openConnectionsSheet() {
        openPeopleSheet(ProfilePeopleSheetKind.CONNECTIONS)
    }

    fun openFollowersSheet() {
        openPeopleSheet(ProfilePeopleSheetKind.FOLLOWERS)
    }

    fun dismissPeopleSheet() {
        _uiState.value = _uiState.value.copy(peopleSheet = ProfilePeopleSheetState())
    }

    fun retryPeopleSheet() {
        _uiState.value.peopleSheet.kind?.let { kind ->
            loadPeopleSheet(kind = kind, reset = true)
        }
    }

    fun loadMorePeopleSheet() {
        val kind = _uiState.value.peopleSheet.kind ?: return
        loadPeopleSheet(kind = kind, reset = false)
    }

    private fun openPeopleSheet(kind: ProfilePeopleSheetKind) {
        val currentSheet = _uiState.value.peopleSheet
        val needsFreshLoad =
            currentSheet.kind != kind ||
                currentSheet.people.isEmpty() ||
                currentSheet.error != null

        _uiState.value = _uiState.value.copy(
            peopleSheet = currentSheet.copy(
                kind = kind,
                isVisible = true,
                error = null
            )
        )

        if (needsFreshLoad) {
            loadPeopleSheet(kind = kind, reset = true)
        }
    }

    private fun loadPeopleSheet(kind: ProfilePeopleSheetKind, reset: Boolean) {
        val profileUserId = _uiState.value.profile?.user?.id ?: return
        val currentSheet = _uiState.value.peopleSheet
        val activeSheet = if (currentSheet.kind == kind) currentSheet else ProfilePeopleSheetState(kind = kind)

        if (!reset && (activeSheet.isLoading || !activeSheet.hasMore)) return

        val nextPage = if (reset) 1 else activeSheet.page + 1

        _uiState.value = _uiState.value.copy(
            peopleSheet = activeSheet.copy(
                kind = kind,
                isVisible = true,
                isLoading = true,
                error = null,
                people = if (reset) emptyList() else activeSheet.people,
                total = if (reset) 0 else activeSheet.total,
                page = if (reset) 1 else activeSheet.page,
                hasMore = if (reset) false else activeSheet.hasMore
            )
        )

        viewModelScope.launch {
            when (kind) {
                ProfilePeopleSheetKind.CONNECTIONS -> {
                    ApiClient.getUserConnections(context, profileUserId, page = nextPage, limit = 30)
                        .onSuccess { response ->
                            val mergedPeople = (
                                if (reset) {
                                    response.connections.map { it.toPeopleSheetItem() }
                                } else {
                                    _uiState.value.peopleSheet.people + response.connections.map { it.toPeopleSheetItem() }
                                }
                            ).distinctBy { it.id }

                            _uiState.value = _uiState.value.copy(
                                peopleSheet = _uiState.value.peopleSheet.copy(
                                    kind = kind,
                                    isVisible = true,
                                    isLoading = false,
                                    people = mergedPeople,
                                    total = response.total,
                                    page = response.page,
                                    hasMore = response.hasMore,
                                    error = null
                                )
                            )
                        }
                        .onFailure { e ->
                            _uiState.value = _uiState.value.copy(
                                peopleSheet = _uiState.value.peopleSheet.copy(
                                    kind = kind,
                                    isVisible = true,
                                    isLoading = false,
                                    error = e.message ?: "Failed to load connections"
                                )
                            )
                        }
                }

                ProfilePeopleSheetKind.FOLLOWERS -> {
                    ApiClient.getFollowers(context, profileUserId, page = nextPage, limit = 30)
                        .onSuccess { response ->
                            val mergedPeople = (
                                if (reset) {
                                    response.followers.map { it.toPeopleSheetItem() }
                                } else {
                                    _uiState.value.peopleSheet.people + response.followers.map { it.toPeopleSheetItem() }
                                }
                            ).distinctBy { it.id }

                            _uiState.value = _uiState.value.copy(
                                peopleSheet = _uiState.value.peopleSheet.copy(
                                    kind = kind,
                                    isVisible = true,
                                    isLoading = false,
                                    people = mergedPeople,
                                    total = response.total,
                                    page = response.page,
                                    hasMore = response.hasMore,
                                    error = null
                                )
                            )
                        }
                        .onFailure { e ->
                            _uiState.value = _uiState.value.copy(
                                peopleSheet = _uiState.value.peopleSheet.copy(
                                    kind = kind,
                                    isVisible = true,
                                    isLoading = false,
                                    error = e.message ?: "Failed to load followers"
                                )
                            )
                        }
                }
            }
        }
    }
    
    fun loadActivityForYear(year: Int) {
        val userId = targetUserId ?: return
        
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(selectedYear = year)
            
            ApiClient.getActivityHeatmap(context, userId, year)
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        activityHeatmap = response.days,
                        activityStats = response.stats
                    )
                }
        }
    }
    
    fun setFeedFilter(filter: String) {
        val normalizedFilter = when (filter.lowercase()) {
            "post" -> "posts"
            "article" -> "articles"
            "reel", "reels", "video" -> "videos"
            else -> filter.lowercase()
        }
        if (normalizedFilter !in setOf("all", "posts", "articles", "forum", "videos")) return
        loadFirstFeedPage(normalizedFilter, keepCurrentItems = false)
    }

    /** Fetch one page only; later pages are requested by the profile scroll position. */
    private fun loadFirstFeedPage(filter: String, keepCurrentItems: Boolean) {
        val userId = _uiState.value.profile?.user?.id ?: targetUserId ?: return
        val requestVersion = ++feedRequestVersion
        val initialItems = when {
            keepCurrentItems && _uiState.value.feedFilter == filter -> _uiState.value.feedItems
            else -> feedItemsByFilter[filter].orEmpty()
        }

        _uiState.value = _uiState.value.copy(
            feedFilter = filter,
            feedPage = 1,
            feedItems = initialItems,
            feedHasMore = false,
            isLoadingFeed = true
        )

        viewModelScope.launch {
            val response = ApiClient.getProfileFeed(
                context = context,
                userId = userId,
                page = 1,
                limit = 20,
                filter = filter
            ).getOrElse {
                if (requestVersion == feedRequestVersion) {
                    _uiState.value = _uiState.value.copy(isLoadingFeed = false, feedHasMore = false)
                }
                return@launch
            }
            if (requestVersion != feedRequestVersion) return@launch

            val pageItems = if (keepCurrentItems) {
                (response.items + initialItems).distinctBy { it.id }
            } else {
                response.items.distinctBy { it.id }
            }
            _uiState.value = _uiState.value.copy(
                feedItems = pageItems,
                feedPage = 1,
                feedHasMore = response.hasMore && response.items.isNotEmpty(),
                isLoadingFeed = false
            )
            feedItemsByFilter[filter] = pageItems
        }
    }

    fun loadMoreFeed() {
        val state = _uiState.value
        val userId = state.profile?.user?.id ?: return
        if (state.isLoadingFeed || !state.feedHasMore) return

        val requestVersion = feedRequestVersion
        val nextPage = state.feedPage + 1
        val filter = state.feedFilter
        _uiState.value = state.copy(isLoadingFeed = true)

        viewModelScope.launch {
            val response = ApiClient.getProfileFeed(
                context = context,
                userId = userId,
                page = nextPage,
                limit = 20,
                filter = filter
            ).getOrElse {
                if (requestVersion == feedRequestVersion) {
                    // Stop here instead of automatically retrying while the list remains at the end.
                    _uiState.value = _uiState.value.copy(isLoadingFeed = false, feedHasMore = false)
                }
                return@launch
            }
            if (requestVersion != feedRequestVersion) return@launch

            val mergedItems = (_uiState.value.feedItems + response.items).distinctBy { it.id }
            _uiState.value = _uiState.value.copy(
                feedItems = mergedItems,
                feedPage = nextPage,
                feedHasMore = response.hasMore && response.items.isNotEmpty(),
                isLoadingFeed = false
            )
            feedItemsByFilter[filter] = mergedItems
        }
    }

    fun votePoll(postId: String, optionId: String) {
        val currentItem = _uiState.value.feedItems.find { it.id == postId } ?: return
        if (currentItem.userVotedOptionId != null || currentItem.pollOptions.isEmpty()) return

        val originalOptions = currentItem.pollOptions
        val optimisticOptions = originalOptions.map { option ->
            if (option.id == optionId) option.copy(votes = option.votes + 1, hasVoted = true) else option
        }
        val totalVotes = optimisticOptions.sumOf { it.votes }
        val optionsWithPercentages = optimisticOptions.map { option ->
            option.copy(
                percentage = if (totalVotes > 0) {
                    (option.votes.toDouble() / totalVotes.toDouble()) * 100.0
                } else {
                    0.0
                },
                hasVoted = option.id == optionId
            )
        }

        _uiState.value = _uiState.value.copy(
            feedItems = _uiState.value.feedItems.map { item ->
                if (item.id == postId) {
                    item.copy(
                        pollOptions = optionsWithPercentages,
                        userVotedOptionId = optionId
                    )
                } else {
                    item
                }
            }
        )

        viewModelScope.launch {
            PostsApiService.votePoll(context, postId, optionId)
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(
                        feedItems = _uiState.value.feedItems.map { item ->
                            if (item.id == postId) {
                                item.copy(
                                    pollOptions = response.pollOptions,
                                    userVotedOptionId = response.userVotedOptionId ?: optionId
                                )
                            } else {
                                item
                            }
                        }
                    )
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(
                        feedItems = _uiState.value.feedItems.map { item ->
                            if (item.id == postId) {
                                item.copy(
                                    pollOptions = originalOptions,
                                    userVotedOptionId = currentItem.userVotedOptionId
                                )
                            } else {
                                item
                            }
                        }
                    )
                }
        }
    }

    fun deleteFeedPost(postId: String, onSuccess: () -> Unit = {}, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            PostsApiService.deletePost(context, postId)
                .onSuccess {
                    val currentProfile = _uiState.value.profile
                    val deletedItem = _uiState.value.feedItems.find { it.id == postId }
                    val updatedFeedItems = _uiState.value.feedItems.filterNot { it.id == postId }

                    val updatedProfile = currentProfile?.let { profile ->
                        val updatedStats = when (deletedItem?.contentType) {
                            "article" -> profile.stats.copy(totalArticles = (profile.stats.totalArticles - 1).coerceAtLeast(0))
                            "short_video" -> profile.stats.copy(totalShortVideos = (profile.stats.totalShortVideos - 1).coerceAtLeast(0))
                            else -> profile.stats.copy(totalPosts = (profile.stats.totalPosts - 1).coerceAtLeast(0))
                        }

                        profile.copy(
                            stats = updatedStats,
                            recentActivity = profile.recentActivity.copy(
                                items = updatedFeedItems,
                                totalCount = (profile.recentActivity.totalCount - 1).coerceAtLeast(0),
                                hasMore = profile.recentActivity.hasMore
                            )
                        )
                    }

                    _uiState.value = _uiState.value.copy(
                        profile = updatedProfile,
                        feedItems = updatedFeedItems
                    )
                    onSuccess()
                }
                .onFailure { e ->
                    onError(e.message ?: "Failed to delete post")
                }
        }
    }
    
    // ==================== Connection Actions ====================
    
    fun sendConnectionRequest() {
        val userId = _uiState.value.profile?.user?.id ?: return
        if (_uiState.value.connectionActionInProgress) return
        
        val previous = PersonRelationship(_uiState.value.connectionStatus, _uiState.value.connectionId)
        applyRelationship(PersonRelationship("pending_sent", null))
        _uiState.value = _uiState.value.copy(connectionActionInProgress = true)
        
        viewModelScope.launch {
            ApiClient.sendConnectionRequest(context, userId)
                .onSuccess { response ->
                    val relationship = response.canonicalRelationship("pending_sent")
                    applyRelationship(relationship)
                    _uiState.value = _uiState.value.copy(
                        connectionActionInProgress = false
                    )
                }
                .onFailure { error ->
                    applyRelationship(previous)
                    _uiState.value = _uiState.value.copy(connectionActionInProgress = false)
                    Toast.makeText(
                        context,
                        error.message ?: "Could not connect. Tap Connect to retry.",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }
    
    /*
     * Cancel by connection id when the header has one, by recipient when it does
     * not. Bailing out on a null id — as this did — made Cancel a button that
     * looked live, sent nothing and reported nothing, which is exactly what a
     * profile restored from a cached snapshot hands you: the pending status
     * without the row that backs it.
     */
    fun cancelConnectionRequest() {
        val userId = _uiState.value.profile?.user?.id ?: return
        if (_uiState.value.connectionActionInProgress) return

        val previous = PersonRelationship(
            _uiState.value.connectionStatus,
            _uiState.value.connectionId
        )
        applyRelationship(PersonRelationship())
        _uiState.value = _uiState.value.copy(connectionActionInProgress = true)

        viewModelScope.launch {
            val connectionId = previous.connectionId
            val result = if (connectionId != null) {
                ApiClient.cancelConnectionRequest(context, connectionId)
            } else {
                ApiClient.cancelSentRequestToUser(context, userId)
            }
            result
                .onSuccess { response ->
                    applyRelationship(response.canonicalRelationship("none"))
                    _uiState.value = _uiState.value.copy(
                        connectionActionInProgress = false
                    )
                }
                .onFailure {
                    applyRelationship(previous)
                    _uiState.value = _uiState.value.copy(connectionActionInProgress = false)
                    Toast.makeText(context, "Could not cancel. Tap again to retry.", Toast.LENGTH_LONG).show()
                }
        }
    }
    
    fun acceptConnectionRequest() {
        val connectionId = _uiState.value.connectionId ?: return
        if (_uiState.value.connectionActionInProgress) return
        
        val previous = PersonRelationship(_uiState.value.connectionStatus, connectionId)
        applyRelationship(PersonRelationship("connected", connectionId))
        _uiState.value = _uiState.value.copy(connectionActionInProgress = true)
        
        viewModelScope.launch {
            ApiClient.acceptConnection(context, connectionId)
                .onSuccess { response ->
                    applyRelationship(response.canonicalRelationship("connected"))
                    _uiState.value = _uiState.value.copy(
                        connectionActionInProgress = false
                    )
                    // Refresh profile to update connection count
                    targetUserId?.let { loadProfile(it, forceRefresh = true) }
                }
                .onFailure {
                    applyRelationship(previous)
                    _uiState.value = _uiState.value.copy(connectionActionInProgress = false)
                    Toast.makeText(context, "Could not accept. Tap Accept to retry.", Toast.LENGTH_LONG).show()
                }
        }
    }
    
    fun rejectConnectionRequest() {
        val connectionId = _uiState.value.connectionId ?: return
        if (_uiState.value.connectionActionInProgress) return
        
        val previous = PersonRelationship(_uiState.value.connectionStatus, connectionId)
        applyRelationship(PersonRelationship())
        _uiState.value = _uiState.value.copy(connectionActionInProgress = true)
        
        viewModelScope.launch {
            ApiClient.rejectConnection(context, connectionId)
                .onSuccess { response ->
                    applyRelationship(response.canonicalRelationship("none"))
                    _uiState.value = _uiState.value.copy(
                        connectionActionInProgress = false
                    )
                }
                .onFailure {
                    applyRelationship(previous)
                    _uiState.value = _uiState.value.copy(connectionActionInProgress = false)
                    Toast.makeText(context, "Could not reject. Tap again to retry.", Toast.LENGTH_LONG).show()
                }
        }
    }
    
    fun removeConnection() {
        val connectionId = _uiState.value.connectionId ?: return
        if (_uiState.value.connectionActionInProgress) return
        
        _uiState.value = _uiState.value.copy(connectionActionInProgress = true)
        
        viewModelScope.launch {
            ApiClient.removeConnection(context, connectionId)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        connectionStatus = "none",
                        connectionId = null,
                        connectionActionInProgress = false
                    )
                    // Refresh profile to update connection count
                    targetUserId?.let { loadProfile(it, forceRefresh = true) }
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(connectionActionInProgress = false)
                }
        }
    }
    
    // ==================== Follow Actions ====================
    
    fun toggleFollow() {
        val userId = _uiState.value.profile?.user?.id ?: return
        if (_uiState.value.followActionInProgress) return
        
        _uiState.value = _uiState.value.copy(followActionInProgress = true)
        
        viewModelScope.launch {
            if (_uiState.value.isFollowing) {
                ApiClient.unfollowUser(context, userId)
                    .onSuccess {
                        val currentProfile = _uiState.value.profile
                        _uiState.value = _uiState.value.copy(
                            isFollowing = false,
                            followActionInProgress = false,
                            profile = currentProfile?.let { profile ->
                                profile.copy(
                                    stats = profile.stats.copy(
                                        followersCount = (profile.stats.followersCount - 1).coerceAtLeast(0)
                                    )
                                )
                            }
                        )
                    }
                    .onFailure {
                        _uiState.value = _uiState.value.copy(followActionInProgress = false)
                    }
            } else {
                ApiClient.followUser(context, userId)
                    .onSuccess {
                        val currentProfile = _uiState.value.profile
                        _uiState.value = _uiState.value.copy(
                            isFollowing = true,
                            followActionInProgress = false,
                            profile = currentProfile?.let { profile ->
                                profile.copy(
                                    stats = profile.stats.copy(
                                        followersCount = profile.stats.followersCount + 1
                                    )
                                )
                            }
                        )
                    }
                    .onFailure {
                        _uiState.value = _uiState.value.copy(followActionInProgress = false)
                    }
            }
        }
    }
    
    // ==================== Profile Edit Actions ====================
    
    fun startEditingBio() {
        _uiState.value = _uiState.value.copy(
            isEditingBio = true,
            editedBio = _uiState.value.profile?.user?.bio ?: "",
            bioEditError = null
        )
    }
    
    fun cancelEditingBio() {
        _uiState.value = _uiState.value.copy(
            isEditingBio = false,
            isSavingBio = false,
            bioEditError = null
        )
    }
    
    fun updateEditedBio(bio: String) {
        _uiState.value = _uiState.value.copy(
            editedBio = bio,
            bioEditError = null
        )
    }
    
    fun saveEditedBio() {
        if (_uiState.value.isSavingBio) return

        val newBio = _uiState.value.editedBio.trim()
        
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSavingBio = true,
                bioEditError = null
            )

            ApiClient.updateProfile(context, ProfileUpdateRequest(bio = newBio))
                .onSuccess {
                    val currentProfile = _uiState.value.profile
                    _uiState.value = _uiState.value.copy(
                        isEditingBio = false,
                        isSavingBio = false,
                        editedBio = newBio,
                        bioEditError = null,
                        profile = currentProfile?.copy(
                            user = currentProfile.user.copy(bio = newBio)
                        )
                    )
                    persistCurrentProfileSnapshot()
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isSavingBio = false,
                        bioEditError = e.message ?: "Failed to save about section"
                    )
                }
        }
    }

    fun startEditingInterests() {
        _uiState.value = _uiState.value.copy(
            isEditingInterests = true,
            editedInterests = _uiState.value.profile?.user?.interests.orEmpty(),
            interestsEditError = null
        )
    }

    fun cancelEditingInterests() {
        _uiState.value = _uiState.value.copy(
            isEditingInterests = false,
            isSavingInterests = false,
            interestsEditError = null
        )
    }

    fun updateEditedInterests(interests: List<String>) {
        val normalized = interests
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(10)
        _uiState.value = _uiState.value.copy(
            editedInterests = normalized,
            interestsEditError = null
        )
    }

    fun saveEditedInterests() {
        val state = _uiState.value
        if (state.isSavingInterests) return
        val interests = state.editedInterests
            .map { it.trim() }
            .filter { it.length in 2..30 }
            .distinctBy { it.lowercase() }
            .take(10)

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSavingInterests = true,
                interestsEditError = null
            )
            ApiClient.updateProfile(context, ProfileUpdateRequest(interests = interests))
                .onSuccess {
                    val currentProfile = _uiState.value.profile
                    _uiState.value = _uiState.value.copy(
                        isEditingInterests = false,
                        isSavingInterests = false,
                        editedInterests = interests,
                        interestsEditError = null,
                        profile = currentProfile?.copy(
                            user = currentProfile.user.copy(interests = interests)
                        )
                    )
                    persistCurrentProfileSnapshot()
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        isSavingInterests = false,
                        interestsEditError = error.message ?: "Failed to save interests"
                    )
                }
        }
    }

    fun startEditingProfile() {
        val user = _uiState.value.profile?.user ?: return
        _uiState.value = _uiState.value.copy(
            isEditingProfile = true,
            isSavingProfile = false,
            profileEditError = null,
            profileEditDraft = user.toProfileEditDraft()
        )
    }

    fun cancelEditingProfile() {
        _uiState.value = _uiState.value.copy(
            isEditingProfile = false,
            isSavingProfile = false,
            profileEditError = null,
            profileEditDraft = null
        )
    }

    fun updateProfileEditDraft(update: (ProfileEditDraft) -> ProfileEditDraft) {
        val currentDraft = _uiState.value.profileEditDraft ?: return
        _uiState.value = _uiState.value.copy(
            profileEditDraft = update(currentDraft),
            profileEditError = null
        )
    }

    fun saveProfileEdits() {
        val state = _uiState.value
        if (state.isSavingProfile) return
        val draft = state.profileEditDraft ?: return
        val currentProfile = state.profile ?: return

        val name = draft.name.trim()
        if (name.isBlank()) {
            _uiState.value = state.copy(profileEditError = "Name cannot be empty")
            return
        }

        fun optionalText(value: String): String? = value.trim().takeIf { it.isNotBlank() }

        val headline = optionalText(draft.headline)
        val location = optionalText(draft.location)
        fun optionalUrl(value: String): String? =
            optionalText(value)?.let { trimmed ->
                if ("://" in trimmed) trimmed else "https://$trimmed"
            }

        val portfolioUrl = optionalUrl(draft.portfolioUrl)
        val linkedinUrl = optionalUrl(draft.linkedinUrl)
        val githubProfileUrl = optionalUrl(draft.githubProfileUrl)

        val explicitNullFields = buildSet {
            if (headline == null) add("headline")
            if (location == null) add("location")
            if (portfolioUrl == null) add("portfolioUrl")
            if (linkedinUrl == null) add("linkedinUrl")
            if (githubProfileUrl == null) add("githubProfileUrl")
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSavingProfile = true,
                profileEditError = null
            )

            ApiClient.updateProfile(
                context = context,
                data = ProfileUpdateRequest(
                    name = name,
                    headline = headline,
                    location = location,
                    portfolioUrl = portfolioUrl,
                    linkedinUrl = linkedinUrl,
                    githubProfileUrl = githubProfileUrl,
                    isOpenToOpportunities = draft.isOpenToOpportunities
                ),
                explicitNullFields = explicitNullFields
            )
                .onSuccess {
                    val updatedProfile = currentProfile.copy(
                        user = currentProfile.user.copy(
                            name = name,
                            headline = headline,
                            location = location,
                            portfolioUrl = portfolioUrl,
                            linkedinUrl = linkedinUrl,
                            githubProfileUrl = githubProfileUrl,
                            isOpenToOpportunities = draft.isOpenToOpportunities
                        )
                    )
                    _uiState.value = _uiState.value.copy(
                        profile = updatedProfile,
                        isEditingProfile = false,
                        isSavingProfile = false,
                        profileEditDraft = null,
                        profileEditError = null,
                        editedBio = currentProfile.user.bio.orEmpty()
                    )
                    persistCurrentProfileSnapshot()
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isSavingProfile = false,
                        profileEditError = e.message ?: "Failed to save profile"
                    )
                }
        }
    }
    
    fun updateOpenToOpportunities(isOpen: Boolean) {
        viewModelScope.launch {
            ApiClient.updateProfile(context, ProfileUpdateRequest(isOpenToOpportunities = isOpen))
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        profile = _uiState.value.profile?.copy(
                            user = _uiState.value.profile!!.user.copy(isOpenToOpportunities = isOpen)
                        )
                    )
                    persistCurrentProfileSnapshot()
                }
        }
    }
    
    // ==================== Avatar/Banner Upload ====================
    
    fun uploadAvatar(imageBytes: ByteArray) {
        if (_uiState.value.isUploadingAvatar) return
        
        _uiState.value = _uiState.value.copy(
            isUploadingAvatar = true,
            uploadError = null
        )
        
        viewModelScope.launch {
            ApiClient.uploadAvatarImage(context, imageBytes)
                .onSuccess { avatarUrl ->
                    _uiState.value = _uiState.value.copy(
                        isUploadingAvatar = false,
                        profile = _uiState.value.profile?.copy(
                            user = _uiState.value.profile!!.user.copy(avatar = avatarUrl)
                        )
                    )
                    persistCurrentProfileSnapshot()
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isUploadingAvatar = false,
                        uploadError = e.message ?: "Failed to upload avatar"
                    )
                }
        }
    }
    
    fun uploadBanner(imageBytes: ByteArray) {
        if (_uiState.value.isUploadingBanner) return
        
        _uiState.value = _uiState.value.copy(
            isUploadingBanner = true,
            uploadError = null
        )
        
        viewModelScope.launch {
            ApiClient.uploadBannerImage(context, imageBytes)
                .onSuccess { bannerUrl ->
                    _uiState.value = _uiState.value.copy(
                        isUploadingBanner = false,
                        profile = _uiState.value.profile?.copy(
                            user = _uiState.value.profile!!.user.copy(bannerImageUrl = bannerUrl)
                        )
                    )
                    persistCurrentProfileSnapshot()
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isUploadingBanner = false,
                        uploadError = e.message ?: "Failed to upload banner"
                    )
                }
        }
    }
    
    // ==================== Project Management ====================
    
    fun createProject(input: ProjectInput, onSuccess: (Project) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            ApiClient.createProject(context, input)
                .onSuccess { project ->
                    // Update local projects list
                    _uiState.value = _uiState.value.copy(
                        profile = _uiState.value.profile?.copy(
                            projects = _uiState.value.profile!!.projects + project
                        )
                    )
                    onSuccess(project)
                }
                .onFailure { e ->
                    onError(e.message ?: "Failed to create project")
                }
        }
    }
    
    fun updateProject(projectId: String, input: ProjectInput, onSuccess: (Project) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            ApiClient.updateProject(context, projectId, input)
                .onSuccess { project ->
                    // Update local projects list
                    _uiState.value = _uiState.value.copy(
                        profile = _uiState.value.profile?.copy(
                            projects = _uiState.value.profile!!.projects.map { 
                                if (it.id == projectId) project else it 
                            }
                        )
                    )
                    onSuccess(project)
                }
                .onFailure { e ->
                    onError(e.message ?: "Failed to update project")
                }
        }
    }
    
    fun deleteProject(projectId: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            ApiClient.deleteProject(context, projectId)
                .onSuccess {
                    // Remove from local projects list
                    _uiState.value = _uiState.value.copy(
                        profile = _uiState.value.profile?.copy(
                            projects = _uiState.value.profile!!.projects.filter { it.id != projectId }
                        )
                    )
                    onSuccess()
                }
                .onFailure { e ->
                    onError(e.message ?: "Failed to delete project")
                }
        }
    }
    
    fun toggleProjectFeatured(projectId: String, onError: (String) -> Unit = {}) {
        viewModelScope.launch {
            ApiClient.toggleProjectFeatured(context, projectId)
                .onSuccess { newFeaturedStatus ->
                    // Update local projects list
                    _uiState.value = _uiState.value.copy(
                        profile = _uiState.value.profile?.copy(
                            projects = _uiState.value.profile!!.projects.map { 
                                if (it.id == projectId) it.copy(featured = newFeaturedStatus) else it 
                            }
                        )
                    )
                }
                .onFailure { e ->
                    onError(e.message ?: "Failed to toggle featured (max 3)")
                }
        }
    }
    
    // ==================== Experience Management ====================
    
    fun addExperience(experience: Experience) {
        // Add to local experiences list (sorted by isCurrent desc, then startDate desc)
        val currentExperiences = _uiState.value.profile?.experiences ?: emptyList()
        val updatedExperiences = (currentExperiences + experience).sortedWith(
            compareByDescending<Experience> { it.isCurrent }
                .thenByDescending { it.startDate }
        )
        _uiState.value = _uiState.value.copy(
            profile = _uiState.value.profile?.copy(experiences = updatedExperiences)
        )
        persistCurrentProfileSnapshot()
    }
    
    fun updateExperience(experience: Experience) {
        // Update local experiences list
        val updatedExperiences = _uiState.value.profile?.experiences?.map {
            if (it.id == experience.id) experience else it
        }?.sortedWith(
            compareByDescending<Experience> { it.isCurrent }
                .thenByDescending { it.startDate }
        ) ?: emptyList()
        
        _uiState.value = _uiState.value.copy(
            profile = _uiState.value.profile?.copy(experiences = updatedExperiences)
        )
        persistCurrentProfileSnapshot()
    }
    
    fun deleteExperience(experienceId: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            ApiClient.deleteExperience(context, experienceId)
                .onSuccess {
                    // Remove from local experiences list
                    _uiState.value = _uiState.value.copy(
                        profile = _uiState.value.profile?.copy(
                            experiences = _uiState.value.profile!!.experiences.filter { it.id != experienceId }
                        )
                    )
                    onSuccess()
                }
                .onFailure { e ->
                    onError(e.message ?: "Failed to delete experience")
                }
        }
    }
    
    // ==================== Education Management ====================
    
    fun addEducation(education: Education) {
        // Add to local education list (sorted by isCurrent desc, then startDate desc)
        val currentEducation = _uiState.value.profile?.education ?: emptyList()
        val updatedEducation = (currentEducation + education).sortedWith(
            compareByDescending<Education> { it.isCurrent }
                .thenByDescending { it.startDate }
        )
        _uiState.value = _uiState.value.copy(
            profile = _uiState.value.profile?.copy(education = updatedEducation)
        )
        persistCurrentProfileSnapshot()
    }
    
    fun updateEducation(education: Education) {
        // Update local education list
        val updatedEducation = _uiState.value.profile?.education?.map {
            if (it.id == education.id) education else it
        }?.sortedWith(
            compareByDescending<Education> { it.isCurrent }
                .thenByDescending { it.startDate }
        ) ?: emptyList()
        
        _uiState.value = _uiState.value.copy(
            profile = _uiState.value.profile?.copy(education = updatedEducation)
        )
        persistCurrentProfileSnapshot()
    }
    
    fun deleteEducation(educationId: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            ApiClient.deleteEducation(context, educationId)
                .onSuccess {
                    // Remove from local education list
                    _uiState.value = _uiState.value.copy(
                        profile = _uiState.value.profile?.copy(
                            education = _uiState.value.profile!!.education.filter { it.id != educationId }
                        )
                    )
                    onSuccess()
                }
                .onFailure { e ->
                    onError(e.message ?: "Failed to delete education")
                }
        }
    }
    
    // ==================== Certificate Management ====================
    
    fun addCertificate(certificate: Certificate) {
        // Add to local certificates list (sorted by issueDate desc)
        val currentCertificates = _uiState.value.profile?.certificates ?: emptyList()
        val updatedCertificates = (currentCertificates + certificate).sortedByDescending { it.issueDate }
        _uiState.value = _uiState.value.copy(
            profile = _uiState.value.profile?.copy(certificates = updatedCertificates)
        )
    }
    
    fun updateCertificate(certificate: Certificate) {
        // Update local certificates list
        val updatedCertificates = _uiState.value.profile?.certificates?.map {
            if (it.id == certificate.id) certificate else it
        }?.sortedByDescending { it.issueDate } ?: emptyList()
        
        _uiState.value = _uiState.value.copy(
            profile = _uiState.value.profile?.copy(certificates = updatedCertificates)
        )
    }
    
    fun deleteCertificate(certificateId: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            ApiClient.deleteCertificate(context, certificateId)
                .onSuccess {
                    // Remove from local certificates list
                    _uiState.value = _uiState.value.copy(
                        profile = _uiState.value.profile?.copy(
                            certificates = _uiState.value.profile!!.certificates.filter { it.id != certificateId }
                        )
                    )
                    onSuccess()
                }
                .onFailure { e ->
                    onError(e.message ?: "Failed to delete certificate")
                }
        }
    }
    
    // ==================== Achievement Management ====================
    
    fun addAchievement(achievement: Achievement) {
        // Add to local achievements list (sorted by date desc)
        val currentAchievements = _uiState.value.profile?.achievements ?: emptyList()
        val updatedAchievements = (currentAchievements + achievement).sortedByDescending { it.date }
        _uiState.value = _uiState.value.copy(
            profile = _uiState.value.profile?.copy(achievements = updatedAchievements)
        )
    }
    
    fun updateAchievement(achievement: Achievement) {
        // Update local achievements list
        val updatedAchievements = _uiState.value.profile?.achievements?.map {
            if (it.id == achievement.id) achievement else it
        }?.sortedByDescending { it.date } ?: emptyList()
        
        _uiState.value = _uiState.value.copy(
            profile = _uiState.value.profile?.copy(achievements = updatedAchievements)
        )
    }
    
    fun deleteAchievement(achievementId: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            ApiClient.deleteAchievement(context, achievementId)
                .onSuccess {
                    // Remove from local achievements list
                    _uiState.value = _uiState.value.copy(
                        profile = _uiState.value.profile?.copy(
                            achievements = _uiState.value.profile!!.achievements.filter { it.id != achievementId }
                        )
                    )
                    onSuccess()
                }
                .onFailure { e ->
                    onError(e.message ?: "Failed to delete achievement")
                }
        }
    }

    // ==================== Skills Management (local only) ====================

    fun addLocalSkill(name: String, proficiency: String?) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val currentProfile = _uiState.value.profile ?: return

        val newSkillId = "local-${System.currentTimeMillis()}"
        val newSkill = UserSkill(
            id = newSkillId,
            skill = Skill(id = newSkillId, name = trimmed),
            proficiency = proficiency?.takeIf { it.isNotBlank() },
            yearsOfExp = null
        )

        _uiState.value = _uiState.value.copy(
            profile = currentProfile.copy(
                skills = currentProfile.skills + newSkill
            )
        )
    }

    fun removeLocalSkill(skillId: String) {
        val currentProfile = _uiState.value.profile ?: return
        _uiState.value = _uiState.value.copy(
            profile = currentProfile.copy(
                skills = currentProfile.skills.filterNot { it.id == skillId }
            )
        )
    }

    // ==================== GitHub Integration ====================

    fun startGitHubOAuth(onOpenAuthUrl: (String) -> Unit) {
        if (_uiState.value.isGitHubConnecting) return

        _uiState.value = _uiState.value.copy(
            isGitHubConnecting = true,
            githubActionError = null
        )

        viewModelScope.launch {
            ApiClient.startGitHubOAuth(context)
                .onSuccess { response ->
                    _uiState.value = _uiState.value.copy(isGitHubConnecting = false)
                    onOpenAuthUrl(response.authUrl)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubConnecting = false,
                        githubActionError = e.message ?: "Failed to start GitHub connection"
                    )
                }
        }
    }

    fun reportGitHubBrowserOpenFailure(message: String) {
        _uiState.value = _uiState.value.copy(
            isGitHubConnecting = false,
            githubActionError = message
        )
    }

    fun syncGitHubStats() {
        if (_uiState.value.isGitHubSyncing) return

        _uiState.value = _uiState.value.copy(
            isGitHubSyncing = true,
            githubActionError = null
        )

        viewModelScope.launch {
            ApiClient.syncGitHubStats(context)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(isGitHubSyncing = false)
                    loadProfile(targetUserId ?: "me", forceRefresh = true)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubSyncing = false,
                        githubActionError = e.message ?: "Failed to sync GitHub stats"
                    )
                }
        }
    }

    fun disconnectGitHub() {
        if (_uiState.value.isGitHubDisconnecting) return

        _uiState.value = _uiState.value.copy(
            isGitHubDisconnecting = true,
            githubActionError = null
        )

        viewModelScope.launch {
            ApiClient.disconnectGitHub(context)
                .onSuccess {
                    val currentProfile = _uiState.value.profile
                    _uiState.value = _uiState.value.copy(
                        isGitHubDisconnecting = false,
                        profile = currentProfile?.copy(github = GitHubProfile())
                    )
                    loadProfile(targetUserId ?: "me", forceRefresh = true)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isGitHubDisconnecting = false,
                        githubActionError = e.message ?: "Failed to disconnect GitHub"
                    )
                }
        }
    }

    fun handleGitHubOAuthResult(status: String?, message: String?) {
        when (status) {
            "connected" -> {
                _uiState.value = _uiState.value.copy(githubActionError = null)
                loadProfile("me", forceRefresh = true)
            }
            "error" -> {
                _uiState.value = _uiState.value.copy(
                    githubActionError = githubOAuthErrorMessage(message)
                )
            }
        }
    }
    
    fun clearUploadError() {
        _uiState.value = _uiState.value.copy(uploadError = null)
    }
    
    fun retry() {
        targetUserId?.let { loadProfile(it, forceRefresh = true) }
    }

    fun toggleProfileSave() {
        val profile = _uiState.value.profile ?: return
        if (_uiState.value.isOwner || _uiState.value.profileSaveActionInProgress) return

        _uiState.value = _uiState.value.copy(profileSaveActionInProgress = true)
        viewModelScope.launch {
            ApiClient.toggleProfileSave(context, profile.user.id)
                .onSuccess { state ->
                    val currentProfile = _uiState.value.profile
                    _uiState.value = _uiState.value.copy(
                        profileSaveActionInProgress = false,
                        profile = currentProfile?.copy(
                            viewerContext = currentProfile.viewerContext.copy(
                                isProfileSaved = state.saved
                            )
                        )
                    )
                    persistCurrentProfileSnapshot()
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(profileSaveActionInProgress = false)
                }
        }
    }
    
    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfileViewModel(context) as T
        }
    }
}

private fun githubOAuthErrorMessage(message: String?): String {
    return when (message) {
        "missing_code" -> "GitHub did not return an authorization code."
        "missing_state", "invalid_state" -> "GitHub sign-in expired. Please try again."
        "invalid_code" -> "GitHub authorization code was invalid or expired."
        "rate_limit" -> "GitHub rate limit exceeded. Please try again later."
        "network_error" -> "Could not reach GitHub. Please try again."
        "oauth_failed" -> "GitHub authorization failed."
        "unexpected_error" -> "GitHub connection failed unexpectedly."
        else -> "GitHub connection failed."
    }
}

private fun ProfileConnectionItem.toPeopleSheetItem(): ProfilePeopleListItem {
    return ProfilePeopleListItem(
        id = user.id,
        username = user.username,
        name = user.name,
        profileImage = user.profileImage,
        headline = user.headline,
        college = user.college,
        isOnline = user.isOnline,
        verified = user.verified,
        isVerified = user.isVerified,
        profileBadgeStyle = user.profileBadgeStyle,
        isPremium = user.isPremium
    )
}

private fun ProfileFollowerItem.toPeopleSheetItem(): ProfilePeopleListItem {
    return ProfilePeopleListItem(
        id = user.id,
        username = user.username,
        name = user.name,
        profileImage = user.profileImage,
        headline = user.headline,
        college = user.college,
        isOnline = user.isOnline,
        verified = user.verified,
        isVerified = user.isVerified,
        profileBadgeStyle = user.profileBadgeStyle,
        isPremium = user.isPremium
    )
}
