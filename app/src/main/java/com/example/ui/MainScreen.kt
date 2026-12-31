package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BundledCatalog
import com.example.data.PremiumPlan
import com.example.data.ThemeMode
import com.example.firebase.signOut
import com.example.ui.screens.DailyStudioScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.ProfilePremiumScreen
import com.example.ui.screens.WallpaperDetailOverlay

private data class NavDestination(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val NAV_DESTINATIONS = listOf(
    NavDestination(
        tab = AppTab.DISCOVER,
        label = "Discover",
        selectedIcon = Icons.Rounded.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_discover",
    ),
    NavDestination(
        tab = AppTab.DAILY_AI,
        label = "Daily AI",
        selectedIcon = Icons.Rounded.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_daily_ai",
    ),
    NavDestination(
        tab = AppTab.FAVORITES,
        label = "Favorites",
        selectedIcon = Icons.Rounded.Favorite,
        unselectedIcon = Icons.Outlined.FavoriteBorder,
        testTag = "nav_favorites",
    ),
    NavDestination(
        tab = AppTab.PROFILE,
        label = "Profile",
        selectedIcon = Icons.Rounded.Person,
        unselectedIcon = Icons.Outlined.PersonOutline,
        testTag = "nav_profile",
    ),
)

@Composable
fun MainScreen(
    viewModel: WallpaperViewModel,
    currentThemeMode: ThemeMode,
    isDarkTheme: Boolean,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val studioCategory by viewModel.studioCategory.collectAsStateWithLifecycle()
    val studioResolution by viewModel.studioResolution.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val only4K by viewModel.only4K.collectAsStateWithLifecycle()
    val filteredWallpapers by viewModel.filteredWallpapers.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val favoriteItems by viewModel.favoriteWallpaperItems.collectAsStateWithLifecycle()
    val generatedRecords by viewModel.generatedRecords.collectAsStateWithLifecycle()
    val userPrefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val activeDetail by viewModel.activeDetail.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val isActionBusy by viewModel.isActionBusy.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()

    val isPremiumActive = userPrefs?.premiumActive == true
    val activePlan = PremiumPlan.fromWire(userPrefs?.premiumPlan)
    val today = BundledCatalog.todayKey()
    val todayGeneratedTotal = remember(generatedRecords, today) {
        generatedRecords.count { it.dateKey == today }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(syncError) {
        val err = syncError
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
            viewModel.clearSyncError()
        }
    }

    // Return to Discover from secondary tabs via hardware/gesture back
    if (selectedTab != AppTab.DISCOVER && activeDetail == null) {
        BackHandler {
            viewModel.selectTab(AppTab.DISCOVER)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val gridColumns = when {
            maxWidth >= 960.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.statusBars,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 2.dp,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        NAV_DESTINATIONS.forEach { dest ->
                            val selected = selectedTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        NAV_DESTINATIONS.forEach { dest ->
                            val selected = selectedTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "tab_content",
                    ) { tab ->
                        when (tab) {
                            AppTab.DISCOVER -> DiscoverScreen(
                                wallpapers = filteredWallpapers,
                                favoriteIds = favoriteIds,
                                selectedCategory = selectedCategory,
                                searchQuery = searchQuery,
                                only4K = only4K,
                                isDarkTheme = isDarkTheme,
                                isPremiumActive = isPremiumActive,
                                todayGeneratedTotal = todayGeneratedTotal,
                                columns = gridColumns,
                                onSearchChange = viewModel::updateSearchQuery,
                                onSelectCategory = viewModel::selectCategory,
                                onToggle4K = viewModel::toggleOnly4K,
                                onToggleTheme = { viewModel.cycleDarkLightTheme(isDarkTheme) },
                                onOpenWallpaper = viewModel::openDetail,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenDailyStudio = viewModel::openDailyStudioFor,
                                onOpenPremium = { viewModel.selectTab(AppTab.PROFILE) },
                            )

                            AppTab.DAILY_AI -> DailyStudioScreen(
                                selectedCategory = studioCategory,
                                selectedResolution = studioResolution,
                                generatedRecords = generatedRecords,
                                favoriteIds = favoriteIds,
                                generationState = generationState,
                                columns = gridColumns,
                                onSelectCategory = viewModel::selectStudioCategory,
                                onSelectResolution = viewModel::selectStudioResolution,
                                onGenerateDailyFive = {
                                    viewModel.generateDailyFive(studioCategory, studioResolution)
                                },
                                onCancelGeneration = viewModel::cancelGeneration,
                                onDismissBanner = viewModel::dismissGenerationBanner,
                                onOpenWallpaper = viewModel::openDetail,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onDeleteRecord = viewModel::deleteGeneratedWallpaper,
                            )

                            AppTab.FAVORITES -> FavoritesScreen(
                                favorites = favoriteItems,
                                columns = gridColumns,
                                onOpenWallpaper = viewModel::openDetail,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onExploreClick = { viewModel.selectTab(AppTab.DISCOVER) },
                            )

                            AppTab.PROFILE -> ProfilePremiumScreen(
                                displayName = userPrefs?.displayName?.ifBlank { viewModel.userDisplayName }
                                    ?: viewModel.userDisplayName,
                                email = viewModel.userEmail,
                                themeMode = currentThemeMode,
                                isPremiumActive = isPremiumActive,
                                activePlan = activePlan,
                                favoritesCount = favoriteItems.size,
                                generatedCount = generatedRecords.size,
                                onSelectTheme = viewModel::setThemeMode,
                                onActivatePremium = viewModel::activatePremium,
                                onDeactivatePremium = viewModel::deactivatePremium,
                                onSignOut = {
                                    signOut(credentialManager, scope)
                                },
                            )
                        }
                    }
                }
            }
        }

        // Full-bleed Wallpaper Detail Preview Overlay
        AnimatedVisibility(
            visible = activeDetail != null,
            enter = fadeIn() + slideInVertically { it / 8 },
            exit = fadeOut() + slideOutVertically { it / 8 },
        ) {
            val detail = activeDetail
            if (detail != null) {
                WallpaperDetailOverlay(
                    item = detail,
                    isFavorited = favoriteIds.contains(detail.id),
                    isBusy = isActionBusy,
                    onBack = viewModel::closeDetail,
                    onToggleFavorite = { viewModel.toggleFavorite(detail) },
                    onDownload = { res -> viewModel.downloadWallpaper(detail, res) },
                    onApply = { target -> viewModel.applyWallpaper(detail, target) },
                )
            }
        }
    }
}
