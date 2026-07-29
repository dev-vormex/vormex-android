package com.kyant.backdrop.catalog.linkedin

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.kyant.backdrop.catalog.ui.BasicText
import com.kyant.backdrop.catalog.ui.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.kyant.backdrop.catalog.R
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.google.android.gms.location.LocationServices
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.catalog.network.ApiClient
import com.kyant.backdrop.catalog.data.SettingsPreferences
import com.kyant.backdrop.catalog.network.models.CollegeInfo
import com.kyant.backdrop.catalog.network.models.NearbyUser
import com.kyant.backdrop.catalog.network.models.PersonInfo
import com.kyant.backdrop.catalog.network.models.RecentViewedProfileItem
import com.kyant.backdrop.catalog.network.models.SavedDiscoverySearch
import com.kyant.backdrop.catalog.network.models.SmartMatch
import com.kyant.backdrop.catalog.network.models.SuggestionQuota
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.RoundedRectangle
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ==================== Main FindPeople Screen ====================

@Composable
fun FindPeopleScreenNew(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    findPeopleViewModel: FindPeopleViewModel,
    onNavigateToProfile: (String) -> Unit = {},
    reduceAnimations: Boolean = false
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val retentionViewModel: RetentionViewModel = viewModel(factory = RetentionViewModel.Factory(context))
    val uiState by findPeopleViewModel.uiState.collectAsState()
    val retentionState by retentionViewModel.uiState.collectAsState()
    
    // Theme preference: "glass", "light", "dark"
    val themeMode by SettingsPreferences.themeMode(context).collectAsState(initial = DefaultThemeModeKey)
    val appearance = currentVormexAppearance(themeMode)
    val isGlassTheme = appearance.isGlassTheme
    val isLightTheme = appearance.isLightTheme
    // One shimmer for all Find skeletons (avoids N× infinite transitions).
    val listShimmerBrush = findPeopleShimmerBrush(isLightTheme)
    
    var isScrolled by remember { mutableStateOf(false) }
    val collapseThresholdPx = with(LocalDensity.current) { 12.dp.toPx() }
    val findScrollConnection = remember(collapseThresholdPx) {
        object : NestedScrollConnection {
            private var accumulatedScroll = 0f

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val verticalScroll = consumed.y
                when {
                    verticalScroll < 0f -> {
                        if (accumulatedScroll > 0f) accumulatedScroll = 0f
                        accumulatedScroll += verticalScroll
                        if (accumulatedScroll <= -collapseThresholdPx) {
                            isScrolled = true
                            accumulatedScroll = 0f
                        }
                    }

                    verticalScroll > 0f -> {
                        if (accumulatedScroll < 0f) accumulatedScroll = 0f
                        accumulatedScroll += verticalScroll
                        if (accumulatedScroll >= collapseThresholdPx) {
                            isScrolled = false
                            accumulatedScroll = 0f
                        }
                    }
                }
                return Offset.Zero
            }
        }
    }
    val hideTabsForSearch =
        uiState.selectedTab == FindPeopleTab.ALL_PEOPLE && uiState.searchQuery.isNotBlank()
    val showFindControls = !isScrolled || hideTabsForSearch
    val navigateToProfile: (String) -> Unit = { userId ->
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
        onNavigateToProfile(userId)
    }
    
    // Clear any existing errors when this screen is opened
    LaunchedEffect(Unit) {
        findPeopleViewModel.clearAllErrors()
        findPeopleViewModel.ensureFindSurfaceLoaded()
    }

    LaunchedEffect(uiState.allPeople.isNotEmpty()) {
        if (uiState.allPeople.isNotEmpty()) {
            delay(150)
            findPeopleViewModel.ensureSupportingDataLoaded()
            retentionViewModel.ensureConnectionLimitLoaded()
        }
    }

    LaunchedEffect(uiState.selectedTab) {
        isScrolled = false
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }
    
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp)
                .nestedScroll(findScrollConnection)
        ) {
            Spacer(Modifier.height(4.dp))

            AnimatedVisibility(
                visible = showFindControls,
                enter = expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = tween(if (reduceAnimations) 0 else 220)
                ) + fadeIn(animationSpec = tween(if (reduceAnimations) 0 else 160)),
                exit = shrinkVertically(
                    shrinkTowards = Alignment.Top,
                    animationSpec = tween(if (reduceAnimations) 0 else 180)
                ) + fadeOut(animationSpec = tween(if (reduceAnimations) 0 else 120))
            ) {
                Column {
                    FindPeopleControlsCard(
                        backdrop = backdrop,
                        contentColor = contentColor,
                        accentColor = accentColor,
                        isGlassTheme = isGlassTheme,
                        isLightTheme = isLightTheme,
                        reduceAnimations = reduceAnimations,
                        isSearchActive = hideTabsForSearch,
                        selectedTab = uiState.selectedTab,
                        onTabSelected = { findPeopleViewModel.selectTab(it) },
                        searchQuery = uiState.searchQuery,
                        normalizedQuery = uiState.searchQuery.trim().lowercase(),
                        isLoading = uiState.isLoadingAllPeople,
                        displayMode = uiState.allPeopleDisplayMode,
                        filterOptions = uiState.filterOptions,
                        selectedCollege = uiState.selectedCollege,
                        selectedBranch = uiState.selectedBranch,
                        selectedGraduationYear = uiState.selectedGraduationYear,
                        selectedSkillLevel = uiState.selectedSkillLevel,
                        selectedIntent = uiState.selectedIntent,
                        selectedAvailability = uiState.selectedAvailability,
                        verifiedOnly = uiState.verifiedOnly,
                        discoveryRadiusKm = uiState.discoveryRadiusKm,
                        discoveryScope = uiState.discoveryScope,
                        isDiscoveryPremiumUnlocked = uiState.isDiscoveryPremiumUnlocked,
                        savedSearches = uiState.savedDiscoverySearches,
                        isLoadingSavedSearches = uiState.isLoadingSavedDiscoverySearches,
                        isSavingSearch = uiState.isSavingDiscoverySearch,
                        savedSearchMessage = uiState.savedDiscoverySearchMessage,
                        savedSearchError = uiState.savedDiscoverySearchError,
                        recentlyViewedProfiles = uiState.recentlyViewedProfiles,
                        isLoadingRecentlyViewedProfiles = uiState.isLoadingRecentlyViewedProfiles,
                        recentlyViewedProfilesError = uiState.recentlyViewedProfilesError,
                        isFilterExpanded = uiState.isFilterExpanded,
                        onSearchQueryChange = { findPeopleViewModel.updateSearchQuery(it) },
                        onToggleFilter = { findPeopleViewModel.toggleFilterExpanded() },
                        onDisplayModeSelected = { findPeopleViewModel.setAllPeopleDisplayMode(it) },
                        onCollegeSelected = { findPeopleViewModel.setCollegeFilter(it) },
                        onBranchSelected = { findPeopleViewModel.setBranchFilter(it) },
                        onYearSelected = { findPeopleViewModel.setGraduationYearFilter(it) },
                        onSkillLevelSelected = { findPeopleViewModel.setSkillLevelFilter(it) },
                        onIntentSelected = { findPeopleViewModel.setIntentFilter(it) },
                        onAvailabilitySelected = { findPeopleViewModel.setAvailabilityFilter(it) },
                        onVerifiedOnlyChanged = { findPeopleViewModel.setVerifiedOnlyFilter(it) },
                        onDiscoveryRadiusSelected = { findPeopleViewModel.setDiscoveryRadius(it) },
                        onDiscoveryScopeSelected = { findPeopleViewModel.setDiscoveryScope(it) },
                        onSaveSearch = { findPeopleViewModel.saveCurrentDiscoverySearch() },
                        onOpenSavedSearches = { findPeopleViewModel.loadSavedDiscoverySearches(forceRefresh = true) },
                        onSavedSearchSelected = { findPeopleViewModel.applySavedDiscoverySearch(it) },
                        onSavedSearchDeleted = { findPeopleViewModel.deleteSavedDiscoverySearch(it) },
                        onOpenRecentlyViewedProfiles = { findPeopleViewModel.loadRecentlyViewedProfiles(forceRefresh = true) },
                        onRecentProfileSelected = navigateToProfile,
                        onClearFilters = { findPeopleViewModel.clearFilters() }
                    )

                    Spacer(Modifier.height(8.dp))

                    if (!hideTabsForSearch) {
                        ConnectionLimitIndicator(
                            limitData = retentionState.connectionLimit,
                            contentColor = contentColor,
                            accentColor = accentColor
                        )
                        Spacer(Modifier.height(8.dp))

                        VariableRewardsSection(
                            // Daily Matches
                            dailyMatches = uiState.dailyMatches,
                            dailyMatchCount = uiState.dailyMatchCount,
                            surpriseMessage = uiState.surpriseMessage,
                            showDailyMatchesBanner = uiState.showDailyMatchesBanner,
                            // Hidden Gem
                            hiddenGem = uiState.hiddenGem,
                            hiddenGemMessage = uiState.hiddenGemMessage,
                            showHiddenGemCard = uiState.showHiddenGemCard,
                            // Trending
                            isTrending = uiState.isTrending,
                            trendingRank = uiState.trendingRank,
                            trendingViewsToday = uiState.trendingViewsToday,
                            trendingMessage = uiState.trendingMessage,
                            showTrendingBanner = uiState.showTrendingBanner,
                            // Backdrop & styling
                            backdrop = backdrop,
                            contentColor = contentColor,
                            accentColor = accentColor,
                            // Actions
                            onMatchClick = navigateToProfile,
                            onHiddenGemViewProfile = {
                                uiState.hiddenGem?.id?.let(navigateToProfile)
                            },
                            onHiddenGemConnect = {
                                uiState.hiddenGem?.id?.let { findPeopleViewModel.performConnectionAction(it) }
                            },
                            onViewTrendingStats = { /* TODO: Navigate to profile stats */ },
                            onDismissDailyMatches = { findPeopleViewModel.dismissDailyMatchesBanner() },
                            onDismissHiddenGem = { findPeopleViewModel.dismissHiddenGemCard() },
                            onDismissTrending = { findPeopleViewModel.dismissTrendingBanner() }
                        )
                    }
                }
            }
            
            // Content based on selected tab
            when (uiState.selectedTab) {
                FindPeopleTab.PEOPLE_YOU_KNOW -> PeopleYouKnowContent(
                    backdrop = backdrop,
                    contentColor = contentColor,
                    accentColor = accentColor,
                    isGlassTheme = isGlassTheme,
                    isLightTheme = isLightTheme,
                    uiState = uiState,
                    viewModel = findPeopleViewModel,
                    onNavigateToProfile = navigateToProfile,
                    reduceAnimations = reduceAnimations
                )

                FindPeopleTab.SMART_MATCHES -> SmartMatchesContent(
                    backdrop = backdrop,
                    contentColor = contentColor,
                    accentColor = accentColor,
                    isGlassTheme = isGlassTheme,
                    isLightTheme = isLightTheme,
                    listShimmerBrush = listShimmerBrush,
                    reduceAnimations = reduceAnimations,
                    matches = uiState.smartMatches,
                    isLoading = uiState.isLoadingSmartMatches,
                    error = uiState.smartMatchError,
                    selectedFilter = uiState.smartMatchFilter,
                    onFilterSelected = { findPeopleViewModel.setSmartMatchFilter(it) },
                    onNavigateToProfile = navigateToProfile,
                    onRetry = { findPeopleViewModel.loadSmartMatches(forceRefresh = true) },
                    onDismissError = { findPeopleViewModel.dismissErrorsWithCooldown() }
                )
            
            FindPeopleTab.ALL_PEOPLE -> AllPeopleContent(
                backdrop = backdrop,
                contentColor = contentColor,
                accentColor = accentColor,
                isGlassTheme = isGlassTheme,
                isLightTheme = isLightTheme,
                listShimmerBrush = listShimmerBrush,
                reduceAnimations = reduceAnimations,
                people = uiState.allPeople,
                recentSearches = uiState.recentSearches,
                isLoading = uiState.isLoadingAllPeople,
                error = uiState.allPeopleError,
                searchQuery = uiState.searchQuery,
                onSearchQueryChange = { findPeopleViewModel.updateSearchQuery(it) },
                displayMode = uiState.allPeopleDisplayMode,
                filterOptions = uiState.filterOptions,
                selectedCollege = uiState.selectedCollege,
                selectedBranch = uiState.selectedBranch,
                selectedGraduationYear = uiState.selectedGraduationYear,
                isFilterExpanded = uiState.isFilterExpanded,
                onToggleFilter = { findPeopleViewModel.toggleFilterExpanded() },
                onDisplayModeSelected = { findPeopleViewModel.setAllPeopleDisplayMode(it) },
                onCollegeSelected = { findPeopleViewModel.setCollegeFilter(it) },
                onBranchSelected = { findPeopleViewModel.setBranchFilter(it) },
                onYearSelected = { findPeopleViewModel.setGraduationYearFilter(it) },
                onClearFilters = { findPeopleViewModel.clearFilters() },
                hasMore = uiState.hasMoreAllPeople,
                onLoadMore = { findPeopleViewModel.loadMorePeople() },
                connectionActionInProgress = uiState.connectionActionInProgress,
                onConnect = { findPeopleViewModel.performConnectionAction(it) },
                onNavigateToProfile = navigateToProfile,
                onRetry = { findPeopleViewModel.loadAllPeople(resetPage = true, forceRefresh = true) },
                onDismissError = { findPeopleViewModel.dismissErrorsWithCooldown() }
            )
            
            FindPeopleTab.FOR_YOU -> ForYouContent(
                backdrop = backdrop,
                contentColor = contentColor,
                accentColor = accentColor,
                isGlassTheme = isGlassTheme,
                isLightTheme = isLightTheme,
                listShimmerBrush = listShimmerBrush,
                reduceAnimations = reduceAnimations,
                people = uiState.suggestions,
                recommendationSessionId = uiState.suggestionRecommendationSessionId,
                recommendationRequestId = uiState.suggestionRecommendationRequestId,
                isLoading = uiState.isLoadingSuggestions,
                error = uiState.suggestionsError,
                quota = uiState.suggestionQuota,
                canRewind = uiState.canRewindSuggestionPass,
                isRewinding = uiState.isRewindingSuggestionPass,
                connectionActionInProgress = uiState.connectionActionInProgress,
                passActionInProgress = uiState.suggestionPassInProgress,
                onConnect = { findPeopleViewModel.performConnectionAction(it) },
                onPass = { findPeopleViewModel.passSuggestion(it) },
                onRewind = { findPeopleViewModel.rewindSuggestionPass() },
                onNavigateToProfile = navigateToProfile,
                onRetry = { findPeopleViewModel.loadSuggestions(forceRefresh = true) },
                onDismissError = { findPeopleViewModel.dismissErrorsWithCooldown() }
            )
            
            FindPeopleTab.SAME_CAMPUS -> SameCampusContent(
                backdrop = backdrop,
                contentColor = contentColor,
                accentColor = accentColor,
                isGlassTheme = isGlassTheme,
                isLightTheme = isLightTheme,
                listShimmerBrush = listShimmerBrush,
                reduceAnimations = reduceAnimations,
                people = uiState.sameCampusPeople,
                isLoading = uiState.isLoadingSameCampus,
                error = uiState.sameCampusError,
                userCollege = uiState.userCollege,
                isSavingCollege = uiState.isSavingCollege,
                collegeSuggestions = uiState.collegeSuggestions,
                isSearchingColleges = uiState.isSearchingColleges,
                connectionActionInProgress = uiState.connectionActionInProgress,
                onConnect = { findPeopleViewModel.performConnectionAction(it) },
                onNavigateToProfile = navigateToProfile,
                onRetry = { findPeopleViewModel.loadSameCampus(forceRefresh = true) },
                onSaveCollege = { findPeopleViewModel.saveCollege(it) },
                onCollegeSearch = { findPeopleViewModel.searchColleges(it) },
                onDismissError = { findPeopleViewModel.dismissErrorsWithCooldown() }
            )
            
            FindPeopleTab.NEARBY -> NearbyContent(
                backdrop = backdrop,
                contentColor = contentColor,
                accentColor = accentColor,
                isLightTheme = isLightTheme,
                listShimmerBrush = listShimmerBrush,
                reduceAnimations = reduceAnimations,
                nearbyPeople = uiState.nearbyPeople,
                isLoading = uiState.isLoadingNearby,
                error = uiState.nearbyError,
                currentLat = uiState.currentLat,
                currentLng = uiState.currentLng,
                currentCity = uiState.currentCity,
                selectedRadius = uiState.selectedRadius,
                hasLocationPermission = uiState.hasLocationPermission,
                onPermissionGranted = { findPeopleViewModel.setLocationPermission(true) },
                onLocationUpdate = { lat, lng, acc -> findPeopleViewModel.updateLocation(lat, lng, acc) },
                onRadiusChange = { findPeopleViewModel.setRadius(it) },
                onNavigateToProfile = navigateToProfile,
                onRefresh = { findPeopleViewModel.loadNearbyPeople(forceRefresh = true) }
            )
        }
        }
        
        // Streak status banner (Duolingo Effect: Fear of loss)
        // Only show when streak is at risk - not just for having a streak
        if (uiState.isStreakAtRisk && uiState.connectionStreak > 0) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 100.dp) // Below header
            ) {
                StreakStatusBanner(
                    connectionStreak = uiState.connectionStreak,
                    isAtRisk = uiState.isStreakAtRisk,
                    backdrop = backdrop,
                    onTap = { /* Navigate to streak details */ },
                    onDismiss = { findPeopleViewModel.dismissErrorsWithCooldown() }
                )
            }
        }
        
    }
}

// ==================== Header ====================

// ==================== Tabs ====================

@Composable
private fun FindPeopleControlsCard(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isGlassTheme: Boolean,
    isLightTheme: Boolean,
    reduceAnimations: Boolean,
    isSearchActive: Boolean,
    selectedTab: FindPeopleTab,
    onTabSelected: (FindPeopleTab) -> Unit,
    searchQuery: String,
    normalizedQuery: String,
    isLoading: Boolean,
    displayMode: AllPeopleDisplayMode,
    filterOptions: com.kyant.backdrop.catalog.network.models.FilterOptions,
    selectedCollege: String?,
    selectedBranch: String?,
    selectedGraduationYear: Int?,
    selectedSkillLevel: String?,
    selectedIntent: String?,
    selectedAvailability: String?,
    verifiedOnly: Boolean,
    discoveryRadiusKm: Int?,
    discoveryScope: DiscoveryScope,
    isDiscoveryPremiumUnlocked: Boolean,
    savedSearches: List<SavedDiscoverySearch>,
    isLoadingSavedSearches: Boolean,
    isSavingSearch: Boolean,
    savedSearchMessage: String?,
    savedSearchError: String?,
    recentlyViewedProfiles: List<RecentViewedProfileItem>,
    isLoadingRecentlyViewedProfiles: Boolean,
    recentlyViewedProfilesError: String?,
    isFilterExpanded: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onToggleFilter: () -> Unit,
    onDisplayModeSelected: (AllPeopleDisplayMode) -> Unit,
    onCollegeSelected: (String?) -> Unit,
    onBranchSelected: (String?) -> Unit,
    onYearSelected: (Int?) -> Unit,
    onSkillLevelSelected: (String?) -> Unit,
    onIntentSelected: (String?) -> Unit,
    onAvailabilitySelected: (String?) -> Unit,
    onVerifiedOnlyChanged: (Boolean) -> Unit,
    onDiscoveryRadiusSelected: (Int?) -> Unit,
    onDiscoveryScopeSelected: (DiscoveryScope) -> Unit,
    onSaveSearch: () -> Unit,
    onOpenSavedSearches: () -> Unit,
    onSavedSearchSelected: (SavedDiscoverySearch) -> Unit,
    onSavedSearchDeleted: (String) -> Unit,
    onOpenRecentlyViewedProfiles: () -> Unit,
    onRecentProfileSelected: (String) -> Unit,
    onClearFilters: () -> Unit
) {
    val activeFilterCount = listOf(
        selectedCollege,
        selectedBranch,
        selectedGraduationYear,
        selectedSkillLevel,
        selectedIntent,
        selectedAvailability,
        discoveryRadiusKm
    ).count { it != null } +
        (if (verifiedOnly) 1 else 0)
    val activeFilters = listOfNotNull(
        selectedCollege?.let { "College · $it" to { onCollegeSelected(null) } },
        selectedBranch?.let { "Branch · $it" to { onBranchSelected(null) } },
        selectedGraduationYear?.let { "Year · $it" to { onYearSelected(null) } },
        selectedSkillLevel?.let { "Level · $it" to { onSkillLevelSelected(null) } },
        selectedIntent?.let { "Intent · $it" to { onIntentSelected(null) } },
        selectedAvailability?.let { "Availability · $it" to { onAvailabilitySelected(null) } },
        discoveryRadiusKm?.let { "Radius · ${it}km" to { onDiscoveryRadiusSelected(null) } },
        if (verifiedOnly) "Verified" to { onVerifiedOnlyChanged(false) } else null
    )
    val showAllControls = selectedTab == FindPeopleTab.ALL_PEOPLE

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .vormexSurface(
                backdrop = backdrop,
                tone = VormexSurfaceTone.Sheet,
                cornerRadius = 20.dp,
                blurRadius = 16.dp,
                lensRadius = 0.dp,
                lensDepth = 0.dp,
                useBackdropEffects = isGlassTheme && !reduceAnimations,
                surfaceColor = when {
                    isLightTheme && isGlassTheme -> Color.White.copy(alpha = 0.72f)
                    isLightTheme -> Color(0xFFF8FAFD)
                    else -> Color.White.copy(alpha = 0.055f)
                },
                borderColor = if (isLightTheme) Color(0xFFD9E2EF) else Color.White.copy(alpha = 0.08f)
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!isSearchActive) {
            FindPeopleTabs(
                contentColor = contentColor,
                accentColor = accentColor,
                selectedTab = selectedTab,
                onTabSelected = onTabSelected
            )
        }

        if (showAllControls) {
            AllPeopleSearchControls(
                backdrop = backdrop,
                contentColor = contentColor,
                accentColor = accentColor,
                isGlassTheme = isGlassTheme,
                isLightTheme = isLightTheme,
                reduceAnimations = reduceAnimations,
                searchQuery = searchQuery,
                normalizedQuery = normalizedQuery,
                isLoading = isLoading,
                activeFilterCount = activeFilterCount,
                isFilterExpanded = isFilterExpanded,
                onSearchQueryChange = onSearchQueryChange,
                onToggleFilter = onToggleFilter
            )

            if (!isSearchActive && activeFilters.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeFilters.forEach { (label, onRemove) ->
                        ActiveFilterPill(
                            label = label,
                            accentColor = accentColor,
                            onRemove = onRemove
                        )
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(contentColor.copy(alpha = 0.06f))
                            .clickable(onClick = onClearFilters)
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        BasicText(
                            "Reset",
                            style = TextStyle(
                                color = contentColor.copy(alpha = 0.68f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
            }

            if (!isSearchActive) {
                SavedSearchControls(
                    contentColor = contentColor,
                    accentColor = accentColor,
                    isPremiumUnlocked = isDiscoveryPremiumUnlocked,
                    savedSearches = savedSearches,
                    isLoadingSavedSearches = isLoadingSavedSearches,
                    isSaving = isSavingSearch,
                    message = savedSearchMessage,
                    error = savedSearchError,
                    recentlyViewedProfiles = recentlyViewedProfiles,
                    isLoadingRecentlyViewedProfiles = isLoadingRecentlyViewedProfiles,
                    recentlyViewedProfilesError = recentlyViewedProfilesError,
                    onSaveSearch = onSaveSearch,
                    onOpenSavedSearches = onOpenSavedSearches,
                    onSavedSearchSelected = onSavedSearchSelected,
                    onSavedSearchDeleted = onSavedSearchDeleted,
                    onOpenRecentlyViewedProfiles = onOpenRecentlyViewedProfiles,
                    onRecentProfileSelected = onRecentProfileSelected
                )
            }

            AnimatedVisibility(
                visible = isFilterExpanded && !isSearchActive,
                enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(160)),
                exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(120))
            ) {
                FilterPanel(
                    backdrop = backdrop,
                    contentColor = contentColor,
                    accentColor = accentColor,
                    filterOptions = filterOptions,
                    displayMode = displayMode,
                    selectedCollege = selectedCollege,
                    selectedBranch = selectedBranch,
                    selectedGraduationYear = selectedGraduationYear,
                    selectedSkillLevel = selectedSkillLevel,
                    selectedIntent = selectedIntent,
                    selectedAvailability = selectedAvailability,
                    verifiedOnly = verifiedOnly,
                    discoveryRadiusKm = discoveryRadiusKm,
                    discoveryScope = discoveryScope,
                    isDiscoveryPremiumUnlocked = isDiscoveryPremiumUnlocked,
                    isGlassTheme = isGlassTheme,
                    isLightTheme = isLightTheme,
                    reduceAnimations = reduceAnimations,
                    onDisplayModeSelected = onDisplayModeSelected,
                    onCollegeSelected = onCollegeSelected,
                    onBranchSelected = onBranchSelected,
                    onYearSelected = onYearSelected,
                    onSkillLevelSelected = onSkillLevelSelected,
                    onIntentSelected = onIntentSelected,
                    onAvailabilitySelected = onAvailabilitySelected,
                    onVerifiedOnlyChanged = onVerifiedOnlyChanged,
                    onDiscoveryRadiusSelected = onDiscoveryRadiusSelected,
                    onDiscoveryScopeSelected = onDiscoveryScopeSelected,
                    onClearFilters = onClearFilters
                )
            }
        }
    }
}

@Composable
private fun FindPeopleTabs(
    contentColor: Color,
    accentColor: Color,
    selectedTab: FindPeopleTab,
    onTabSelected: (FindPeopleTab) -> Unit
) {
    val tabs = remember {
        listOf(
            FindPeopleTabSpec(
                tab = FindPeopleTab.ALL_PEOPLE,
                label = "All",
                icon = { color -> FooterFindIcon(color = color, size = 16.dp) }
            ),
            FindPeopleTabSpec(
                tab = FindPeopleTab.SMART_MATCHES,
                label = "Smart",
                icon = { color -> ZapIcon(color = color, size = 16.dp) }
            ),
            FindPeopleTabSpec(
                tab = FindPeopleTab.FOR_YOU,
                label = "For You",
                icon = { color -> SparkleIcon(color = color, size = 16.dp) }
            ),
            FindPeopleTabSpec(
                tab = FindPeopleTab.SAME_CAMPUS,
                label = "Campus",
                icon = { color -> GraduationCapIcon(color = color, size = 16.dp) }
            ),
            FindPeopleTabSpec(
                tab = FindPeopleTab.NEARBY,
                label = "Nearby",
                icon = { color -> LocationPinIcon(color = color, size = 16.dp) }
            ),
            FindPeopleTabSpec(
                tab = FindPeopleTab.PEOPLE_YOU_KNOW,
                label = "Known",
                icon = { color -> UsersIcon(color = color, size = 16.dp) }
            )
        )
    }

    LazyRow(
        Modifier
            .fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 0.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(tabs, key = { it.tab.name }) { tabSpec ->
            FindPeopleTabItem(
                icon = tabSpec.icon,
                label = tabSpec.label,
                isSelected = selectedTab == tabSpec.tab,
                contentColor = contentColor,
                accentColor = accentColor,
                onClick = { onTabSelected(tabSpec.tab) }
            )
        }
    }
}

private data class FindPeopleTabSpec(
    val tab: FindPeopleTab,
    val label: String,
    val icon: @Composable (Color) -> Unit
)

@Composable
private fun FindPeopleVectorTabIcon(
    drawableRes: Int,
    color: Color,
    size: androidx.compose.ui.unit.Dp = 14.dp
) {
    androidx.compose.foundation.Image(
        painter = painterResource(drawableRes),
        contentDescription = null,
        modifier = Modifier.size(size),
        colorFilter = ColorFilter.tint(color)
    )
}

@Composable
private fun FindPeopleTabItem(
    icon: @Composable (Color) -> Unit,
    label: String,
    isSelected: Boolean,
    contentColor: Color,
    accentColor: Color,
    onClick: () -> Unit
) {
    val foregroundColor = if (isSelected) accentColor else contentColor.copy(alpha = 0.68f)
    val iconColor = if (isSelected) accentColor else contentColor.copy(alpha = 0.52f)
    
    Box(
        Modifier
            .widthIn(min = 70.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isSelected) accentColor.copy(alpha = 0.12f)
                else Color.Transparent
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            icon(iconColor)

            BasicText(
                label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = foregroundColor,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                )
            )
        }
    }
}

// ==================== Shimmer/Skeleton ====================

@Composable
private fun findPeopleShimmerBrush(isLightTheme: Boolean): Brush {
    val shimmerColors = if (isLightTheme) {
        listOf(
            Color.LightGray.copy(alpha = 0.3f),
            Color.LightGray.copy(alpha = 0.5f),
            Color.LightGray.copy(alpha = 0.3f)
        )
    } else {
        listOf(
            Color.DarkGray.copy(alpha = 0.3f),
            Color.DarkGray.copy(alpha = 0.5f),
            Color.DarkGray.copy(alpha = 0.3f)
        )
    }
    
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnimation = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_translate"
    )
    
    return Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(translateAnimation.value - 300f, translateAnimation.value - 300f),
        end = Offset(translateAnimation.value, translateAnimation.value)
    )
}

/** Glass blur is expensive; use a flat surface when [reduceAnimations] is enabled. */
@Composable
private fun Modifier.findPeopleGlassSurface(
    backdrop: LayerBackdrop,
    cornerDp: Float,
    blurDp: Float,
    isLightTheme: Boolean,
    reduceAnimations: Boolean,
    onDrawSurfaceColor: Color = Color.White.copy(alpha = 0.1f)
): Modifier {
    return this.vormexSurface(
        backdrop = backdrop,
        tone = VormexSurfaceTone.Card,
        cornerRadius = cornerDp.dp,
        blurRadius = blurDp.dp,
        lensRadius = 0.dp,
        lensDepth = 0.dp,
        useBackdropEffects = !reduceAnimations
    )
}

@Composable
private fun PersonCardSkeleton(
    shimmerBrush: Brush,
    isLightTheme: Boolean
) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .aspectRatio(FindPersonCardAspectRatio)
            .clip(RoundedCornerShape(18.dp))
            .background(if (isLightTheme) Color.Black.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.04f))
    ) {
        val compactCard = maxWidth < 240.dp
        val bannerHeight = if (compactCard) maxWidth * 0.24f else (maxWidth * 0.25f).coerceIn(70.dp, 80.dp)
        val avatarSize = if (compactCard) (maxWidth * 0.32f).coerceIn(48.dp, 58.dp) else (maxWidth * 0.30f).coerceIn(84.dp, 96.dp)
        val contentTop = bannerHeight + (avatarSize / 2) + if (compactCard) 5.dp else 10.dp

        Box(
            Modifier
                .fillMaxWidth()
                .height(bannerHeight)
                .background(if (isLightTheme) Color(0xFFF1F4F7) else Color(0xFF1A2742))
        )

        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = bannerHeight - (avatarSize / 2))
                .size(avatarSize)
                .clip(CircleShape)
                .background(shimmerBrush)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (compactCard) 8.dp else 16.dp,
                    top = contentTop,
                    end = if (compactCard) 8.dp else 16.dp,
                    bottom = if (compactCard) 8.dp else 14.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compactCard) 3.dp else 7.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(0.58f)
                    .height(if (compactCard) 11.dp else 16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(shimmerBrush)
            )
            Box(
                Modifier
                    .fillMaxWidth(0.42f)
                    .height(if (compactCard) 8.dp else 10.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(shimmerBrush)
            )
            Box(
                Modifier
                    .fillMaxWidth(0.86f)
                    .height(if (compactCard) 18.dp else 13.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(shimmerBrush)
            )

            Box(
                Modifier
                    .fillMaxWidth(0.55f)
                    .height(if (compactCard) 9.dp else 11.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(shimmerBrush)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(if (compactCard) 2 else 3) {
                    Box(
                        Modifier
                            .width(if (compactCard) 40.dp else 52.dp)
                            .height(if (compactCard) 18.dp else 22.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(shimmerBrush)
                    )
                }
            }

            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (compactCard) 34.dp else 40.dp)
                    .clip(CircleShape)
                    .background(shimmerBrush)
            )
        }
    }
}

@Composable
private fun SmartMatchCardSkeleton(
    shimmerBrush: Brush,
    isLightTheme: Boolean
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isLightTheme) Color.Black.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.04f))
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Avatar
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(shimmerBrush)
            )
            
            Spacer(Modifier.width(10.dp))
            
            Column(Modifier.weight(1f)) {
                // Name + badge
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .width(100.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(shimmerBrush)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .width(35.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(shimmerBrush)
                    )
                }
                
                Spacer(Modifier.height(6.dp))
                
                // Details
                Box(
                    Modifier
                        .fillMaxWidth(0.7f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerBrush)
                )
                
                Spacer(Modifier.height(6.dp))
                
                // Tags
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(2) {
                        Box(
                            Modifier
                                .width(60.dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmerBrush)
                        )
                    }
                }
            }
            
            Spacer(Modifier.width(8.dp))
            
            // View button
            Box(
                Modifier
                    .width(50.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(shimmerBrush)
            )
        }
    }
}

// ==================== PersonCard Component ====================

@Composable
fun PersonCard(
    person: PersonInfo,
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isGlassTheme: Boolean = false,
    isLightTheme: Boolean = true,
    isActionInProgress: Boolean = false,
    onConnect: () -> Unit = {},
    onCardClick: () -> Unit = {},
    reduceAnimations: Boolean = false
) {
    val imageCrossfadeMs = if (reduceAnimations) 0 else 300
    val displayName = person.productionDisplayName()
    val handle = person.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
    val cardContent = person.productionCardContent()
    val cardSurfaceColor = when {
        isLightTheme && isGlassTheme -> Color.White.copy(alpha = 0.78f)
        isLightTheme -> Color.White
        else -> Color(0xFF151515)
    }
    val cardBorderColor = when {
        isLightTheme -> Color(0xFFDCE1E7)
        else -> Color.White.copy(alpha = 0.10f)
    }

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .aspectRatio(FindPersonCardAspectRatio)
            .clip(RoundedCornerShape(18.dp))
            .vormexSurface(
                backdrop = backdrop,
                tone = VormexSurfaceTone.Card,
                cornerRadius = 18.dp,
                blurRadius = 16.dp,
                lensRadius = 0.dp,
                lensDepth = 0.dp,
                useBackdropEffects = isGlassTheme && !reduceAnimations,
                surfaceColor = cardSurfaceColor,
                borderColor = cardBorderColor
            )
            .clickable(onClick = onCardClick)
            .semantics { contentDescription = "Open profile ${person.id}" }
    ) {
        val compactCard = maxWidth < 240.dp
        val bannerHeight = if (compactCard) maxWidth * 0.24f else (maxWidth * 0.25f).coerceIn(70.dp, 80.dp)
        val avatarSize = if (compactCard) (maxWidth * 0.32f).coerceIn(48.dp, 58.dp) else (maxWidth * 0.30f).coerceIn(84.dp, 96.dp)
        val contentTop = bannerHeight + (avatarSize / 2) + if (compactCard) 5.dp else 10.dp
        val displayedTags = if (compactCard) cardContent.visibleTags.take(2) else cardContent.visibleTags
        val hiddenTagCount = cardContent.remainingTags + (cardContent.visibleTags.size - displayedTags.size)

        Box(
            Modifier
                .fillMaxWidth()
                .height(bannerHeight)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            if (isLightTheme) Color(0xFFF0F3F6) else Color(0xFF17233D),
                            if (isLightTheme) Color(0xFFF8F9FA) else Color(0xFF1E2E50),
                            if (isLightTheme) Color(0xFFF0F3F6) else Color(0xFF17233D)
                        )
                    )
                )
        ) {
            if (!person.bannerImageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(person.bannerImageUrl)
                        .size(if (compactCard) 320 else 640, if (compactCard) 120 else 240)
                        .crossfade(imageCrossfadeMs)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = bannerHeight - (avatarSize / 2)),
            contentAlignment = Alignment.BottomEnd
        ) {
            Box(
                Modifier
                    .size(avatarSize + 6.dp)
                    .clip(CircleShape)
                    .background(if (isLightTheme) Color.White else Color(0xFF15181D))
                    .padding(3.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!person.profileImage.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(person.profileImage)
                                .size(if (compactCard) 112 else 192)
                                .crossfade(imageCrossfadeMs)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build(),
                            contentDescription = "Profile",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    } else {
                        val initials = displayName
                            .split(" ")
                            .mapNotNull { it.firstOrNull()?.uppercase() }
                            .take(2)
                            .joinToString("")
                        BasicText(
                            initials,
                            style = TextStyle(
                                accentColor,
                                if (compactCard) 13.sp else 20.sp,
                                FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            if (person.isOnline) {
                Box(
                    Modifier
                        .size(if (compactCard) 13.dp else 18.dp)
                        .clip(CircleShape)
                        .background(if (isLightTheme) Color.White else Color(0xFF15181D))
                        .padding(2.dp)
                ) {
                    Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFF22C55E)))
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (compactCard) 8.dp else 16.dp,
                    top = contentTop,
                    end = if (compactCard) 8.dp else 16.dp,
                    bottom = if (compactCard) 8.dp else 14.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compactCard) 2.dp else 7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                BasicText(
                    displayName,
                    style = TextStyle(
                        contentColor,
                        if (compactCard) 11.sp else 16.sp,
                        FontWeight.Bold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(4.dp))
                VerificationBadge(
                    verified = person.hasVerificationBadge(),
                    badgeStyle = person.verificationBadgeStyle(),
                    size = VerificationBadgeSize.Small
                )
            }

            handle?.let { line ->
                BasicText(
                    line,
                    style = TextStyle(
                        contentColor.copy(alpha = 0.58f),
                        if (compactCard) 8.sp else 11.sp,
                        FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (cardContent.headline.isNotBlank()) {
                BasicText(
                    cardContent.headline,
                    style = TextStyle(
                        contentColor.copy(alpha = 0.76f),
                        if (compactCard) 9.sp else 13.sp,
                        FontWeight.Normal
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (cardContent.education.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(R.drawable.ic_education),
                        contentDescription = null,
                        modifier = Modifier.size(if (compactCard) 10.dp else 14.dp),
                        colorFilter = ColorFilter.tint(contentColor.copy(alpha = 0.52f))
                    )
                    Spacer(Modifier.width(5.dp))
                    BasicText(
                        cardContent.education,
                        style = TextStyle(
                            contentColor.copy(alpha = 0.58f),
                            if (compactCard) 8.sp else 12.sp,
                            FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (displayedTags.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    displayedTags.forEachIndexed { index, tag ->
                        if (index > 0) Spacer(Modifier.width(4.dp))
                        SkillChip(text = tag, contentColor = contentColor, accentColor = accentColor, compact = compactCard)
                    }
                    if (hiddenTagCount > 0) {
                        Spacer(Modifier.width(4.dp))
                        SkillChip(text = "+$hiddenTagCount", contentColor = contentColor, accentColor = accentColor, compact = compactCard)
                    }
                }
            }

            if (person.mutualConnections > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(R.drawable.ic_users),
                        contentDescription = null,
                        modifier = Modifier.size(if (compactCard) 10.dp else 14.dp),
                        colorFilter = ColorFilter.tint(contentColor.copy(alpha = 0.52f))
                    )
                    Spacer(Modifier.width(5.dp))
                    BasicText(
                        "${person.mutualConnections} mutual ${if (person.mutualConnections == 1) "connection" else "connections"}",
                        style = TextStyle(contentColor.copy(alpha = 0.58f), if (compactCard) 8.sp else 12.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            ConnectionButton(
                status = person.connectionStatus,
                contentColor = contentColor,
                accentColor = accentColor,
                isLoading = isActionInProgress,
                portrait = true,
                compact = compactCard,
                onConnect = onConnect
            )
        }
    }
}

@Composable
private fun SkillChip(
    text: String,
    contentColor: Color,
    accentColor: Color,
    compact: Boolean = false
) {
    Box(
        Modifier
            .widthIn(max = if (compact) 44.dp else 68.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor.copy(alpha = 0.08f))
            .padding(
                horizontal = if (compact) 5.dp else 8.dp,
                vertical = if (compact) 2.dp else 4.dp
            )
    ) {
        BasicText(
            text,
            style = TextStyle(
                color = contentColor.copy(alpha = 0.72f),
                fontSize = if (compact) 8.sp else 10.sp,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InterestChip(text: String, accentColor: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor.copy(alpha = 0.10f))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        BasicText(
            text,
            style = TextStyle(accentColor, 10.sp, FontWeight.Medium)
        )
    }
}

@Composable
private fun ConnectionButton(
    status: String,
    contentColor: Color,
    accentColor: Color,
    isLoading: Boolean,
    portrait: Boolean = false,
    compact: Boolean = false,
    onConnect: () -> Unit
) {
    val text = when (status) {
        "connected" -> "Connected"
        "pending_sent" -> "Requested"
        "pending_received" -> "Accept"
        else -> "Connect"
    }
    val textColor = when (status) {
        "connected" -> contentColor.copy(alpha = 0.58f)
        "pending_sent" -> Color(0xFFD97706)
        "pending_received" -> Color(0xFF15803D)
        else -> accentColor
    }
    val bgColor = when (status) {
        "connected" -> contentColor.copy(alpha = 0.035f)
        "pending_sent" -> Color(0xFFF59E0B).copy(alpha = 0.10f)
        "pending_received" -> Color(0xFF22C55E).copy(alpha = 0.10f)
        else -> Color.Transparent
    }
    val borderColor = when (status) {
        "connected" -> contentColor.copy(alpha = 0.16f)
        "pending_sent" -> Color(0xFFF59E0B).copy(alpha = 0.55f)
        "pending_received" -> Color(0xFF22C55E).copy(alpha = 0.55f)
        else -> accentColor
    }
    val enabled = status == "none" || status == "pending_received"
    val buttonShape = if (portrait) CircleShape else RoundedCornerShape(12.dp)
    
    Box(
        Modifier
            .fillMaxWidth()
            .height(if (portrait && !compact) 40.dp else 34.dp)
            .clip(buttonShape)
            .background(bgColor)
            .border(1.dp, borderColor, buttonShape)
            .clickable(enabled = enabled && !isLoading, onClick = onConnect),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = textColor,
                strokeWidth = 2.dp
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (portrait) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(
                            if (status == "pending_received") R.drawable.ic_check else R.drawable.ic_users
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(if (compact) 13.dp else 17.dp),
                        colorFilter = ColorFilter.tint(textColor)
                    )
                    Spacer(Modifier.width(if (compact) 4.dp else 7.dp))
                }
                BasicText(
                    text,
                    style = TextStyle(
                        textColor,
                        if (compact) 10.sp else if (portrait) 14.sp else 12.sp,
                        FontWeight.SemiBold
                    )
                )
            }
        }
    }
}

// ==================== Smart Match Card ====================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartMatchCard(
    match: SmartMatch,
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isGlassTheme: Boolean = false,
    isLightTheme: Boolean = true,
    onViewClick: () -> Unit = {},
    reduceAnimations: Boolean = false
) {
    var whyExpanded by remember(match.user.id) { mutableStateOf(false) }
    val imageCrossfadeMs = if (reduceAnimations) 0 else 300
    val boundedPercentage = match.matchPercentage.coerceIn(0, 100)
    val percentageColor = when {
        boundedPercentage >= 70 -> Color(0xFF22C55E)
        boundedPercentage >= 45 -> Color(0xFF3B82F6)
        else -> Color(0xFFF97316) // Orange
    }
    val matchFitLabel = when {
        boundedPercentage >= 70 -> "Strong fit"
        boundedPercentage >= 45 -> "Good fit"
        else -> "Fresh fit"
    }
    val displayName = match.user.name ?: match.user.username ?: "Unknown"
    val why = match.whyMatched
    val sharedSignals = match.sharedSignals
    val reasonChips = (match.tags.ifEmpty { match.reasons }).take(4)
    val summary = why?.summary?.takeIf { it.isNotBlank() }
    val details = buildList {
        match.user.college?.let { add(it) }
        match.user.onboarding?.primaryGoal?.let { add(mapPrimaryGoalToDisplay(it)) }
        sharedSignals?.locationLabel?.takeIf { it.isNotBlank() && !contains(it) }?.let { add(it) }
    }
    
    Box(
        Modifier
            .fillMaxWidth()
            .vormexSurface(
                backdrop = backdrop,
                tone = VormexSurfaceTone.Card,
                cornerRadius = 18.dp,
                blurRadius = 12.dp,
                lensRadius = 0.dp,
                lensDepth = 0.dp,
                useBackdropEffects = isGlassTheme && !reduceAnimations,
                surfaceColor = when {
                    isLightTheme && isGlassTheme -> Color.White.copy(alpha = 0.68f)
                    isLightTheme -> Color(0xFFF8FAFD)
                    else -> Color.White.copy(alpha = 0.055f)
                },
                borderColor = if (isLightTheme) {
                    Color(0xFFD9E2EF)
                } else {
                    Color.White.copy(alpha = 0.08f)
                }
            )
            .clickable(onClick = onViewClick)
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!match.user.profileImage.isNullOrEmpty()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(match.user.profileImage)
                                .crossfade(imageCrossfadeMs)
                                .build(),
                            contentDescription = "Profile",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        val initials = displayName
                            .split(" ")
                            .mapNotNull { it.firstOrNull()?.uppercase() }
                            .take(2)
                            .joinToString("")
                        BasicText(
                            initials,
                            style = TextStyle(accentColor, 15.sp, FontWeight.SemiBold)
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BasicText(
                            displayName,
                            style = TextStyle(contentColor, 14.sp, FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        VerificationBadge(
                            verified = match.user.hasVerificationBadge(),
                            badgeStyle = match.user.verificationBadgeStyle(),
                            size = VerificationBadgeSize.Small
                        )
                    }

                    if (details.isNotEmpty()) {
                        BasicText(
                            details.joinToString(" · "),
                            style = TextStyle(contentColor.copy(alpha = 0.58f), 12.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(10.dp))

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(11.dp))
                            .background(percentageColor.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        BasicText(
                            "$boundedPercentage%",
                            style = TextStyle(percentageColor, 11.sp, FontWeight.Bold),
                            maxLines = 1
                        )
                    }
                    BasicText(
                        matchFitLabel,
                        style = TextStyle(percentageColor, 10.sp, FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
            }

            if (!summary.isNullOrBlank()) {
                BasicText(
                    summary,
                    style = TextStyle(contentColor.copy(alpha = 0.76f), 12.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (reasonChips.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    reasonChips.forEach { tag ->
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(accentColor.copy(alpha = 0.08f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            BasicText(
                                tag,
                                style = TextStyle(contentColor.copy(alpha = 0.72f), 10.sp, FontWeight.Medium),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            why?.scorecard
                ?.filter { it.max > 0 }
                ?.take(3)
                ?.takeIf { it.isNotEmpty() }
                ?.let { scorecard ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        scorecard.forEach { item ->
                            val progress = (item.score.toFloat() / item.max.toFloat()).coerceIn(0f, 1f)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    BasicText(
                                        item.label,
                                        style = TextStyle(contentColor.copy(alpha = 0.62f), 10.sp, FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    BasicText(
                                        "${item.score}",
                                        style = TextStyle(contentColor.copy(alpha = 0.54f), 10.sp),
                                        maxLines = 1
                                    )
                                }
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(contentColor.copy(alpha = 0.08f))
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(progress)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(percentageColor.copy(alpha = 0.72f))
                                    )
                                }
                            }
                        }
                    }
                }

            AnimatedVisibility(visible = whyExpanded && why != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    why?.bullets.orEmpty().take(4).forEach { bullet ->
                        BasicText(
                            bullet,
                            style = TextStyle(contentColor.copy(alpha = 0.70f), 11.sp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    why?.scorecard
                        ?.filter { it.signals.isNotEmpty() }
                        ?.forEach { item ->
                            BasicText(
                                "${item.label}: ${item.signals.take(3).joinToString(", ")}",
                                style = TextStyle(contentColor.copy(alpha = 0.58f), 10.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (why != null) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(contentColor.copy(alpha = 0.06f))
                            .clickable { whyExpanded = !whyExpanded }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        BasicText(
                            if (whyExpanded) "Hide why" else "Why matched",
                            style = TextStyle(contentColor.copy(alpha = 0.72f), 11.sp, FontWeight.SemiBold),
                            maxLines = 1
                        )
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                Box(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.12f))
                        .clickable(onClick = onViewClick)
                        .padding(horizontal = 11.dp, vertical = 7.dp)
                ) {
                    BasicText(
                        "View",
                        style = TextStyle(accentColor, 12.sp, FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

// ==================== Tab Contents ====================

@Composable
private fun SmartMatchesContent(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isGlassTheme: Boolean,
    isLightTheme: Boolean,
    listShimmerBrush: Brush,
    reduceAnimations: Boolean,
    matches: List<SmartMatch>,
    isLoading: Boolean,
    error: String?,
    selectedFilter: SmartMatchFilter,
    onFilterSelected: (SmartMatchFilter) -> Unit,
    onNavigateToProfile: (String) -> Unit = {},
    onRetry: () -> Unit,
    onDismissError: () -> Unit = {}
) {
    Column(Modifier.fillMaxSize()) {
        // Sub-filters
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                SmartMatchFilter.ALL to "Best Matches",
                SmartMatchFilter.SAME_CAMPUS to "Same Campus",
                SmartMatchFilter.SAME_GOAL to "Same Goal",
                SmartMatchFilter.FIND_MENTOR to "Find Mentor"
            ).forEach { (filter, label) ->
                val isSelected = selectedFilter == filter
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (isSelected) accentColor.copy(alpha = 0.2f)
                            else contentColor.copy(alpha = 0.08f)
                        )
                        .clickable { onFilterSelected(filter) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    BasicText(
                        label,
                        style = TextStyle(
                            if (isSelected) accentColor else contentColor.copy(alpha = 0.7f),
                            12.sp,
                            if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    )
                }
            }
        }
        
        Spacer(Modifier.height(12.dp))
        
        // Content
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when {
                isLoading -> {
                    items(count = 4, key = { "smart_match_sk_$it" }) {
                        SmartMatchCardSkeleton(listShimmerBrush, isLightTheme)
                    }
                }
                error != null -> {
                    item {
                        ErrorState(
                            message = error,
                            backdrop = backdrop,
                            contentColor = contentColor,
                            accentColor = accentColor,
                            reduceAnimations = reduceAnimations,
                            onRetry = onRetry,
                            onDismiss = onDismissError
                        )
                    }
                }
                matches.isEmpty() -> {
                    item {
                        EmptyState(
                            iconRes = R.drawable.ic_search,
                            title = "No matches found",
                            subtitle = "Complete your profile and add interests to get matched",
                            backdrop = backdrop,
                            contentColor = contentColor
                        )
                    }
                }
                else -> {
                    items(matches, key = { it.user.id }) { match ->
                        SmartMatchCard(
                            match = match,
                            backdrop = backdrop,
                            contentColor = contentColor,
                            accentColor = accentColor,
                            isGlassTheme = isGlassTheme,
                            isLightTheme = isLightTheme,
                            reduceAnimations = reduceAnimations,
                            onViewClick = { onNavigateToProfile(match.user.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllPeopleContent(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isGlassTheme: Boolean,
    isLightTheme: Boolean,
    listShimmerBrush: Brush,
    reduceAnimations: Boolean,
    people: List<PersonInfo>,
    recentSearches: List<String>,
    isLoading: Boolean,
    error: String?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    displayMode: AllPeopleDisplayMode,
    filterOptions: com.kyant.backdrop.catalog.network.models.FilterOptions,
    selectedCollege: String?,
    selectedBranch: String?,
    selectedGraduationYear: Int?,
    isFilterExpanded: Boolean,
    onToggleFilter: () -> Unit,
    onDisplayModeSelected: (AllPeopleDisplayMode) -> Unit,
    onCollegeSelected: (String?) -> Unit,
    onBranchSelected: (String?) -> Unit,
    onYearSelected: (Int?) -> Unit,
    onClearFilters: () -> Unit,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    connectionActionInProgress: Set<String>,
    onConnect: (String) -> Unit,
    onNavigateToProfile: (String) -> Unit = {},
    onRetry: () -> Unit,
    onDismissError: () -> Unit = {}
) {
    val normalizedQuery = searchQuery.trim().lowercase()
    val searchActive = normalizedQuery.length >= 2
    val displayedPeople = people
    val gridColumns = GridCells.Adaptive(minSize = FindPersonCardMinWidthDp.dp)
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val searchListState = rememberLazyListState()
    val shouldLoadMoreGrid by remember(gridState, displayedPeople.size, hasMore) {
        derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            hasMore && displayedPeople.isNotEmpty() && lastVisible >= displayedPeople.lastIndex - 5
        }
    }
    val shouldLoadMoreSearch by remember(searchListState, displayedPeople.size, hasMore) {
        derivedStateOf {
            val lastVisible = searchListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            hasMore && displayedPeople.isNotEmpty() && lastVisible >= displayedPeople.lastIndex - 5
        }
    }
    LaunchedEffect(shouldLoadMoreGrid, shouldLoadMoreSearch, isLoading, hasMore) {
        if (!isLoading && (shouldLoadMoreGrid || shouldLoadMoreSearch)) onLoadMore()
    }
    val showInitialLoading = isLoading && people.isEmpty()

    Column(Modifier.fillMaxSize()) {
        when {
            showInitialLoading -> {
                if (searchActive) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 100.dp)
                    ) {
                        items(count = 8, key = { "search_people_sk_$it" }) {
                            InstagramSearchRowSkeleton(listShimmerBrush, isLightTheme)
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = gridColumns,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 100.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(count = 8, key = { "all_people_sk_$it" }) {
                            PersonCardSkeleton(listShimmerBrush, isLightTheme)
                        }
                    }
                }
            }
            error != null -> {
                ErrorState(
                    message = error,
                    backdrop = backdrop,
                    contentColor = contentColor,
                    accentColor = accentColor,
                    reduceAnimations = reduceAnimations,
                    onRetry = onRetry,
                    onDismiss = onDismissError
                )
            }
            normalizedQuery.length == 1 && recentSearches.isNotEmpty() -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 100.dp)
                ) {
                    item {
                        BasicText(
                            "Recent searches",
                            style = TextStyle(contentColor.copy(alpha = 0.68f), 13.sp, FontWeight.SemiBold),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    items(recentSearches, key = { it.lowercase() }) { recent ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSearchQueryChange(recent) }
                                .padding(horizontal = 12.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.foundation.Image(
                                painter = painterResource(R.drawable.ic_search),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                colorFilter = ColorFilter.tint(contentColor.copy(alpha = 0.56f))
                            )
                            Spacer(Modifier.width(10.dp))
                            BasicText(
                                recent,
                                style = TextStyle(contentColor, 14.sp, FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            displayedPeople.isEmpty() -> {
                EmptyState(
                    iconRes = R.drawable.ic_users,
                    title = "No people found",
                    subtitle = if (normalizedQuery.length == 1) {
                        "Type one more character to search the Vormex network."
                    } else if (normalizedQuery.isNotBlank() && isLoading) {
                        "Looking for matches across the network..."
                    } else if (normalizedQuery.isNotBlank()) {
                        "Try another name, username, college, or skill."
                    } else {
                        "Try adjusting your search or filters"
                    },
                    backdrop = backdrop,
                    contentColor = contentColor
                )
            }
            searchActive -> {
                LazyColumn(
                    state = searchListState,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 100.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items = displayedPeople, key = { it.id }) { person ->
                        InstagramSearchPersonRow(
                            person = person,
                            query = normalizedQuery,
                            contentColor = contentColor,
                            accentColor = accentColor,
                            isLightTheme = isLightTheme,
                            isActionInProgress = connectionActionInProgress.contains(person.id),
                            onAction = { onConnect(person.id) },
                            onClick = { onNavigateToProfile(person.id) }
                        )
                    }
                    if (hasMore) {
                        item {
                            Box(
                                Modifier.fillMaxWidth().padding(18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(Modifier.size(24.dp), color = accentColor)
                            }
                        }
                    }
                }
            }
            else -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = gridColumns,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 100.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items = displayedPeople, key = { it.id }) { person ->
                        PersonCard(
                            person = person,
                            backdrop = backdrop,
                            contentColor = contentColor,
                            accentColor = accentColor,
                            isGlassTheme = isGlassTheme,
                            isLightTheme = isLightTheme,
                            isActionInProgress = connectionActionInProgress.contains(person.id),
                            onConnect = { onConnect(person.id) },
                            onCardClick = { onNavigateToProfile(person.id) },
                            reduceAnimations = reduceAnimations
                        )
                    }

                    if (hasMore) {
                        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = accentColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstagramSearchRowSkeleton(shimmerBrush: Brush, isLightTheme: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isLightTheme) Color.Black.copy(alpha = 0.035f) else Color.White.copy(alpha = 0.04f))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(shimmerBrush))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.width(130.dp).height(13.dp).clip(RoundedCornerShape(4.dp)).background(shimmerBrush))
            Box(Modifier.width(90.dp).height(10.dp).clip(RoundedCornerShape(4.dp)).background(shimmerBrush))
        }
        Box(Modifier.width(92.dp).height(34.dp).clip(RoundedCornerShape(10.dp)).background(shimmerBrush))
    }
}

@Composable
private fun InstagramSearchPersonRow(
    person: PersonInfo,
    query: String,
    contentColor: Color,
    accentColor: Color,
    isLightTheme: Boolean,
    isActionInProgress: Boolean,
    onAction: () -> Unit,
    onClick: () -> Unit
) {
    val displayName = person.productionDisplayName()
    val handle = person.username?.trim()?.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
    val matchedContext = remember(person, query) {
        sequenceOf(
            person.college?.takeIf { it.contains(query, ignoreCase = true) }?.let { "Studies at $it" },
            person.skills.firstOrNull { it.contains(query, ignoreCase = true) }?.let { "Skill · $it" },
            person.interests.firstOrNull { it.contains(query, ignoreCase = true) }?.let { "Interest · $it" },
            person.branch?.takeIf { it.contains(query, ignoreCase = true) },
            person.headline
        ).filterNotNull().firstOrNull()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isLightTheme) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.045f))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Open profile ${person.id}" }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(accentColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                if (!person.profileImage.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(person.profileImage)
                            .size(128)
                            .crossfade(false)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                } else {
                    BasicText(
                        displayName.take(1).uppercase(),
                        style = TextStyle(accentColor, 16.sp, FontWeight.Bold)
                    )
                }
            }
            if (person.isOnline) {
                Box(
                    Modifier.size(13.dp).clip(CircleShape)
                        .background(if (isLightTheme) Color.White else Color(0xFF15181D)).padding(2.dp)
                ) {
                    Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFF22C55E)))
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    displayName,
                    style = TextStyle(contentColor, 14.sp, FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                VerificationBadge(
                    verified = person.hasVerificationBadge(),
                    badgeStyle = person.verificationBadgeStyle(),
                    size = VerificationBadgeSize.Small
                )
            }
            if (handle.isNotBlank()) {
                BasicText(handle, style = TextStyle(contentColor.copy(alpha = 0.58f), 11.sp), maxLines = 1)
            }
            matchedContext?.takeIf { it.isNotBlank() }?.let {
                BasicText(
                    it,
                    style = TextStyle(contentColor.copy(alpha = 0.64f), 11.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(Modifier.width(94.dp)) {
            ConnectionButton(
                status = person.connectionStatus,
                contentColor = contentColor,
                accentColor = accentColor,
                isLoading = isActionInProgress,
                onConnect = onAction
            )
        }
    }
}

@Composable
private fun AllPeopleSearchControls(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isGlassTheme: Boolean,
    isLightTheme: Boolean,
    reduceAnimations: Boolean,
    searchQuery: String,
    normalizedQuery: String,
    isLoading: Boolean,
    activeFilterCount: Int,
    isFilterExpanded: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onToggleFilter: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .weight(1f)
                .vormexSurface(
                    backdrop = backdrop,
                    tone = VormexSurfaceTone.Sheet,
                    cornerRadius = 20.dp,
                    blurRadius = 16.dp,
                    lensRadius = 0.dp,
                    lensDepth = 0.dp,
                    useBackdropEffects = isGlassTheme && !reduceAnimations,
                    surfaceColor = when {
                        isLightTheme && isGlassTheme -> Color.White.copy(alpha = 0.74f)
                        isLightTheme -> Color.White
                        else -> Color.White.copy(alpha = 0.06f)
                    },
                    borderColor = if (isLightTheme) Color(0xFFD7E1EC) else Color.White.copy(alpha = 0.10f)
                )
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.foundation.Image(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = "Search",
                    modifier = Modifier.size(16.dp),
                    colorFilter = ColorFilter.tint(contentColor.copy(alpha = 0.72f))
                )
                Spacer(Modifier.width(10.dp))

                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    textStyle = TextStyle(contentColor, 14.sp),
                    cursorBrush = SolidColor(accentColor),
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    decorationBox = { innerTextField ->
                        if (searchQuery.isEmpty()) {
                            BasicText(
                                "Search people, colleges, skills",
                                style = TextStyle(contentColor.copy(alpha = 0.4f), 14.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                )

                if (isLoading && normalizedQuery.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = accentColor,
                        strokeWidth = 2.dp
                    )
                }

                if (searchQuery.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(contentColor.copy(alpha = 0.08f))
                            .clickable { onSearchQueryChange("") }
                            .padding(4.dp)
                    ) {
                        BasicText(
                            "✕",
                            style = TextStyle(
                                color = contentColor.copy(alpha = 0.55f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = searchQuery.isBlank()) {
            FilterToggleButton(
                contentColor = contentColor,
                accentColor = accentColor,
                isExpanded = isFilterExpanded,
                activeFilterCount = activeFilterCount,
                onClick = onToggleFilter
            )
        }
    }
}

@Composable
private fun FilterToggleButton(
    contentColor: Color,
    accentColor: Color,
    isExpanded: Boolean,
    activeFilterCount: Int,
    onClick: () -> Unit
) {
    val active = isExpanded || activeFilterCount > 0

    Box(
        Modifier
            .height(46.dp)
            .widthIn(min = 92.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (active) accentColor.copy(alpha = 0.12f)
                else contentColor.copy(alpha = 0.05f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            FilterSlidersGlyph(
                color = if (active) accentColor else contentColor.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp)
            )
            BasicText(
                "Filters",
                style = TextStyle(
                    color = if (active) accentColor else contentColor.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }

        if (activeFilterCount > 0) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.92f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                BasicText(
                    activeFilterCount.toString(),
                    style = TextStyle(
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun FilterSlidersGlyph(
    color: Color,
    modifier: Modifier = Modifier
) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val stroke = 1.8.dp.toPx()
        val knobRadius = 2.2.dp.toPx()
        val startX = 1.5.dp.toPx()
        val endX = size.width - 1.5.dp.toPx()
        val topY = size.height * 0.34f
        val bottomY = size.height * 0.68f

        drawLine(
            color = color,
            start = Offset(startX, topY),
            end = Offset(endX, topY),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(startX, bottomY),
            end = Offset(endX, bottomY),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawCircle(color = color, radius = knobRadius, center = Offset(size.width * 0.38f, topY))
        drawCircle(color = color, radius = knobRadius, center = Offset(size.width * 0.66f, bottomY))
    }
}

@Composable
private fun ActiveFilterPill(
    label: String,
    accentColor: Color,
    onRemove: () -> Unit
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accentColor.copy(alpha = 0.10f))
            .clickable(onClick = onRemove)
            .padding(horizontal = 11.dp, vertical = 7.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BasicText(
                label,
                style = TextStyle(
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            BasicText(
                "x",
                style = TextStyle(
                    color = accentColor.copy(alpha = 0.76f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedSearchControls(
    contentColor: Color,
    accentColor: Color,
    isPremiumUnlocked: Boolean,
    savedSearches: List<SavedDiscoverySearch>,
    isLoadingSavedSearches: Boolean,
    isSaving: Boolean,
    message: String?,
    error: String?,
    recentlyViewedProfiles: List<RecentViewedProfileItem>,
    isLoadingRecentlyViewedProfiles: Boolean,
    recentlyViewedProfilesError: String?,
    onSaveSearch: () -> Unit,
    onOpenSavedSearches: () -> Unit,
    onSavedSearchSelected: (SavedDiscoverySearch) -> Unit,
    onSavedSearchDeleted: (String) -> Unit,
    onOpenRecentlyViewedProfiles: () -> Unit,
    onRecentProfileSelected: (String) -> Unit
) {
    var showSheet by remember { mutableStateOf(false) }
    var showRecentSheet by remember { mutableStateOf(false) }
    val savedSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val recentSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val unseenCount = savedSearches.sumOf { it.unseenCount }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SavedSearchActionChip(
            label = if (isSaving) "Saving" else if (isPremiumUnlocked) "Save search" else "Premium save",
            contentColor = contentColor,
            accentColor = accentColor,
            isPremiumUnlocked = isPremiumUnlocked,
            isSaving = isSaving,
            onClick = {
                if (isPremiumUnlocked && !isSaving) {
                    onSaveSearch()
                } else {
                    showSheet = true
                }
            }
        )

        Box(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (unseenCount > 0) accentColor.copy(alpha = 0.12f)
                    else contentColor.copy(alpha = 0.045f)
                )
                .clickable {
                    if (isPremiumUnlocked) {
                        onOpenSavedSearches()
                    }
                    showSheet = true
                }
                .padding(horizontal = 13.dp, vertical = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                BasicText(
                    "Saved",
                    style = TextStyle(
                        color = if (unseenCount > 0) accentColor else contentColor.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                if (unseenCount > 0) {
                    BasicText(
                        unseenCount.coerceAtMost(99).toString(),
                        style = TextStyle(
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }

        Box(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(contentColor.copy(alpha = 0.045f))
                .clickable {
                    onOpenRecentlyViewedProfiles()
                    showRecentSheet = true
                }
                .padding(horizontal = 13.dp, vertical = 8.dp)
        ) {
            BasicText(
                "Recent",
                style = TextStyle(
                    color = contentColor.copy(alpha = 0.72f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    val statusText = error ?: message
    if (!statusText.isNullOrBlank()) {
        BasicText(
            statusText,
            style = TextStyle(
                color = if (error != null) Color(0xFFEF4444) else contentColor.copy(alpha = 0.64f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            ),
            modifier = Modifier.padding(top = 6.dp)
        )
    }

    if (showSheet) {
        val sheetContainerColor = Color(0xFF101114)
        val sheetContentColor = Color.White.copy(alpha = 0.94f)
        val sheetMutedContentColor = Color.White.copy(alpha = 0.64f)
        val sheetRowColor = Color.White.copy(alpha = 0.07f)
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            sheetState = savedSheetState,
            containerColor = sheetContainerColor,
            contentColor = sheetContentColor,
            tonalElevation = 0.dp,
            scrimColor = Color.Transparent
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BasicText(
                    "Saved searches",
                    style = TextStyle(sheetContentColor, 18.sp, FontWeight.Bold)
                )

                if (!isPremiumUnlocked) {
                    BasicText(
                        "Premium required to save and reopen discovery searches.",
                        style = TextStyle(sheetMutedContentColor, 13.sp)
                    )
                } else if (isLoadingSavedSearches) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = accentColor,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        BasicText(
                            "Loading saved searches",
                            style = TextStyle(sheetMutedContentColor, 13.sp)
                        )
                    }
                } else if (savedSearches.isEmpty()) {
                    BasicText(
                        "No saved searches yet. Add a search or filter, then tap Save search.",
                        style = TextStyle(sheetMutedContentColor, 13.sp)
                    )
                } else {
                    savedSearches.forEach { search ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(sheetRowColor)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clickable {
                                        showSheet = false
                                        onSavedSearchSelected(search)
                                    }
                            ) {
                                BasicText(
                                    search.name,
                                    style = TextStyle(sheetContentColor, 14.sp, FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                BasicText(
                                    if (search.unseenCount > 0) "${search.unseenCount} new" else "Up to date",
                                    style = TextStyle(
                                        color = if (search.unseenCount > 0) accentColor else sheetMutedContentColor,
                                        fontSize = 12.sp
                                    )
                                )
                            }

                            BasicText(
                                "Delete",
                                style = TextStyle(sheetMutedContentColor, 12.sp, FontWeight.SemiBold),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSavedSearchDeleted(search.id) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showRecentSheet) {
        val sheetContainerColor = Color(0xFF101114)
        val sheetContentColor = Color.White.copy(alpha = 0.94f)
        val sheetMutedContentColor = Color.White.copy(alpha = 0.64f)
        ModalBottomSheet(
            onDismissRequest = { showRecentSheet = false },
            sheetState = recentSheetState,
            containerColor = sheetContainerColor,
            contentColor = sheetContentColor,
            tonalElevation = 0.dp,
            scrimColor = Color.Transparent
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BasicText(
                    "Recently viewed",
                    style = TextStyle(sheetContentColor, 18.sp, FontWeight.Bold)
                )

                when {
                    isLoadingRecentlyViewedProfiles -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = accentColor,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            BasicText(
                                "Loading recently viewed profiles",
                                style = TextStyle(sheetMutedContentColor, 13.sp)
                            )
                        }
                    }
                    !recentlyViewedProfilesError.isNullOrBlank() -> {
                        BasicText(
                            recentlyViewedProfilesError,
                            style = TextStyle(Color(0xFFFCA5A5), 13.sp)
                        )
                    }
                    recentlyViewedProfiles.isEmpty() -> {
                        BasicText(
                            "Profiles you open from Find People will show up here.",
                            style = TextStyle(sheetMutedContentColor, 13.sp)
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 520.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(recentlyViewedProfiles, key = { item -> item.viewedId }) { item ->
                                RecentlyViewedProfileRow(
                                    item = item,
                                    accentColor = accentColor,
                                    sheetContentColor = sheetContentColor,
                                    sheetMutedContentColor = sheetMutedContentColor,
                                    onClick = {
                                        showRecentSheet = false
                                        onRecentProfileSelected(item.profile.id)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun FilterPanel(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    filterOptions: com.kyant.backdrop.catalog.network.models.FilterOptions,
    displayMode: AllPeopleDisplayMode,
    selectedCollege: String?,
    selectedBranch: String?,
    selectedGraduationYear: Int?,
    selectedSkillLevel: String?,
    selectedIntent: String?,
    selectedAvailability: String?,
    verifiedOnly: Boolean,
    discoveryRadiusKm: Int?,
    discoveryScope: DiscoveryScope,
    isDiscoveryPremiumUnlocked: Boolean,
    isGlassTheme: Boolean,
    isLightTheme: Boolean,
    reduceAnimations: Boolean,
    onDisplayModeSelected: (AllPeopleDisplayMode) -> Unit,
    onCollegeSelected: (String?) -> Unit,
    onBranchSelected: (String?) -> Unit,
    onYearSelected: (Int?) -> Unit,
    onSkillLevelSelected: (String?) -> Unit,
    onIntentSelected: (String?) -> Unit,
    onAvailabilitySelected: (String?) -> Unit,
    onVerifiedOnlyChanged: (Boolean) -> Unit,
    onDiscoveryRadiusSelected: (Int?) -> Unit,
    onDiscoveryScopeSelected: (DiscoveryScope) -> Unit,
    onClearFilters: () -> Unit
) {
    val activeFilterCount = listOf(
        selectedCollege,
        selectedBranch,
        selectedGraduationYear,
        selectedSkillLevel,
        selectedIntent,
        selectedAvailability,
        discoveryRadiusKm
    ).count { it != null } +
        (if (verifiedOnly) 1 else 0) +
        (if (discoveryScope == DiscoveryScope.GLOBAL) 1 else 0)
    var isCollegeSheetVisible by remember { mutableStateOf(false) }
    var isBranchSheetVisible by remember { mutableStateOf(false) }
    var isYearSheetVisible by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .vormexSurface(
                backdrop = backdrop,
                tone = VormexSurfaceTone.Overlay,
                cornerRadius = 18.dp,
                blurRadius = 14.dp,
                lensRadius = 0.dp,
                lensDepth = 0.dp,
                useBackdropEffects = isGlassTheme && !reduceAnimations,
                surfaceColor = when {
                    isLightTheme && isGlassTheme -> Color.White.copy(alpha = 0.70f)
                    isLightTheme -> Color.White
                    else -> Color.White.copy(alpha = 0.05f)
                },
                borderColor = if (isLightTheme) Color(0xFFD9E2EF) else Color.White.copy(alpha = 0.08f)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                "Filters",
                style = TextStyle(
                    color = contentColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )

            if (activeFilterCount > 0) {
                BasicText(
                    "Clear",
                    style = TextStyle(
                        color = contentColor.copy(alpha = 0.62f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(contentColor.copy(alpha = 0.06f))
                        .clickable(onClick = onClearFilters)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        FilterChipSection(
            label = "Display",
            selectedValue = when (displayMode) {
                AllPeopleDisplayMode.TWO_PER_ROW -> "2 cards"
                AllPeopleDisplayMode.ONE_PER_ROW -> "1 card"
            },
            contentColor = contentColor,
            accentColor = accentColor
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterOptionChip(
                        label = "2 cards",
                        isSelected = displayMode == AllPeopleDisplayMode.TWO_PER_ROW,
                        contentColor = contentColor,
                        accentColor = accentColor,
                        onClick = { onDisplayModeSelected(AllPeopleDisplayMode.TWO_PER_ROW) }
                    )
                }
                item {
                    FilterOptionChip(
                        label = "1 card",
                        isSelected = displayMode == AllPeopleDisplayMode.ONE_PER_ROW,
                        contentColor = contentColor,
                        accentColor = accentColor,
                        onClick = { onDisplayModeSelected(AllPeopleDisplayMode.ONE_PER_ROW) }
                    )
                }
            }
        }

        FilterSelectionCard(
            title = "College",
            value = selectedCollege,
            placeholder = "Choose your campus from a searchable list",
            contentColor = contentColor,
            accentColor = accentColor,
            onClick = { isCollegeSheetVisible = true },
            icon = {
                GraduationCapIcon(color = accentColor, size = 18.dp)
            }
        )

        FilterSelectionCard(
            title = "Branch",
            value = selectedBranch,
            placeholder = "Pick a branch from the full list",
            contentColor = contentColor,
            accentColor = accentColor,
            onClick = { isBranchSheetVisible = true },
            icon = {
                FindPeopleVectorTabIcon(
                    drawableRes = R.drawable.ic_list,
                    color = accentColor,
                    size = 18.dp
                )
            }
        )

        FilterSelectionCard(
            title = "Graduation year",
            value = selectedGraduationYear?.toString(),
            placeholder = "Choose the passing year",
            contentColor = contentColor,
            accentColor = accentColor,
            onClick = { isYearSheetVisible = true },
            icon = {
                FindPeopleVectorTabIcon(
                    drawableRes = R.drawable.ic_calendar,
                    color = accentColor,
                    size = 18.dp
                )
            }
        )

        PremiumFilterChipSection(
            label = "Discovery scope",
            locked = !isDiscoveryPremiumUnlocked,
            contentColor = contentColor,
            accentColor = accentColor
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterOptionChip(
                        label = "Local",
                        isSelected = discoveryScope == DiscoveryScope.LOCAL,
                        contentColor = contentColor,
                        accentColor = accentColor,
                        onClick = { onDiscoveryScopeSelected(DiscoveryScope.LOCAL) }
                    )
                }
                item {
                    FilterOptionChip(
                        label = if (isDiscoveryPremiumUnlocked) "Global" else "Global Premium",
                        isSelected = discoveryScope == DiscoveryScope.GLOBAL,
                        contentColor = contentColor,
                        accentColor = accentColor,
                        onClick = { onDiscoveryScopeSelected(DiscoveryScope.GLOBAL) }
                    )
                }
            }
        }

        PremiumFilterChipSection(
            label = "Skill level",
            locked = !isDiscoveryPremiumUnlocked,
            contentColor = contentColor,
            accentColor = accentColor
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Beginner", "Intermediate", "Advanced").forEach { level ->
                    item {
                        FilterOptionChip(
                            label = level,
                            isSelected = selectedSkillLevel == level,
                            contentColor = contentColor,
                            accentColor = accentColor,
                            onClick = { onSkillLevelSelected(if (selectedSkillLevel == level) null else level) }
                        )
                    }
                }
            }
        }

        PremiumFilterChipSection(
            label = "Intent",
            locked = !isDiscoveryPremiumUnlocked,
            contentColor = contentColor,
            accentColor = accentColor
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("co-founder", "collab", "mentor", "learn").forEach { intent ->
                    item {
                        FilterOptionChip(
                            label = intent,
                            isSelected = selectedIntent == intent,
                            contentColor = contentColor,
                            accentColor = accentColor,
                            onClick = { onIntentSelected(if (selectedIntent == intent) null else intent) }
                        )
                    }
                }
            }
        }

        PremiumFilterChipSection(
            label = "Availability",
            locked = !isDiscoveryPremiumUnlocked,
            contentColor = contentColor,
            accentColor = accentColor
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Weekdays", "Weekends", "Evenings").forEach { availability ->
                    item {
                        FilterOptionChip(
                            label = availability,
                            isSelected = selectedAvailability == availability,
                            contentColor = contentColor,
                            accentColor = accentColor,
                            onClick = {
                                onAvailabilitySelected(
                                    if (selectedAvailability == availability) null else availability
                                )
                            }
                        )
                    }
                }
            }
        }

        PremiumFilterChipSection(
            label = "Trust",
            locked = !isDiscoveryPremiumUnlocked,
            contentColor = contentColor,
            accentColor = accentColor
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterOptionChip(
                        label = "Verified only",
                        isSelected = verifiedOnly,
                        contentColor = contentColor,
                        accentColor = accentColor,
                        onClick = { onVerifiedOnlyChanged(!verifiedOnly) }
                    )
                }
                listOf(25, 50, 100).forEach { radius ->
                    item {
                        FilterOptionChip(
                            label = "${radius}km",
                            isSelected = discoveryRadiusKm == radius,
                            contentColor = contentColor,
                            accentColor = accentColor,
                            onClick = { onDiscoveryRadiusSelected(if (discoveryRadiusKm == radius) null else radius) }
                        )
                    }
                }
            }
        }

        if (activeFilterCount > 0) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(contentColor.copy(alpha = 0.06f))
                    .clickable(onClick = onClearFilters)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    "Reset filters",
                    style = TextStyle(
                        color = contentColor.copy(alpha = 0.68f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }

    if (isCollegeSheetVisible) {
        CollegePickerSheet(
            colleges = filterOptions.colleges,
            selectedCollege = selectedCollege,
            contentColor = contentColor,
            accentColor = accentColor,
            isLightTheme = isLightTheme,
            onDismiss = { isCollegeSheetVisible = false },
            onSelected = {
                isCollegeSheetVisible = false
                onCollegeSelected(it)
            }
        )
    }

    if (isBranchSheetVisible) {
        BranchPickerSheet(
            branches = filterOptions.branches,
            selectedBranch = selectedBranch,
            contentColor = contentColor,
            accentColor = accentColor,
            isLightTheme = isLightTheme,
            onDismiss = { isBranchSheetVisible = false },
            onSelected = {
                isBranchSheetVisible = false
                onBranchSelected(it)
            }
        )
    }

    if (isYearSheetVisible) {
        GraduationYearPickerSheet(
            years = filterOptions.graduationYears,
            selectedYear = selectedGraduationYear,
            contentColor = contentColor,
            accentColor = accentColor,
            isLightTheme = isLightTheme,
            onDismiss = { isYearSheetVisible = false },
            onSelected = {
                isYearSheetVisible = false
                onYearSelected(it)
            }
        )
    }
}

@Composable
private fun FilterChipSection(
    label: String,
    selectedValue: String,
    contentColor: Color,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                label,
                style = TextStyle(
                    color = contentColor.copy(alpha = 0.58f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )

            BasicText(
                selectedValue,
                style = TextStyle(
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        content()
    }
}

@Composable
private fun PremiumFilterChipSection(
    label: String,
    locked: Boolean,
    contentColor: Color,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                label,
                style = TextStyle(
                    color = contentColor.copy(alpha = 0.58f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
            if (locked) {
                BasicText(
                    "Premium",
                    style = TextStyle(
                        color = accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
        content()
    }
}

@Composable
private fun RecentlyViewedProfileRow(
    item: RecentViewedProfileItem,
    accentColor: Color,
    sheetContentColor: Color,
    sheetMutedContentColor: Color,
    onClick: () -> Unit
) {
    val profile = item.profile
    val title = profile.name.ifBlank { profile.username }
    val subtitle = listOfNotNull(
        profile.headline?.takeIf { it.isNotBlank() },
        profile.college?.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!profile.profileImage.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(profile.profileImage)
                    .crossfade(true)
                    .build(),
                contentDescription = title,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    text = title.trim().take(1).uppercase(Locale.getDefault()).ifBlank { "?" },
                    style = TextStyle(accentColor, 14.sp, FontWeight.Bold)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BasicText(
                    title,
                    style = TextStyle(sheetContentColor, 14.sp, FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                VerificationBadge(
                    verified = profile.hasVerificationBadge(),
                    badgeStyle = profile.verificationBadgeStyle(),
                    size = VerificationBadgeSize.Small
                )
            }
            if (subtitle.isNotBlank()) {
                BasicText(
                    subtitle,
                    style = TextStyle(sheetMutedContentColor, 11.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            BasicText(
                findPeopleRelativeTime(item.lastViewedAt),
                style = TextStyle(sheetContentColor, 12.sp, FontWeight.SemiBold)
            )
            if (item.viewCount > 1) {
                BasicText(
                    "${item.viewCount} visits",
                    style = TextStyle(sheetMutedContentColor, 10.sp)
                )
            }
        }
    }
}

@Composable
private fun SavedSearchActionChip(
    label: String,
    contentColor: Color,
    accentColor: Color,
    isPremiumUnlocked: Boolean,
    isSaving: Boolean,
    onClick: () -> Unit
) {
    val accentTextColor = if (accentColor.luminance() > 0.55f) {
        Color.Black.copy(alpha = 0.86f)
    } else {
        Color.White
    }
    val backgroundColor = when {
        isPremiumUnlocked && !isSaving -> accentColor.copy(alpha = 0.94f)
        isPremiumUnlocked -> accentColor.copy(alpha = 0.36f)
        else -> contentColor.copy(alpha = 0.06f)
    }
    val textColor = if (isPremiumUnlocked) accentTextColor else accentColor

    Box(
        Modifier
            .widthIn(max = 190.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(backgroundColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    color = textColor,
                    strokeWidth = 2.dp
                )
            } else if (!isPremiumUnlocked) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            BasicText(
                label,
                style = TextStyle(
                    color = textColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

}

@Composable
private fun FilterOptionChip(
    label: String,
    isSelected: Boolean,
    contentColor: Color,
    accentColor: Color,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .widthIn(max = 180.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isSelected) accentColor.copy(alpha = 0.11f)
                else contentColor.copy(alpha = 0.045f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (isSelected) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            BasicText(
                label,
                style = TextStyle(
                    color = if (isSelected) accentColor else contentColor.copy(alpha = 0.82f),
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FilterSelectionCard(
    title: String,
    value: String?,
    placeholder: String,
    contentColor: Color,
    accentColor: Color,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(contentColor.copy(alpha = 0.045f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    icon()
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BasicText(
                        title,
                        style = TextStyle(
                            color = contentColor.copy(alpha = 0.50f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    BasicText(
                        value ?: placeholder,
                        style = TextStyle(
                            color = if (value != null) contentColor else contentColor.copy(alpha = 0.70f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            BasicText(
                if (value != null) "Edit" else "Select",
                style = TextStyle(
                    color = accentColor.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CollegePickerSheet(
    colleges: List<String>,
    selectedCollege: String?,
    contentColor: Color,
    accentColor: Color,
    isLightTheme: Boolean,
    onDismiss: () -> Unit,
    onSelected: (String?) -> Unit
) {
    OptionPickerSheet(
        title = "Select college",
        subtitle = "Search the campus list and pick the one that fits best.",
        searchPlaceholder = "Search colleges",
        allLabel = "All colleges",
        options = colleges.distinct().sorted(),
        selectedOption = selectedCollege,
        contentColor = contentColor,
        accentColor = accentColor,
        isLightTheme = isLightTheme,
        onDismiss = onDismiss,
        onSelected = onSelected
    )
}

@Composable
private fun BranchPickerSheet(
    branches: List<String>,
    selectedBranch: String?,
    contentColor: Color,
    accentColor: Color,
    isLightTheme: Boolean,
    onDismiss: () -> Unit,
    onSelected: (String?) -> Unit
) {
    OptionPickerSheet(
        title = "Select branch",
        subtitle = "Browse the available branches and narrow the people list cleanly.",
        searchPlaceholder = "Search branches",
        allLabel = "All branches",
        options = branches.distinct().sorted(),
        selectedOption = selectedBranch,
        contentColor = contentColor,
        accentColor = accentColor,
        isLightTheme = isLightTheme,
        onDismiss = onDismiss,
        onSelected = onSelected
    )
}

@Composable
private fun GraduationYearPickerSheet(
    years: List<Int>,
    selectedYear: Int?,
    contentColor: Color,
    accentColor: Color,
    isLightTheme: Boolean,
    onDismiss: () -> Unit,
    onSelected: (Int?) -> Unit
) {
    OptionPickerSheet(
        title = "Select graduation year",
        subtitle = "Choose the year you want to focus on from the available graduating batches.",
        searchPlaceholder = "Search graduation year",
        allLabel = "All years",
        options = years.distinct().sortedDescending().map(Int::toString),
        selectedOption = selectedYear?.toString(),
        contentColor = contentColor,
        accentColor = accentColor,
        isLightTheme = isLightTheme,
        onDismiss = onDismiss,
        onSelected = { value ->
            onSelected(value?.toIntOrNull())
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionPickerSheet(
    title: String,
    subtitle: String,
    searchPlaceholder: String,
    allLabel: String,
    options: List<String>,
    selectedOption: String?,
    contentColor: Color,
    accentColor: Color,
    isLightTheme: Boolean,
    onDismiss: () -> Unit,
    onSelected: (String?) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val visibleOptions = remember(options, searchQuery) {
        val normalizedQuery = searchQuery.trim().lowercase()
        options.filter { option ->
            normalizedQuery.isBlank() || option.lowercase().contains(normalizedQuery)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = if (isLightTheme) Color.White else Color(0xFF101114),
        contentColor = contentColor
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText(
                    title,
                    style = TextStyle(
                        color = contentColor,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                BasicText(
                    subtitle,
                    style = TextStyle(
                        color = contentColor.copy(alpha = 0.58f),
                        fontSize = 12.sp
                    )
                )
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(contentColor.copy(alpha = 0.05f))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = searchPlaceholder,
                        modifier = Modifier.size(16.dp),
                        colorFilter = ColorFilter.tint(contentColor.copy(alpha = 0.72f))
                    )
                    Spacer(Modifier.width(10.dp))

                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        textStyle = TextStyle(contentColor, 14.sp),
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        decorationBox = { innerTextField ->
                            if (searchQuery.isEmpty()) {
                                BasicText(
                                    searchPlaceholder,
                                    style = TextStyle(contentColor.copy(alpha = 0.4f), 14.sp)
                                )
                            }
                            innerTextField()
                        }
                    )

                    if (searchQuery.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(contentColor.copy(alpha = 0.08f))
                                .clickable { searchQuery = "" }
                                .padding(4.dp)
                        ) {
                            BasicText(
                                "x",
                                style = TextStyle(
                                    color = contentColor.copy(alpha = 0.55f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OptionSheetRow(
                        label = allLabel,
                        isSelected = selectedOption == null,
                        contentColor = contentColor,
                        accentColor = accentColor,
                        onClick = { onSelected(null) }
                    )
                }

                if (visibleOptions.isEmpty()) {
                    item {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(contentColor.copy(alpha = 0.04f))
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText(
                                "No results found for \"$searchQuery\"",
                                style = TextStyle(
                                    color = contentColor.copy(alpha = 0.58f),
                                    fontSize = 13.sp
                                )
                            )
                        }
                    }
                } else {
                    items(visibleOptions, key = { it }) { option ->
                        OptionSheetRow(
                            label = option,
                            isSelected = option == selectedOption,
                            contentColor = contentColor,
                            accentColor = accentColor,
                            onClick = { onSelected(option) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionSheetRow(
    label: String,
    isSelected: Boolean,
    contentColor: Color,
    accentColor: Color,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isSelected) accentColor.copy(alpha = 0.10f)
                else contentColor.copy(alpha = 0.04f)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                label,
                style = TextStyle(
                    color = if (isSelected) accentColor else contentColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (isSelected) {
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
        }
    }
}

@Composable
private fun ForYouContent(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isGlassTheme: Boolean,
    isLightTheme: Boolean,
    listShimmerBrush: Brush,
    reduceAnimations: Boolean,
    people: List<PersonInfo>,
    recommendationSessionId: String?,
    recommendationRequestId: String?,
    isLoading: Boolean,
    error: String?,
    quota: SuggestionQuota?,
    canRewind: Boolean,
    isRewinding: Boolean,
    connectionActionInProgress: Set<String>,
    passActionInProgress: Set<String>,
    onConnect: (String) -> Unit,
    onPass: (String) -> Unit,
    onRewind: () -> Unit,
    onNavigateToProfile: (String) -> Unit = {},
    onRetry: () -> Unit,
    onDismissError: () -> Unit = {}
) {
    Column(Modifier.fillMaxSize()) {
        if (quota != null || canRewind) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (quota != null && !quota.isPremium) {
                    BasicText(
                        "${quota.remaining ?: 0}/${quota.limit ?: 20} suggestions left",
                        style = TextStyle(contentColor.copy(alpha = 0.68f), 12.sp, FontWeight.SemiBold)
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                if (canRewind || isRewinding) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = 0.12f))
                            .clickable(enabled = !isRewinding, onClick = onRewind)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        BasicText(
                            if (isRewinding) "Rewinding" else "Rewind",
                            style = TextStyle(accentColor, 12.sp, FontWeight.SemiBold)
                        )
                    }
                }
            }
        }

        PeopleGridContent(
            backdrop = backdrop,
            contentColor = contentColor,
            accentColor = accentColor,
            isGlassTheme = isGlassTheme,
            isLightTheme = isLightTheme,
            listShimmerBrush = listShimmerBrush,
            reduceAnimations = reduceAnimations,
            people = people,
            recommendationSessionId = recommendationSessionId,
            recommendationRequestId = recommendationRequestId,
            isLoading = isLoading,
            error = error,
            emptyIcon = R.drawable.ic_sparkles,
            emptyTitle = "No suggestions yet",
            emptySubtitle = "We'll suggest people based on your profile and interests",
            connectionActionInProgress = connectionActionInProgress,
            passActionInProgress = passActionInProgress,
            onConnect = onConnect,
            onPass = onPass,
            onNavigateToProfile = onNavigateToProfile,
            onRetry = onRetry,
            onDismissError = onDismissError
        )
    }
}

@Composable
private fun SameCampusContent(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isGlassTheme: Boolean,
    isLightTheme: Boolean,
    listShimmerBrush: Brush,
    reduceAnimations: Boolean,
    people: List<PersonInfo>,
    isLoading: Boolean,
    error: String?,
    userCollege: String?,
    isSavingCollege: Boolean,
    collegeSuggestions: List<CollegeInfo>,
    isSearchingColleges: Boolean,
    connectionActionInProgress: Set<String>,
    onConnect: (String) -> Unit,
    onNavigateToProfile: (String) -> Unit = {},
    onRetry: () -> Unit,
    onSaveCollege: (String) -> Unit,
    onCollegeSearch: (String) -> Unit,
    onDismissError: () -> Unit = {}
) {
    // If user doesn't have a college set, show the college input form
    if (userCollege == null && !isLoading) {
        CollegeInputForm(
            backdrop = backdrop,
            contentColor = contentColor,
            accentColor = accentColor,
            isSaving = isSavingCollege,
            error = error,
            collegeSuggestions = collegeSuggestions,
            isSearchingColleges = isSearchingColleges,
            onSaveCollege = onSaveCollege,
            onCollegeSearch = onCollegeSearch,
            isLightTheme = isLightTheme,
            reduceAnimations = reduceAnimations
        )
    } else {
        // Show results with college name header
        Column(Modifier.fillMaxSize()) {
            // Show college header if set
            if (userCollege != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .findPeopleGlassSurface(
                            backdrop = backdrop,
                            cornerDp = 12f,
                            blurDp = 12f,
                            isLightTheme = isLightTheme,
                            reduceAnimations = reduceAnimations,
                            onDrawSurfaceColor = if (isLightTheme) Color.White.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.1f)
                        )
                        .padding(12.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BasicText("🎓", style = TextStyle(fontSize = 20.sp))
                        Column(Modifier.weight(1f)) {
                            BasicText(
                                userCollege,
                                style = TextStyle(contentColor, 14.sp, FontWeight.SemiBold)
                            )
                            BasicText(
                                "${people.size} campus mates found",
                                style = TextStyle(contentColor.copy(alpha = 0.6f), 12.sp)
                            )
                        }
                    }
                }
            }
            
            // Show people grid
                PeopleGridContent(
                backdrop = backdrop,
                contentColor = contentColor,
                accentColor = accentColor,
                isGlassTheme = isGlassTheme,
                isLightTheme = isLightTheme,
                listShimmerBrush = listShimmerBrush,
                reduceAnimations = reduceAnimations,
                    people = people,
                    isLoading = isLoading,
                    error = error,
                    emptyIcon = R.drawable.ic_education,
                emptyTitle = "No campus mates found",
                emptySubtitle = "Be the first from your campus to join Vormex!",
                connectionActionInProgress = connectionActionInProgress,
                onConnect = onConnect,
                onNavigateToProfile = onNavigateToProfile,
                onRetry = onRetry,
                onDismissError = onDismissError
            )
        }
    }
}

@Composable
private fun CollegeInputForm(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isSaving: Boolean,
    error: String?,
    collegeSuggestions: List<CollegeInfo>,
    isSearchingColleges: Boolean,
    onSaveCollege: (String) -> Unit,
    onCollegeSearch: (String) -> Unit,
    isLightTheme: Boolean,
    reduceAnimations: Boolean
) {
    var collegeName by remember { mutableStateOf("") }
    val isValid = collegeName.trim().length >= 3
    var showSuggestions by remember { mutableStateOf(false) }
    
    // Trigger search when text changes
    LaunchedEffect(collegeName) {
        if (collegeName.length >= 2) {
            onCollegeSearch(collegeName)
            showSuggestions = true
        } else {
            showSuggestions = false
        }
    }
    
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Icon
        BasicText("🎓", style = TextStyle(fontSize = 64.sp))
        
        Spacer(Modifier.height(24.dp))
        
        // Title
        BasicText(
            "Find your campus mates",
            style = TextStyle(contentColor, 22.sp, FontWeight.Bold)
        )
        
        Spacer(Modifier.height(8.dp))
        
        // Subtitle
        BasicText(
            "Enter your college/university name to discover people from the same campus",
            style = TextStyle(contentColor.copy(alpha = 0.7f), 14.sp),
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        
        Spacer(Modifier.height(32.dp))
        
        // Input field with suggestions
        Box(Modifier.fillMaxWidth()) {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .findPeopleGlassSurface(
                            backdrop = backdrop,
                            cornerDp = 12f,
                            blurDp = 12f,
                            isLightTheme = isLightTheme,
                            reduceAnimations = reduceAnimations,
                            onDrawSurfaceColor = Color.White.copy(alpha = 0.1f)
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = collegeName,
                            onValueChange = { collegeName = it },
                            textStyle = TextStyle(contentColor, 16.sp),
                            cursorBrush = SolidColor(accentColor),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            decorationBox = { innerTextField ->
                                Box {
                                    if (collegeName.isEmpty()) {
                                        BasicText(
                                            "e.g. Stanford University, IIT Delhi",
                                            style = TextStyle(contentColor.copy(alpha = 0.4f), 16.sp)
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                        if (isSearchingColleges) {
                            Spacer(Modifier.width(8.dp))
                            CircularProgressIndicator(
                                color = contentColor.copy(alpha = 0.5f),
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }
                
                // Suggestions dropdown
                if (showSuggestions && collegeSuggestions.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .findPeopleGlassSurface(
                                backdrop = backdrop,
                                cornerDp = 12f,
                                blurDp = 12f,
                                isLightTheme = isLightTheme,
                                reduceAnimations = reduceAnimations,
                                onDrawSurfaceColor = Color.White.copy(alpha = 0.15f)
                            )
                    ) {
                        Column(
                            Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(8.dp)
                        ) {
                            collegeSuggestions.take(12).forEach { college ->
                                FindPeopleCollegeSuggestionRow(
                                    college = college,
                                    contentColor = contentColor,
                                    onClick = {
                                        collegeName = college.name
                                        showSuggestions = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        
        // Error message
        error?.let {
            Spacer(Modifier.height(8.dp))
            BasicText(
                it,
                style = TextStyle(Color.Red, 13.sp)
            )
        }
        
        Spacer(Modifier.height(24.dp))
        
        // Save button
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (isValid && !isSaving) accentColor else accentColor.copy(alpha = 0.5f))
                .clickable(enabled = isValid && !isSaving) {
                    onSaveCollege(collegeName)
                }
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                BasicText(
                    "Save & Find Campus Mates",
                    style = TextStyle(Color.White, 15.sp, FontWeight.SemiBold)
                )
            }
        }
        
        Spacer(Modifier.height(16.dp))
        
        // Hint
        BasicText(
            "You can change this later in your profile settings",
            style = TextStyle(contentColor.copy(alpha = 0.5f), 12.sp)
        )
    }
}

@Composable
private fun FindPeopleCollegeSuggestionRow(
    college: CollegeInfo,
    contentColor: Color,
    onClick: () -> Unit
) {
    val meta = buildList {
        college.kind?.takeIf { it.isNotBlank() }?.let { add(it) }
        college.city?.takeIf { it.isNotBlank() }?.let { add(it) }
        college.state?.takeIf { it.isNotBlank() && !it.equals(college.city, ignoreCase = true) }?.let { add(it) }
        college.country?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (college.count > 0) add("${college.count} ${if (college.count == 1) "member" else "members"}")
    }.joinToString(" · ")

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FindPeopleCollegeLogoBadge(college = college, contentColor = contentColor)
        Column(Modifier.weight(1f)) {
            BasicText(
                college.name,
                style = TextStyle(contentColor, 14.sp, FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (meta.isNotBlank()) {
                BasicText(
                    meta,
                    style = TextStyle(contentColor.copy(alpha = 0.55f), 12.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FindPeopleCollegeLogoBadge(
    college: CollegeInfo,
    contentColor: Color
) {
    val context = LocalContext.current
    val initials = remember(college.name) { findPeopleCollegeInitials(college.name) }
    val logoUrl = remember(college.logoUrl, college.domain) {
        ApiClient.resolveCollegeLogoUrl(college.logoUrl, college.domain)
    }
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.86f)),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            initials,
            style = TextStyle(
                color = contentColor.copy(alpha = 0.72f),
                fontSize = if (initials.length > 2) 10.sp else 12.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        logoUrl?.let { resolvedLogoUrl ->
            val logoRequest = remember(logoUrl) {
                ImageRequest.Builder(context)
                    .data(resolvedLogoUrl)
                    .crossfade(true)
                    .allowHardware(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .networkCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            AsyncImage(
                model = logoRequest,
                contentDescription = null,
                modifier = Modifier
                    .matchParentSize()
                    .padding(4.dp),
                contentScale = ContentScale.Fit
            )
        }
    }
}

private fun findPeopleCollegeInitials(name: String): String {
    Regex("\\b[A-Z]{2,5}\\b").find(name)?.let { return it.value.take(3) }
    return name
        .replace("&", " ")
        .split(Regex("\\s+"))
        .map { it.trim(',', '.', '-', '(', ')') }
        .filter { it.isNotBlank() }
        .filterNot { it.lowercase(Locale.US) in setOf("of", "and", "the", "in", "for") }
        .take(3)
        .mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }
        .joinToString("")
        .ifBlank { "S" }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeopleGridContent(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isGlassTheme: Boolean,
    isLightTheme: Boolean,
    listShimmerBrush: Brush,
    reduceAnimations: Boolean,
    people: List<PersonInfo>,
    recommendationSessionId: String? = null,
    recommendationRequestId: String? = null,
    isLoading: Boolean,
    error: String?,
    emptyIcon: Int,
    emptyTitle: String,
    emptySubtitle: String,
    connectionActionInProgress: Set<String>,
    passActionInProgress: Set<String> = emptySet(),
    onConnect: (String) -> Unit,
    onPass: ((String) -> Unit)? = null,
    onNavigateToProfile: (String) -> Unit = {},
    onRetry: () -> Unit,
    onDismissError: () -> Unit = {}
) {
    var isRefreshing by remember { mutableStateOf(false) }
    val pullToRefreshState = rememberPullToRefreshState()
    val recommendationGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    TrackPeopleRecommendationVisibility(
        gridState = recommendationGridState,
        people = people,
        recommendationSessionId = recommendationSessionId,
        requestId = recommendationRequestId
    )
    
    // Reset refreshing state when loading completes
    LaunchedEffect(isLoading) {
        if (!isLoading) {
            isRefreshing = false
        }
    }
    
    when {
        isLoading && !isRefreshing -> {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = FindPersonCardMinWidthDp.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(count = 6, key = { "people_grid_sk_$it" }) {
                    PersonCardSkeleton(listShimmerBrush, isLightTheme)
                }
            }
        }
        error != null && people.isEmpty() -> {
            ErrorState(
                message = error,
                backdrop = backdrop,
                contentColor = contentColor,
                accentColor = accentColor,
                reduceAnimations = reduceAnimations,
                onRetry = onRetry,
                onDismiss = onDismissError
            )
        }
        people.isEmpty() && !isLoading -> {
            EmptyState(
                iconRes = emptyIcon,
                title = emptyTitle,
                subtitle = emptySubtitle,
                backdrop = backdrop,
                contentColor = contentColor
            )
        }
        else -> {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    isRefreshing = true
                    onRetry()
                },
                state = pullToRefreshState,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyVerticalGrid(
                    state = recommendationGridState,
                    columns = GridCells.Adaptive(minSize = FindPersonCardMinWidthDp.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 80.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items = people, key = { it.id }) { person ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            person.reasonText?.let { reason ->
                                BasicText(
                                    "Why this?  $reason",
                                    style = TextStyle(contentColor.copy(alpha = 0.62f), 11.sp),
                                    maxLines = 2
                                )
                            }
                            PersonCard(
                                person = person,
                                backdrop = backdrop,
                                contentColor = contentColor,
                                accentColor = accentColor,
                                isGlassTheme = isGlassTheme,
                                isLightTheme = isLightTheme,
                                isActionInProgress = connectionActionInProgress.contains(person.id),
                                onConnect = { onConnect(person.id) },
                                onCardClick = { onNavigateToProfile(person.id) },
                                reduceAnimations = reduceAnimations
                            )
                            if (onPass != null) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(contentColor.copy(alpha = 0.06f))
                                        .clickable(enabled = !passActionInProgress.contains(person.id)) {
                                            onPass(person.id)
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    BasicText(
                                        if (passActionInProgress.contains(person.id)) "Passing" else "Pass",
                                        style = TextStyle(
                                            color = contentColor.copy(alpha = 0.72f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== Nearby Content ====================

@SuppressLint("MissingPermission")
@Composable
private fun NearbyContent(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isLightTheme: Boolean,
    listShimmerBrush: Brush,
    reduceAnimations: Boolean,
    nearbyPeople: List<NearbyUser>,
    isLoading: Boolean,
    error: String?,
    currentLat: Double?,
    currentLng: Double?,
    currentCity: String?,
    selectedRadius: Int,
    hasLocationPermission: Boolean,
    onPermissionGranted: () -> Unit,
    onLocationUpdate: (Double, Double, Float?) -> Unit,
    onRadiusChange: (Int) -> Unit,
    onNavigateToProfile: (String) -> Unit = {},
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    
    // Helper function to get current location
    @SuppressLint("MissingPermission")
    fun fetchCurrentLocation() {
        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
        // Try lastLocation first, if null request fresh location
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                onLocationUpdate(location.latitude, location.longitude, location.accuracy)
            } else {
                // Request fresh location with high accuracy
                val locationRequest = com.google.android.gms.location.LocationRequest.Builder(
                    com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY,
                    5000L // 5 second interval
                ).setMaxUpdates(1).build()
                
                val locationCallback = object : com.google.android.gms.location.LocationCallback() {
                    override fun onLocationResult(result: com.google.android.gms.location.LocationResult) {
                        result.lastLocation?.let { loc ->
                            onLocationUpdate(loc.latitude, loc.longitude, loc.accuracy)
                        }
                        fusedLocationClient.removeLocationUpdates(this)
                    }
                }
                fusedLocationClient.requestLocationUpdates(
                    locationRequest,
                    locationCallback,
                    android.os.Looper.getMainLooper()
                )
            }
        }
    }
    
    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onPermissionGranted()
            fetchCurrentLocation()
        }
    }
    
    // Check permission when page loads
    LaunchedEffect(Unit) {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        
        if (hasPermission) {
            onPermissionGranted()
            fetchCurrentLocation()
        }
    }
    
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        if (!hasLocationPermission) {
            // Permission request UI (clean, no animations)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(400.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .then(
                        if (reduceAnimations) {
                            Modifier.background(
                                Brush.verticalGradient(
                                    listOf(
                                        accentColor.copy(alpha = 0.12f),
                                        Color.Transparent
                                    )
                                )
                            )
                        } else {
                            Modifier.drawBackdrop(
                                backdrop = backdrop,
                                shape = { RoundedRectangle(24f.dp) },
                                effects = {
                                    vibrancy()
                                    blur(16f.dp.toPx())
                                },
                                onDrawSurface = {
                                    drawRect(
                                        Brush.verticalGradient(
                                            listOf(
                                                accentColor.copy(alpha = 0.15f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                                }
                            )
                        }
                    )
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Static location icon
                    Box(contentAlignment = Alignment.Center) {
                        // Outer ring
                        Box(
                            Modifier
                                .size(100.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.1f))
                        )
                        // Middle ring
                        Box(
                            Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.2f))
                        )
                        // Inner circle with icon
                        Box(
                            Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(accentColor),
                            contentAlignment = Alignment.Center
                        ) {
                            BasicText("📍", style = TextStyle(fontSize = 28.sp))
                        }
                    }
                    
                    Spacer(Modifier.height(8.dp))
                    
                    BasicText(
                        "Discover People Nearby",
                        style = TextStyle(contentColor, 22.sp, FontWeight.Bold)
                    )
                    BasicText(
                        "Enable location to find and connect with\npeople around you",
                        style = TextStyle(
                            contentColor.copy(alpha = 0.7f),
                            14.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    )
                    
                    Spacer(Modifier.height(16.dp))
                    
                    // Enable button
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(accentColor)
                            .clickable { permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION) }
                            .padding(horizontal = 32.dp, vertical = 14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BasicText("📍", style = TextStyle(fontSize = 16.sp))
                            BasicText(
                                "Enable Location",
                                style = TextStyle(Color.White, 15.sp, FontWeight.SemiBold)
                            )
                        }
                    }
                    
                    BasicText(
                        "Your location is only visible to others\nwhen you choose to share it",
                        style = TextStyle(
                            contentColor.copy(alpha = 0.5f),
                            12.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    )
                }
            }
        } else {
            // Location header with city name
            Box(
                Modifier
                    .fillMaxWidth()
                    .findPeopleGlassSurface(
                        backdrop = backdrop,
                        cornerDp = 20f,
                        blurDp = 12f,
                        isLightTheme = isLightTheme,
                        reduceAnimations = reduceAnimations,
                        onDrawSurfaceColor = if (isLightTheme) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.1f)
                    )
                    .padding(16.dp)
            ) {
                Column {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Static location indicator
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText("📍", style = TextStyle(fontSize = 18.sp))
                            }
                            
                            Column {
                                BasicText(
                                    currentCity ?: "Your Location",
                                    style = TextStyle(contentColor, 16.sp, FontWeight.SemiBold)
                                )
                                if (currentLat != null && currentLng != null) {
                                    BasicText(
                                        "${nearbyPeople.size} people within ${selectedRadius}km",
                                        style = TextStyle(contentColor.copy(alpha = 0.6f), 12.sp)
                                    )
                                }
                            }
                        }
                        
                        // Refresh button
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.15f))
                                .clickable { fetchCurrentLocation() }
                                .padding(10.dp)
                        ) {
                            BasicText("🔄", style = TextStyle(fontSize = 18.sp))
                        }
                    }
                    
                    Spacer(Modifier.height(16.dp))
                    
                    // Radius selector with animated selection
                    BasicText(
                        "Search Radius",
                        style = TextStyle(contentColor.copy(alpha = 0.6f), 12.sp, FontWeight.Medium)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(10, 25, 50, 100, 200).forEach { radius ->
                            val isSelected = selectedRadius == radius
                            Box(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) 
                                            Brush.horizontalGradient(listOf(accentColor, accentColor.copy(alpha = 0.7f)))
                                        else 
                                            Brush.horizontalGradient(listOf(contentColor.copy(alpha = 0.08f), contentColor.copy(alpha = 0.08f)))
                                    )
                                    .clickable { onRadiusChange(radius) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    "${radius}km",
                                    style = TextStyle(
                                        if (isSelected) Color.White else contentColor.copy(alpha = 0.7f),
                                        13.sp,
                                        FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }
                }
            }
            
            Spacer(Modifier.height(12.dp))
            
            // Map View with OpenStreetMap
            if (currentLat != null && currentLng != null) {
                NearbyMapView(
                    currentLat = currentLat,
                    currentLng = currentLng,
                    nearbyPeople = nearbyPeople,
                    selectedRadius = selectedRadius,
                    backdrop = backdrop,
                    accentColor = accentColor,
                    isLightTheme = isLightTheme,
                    reduceAnimations = reduceAnimations,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(20.dp))
                )
                
                Spacer(Modifier.height(16.dp))
            }
            
            // Nearby people list with animation
            when {
                isLoading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(4) { index ->
                            AnimatedNearbyCardSkeleton(
                                backdrop = backdrop,
                                listShimmerBrush = listShimmerBrush,
                                isLightTheme = isLightTheme,
                                reduceAnimations = reduceAnimations,
                                delay = index * 100
                            )
                        }
                    }
                }
                error != null -> {
                    ErrorState(
                        message = error,
                        backdrop = backdrop,
                        contentColor = contentColor,
                        accentColor = accentColor,
                        reduceAnimations = reduceAnimations,
                        onRetry = onRefresh
                    )
                }
                nearbyPeople.isEmpty() -> {
                    NearbyEmptyState(
                        backdrop = backdrop,
                        contentColor = contentColor,
                        accentColor = accentColor,
                        isLightTheme = isLightTheme,
                        reduceAnimations = reduceAnimations,
                        selectedRadius = selectedRadius
                    )
                }
                else -> {
                    // Section header with count badge
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicText(
                            "People Near You",
                            style = TextStyle(contentColor, 18.sp, FontWeight.Bold)
                        )
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(accentColor.copy(alpha = 0.15f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            BasicText(
                                "${nearbyPeople.size} found",
                                style = TextStyle(accentColor, 12.sp, FontWeight.SemiBold)
                            )
                        }
                    }
                    
                    nearbyPeople.forEachIndexed { index, user ->
                        AnimatedNearbyPersonCard(
                            user = user,
                            backdrop = backdrop,
                            contentColor = contentColor,
                            accentColor = accentColor,
                            isLightTheme = isLightTheme,
                            index = index,
                            reduceAnimations = reduceAnimations,
                            onCardClick = { onNavigateToProfile(user.id) }
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }
        }
        
        Spacer(Modifier.height(80.dp))
    }
}

// Animated nearby card with stagger effect
@Composable
private fun AnimatedNearbyPersonCard(
    user: NearbyUser,
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isLightTheme: Boolean,
    index: Int,
    reduceAnimations: Boolean,
    onCardClick: () -> Unit
) {
    // Simple fade-in, no bouncing
    var visible by remember { mutableStateOf(reduceAnimations) }
    
    LaunchedEffect(Unit) {
        if (!reduceAnimations) {
            kotlinx.coroutines.delay(index * 50L)
        }
        visible = true
    }
    
    AnimatedVisibility(
        visible = visible,
        enter = androidx.compose.animation.fadeIn(
            animationSpec = tween(if (reduceAnimations) 0 else 200)
        )
    ) {
        NearbyPersonCard(
            user = user,
            backdrop = backdrop,
            contentColor = contentColor,
            accentColor = accentColor,
            isLightTheme = isLightTheme,
            reduceAnimations = reduceAnimations,
            onCardClick = onCardClick
        )
    }
}

// Empty state specific to nearby
@Composable
private fun NearbyEmptyState(
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isLightTheme: Boolean,
    reduceAnimations: Boolean,
    selectedRadius: Int
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp)
            .findPeopleGlassSurface(
                backdrop = backdrop,
                cornerDp = 24f,
                blurDp = 12f,
                isLightTheme = isLightTheme,
                reduceAnimations = reduceAnimations,
                onDrawSurfaceColor = Color.White.copy(alpha = 0.08f)
            )
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BasicText("🌍", style = TextStyle(fontSize = 56.sp))
            BasicText(
                "No one nearby yet",
                style = TextStyle(contentColor, 18.sp, FontWeight.Bold)
            )
            BasicText(
                "Try increasing the search radius above ${selectedRadius}km\nor check back later",
                style = TextStyle(
                    contentColor.copy(alpha = 0.6f),
                    14.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            )
        }
    }
}

// Animated skeleton for loading
@Composable
private fun AnimatedNearbyCardSkeleton(
    backdrop: LayerBackdrop,
    listShimmerBrush: Brush,
    isLightTheme: Boolean,
    reduceAnimations: Boolean,
    delay: Int
) {
    val infiniteTransition = rememberInfiniteTransition(label = "shimmer")
    val shimmerOffset by infiniteTransition.animateFloat(
        initialValue = -200f,
        targetValue = 400f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, delayMillis = if (reduceAnimations) 0 else delay, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )
    val lineBrush = if (reduceAnimations) {
        listShimmerBrush
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.Gray.copy(alpha = 0.2f),
                Color.Gray.copy(alpha = 0.4f),
                Color.Gray.copy(alpha = 0.2f)
            ),
            start = Offset(shimmerOffset, 0f),
            end = Offset(shimmerOffset + 200f, 0f)
        )
    }
    
    Box(
        Modifier
            .fillMaxWidth()
            .height(90.dp)
            .findPeopleGlassSurface(
                backdrop = backdrop,
                cornerDp = 16f,
                blurDp = 8f,
                isLightTheme = isLightTheme,
                reduceAnimations = reduceAnimations,
                onDrawSurfaceColor = if (isLightTheme) Color.White.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.08f)
            )
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Avatar skeleton
            Box(
                Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(lineBrush)
            )
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .width(120.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(lineBrush)
                )
                Box(
                    Modifier
                        .width(80.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(lineBrush)
                )
            }
        }
    }
}

// ==================== Nearby Map View ====================

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun NearbyMapView(
    currentLat: Double,
    currentLng: Double,
    nearbyPeople: List<NearbyUser>,
    selectedRadius: Int,
    backdrop: LayerBackdrop,
    accentColor: Color,
    isLightTheme: Boolean,
    reduceAnimations: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val mapView = remember(context) {
        Configuration.getInstance().userAgentValue = context.packageName
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            setTilesScaledToDpi(true)
            setUseDataConnection(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0
            maxZoomLevel = 19.0
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN,
                    MotionEvent.ACTION_MOVE -> view.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> view.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
        }
    }

    DisposableEffect(mapView) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }
    
    Box(
        modifier
            .findPeopleGlassSurface(
                backdrop = backdrop,
                cornerDp = 20f,
                blurDp = 10f,
                isLightTheme = isLightTheme,
                reduceAnimations = reduceAnimations,
                onDrawSurfaceColor = Color.White.copy(alpha = 0.08f)
            )
    ) {
        AndroidView(
            factory = { mapView },
            update = { view ->
                updateNearbyMap(
                    context = context,
                    mapView = view,
                    currentLat = currentLat,
                    currentLng = currentLng,
                    nearbyPeople = nearbyPeople,
                    selectedRadius = selectedRadius,
                    accentColor = accentColor,
                    isLightTheme = isLightTheme
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
        )

        BasicText(
            "(C) OpenStreetMap contributors",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isLightTheme) Color.White.copy(alpha = 0.82f) else Color.Black.copy(alpha = 0.58f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            style = TextStyle(
                color = if (isLightTheme) Color.Black.copy(alpha = 0.68f) else Color.White.copy(alpha = 0.78f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
        )
    }
}

private fun updateNearbyMap(
    context: Context,
    mapView: MapView,
    currentLat: Double,
    currentLng: Double,
    nearbyPeople: List<NearbyUser>,
    selectedRadius: Int,
    accentColor: Color,
    isLightTheme: Boolean
) {
    val center = GeoPoint(currentLat, currentLng)
    val density = context.resources.displayMetrics.density
    val accentArgb = accentColor.toArgb()
    val whiteArgb = android.graphics.Color.WHITE
    val peopleArgb = Color(0xFF10B981).toArgb()

    mapView.setBackgroundColor(
        if (isLightTheme) android.graphics.Color.rgb(232, 238, 242) else android.graphics.Color.rgb(26, 32, 38)
    )
    mapView.controller.setZoom(nearbyMapZoomForRadius(selectedRadius))
    mapView.controller.setCenter(center)
    mapView.overlays.clear()

    val radiusOverlay = Polygon(mapView).apply {
        setPoints(buildMapCirclePoints(currentLat, currentLng, selectedRadius * 1000.0))
        fillPaint.color = accentColor.copy(alpha = if (isLightTheme) 0.12f else 0.18f).toArgb()
        fillPaint.style = Paint.Style.FILL
        outlinePaint.color = accentColor.copy(alpha = 0.78f).toArgb()
        outlinePaint.style = Paint.Style.STROKE
        outlinePaint.strokeWidth = 2f * density
    }
    mapView.overlays.add(radiusOverlay)

    mapView.overlays.add(
        Marker(mapView).apply {
            position = center
            title = "You"
            icon = circleMarkerDrawable(
                context = context,
                fillColor = accentArgb,
                strokeColor = whiteArgb,
                sizeDp = 22f,
                strokeDp = 3f
            )
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
    )

    nearbyPeople.forEach { user ->
        val location = user.location ?: return@forEach
        mapView.overlays.add(
            Marker(mapView).apply {
                position = GeoPoint(location.lat, location.lng)
                title = user.name ?: user.username ?: "Nearby person"
                subDescription = "${formatDistance(user.distance)} away"
                icon = circleMarkerDrawable(
                    context = context,
                    fillColor = peopleArgb,
                    strokeColor = whiteArgb,
                    sizeDp = if (user.isOnline) 19f else 16f,
                    strokeDp = 2f
                )
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
        )
    }

    mapView.invalidate()
}

private fun nearbyMapZoomForRadius(radiusKm: Int): Double {
    return when {
        radiusKm <= 10 -> 12.2
        radiusKm <= 25 -> 11.1
        radiusKm <= 50 -> 10.0
        radiusKm <= 100 -> 9.0
        else -> 8.0
    }
}

private fun circleMarkerDrawable(
    context: Context,
    fillColor: Int,
    strokeColor: Int,
    sizeDp: Float,
    strokeDp: Float
): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val sizePx = (sizeDp * density).roundToInt().coerceAtLeast(1)
    val strokePx = strokeDp * density
    val center = sizePx / 2f
    val radius = center - strokePx / 2f
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fillColor
    }

    canvas.drawCircle(center, center, radius, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = strokePx
    paint.color = strokeColor
    canvas.drawCircle(center, center, radius, paint)

    return BitmapDrawable(context.resources, bitmap).apply {
        setBounds(0, 0, sizePx, sizePx)
    }
}

private fun buildMapCirclePoints(
    centerLat: Double,
    centerLng: Double,
    radiusMeters: Double,
    steps: Int = 96
): List<GeoPoint> {
    val earthRadiusMeters = 6_371_000.0
    val centerLatRad = Math.toRadians(centerLat)
    val centerLngRad = Math.toRadians(centerLng)
    val angularDistance = radiusMeters / earthRadiusMeters

    return (0..steps).map { index ->
        val bearing = 2.0 * Math.PI * index / steps
        val pointLatRad = asin(
            sin(centerLatRad) * cos(angularDistance) +
                cos(centerLatRad) * sin(angularDistance) * cos(bearing)
        )
        val pointLngRad = centerLngRad + atan2(
            sin(bearing) * sin(angularDistance) * cos(centerLatRad),
            cos(angularDistance) - sin(centerLatRad) * sin(pointLatRad)
        )

        GeoPoint(Math.toDegrees(pointLatRad), normalizeMapLongitude(Math.toDegrees(pointLngRad)))
    }
}

private fun normalizeMapLongitude(longitude: Double): Double {
    var normalized = longitude
    while (normalized < -180.0) normalized += 360.0
    while (normalized > 180.0) normalized -= 360.0
    return normalized
}

@Composable
private fun NearbyPersonCard(
    user: NearbyUser,
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    isLightTheme: Boolean,
    reduceAnimations: Boolean,
    onCardClick: () -> Unit = {}
) {
    val imageCrossfadeMs = if (reduceAnimations) 0 else 300
    val appearance = currentVormexAppearance()
    val displayName = user.name ?: user.username ?: "Unknown"
    val handle = user.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
    val locationLabel = listOfNotNull(user.location?.city, user.location?.state)
        .take(2)
        .joinToString(", ")
        .takeIf { it.isNotBlank() }
    val detailLine = user.headline ?: handle ?: locationLabel
    val supportingLine = when {
        user.headline != null && locationLabel != null -> locationLabel
        user.headline != null && handle != null -> handle
        else -> null
    }

    Box(
        Modifier
            .fillMaxWidth()
            .vormexSurface(
                backdrop = backdrop,
                tone = VormexSurfaceTone.Card,
                cornerRadius = 18.dp,
                blurRadius = 10.dp,
                lensRadius = 0.dp,
                lensDepth = 0.dp,
                useBackdropEffects = appearance.isGlassTheme && !reduceAnimations,
                surfaceColor = when {
                    isLightTheme && appearance.isGlassTheme -> Color.White.copy(alpha = 0.68f)
                    isLightTheme -> Color(0xFFF8FAFD)
                    else -> Color.White.copy(alpha = 0.07f)
                },
                borderColor = if (isLightTheme) Color(0xFFD9E2EF) else Color.White.copy(alpha = 0.08f)
            )
            .clickable(onClick = onCardClick)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.BottomEnd) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!user.profileImage.isNullOrEmpty()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(user.profileImage)
                                .crossfade(imageCrossfadeMs)
                                .build(),
                            contentDescription = "Profile",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        val initials = displayName
                            .split(" ")
                            .mapNotNull { it.firstOrNull()?.uppercase() }
                            .take(2)
                            .joinToString("")
                        BasicText(
                            initials,
                            style = TextStyle(accentColor, 15.sp, FontWeight.SemiBold)
                        )
                    }
                }

                if (user.isOnline) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (isLightTheme) Color.White else Color(0xFF15181D))
                            .padding(2.dp)
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E))
                        )
                    }
                }
            }
            
            Spacer(Modifier.width(12.dp))
            
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BasicText(
                        displayName,
                        style = TextStyle(contentColor, 14.sp, FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    VerificationBadge(
                        verified = user.hasVerificationBadge(),
                        badgeStyle = user.verificationBadgeStyle(),
                        size = VerificationBadgeSize.Small
                    )

                    if (user.isOnline) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color(0xFF22C55E).copy(alpha = 0.12f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            BasicText(
                                "Active",
                                style = TextStyle(Color(0xFF16A34A), 10.sp, FontWeight.SemiBold)
                            )
                        }
                    }
                }

                detailLine?.let { line ->
                    BasicText(
                        line,
                        style = TextStyle(contentColor.copy(alpha = 0.62f), 12.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    supportingLine?.let { line ->
                        Box(
                            Modifier
                                .widthIn(max = 140.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(contentColor.copy(alpha = 0.06f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            BasicText(
                                line,
                                style = TextStyle(contentColor.copy(alpha = 0.58f), 10.sp, FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    (user.skills.firstOrNull() ?: user.interests.firstOrNull())?.let { tag ->
                        Box(
                            Modifier
                                .widthIn(max = 120.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(accentColor.copy(alpha = 0.08f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            BasicText(
                                tag,
                                style = TextStyle(contentColor.copy(alpha = 0.70f), 10.sp, FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            
            Spacer(Modifier.width(10.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.11f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BasicText(
                            formatDistance(user.distance),
                            style = TextStyle(accentColor, 12.sp, FontWeight.SemiBold)
                        )
                        BasicText(
                            "away",
                            style = TextStyle(accentColor.copy(alpha = 0.66f), 9.sp, FontWeight.Medium)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NearbyPersonCardSkeleton(
    backdrop: LayerBackdrop,
    shimmerBrush: Brush,
    isLightTheme: Boolean,
    reduceAnimations: Boolean
) {
    Box(
        Modifier
            .fillMaxWidth()
            .findPeopleGlassSurface(
                backdrop = backdrop,
                cornerDp = 20f,
                blurDp = 12f,
                isLightTheme = isLightTheme,
                reduceAnimations = reduceAnimations,
                onDrawSurfaceColor = Color.White.copy(alpha = 0.1f)
            )
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(shimmerBrush)
            )
            
            Spacer(Modifier.width(12.dp))
            
            Column(Modifier.weight(1f)) {
                Box(
                    Modifier
                        .width(100.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerBrush)
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .width(150.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(shimmerBrush)
                )
            }
            
            Box(
                Modifier
                    .width(50.dp)
                    .height(24.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(shimmerBrush)
            )
        }
    }
}

private fun formatDistance(distanceKm: Double): String {
    return when {
        distanceKm < 1 -> "${(distanceKm * 1000).toInt()}m"
        distanceKm < 10 -> String.format("%.1fkm", distanceKm)
        else -> "${distanceKm.toInt()}km"
    }
}

// ==================== Common States ====================

@Composable
private fun EmptyState(
    iconRes: Int,
    title: String,
    subtitle: String,
    backdrop: LayerBackdrop,
    contentColor: Color
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(iconRes),
                contentDescription = title,
                modifier = Modifier.size(48.dp),
                colorFilter = ColorFilter.tint(contentColor)
            )
            BasicText(
                title,
                style = TextStyle(contentColor, 16.sp, FontWeight.SemiBold)
            )
            BasicText(
                subtitle,
                style = TextStyle(contentColor.copy(alpha = 0.6f), 13.sp)
            )
        }
    }
}

@Composable
private fun ErrorState(
    message: String,
    backdrop: LayerBackdrop,
    contentColor: Color,
    accentColor: Color,
    reduceAnimations: Boolean = false,
    onRetry: () -> Unit,
    onDismiss: () -> Unit = {}
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (reduceAnimations) {
                    Modifier.background(Color.Red.copy(alpha = 0.12f))
                } else {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedRectangle(16f.dp) },
                        effects = { blur(8f.dp.toPx()) },
                        onDrawSurface = { drawRect(Color.Red.copy(alpha = 0.1f)) }
                    )
                }
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(R.drawable.ic_warning),
                contentDescription = "Error",
                modifier = Modifier.size(32.dp),
                colorFilter = ColorFilter.tint(accentColor)
            )
            BasicText(
                message,
                style = TextStyle(contentColor, 14.sp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Dismiss button
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(contentColor.copy(alpha = 0.1f))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    BasicText(
                        "Dismiss",
                        style = TextStyle(contentColor.copy(alpha = 0.7f), 13.sp, FontWeight.Medium)
                    )
                }
                // Retry button
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.2f))
                        .clickable(onClick = onRetry)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    BasicText(
                        "Retry",
                        style = TextStyle(accentColor, 13.sp, FontWeight.Medium)
                    )
                }
            }
        }
    }
}

private fun findPeopleRelativeTime(timestamp: String): String {
    val instant = runCatching { Instant.parse(timestamp) }.getOrNull() ?: return "Just now"
    val duration = Duration.between(instant, Instant.now())
    return when {
        duration.isNegative || duration.toMinutes() < 1 -> "Just now"
        duration.toHours() < 1 -> "${duration.toMinutes()}m ago"
        duration.toDays() < 1 -> "${duration.toHours()}h ago"
        duration.toDays() < 7 -> "${duration.toDays()}d ago"
        duration.toDays() < 30 -> "${duration.toDays() / 7}w ago"
        duration.toDays() < 365 -> "${duration.toDays() / 30}mo ago"
        else -> "${duration.toDays() / 365}y ago"
    }
}
