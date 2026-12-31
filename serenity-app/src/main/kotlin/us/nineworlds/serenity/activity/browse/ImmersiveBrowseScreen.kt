package us.nineworlds.serenity.activity.browse

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SelectableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text as TvText
import coil.compose.AsyncImage
import coil.request.ImageRequest
import us.nineworlds.serenity.R
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.core.menus.MenuItem
import us.nineworlds.serenity.core.model.CategoryInfo
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.ui.androidtv.PreviewVideoContentInfo
import us.nineworlds.serenity.ui.androidtv.TvLoadingIndicator
import us.nineworlds.serenity.ui.androidtv.TvPreviewBackdropPlaceholder
import us.nineworlds.serenity.ui.theme.TvTheme
import us.nineworlds.serenity.activity.posterindicator.PosterIndicatorScreen
import us.nineworlds.serenity.activity.posterindicator.PosterIndicatorState
import us.nineworlds.serenity.activity.tvclock.TvClockScreen
import us.nineworlds.serenity.activity.tvclock.TvClockState

/**
 * SPEC-003 Phase 3 (Slice 2) — ImmersiveBrowseScreen Compose implementation
 * (tv.material3) strangling legacy `MainMenuVideoContentVerticalGridFragment.kt` +
 * `MainMenuFragment.kt`.
 */
@Composable
fun ImmersiveBrowseScreen(
    state: BrowseState,
    onSelectMenuItem: (MenuItem) -> Unit,
    onFocusItem: (VideoContentInfo) -> Unit,
    onSelectItem: (VideoContentInfo) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectUser: () -> Unit = {},
    onLoadMoreCategory: (String) -> Unit = {},
    clockState: TvClockState = TvClockState.Hidden,
) {
    TvTheme {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colorResource(android.R.color.background_dark)),
        ) {
            when (state) {
                BrowseState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        HeroBackground(
                            bgUrl = null,
                            defaultBackgroundRes = R.drawable.movies,
                        )
                        TvLoadingIndicator(color = Color.White)
                    }
                }

                is BrowseState.Content -> {
                    ImmersiveBrowseContent(
                        state = state,
                        onSelectMenuItem = onSelectMenuItem,
                        onFocusItem = onFocusItem,
                        onSelectItem = onSelectItem,
                        onSelectUser = onSelectUser,
                        onLoadMoreCategory = onLoadMoreCategory,
                        clockState = clockState,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is BrowseState.Error -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            TvText(
                                text = state.message,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Button(
                                onClick = onRetry,
                                modifier = Modifier.padding(top = 16.dp),
                            ) {
                                TvText(text = "Retry")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImmersiveBrowseContent(
    state: BrowseState.Content,
    onSelectMenuItem: (MenuItem) -> Unit,
    onFocusItem: (VideoContentInfo) -> Unit,
    onSelectItem: (VideoContentInfo) -> Unit,
    onSelectUser: () -> Unit,
    onLoadMoreCategory: (String) -> Unit,
    clockState: TvClockState,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Hero background image crossfade (falls back to section default background while loading)
        HeroBackground(
            bgUrl = state.focusedItem?.getBackgroundURL(),
            defaultBackgroundRes = defaultBackgroundResForMenuType(state.selectedMenuItem?.type),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 16.dp),
        ) {
            // Top Clock + Menu Bar + User Switcher Icon
            TopMenuBar(
                menuItems = state.menuItems,
                selectedMenuItem = state.selectedMenuItem,
                onSelectMenuItem = onSelectMenuItem,
                onSelectUser = onSelectUser,
                clockState = clockState,
            )

            // Focused item details / title (reserved height so rows never jitter)
            val focused = state.focusedItem
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                if (focused != null) {
                    Column {
                        val seriesLabel = formatEpisodeEyebrow(focused)
                        if (seriesLabel != null) {
                            TvText(
                                text = seriesLabel,
                                color = Color.LightGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                        }
                        TvText(
                            text = focused.getTitle() ?: "",
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        if (!focused.getSummary().isNullOrEmpty()) {
                            TvText(
                                text = focused.getSummary() ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = if (focused.seriesName.isNullOrBlank()) 3 else 2,
                                overflow = TextOverflow.Ellipsis,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }

            // Category rows (or centered loading spinner while rows are fetching)
            if (state.isLoadingRows) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    TvLoadingIndicator(color = Color.White)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(state.rows) { row ->
                        CategoryRow(
                            row = row,
                            onFocusItem = onFocusItem,
                            onSelectItem = onSelectItem,
                            onLoadMoreCategory = onLoadMoreCategory,
                        )
                    }
                }
            }
        }
    }
}

internal fun defaultBackgroundResForMenuType(menuType: String?): Int =
    when (menuType?.lowercase()) {
        "tvshows", "show", "tv show", "series" -> R.drawable.tvshows
        "artist", "music" -> R.drawable.music
        "search" -> R.drawable.search
        else -> R.drawable.movies
    }

@Composable
private fun HeroBackground(
    bgUrl: String?,
    defaultBackgroundRes: Int,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Crossfade(
            targetState = bgUrl?.takeIf { it.isNotBlank() } to defaultBackgroundRes,
            animationSpec = tween(durationMillis = 500),
            label = "hero_bg_crossfade",
        ) { (url, fallbackRes) ->
            if (url != null) {
                if (LocalInspectionMode.current) {
                    TvPreviewBackdropPlaceholder(modifier = Modifier.fillMaxSize())
                } else {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(url)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                Image(
                    painter = painterResource(fallbackRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("browse_default_background"),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.5f)),
        )
    }
}

@Composable
private fun TopMenuBar(
    menuItems: List<MenuItem>,
    selectedMenuItem: MenuItem?,
    onSelectMenuItem: (MenuItem) -> Unit,
    onSelectUser: () -> Unit,
    clockState: TvClockState,
    modifier: Modifier = Modifier,
) {
    val initialMenuFocusRequester = remember { FocusRequester() }
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    val targetIndex = remember(menuItems, selectedMenuItem) {
        val idx = menuItems.indexOf(selectedMenuItem)
        if (idx >= 0) idx else 0
    }

    LaunchedEffect(menuItems, isWindowFocused) {
        if (isWindowFocused && menuItems.isNotEmpty()) {
            withFrameNanos { }
            runCatching { initialMenuFocusRequester.requestFocus() }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvClockScreen(state = clockState)

        val chipShape = RoundedCornerShape(12.dp)
        LazyRow(
            modifier = Modifier
                .weight(1f)
                .focusRestorer(initialMenuFocusRequester),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(
                items = menuItems,
                key = { index, item -> "${item.type}_${item.title}_$index" },
            ) { index, item ->
                val itemModifier = if (index == targetIndex) {
                    Modifier.focusRequester(initialMenuFocusRequester)
                } else {
                    Modifier
                }
                Surface(
                    onClick = { onSelectMenuItem(item) },
                    selected = item == selectedMenuItem,
                    shape = SelectableSurfaceDefaults.shape(shape = chipShape),
                    border = SelectableSurfaceDefaults.border(
                        focusedBorder = Border(
                            border = BorderStroke(2.dp, Color.White),
                            shape = chipShape,
                        ),
                        focusedSelectedBorder = Border(
                            border = BorderStroke(2.dp, Color.White),
                            shape = chipShape,
                        ),
                    ),
                    modifier = itemModifier,
                ) {
                    TvText(
                        text = item.title,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }

        Surface(
            onClick = onSelectUser,
            shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Black.copy(alpha = 0.4f),
                focusedContainerColor = Color.White.copy(alpha = 0.2f),
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(
                    border = BorderStroke(2.dp, Color.White),
                    shape = CircleShape,
                ),
            ),
            modifier = Modifier.size(45.dp),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_generic_user),
                    contentDescription = "Switch User",
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(Color.White),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                )
            }
        }
    }
}

private const val PREFETCH_THRESHOLD = 3

@Composable
private fun CategoryRow(
    row: BrowseCategoryRow,
    onFocusItem: (VideoContentInfo) -> Unit,
    onSelectItem: (VideoContentInfo) -> Unit,
    onLoadMoreCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val categoryId = row.category.category.orEmpty()
    val listState = rememberLazyListState()

    LaunchedEffect(listState, row.items.size, row.hasMore, row.isLoadingMore) {
        if (!row.hasMore || row.isLoadingMore || categoryId.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { lastVisible ->
                if (lastVisible != null && lastVisible >= (row.items.size - PREFETCH_THRESHOLD).coerceAtLeast(0)) {
                    onLoadMoreCategory(categoryId)
                }
            }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        TvText(
            text = categoryId,
            color = Color.White,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )

        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .focusRestorer()
                .testTag("category_row_$categoryId"),
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(row.items) { index, item ->
                BrowseItemCard(
                    item = item,
                    onFocus = {
                        onFocusItem(item)
                        if (row.hasMore && !row.isLoadingMore && categoryId.isNotEmpty() &&
                            index >= (row.items.size - PREFETCH_THRESHOLD).coerceAtLeast(0)
                        ) {
                            onLoadMoreCategory(categoryId)
                        }
                    },
                    onClick = { onSelectItem(item) },
                )
            }
            if (row.isLoadingMore) {
                item(key = "loading_more_$categoryId") {
                    Box(
                        modifier = Modifier
                            .width(80.dp)
                            .height(210.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TvLoadingIndicator(
                            color = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseItemCard(
    item: VideoContentInfo,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }
    val isEpisode = item.getType() == Types.EPISODE
    val cardWidth = if (isEpisode) 240.dp else 140.dp
    val cardHeight = if (isEpisode) 135.dp else 210.dp
    val cardShape = RoundedCornerShape(8.dp)
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape = cardShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent,
            pressedContainerColor = Color.Transparent,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(3.dp, Color.White),
                shape = cardShape,
            ),
        ),
        modifier = modifier
            .width(cardWidth)
            .height(cardHeight)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocus()
            },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            PosterIndicatorScreen(
                state = PosterIndicatorState.Visible(
                    posterUrl = item.getImageURL() ?: "",
                    title = item.getTitle() ?: "",
                    progressFraction = if (item.duration > 0 && item.resumeOffset > 0) {
                        (item.resumeOffset.toFloat() / item.duration.toFloat()).coerceIn(0.1f, 1f)
                    } else null,
                    isWatched = item.isWatched,
                    isFocused = isFocused,
                ),
            )
            if (isEpisode && (!item.seriesName.isNullOrBlank() || !item.getTitle().isNullOrBlank())) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                            ),
                        )
                        .padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 10.dp),
                ) {
                    if (!item.seriesName.isNullOrBlank()) {
                        TvText(
                            text = item.seriesName.orEmpty(),
                            color = Color.LightGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                    if (!item.getTitle().isNullOrBlank()) {
                        TvText(
                            text = item.getTitle().orEmpty(),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        }
    }
}

private fun formatEpisodeEyebrow(item: VideoContentInfo): String? {
    val series = item.seriesName?.takeIf { it.isNotBlank() }
    val episodeCode = if (item.seasonNumber > 0 && item.episodeNumber > 0) {
        "S%02dE%02d".format(item.seasonNumber, item.episodeNumber)
    } else {
        null
    }
    return listOfNotNull(series, episodeCode).joinToString(" • ").ifBlank { null }
}

@Preview(name = "ImmersiveBrowseScreen — Content", device = Devices.TV_1080p)
@Composable
private fun ImmersiveBrowseScreenContentPreview() {
    val moviesMenu = MenuItem().apply {
        title = "Movies"
        type = "movies"
    }
    val tvMenu = MenuItem().apply {
        title = "TV Shows"
        type = "tvshows"
    }
    val searchMenu = MenuItem().apply {
        title = "Search"
        type = "search"
    }
    val featured = PreviewVideoContentInfo(
        videoId = "m1",
        videoTitle = "Interstellar",
        videoSummary = "When Earth becomes uninhabitable in the future, a farmer and ex-NASA pilot is tasked to pilot a spacecraft through a wormhole.",
        resumeOffset = 2_880_000,
        duration = 10_140_000,
    )
    val continueWatching = listOf(
        featured,
        PreviewVideoContentInfo(
            videoId = "e1",
            videoTitle = "Ozymandias",
            seriesName = "Breaking Bad",
            seasonNumber = 5,
            episodeNumber = 14,
            videoType = Types.EPISODE,
            resumeOffset = 1_500_000,
            duration = 2_880_000,
        ),
        PreviewVideoContentInfo(
            videoId = "m2",
            videoTitle = "Blade Runner 2049",
            viewCount = 1,
        ),
        PreviewVideoContentInfo(
            videoId = "m3",
            videoTitle = "Arrival",
        ),
    )
    val recentMovies = listOf(
        PreviewVideoContentInfo(videoId = "m4", videoTitle = "Dune: Part Two"),
        PreviewVideoContentInfo(videoId = "m5", videoTitle = "The Martian", viewCount = 1),
        PreviewVideoContentInfo(videoId = "m6", videoTitle = "Ex Machina"),
        PreviewVideoContentInfo(videoId = "m7", videoTitle = "Inception"),
    )
    val cat1 = CategoryInfo().apply { category = "Continue Watching" }
    val cat2 = CategoryInfo().apply { category = "Recently Added Movies" }

    ImmersiveBrowseScreen(
        state = BrowseState.Content(
            menuItems = listOf(moviesMenu, tvMenu, searchMenu),
            selectedMenuItem = moviesMenu,
            categories = listOf(cat1, cat2),
            rows = listOf(
                BrowseCategoryRow(category = cat1, items = continueWatching),
                BrowseCategoryRow(category = cat2, items = recentMovies),
            ),
            focusedItem = featured,
        ),
        onSelectMenuItem = {},
        onFocusItem = {},
        onSelectItem = {},
        onRetry = {},
        clockState = TvClockState.Visible(formattedTime = "9:41 pm", is24Hour = false),
    )
}

@Preview(name = "ImmersiveBrowseScreen — Loading Rows", device = Devices.TV_1080p)
@Composable
private fun ImmersiveBrowseScreenLoadingRowsPreview() {
    val moviesMenu = MenuItem().apply {
        title = "Movies"
        type = "movies"
    }
    val tvMenu = MenuItem().apply {
        title = "TV Shows"
        type = "tvshows"
    }
    ImmersiveBrowseScreen(
        state = BrowseState.Content(
            menuItems = listOf(moviesMenu, tvMenu),
            selectedMenuItem = moviesMenu,
            isLoadingRows = true,
        ),
        onSelectMenuItem = {},
        onFocusItem = {},
        onSelectItem = {},
        onRetry = {},
        clockState = TvClockState.Visible(formattedTime = "9:41 pm", is24Hour = false),
    )
}

@Preview(name = "ImmersiveBrowseScreen — Loading", device = Devices.TV_1080p)
@Composable
private fun ImmersiveBrowseScreenLoadingPreview() {
    ImmersiveBrowseScreen(
        state = BrowseState.Loading,
        onSelectMenuItem = {},
        onFocusItem = {},
        onSelectItem = {},
        onRetry = {},
    )
}

@Preview(name = "ImmersiveBrowseScreen — Error", device = Devices.TV_1080p)
@Composable
private fun ImmersiveBrowseScreenErrorPreview() {
    ImmersiveBrowseScreen(
        state = BrowseState.Error("Unable to reach media server"),
        onSelectMenuItem = {},
        onFocusItem = {},
        onSelectItem = {},
        onRetry = {},
    )
}
