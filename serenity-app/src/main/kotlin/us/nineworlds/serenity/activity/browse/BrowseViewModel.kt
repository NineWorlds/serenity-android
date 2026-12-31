package us.nineworlds.serenity.activity.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.common.repository.Result.Error
import us.nineworlds.serenity.common.repository.Result.Success
import us.nineworlds.serenity.core.menus.MenuItem
import us.nineworlds.serenity.core.model.CategoryInfo
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.core.model.impl.MenuMediaContainer
import us.nineworlds.serenity.core.repository.CategoryRepository

/**
 * SPEC-003 Phase 3 (Slice 2) — MVI kernel for ImmersiveBrowseScreen,
 * strangling legacy `MainMenuVideoContentVerticalGridFragment.kt` +
 * `MainMenuFragment.kt` + `MainMenuPresenter.kt`.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
@InjectConstructor
class BrowseViewModel(
    private val categoryRepository: CategoryRepository
) : ViewModel(),
    MviPresenter<BrowseIntent, BrowseState, BrowseEffect>,
    StateDelegate<BrowseState, BrowseEffect> by StateDelegateImpl(BrowseState.Loading) {

    private var loadCategoriesJob: Job? = null
    private val loadMoreJobs = mutableMapOf<String, Job>()

    init {
        loadMainMenu()
    }

    override fun processIntent(intent: BrowseIntent) {
        when (intent) {
            is BrowseIntent.LoadMenu -> loadMainMenu()
            is BrowseIntent.SelectMenuItem -> selectMenuItem(intent.menuItem)
            is BrowseIntent.FocusItem -> focusItem(intent.item)
            is BrowseIntent.SelectItem -> selectItem(intent.item)
            is BrowseIntent.LoadMoreCategory -> loadMoreCategory(intent.categoryId)
            is BrowseIntent.Retry -> loadMainMenu()
        }
    }

    private fun loadMainMenu() {
        updateState { BrowseState.Loading }
        viewModelScope.launch {
            when (val result = categoryRepository.loadMainMenu()) {
                is Success -> {
                    val menuContainer = MenuMediaContainer(result.data.mediaContainer)
                    val menuItems = menuContainer.createMenuItems()
                    val firstCategoryItem = menuItems.firstOrNull {
                        val type = it.type
                        type == "movies" || type == "tvshows" || type == "movie" || type == "tv show"
                    } ?: menuItems.firstOrNull()

                    val initialState = BrowseState.Content(
                        menuItems = menuItems,
                        selectedMenuItem = firstCategoryItem,
                        isLoadingRows = firstCategoryItem?.section != null
                    )
                    updateState { initialState }

                    if (firstCategoryItem != null) {
                        loadCategoriesForMenuItem(firstCategoryItem)
                    }
                }

                is Error -> {
                    val msg = result.exception.message ?: "Failed to load menu"
                    updateState { BrowseState.Error(msg) }
                    emitEffect(BrowseEffect.ShowError(msg))
                }
            }
        }
    }

    private fun selectMenuItem(menuItem: MenuItem) {
        when (menuItem.type) {
            SETTINGS_TYPE -> viewModelScope.launch { emitEffect(BrowseEffect.NavigateToSettings) }

            SEARCH_TYPE -> viewModelScope.launch { emitEffect(BrowseEffect.NavigateToSearch) }

            else -> {
                val current = currentState as? BrowseState.Content ?: return
                updateState {
                    current.copy(
                        selectedMenuItem = menuItem,
                        categories = emptyList(),
                        rows = emptyList(),
                        focusedItem = null,
                        isLoadingRows = menuItem.section != null
                    )
                }
                loadCategoriesForMenuItem(menuItem)
            }
        }
    }

    private fun loadCategoriesForMenuItem(menuItem: MenuItem) {
        loadCategoriesJob?.cancel()
        loadMoreJobs.values.forEach { it.cancel() }
        loadMoreJobs.clear()
        val itemId = menuItem.section ?: return
        val type = menuItem.type ?: "movies"
        loadCategoriesJob = viewModelScope.launch {
            when (val result = categoryRepository.retrieveCategories(itemId)) {
                is Success -> {
                    val categories = result.data
                        .filter { it.category != "unwatched" }
                        .sortedBy { categorySortPriority(it.category) }
                    val loadedRows = mutableListOf<BrowseCategoryRow>()
                    var hasDisplayedData = false

                    for (category in categories) {
                        val itemsResult = categoryRepository.fetchItemsByCategory(
                            categoryId = category.category.orEmpty(),
                            itemId = itemId,
                            type = type,
                            startIndex = 0,
                            limit = PAGE_SIZE
                        )
                        val items = if (itemsResult is Success) itemsResult.data else emptyList()
                        loadedRows.add(
                            BrowseCategoryRow(
                                category = category,
                                items = items,
                                hasMore = items.size >= PAGE_SIZE
                            )
                        )
                        if (items.isNotEmpty()) {
                            hasDisplayedData = true
                        }
                        if (hasDisplayedData) {
                            publishLoadedRows(menuItem, categories, loadedRows.toList())
                            yield()
                        }
                    }

                    if (!hasDisplayedData) {
                        publishLoadedRows(menuItem, categories, loadedRows.toList())
                    }
                }

                is Error -> {
                    updateState {
                        (currentState as? BrowseState.Content)?.copy(isLoadingRows = false) ?: currentState
                    }
                    val msg = result.exception.message ?: "Failed to load categories"
                    emitEffect(BrowseEffect.ShowError(msg))
                }
            }
        }
    }

    private fun loadMoreCategory(categoryId: String) {
        val current = currentState as? BrowseState.Content ?: return
        val selectedMenu = current.selectedMenuItem ?: return
        val itemId = selectedMenu.section ?: return
        val type = selectedMenu.type ?: "movies"
        val targetRow = current.rows.firstOrNull { it.category.category == categoryId } ?: return
        if (!targetRow.hasMore || targetRow.isLoadingMore) return

        val startIndex = targetRow.items.size
        updateRow(categoryId) { it.copy(isLoadingMore = true) }

        loadMoreJobs[categoryId] = viewModelScope.launch {
            when (
                val result = categoryRepository.fetchItemsByCategory(
                    categoryId = categoryId,
                    itemId = itemId,
                    type = type,
                    startIndex = startIndex,
                    limit = PAGE_SIZE
                )
            ) {
                is Success -> {
                    updateRow(categoryId) { row ->
                        row.copy(
                            items = row.items + result.data,
                            hasMore = result.data.size >= PAGE_SIZE,
                            isLoadingMore = false
                        )
                    }
                }

                is Error -> {
                    updateRow(categoryId) { it.copy(isLoadingMore = false) }
                    val msg = result.exception.message ?: "Failed to load more items"
                    emitEffect(BrowseEffect.ShowError(msg))
                }
            }
        }
    }

    private fun updateRow(
        categoryId: String,
        transform: (BrowseCategoryRow) -> BrowseCategoryRow
    ) {
        updateState {
            val content = currentState as? BrowseState.Content ?: return@updateState currentState
            content.copy(
                rows = content.rows.map { row ->
                    if (row.category.category == categoryId) transform(row) else row
                }
            )
        }
    }

    private fun publishLoadedRows(
        menuItem: MenuItem,
        categories: List<CategoryInfo>,
        rows: List<BrowseCategoryRow>
    ) {
        val firstItem = rows.firstOrNull { it.items.isNotEmpty() }?.items?.firstOrNull()
        updateState {
            val c = currentState as? BrowseState.Content
            c?.copy(
                categories = categories,
                rows = rows,
                focusedItem = c.focusedItem ?: firstItem,
                isLoadingRows = false
            ) ?: BrowseState.Content(
                menuItems = listOf(menuItem),
                selectedMenuItem = menuItem,
                categories = categories,
                rows = rows,
                focusedItem = firstItem,
                isLoadingRows = false
            )
        }
    }

    private fun focusItem(item: VideoContentInfo) {
        val current = currentState as? BrowseState.Content ?: return
        updateState { current.copy(focusedItem = item) }
        viewModelScope.launch {
            emitEffect(BrowseEffect.HeroMetadataSelected(item))
        }
    }

    private fun selectItem(item: VideoContentInfo) {
        viewModelScope.launch {
            emitEffect(BrowseEffect.NavigateToDetail(item))
        }
    }

    private fun categorySortPriority(categoryKey: String?): Int =
        when (categoryKey?.lowercase()) {
            "ondeck" -> 0
            "recentlyadded" -> 1
            "all" -> 2
            else -> 3
        }

    private companion object {
        const val SEARCH_TYPE = "search"
        const val SETTINGS_TYPE = "settings"
        const val PAGE_SIZE = 10
    }
}
