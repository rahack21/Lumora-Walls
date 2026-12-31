package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BundledCatalog
import com.example.data.FavoriteWallpaper
import com.example.data.GeneratedWallpaperRecord
import com.example.data.PremiumPlan
import com.example.data.ResolutionTier
import com.example.data.ThemeMode
import com.example.data.ThemePreferencesStore
import com.example.data.UserPreferences
import com.example.data.WallpaperActions
import com.example.data.WallpaperAiService
import com.example.data.WallpaperCategory
import com.example.data.WallpaperItem
import com.example.data.WallpaperRepository
import com.example.data.WallpaperSource
import com.example.data.WallpaperTarget
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "WallpaperVM"
private const val STOP_TIMEOUT_MS = 5000L

enum class AppTab(val label: String) {
    DISCOVER("Discover"),
    DAILY_AI("Daily AI"),
    FAVORITES("Favorites"),
    PROFILE("Profile"),
}

sealed interface DailyGenUiState {
    data object Idle : DailyGenUiState
    data class Planning(val category: WallpaperCategory) : DailyGenUiState
    data class Generating(
        val category: WallpaperCategory,
        val completed: Int,
        val total: Int,
        val currentTitle: String,
    ) : DailyGenUiState
    data class Success(val category: WallpaperCategory, val count: Int) : DailyGenUiState
    data class Error(val category: WallpaperCategory, val message: String) : DailyGenUiState
}

class WallpaperViewModel(
    private val repository: WallpaperRepository,
    private val aiService: WallpaperAiService,
    private val themeStore: ThemePreferencesStore,
    private val appContext: Context,
    val currentUserId: String,
    val userDisplayName: String,
    val userEmail: String,
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(AppTab.DISCOVER)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _selectedCategory = MutableStateFlow(WallpaperCategory.ALL)
    val selectedCategory: StateFlow<WallpaperCategory> = _selectedCategory.asStateFlow()

    private val _studioCategory = MutableStateFlow(WallpaperCategory.AMOLED)
    val studioCategory: StateFlow<WallpaperCategory> = _studioCategory.asStateFlow()

    private val _studioResolution = MutableStateFlow(ResolutionTier.UHD_4K)
    val studioResolution: StateFlow<ResolutionTier> = _studioResolution.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _only4K = MutableStateFlow(false)
    val only4K: StateFlow<Boolean> = _only4K.asStateFlow()

    private val _activeDetail = MutableStateFlow<WallpaperItem?>(null)
    val activeDetail: StateFlow<WallpaperItem?> = _activeDetail.asStateFlow()

    private val _generationState = MutableStateFlow<DailyGenUiState>(DailyGenUiState.Idle)
    val generationState: StateFlow<DailyGenUiState> = _generationState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isActionBusy = MutableStateFlow(false)
    val isActionBusy: StateFlow<Boolean> = _isActionBusy.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private var generationJob: Job? = null

    val userPrefs: StateFlow<UserPreferences?> = repository.observePreferences(currentUserId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing preferences", fsError ?: error)
            _syncError.value = (fsError ?: error).localizedMessage ?: "Failed to sync preferences."
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val favorites: StateFlow<List<FavoriteWallpaper>> = repository.observeFavorites(currentUserId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing favorites", fsError ?: error)
            _syncError.value = (fsError ?: error).localizedMessage ?: "Failed to sync favorites."
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val favoriteIds: StateFlow<Set<String>> = favorites
        .map { list -> list.map { it.wallpaperId }.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    val generatedRecords: StateFlow<List<GeneratedWallpaperRecord>> =
        repository.observeGeneratedWallpapers(currentUserId)
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing generated wallpapers", fsError ?: error)
                _syncError.value = (fsError ?: error).localizedMessage ?: "Failed to sync daily AI vault."
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val allWallpapers: StateFlow<List<WallpaperItem>> = generatedRecords
        .map { records ->
            val today = BundledCatalog.todayKey()
            val generatedItems = records
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                .mapNotNull { record ->
                    val file = WallpaperAiService.fileForName(appContext, record.localFileName)
                    if (!file.exists()) return@mapNotNull null
                    WallpaperItem(
                        id = record.id.ifBlank { record.localFileName.removeSuffix(".jpg") },
                        title = record.title,
                        category = WallpaperCategory.fromId(record.category),
                        resolution = ResolutionTier.fromWire(record.resolution),
                        tags = record.tags,
                        source = WallpaperSource.LocalFile(record.localFileName),
                        dateKey = record.dateKey.ifBlank { today },
                        isDailyDrop = record.dateKey == today,
                        prompt = record.prompt,
                        createdAtMillis = record.createdAt?.toDate()?.time ?: 0L,
                    )
                }
            generatedItems + BundledCatalog.starterWallpapers
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            BundledCatalog.starterWallpapers,
        )

    val filteredWallpapers: StateFlow<List<WallpaperItem>> = combine(
        allWallpapers,
        selectedCategory,
        searchQuery,
        only4K,
    ) { items, category, query, fourKOnly ->
        val trimmed = query.trim().lowercase()
        items.filter { item ->
            val matchesCategory = category == WallpaperCategory.ALL || item.category == category
            val matchesRes = !fourKOnly || item.resolution == ResolutionTier.UHD_4K
            val matchesQuery = trimmed.isEmpty() ||
                item.title.lowercase().contains(trimmed) ||
                item.category.label.lowercase().contains(trimmed) ||
                item.tags.any { it.lowercase().contains(trimmed) } ||
                item.prompt.lowercase().contains(trimmed)
            matchesCategory && matchesRes && matchesQuery
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        BundledCatalog.starterWallpapers,
    )

    val favoriteWallpaperItems: StateFlow<List<WallpaperItem>> = combine(
        favorites,
        allWallpapers,
    ) { favList, all ->
        val byId = all.associateBy { it.id }
        favList
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            .map { fav ->
                byId[fav.wallpaperId] ?: WallpaperItem(
                    id = fav.wallpaperId,
                    title = fav.title,
                    category = WallpaperCategory.fromId(fav.category),
                    resolution = ResolutionTier.fromWire(fav.resolution),
                    tags = listOf(fav.category.lowercase()),
                    source = if (fav.sourceType == "AI_GENERATED") {
                        WallpaperSource.LocalFile(fav.sourceRef)
                    } else {
                        WallpaperSource.Bundled(
                            drawableRes = BundledCatalog.drawableForKey(fav.sourceRef),
                            sourceRef = fav.sourceRef,
                        )
                    },
                    dateKey = BundledCatalog.todayKey(),
                )
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    init {
        viewModelScope.launch {
            repository.ensurePreferences(currentUserId, userDisplayName)
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun selectCategory(category: WallpaperCategory) {
        _selectedCategory.value = category
    }

    fun selectStudioCategory(category: WallpaperCategory) {
        _studioCategory.value = category
    }

    fun selectStudioResolution(resolution: ResolutionTier) {
        _studioResolution.value = resolution
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleOnly4K() {
        _only4K.value = !_only4K.value
    }

    fun openDetail(item: WallpaperItem) {
        _activeDetail.value = item
    }

    fun closeDetail() {
        _activeDetail.value = null
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearSyncError() {
        _syncError.value = null
    }

    fun openDailyStudioFor(category: WallpaperCategory) {
        val target = if (category == WallpaperCategory.ALL) WallpaperCategory.AMOLED else category
        _studioCategory.value = target
        _selectedTab.value = AppTab.DAILY_AI
    }

    fun todayCountForCategory(category: WallpaperCategory): Int {
        val today = BundledCatalog.todayKey()
        return generatedRecords.value.count {
            it.category.equals(category.id, ignoreCase = true) && it.dateKey == today
        }
    }

    fun toggleFavorite(item: WallpaperItem) {
        val currentlyFav = favoriteIds.value.contains(item.id)
        viewModelScope.launch {
            val result = repository.toggleFavorite(currentUserId, item, currentlyFav)
            result.onSuccess { nowFav ->
                _snackbarMessage.value = if (nowFav) "Saved to Favorites" else "Removed from Favorites"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to update favorites."
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themeStore.setThemeMode(mode)
            repository.updateThemeMode(currentUserId, userDisplayName, mode)
        }
    }

    fun cycleDarkLightTheme(currentlyDark: Boolean) {
        setThemeMode(if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK)
    }

    fun activatePremium(plan: PremiumPlan) {
        viewModelScope.launch {
            val result = repository.updatePremiumPlan(currentUserId, userDisplayName, plan, active = true)
            result.onSuccess {
                _snackbarMessage.value = "Lumora Pro (${plan.title}) ad-free preview active!"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not update plan."
            }
        }
    }

    fun deactivatePremium() {
        viewModelScope.launch {
            val result = repository.updatePremiumPlan(currentUserId, userDisplayName, PremiumPlan.NONE, active = false)
            result.onSuccess {
                _snackbarMessage.value = "Switched back to Free plan."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not update plan."
            }
        }
    }

    fun generateDailyFive(category: WallpaperCategory, resolution: ResolutionTier) {
        if (generationJob?.isActive == true) return
        val targetCategory = if (category == WallpaperCategory.ALL) WallpaperCategory.AMOLED else category
        val dateKey = BundledCatalog.todayKey()

        generationJob = viewModelScope.launch {
            _generationState.value = DailyGenUiState.Planning(targetCategory)
            try {
                val targetCount = 5
                val concepts = aiService.planDailyConcepts(
                    category = targetCategory,
                    dateKey = dateKey,
                    count = targetCount,
                )

                var savedCount = 0
                concepts.forEachIndexed { index, concept ->
                    _generationState.value = DailyGenUiState.Generating(
                        category = targetCategory,
                        completed = index,
                        total = concepts.size,
                        currentTitle = concept.title,
                    )
                    val generated = aiService.generateSingleWallpaper(
                        concept = concept,
                        category = targetCategory,
                        resolution = resolution,
                        dateKey = dateKey,
                        slotIndex = index + 1,
                    )
                    val saveResult = repository.saveGeneratedWallpaper(
                        userId = currentUserId,
                        wallpaperId = generated.wallpaperId,
                        title = generated.title,
                        category = generated.category,
                        prompt = generated.prompt,
                        resolution = generated.resolution,
                        dateKey = generated.dateKey,
                        localFileName = generated.fileName,
                        tags = generated.tags,
                    )
                    if (saveResult.isSuccess) {
                        savedCount++
                    }
                }

                _generationState.value = DailyGenUiState.Success(targetCategory, savedCount)
                _snackbarMessage.value = "Generated $savedCount new ${targetCategory.label} wallpapers!"
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Daily AI generation timed out", e)
                _generationState.value = DailyGenUiState.Error(
                    category = targetCategory,
                    message = "Generation timed out. Check your connection and retry.",
                )
            } catch (e: CancellationException) {
                _generationState.value = DailyGenUiState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Daily AI generation failed", e)
                _generationState.value = DailyGenUiState.Error(
                    category = targetCategory,
                    message = e.localizedMessage ?: "AI generation failed. Ensure Firebase AI Logic and Blaze billing are enabled.",
                )
            }
        }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null
        _generationState.value = DailyGenUiState.Idle
    }

    fun dismissGenerationBanner() {
        _generationState.value = DailyGenUiState.Idle
    }

    fun deleteGeneratedWallpaper(record: GeneratedWallpaperRecord) {
        viewModelScope.launch {
            val result = repository.deleteGeneratedWallpaper(currentUserId, record.id)
            result.onSuccess {
                val file = WallpaperAiService.fileForName(appContext, record.localFileName)
                if (file.exists()) file.delete()
                _snackbarMessage.value = "Removed ${record.title} from vault."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not delete wallpaper."
            }
        }
    }

    fun applyWallpaper(item: WallpaperItem, target: WallpaperTarget) {
        viewModelScope.launch {
            _isActionBusy.value = true
            val result = WallpaperActions.applyWallpaper(appContext, item, target)
            _isActionBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Applied to ${target.label.lowercase()}!"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not apply wallpaper."
            }
        }
    }

    fun downloadWallpaper(item: WallpaperItem, resolution: ResolutionTier) {
        viewModelScope.launch {
            _isActionBusy.value = true
            val result = WallpaperActions.saveToGallery(appContext, item, resolution)
            _isActionBusy.value = false
            result.onSuccess { message ->
                _snackbarMessage.value = message
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Could not download wallpaper."
            }
        }
    }
}
