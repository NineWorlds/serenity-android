package us.nineworlds.serenity.ui.browse

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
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
class BrowseViewModel(
    private val categoryRepository: CategoryRepository,
    private val scope: CoroutineScope,
    private val delegate: StateDelegate<BrowseState, BrowseEffect> =
        StateDelegateImpl(BrowseState.Loading)
) : MviPresenter<BrowseIntent, BrowseState, BrowseEffect>,
    StateDelegate<BrowseState, BrowseEffect> by delegate {

    init {
        loadMainMenu()
    }

    override fun processIntent(intent: BrowseIntent) {
        when (intent) {
            is BrowseIntent.LoadMenu -> loadMainMenu()
            is BrowseIntent.SelectMenuItem -> selectMenuItem(intent.menuItem)
            is BrowseIntent.FocusItem -> focusItem(intent.item)
            is BrowseIntent.SelectItem -> selectItem(intent.item)
            is BrowseIntent.Retry -> loadMainMenu()
        }
    }

    private fun loadMainMenu() {
        updateState { BrowseState.Loading }
        scope.launch {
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
                        selectedMenuItem = firstCategoryItem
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
            SETTINGS_TYPE -> scope.launch { emitEffect(BrowseEffect.NavigateToSettings) }

            SEARCH_TYPE -> scope.launch { emitEffect(BrowseEffect.NavigateToSearch) }

            else -> {
                val current = currentState as? BrowseState.Content ?: return
                updateState {
                    current.copy(
                        selectedMenuItem = menuItem,
                        categories = emptyList(),
                        rows = emptyList(),
                        focusedItem = null
                    )
                }
                loadCategoriesForMenuItem(menuItem)
            }
        }
    }

    private fun loadCategoriesForMenuItem(menuItem: MenuItem) {
        val itemId = menuItem.section ?: return
        val type = menuItem.type ?: "movies"
        scope.launch {
            when (val result = categoryRepository.retrieveCategories(itemId)) {
                is Success -> {
                    val categories = result.data.filter { it.category != "unwatched" }
                    val rows = categories.map { category ->
                        val itemsResult = categoryRepository.fetchItemsByCategory(
                            categoryId = category.category.orEmpty(),
                            itemId = itemId,
                            type = type
                        )
                        val items = if (itemsResult is Success) itemsResult.data else emptyList()
                        BrowseCategoryRow(category = category, items = items)
                    }
                    val firstItem = rows.firstOrNull { it.items.isNotEmpty() }?.items?.firstOrNull()
                    updateState {
                        val c = currentState as? BrowseState.Content
                        c?.copy(
                            categories = categories,
                            rows = rows,
                            focusedItem = firstItem
                        ) ?: BrowseState.Content(
                            menuItems = listOf(menuItem),
                            selectedMenuItem = menuItem,
                            categories = categories,
                            rows = rows,
                            focusedItem = firstItem
                        )
                    }
                }

                is Error -> {
                    val msg = result.exception.message ?: "Failed to load categories"
                    emitEffect(BrowseEffect.ShowError(msg))
                }
            }
        }
    }

    private fun focusItem(item: VideoContentInfo) {
        val current = currentState as? BrowseState.Content ?: return
        updateState { current.copy(focusedItem = item) }
        scope.launch {
            emitEffect(BrowseEffect.HeroMetadataSelected(item))
        }
    }

    private fun selectItem(item: VideoContentInfo) {
        scope.launch {
            emitEffect(BrowseEffect.NavigateToDetail(item))
        }
    }

    private companion object {
        const val SEARCH_TYPE = "search"
        const val SETTINGS_TYPE = "settings"
    }
}
