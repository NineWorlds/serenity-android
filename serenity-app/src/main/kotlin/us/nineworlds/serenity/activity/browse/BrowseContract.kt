package us.nineworlds.serenity.activity.browse

import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState
import us.nineworlds.serenity.core.menus.MenuItem
import us.nineworlds.serenity.core.model.CategoryInfo
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * SPEC-003 Phase 3 (Slice 2) — MVI contract for ImmersiveBrowseScreen,
 * strangling legacy `MainMenuVideoContentVerticalGridFragment.kt` +
 * `MainMenuFragment.kt` + `MainMenuPresenter.kt`.
 */

data class BrowseCategoryRow(
    val category: CategoryInfo,
    val items: List<VideoContentInfo> = emptyList(),
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false
)

sealed interface BrowseState : MviViewState {

    data object Loading : BrowseState

    data class Content(
        val menuItems: List<MenuItem> = emptyList(),
        val selectedMenuItem: MenuItem? = null,
        val categories: List<CategoryInfo> = emptyList(),
        val rows: List<BrowseCategoryRow> = emptyList(),
        val focusedItem: VideoContentInfo? = null,
        val isLoadingRows: Boolean = false
    ) : BrowseState

    data class Error(val message: String) : BrowseState
}

sealed interface BrowseIntent : MviIntent {

    data object LoadMenu : BrowseIntent

    data class SelectMenuItem(val menuItem: MenuItem) : BrowseIntent

    data class FocusItem(val item: VideoContentInfo) : BrowseIntent

    data class SelectItem(val item: VideoContentInfo) : BrowseIntent

    data class LoadMoreCategory(val categoryId: String) : BrowseIntent

    data object Retry : BrowseIntent
}

sealed interface BrowseEffect : MviEffect {

    data class NavigateToDetail(val item: VideoContentInfo) : BrowseEffect

    data object NavigateToSearch : BrowseEffect

    data object NavigateToSettings : BrowseEffect

    data class HeroMetadataSelected(val item: VideoContentInfo) : BrowseEffect

    data class ShowError(val message: String) : BrowseEffect
}
