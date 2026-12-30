package us.nineworlds.serenity.ui.browse

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text as TvText
import coil.compose.AsyncImage
import coil.request.ImageRequest
import us.nineworlds.serenity.core.menus.MenuItem
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.ui.views.posterindicator.PosterIndicatorScreen
import us.nineworlds.serenity.ui.views.posterindicator.PosterIndicatorState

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
) {
    when (state) {
        BrowseState.Loading -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        is BrowseState.Content -> {
            ImmersiveBrowseContent(
                state = state,
                onSelectMenuItem = onSelectMenuItem,
                onFocusItem = onFocusItem,
                onSelectItem = onSelectItem,
                modifier = modifier,
            )
        }

        is BrowseState.Error -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TvText(
                        text = state.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error,
                    )
                    androidx.compose.material3.Button(
                        onClick = onRetry,
                        modifier = Modifier.padding(top = 16.dp),
                    ) {
                        Text(text = "Retry")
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
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        // Hero background image crossfade
        HeroBackground(bgUrl = state.focusedItem?.getBackgroundURL())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 16.dp),
        ) {
            // Top Menu Bar
            if (state.menuItems.isNotEmpty()) {
                TopMenuBar(
                    menuItems = state.menuItems,
                    selectedMenuItem = state.selectedMenuItem,
                    onSelectMenuItem = onSelectMenuItem,
                )
            }

            // Focused item details / title
            val focused = state.focusedItem
            if (focused != null) {
                Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                    TvText(
                        text = focused.getTitle() ?: "",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    if (!focused.getSummary().isNullOrEmpty()) {
                        TvText(
                            text = focused.getSummary() ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }

            // Category rows
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(state.rows) { row ->
                    CategoryRow(
                        row = row,
                        onFocusItem = onFocusItem,
                        onSelectItem = onSelectItem,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroBackground(bgUrl: String?, modifier: Modifier = Modifier) {
    Crossfade(
        targetState = bgUrl,
        animationSpec = tween(durationMillis = 500),
        label = "hero_bg_crossfade",
    ) { url ->
        if (!url.isNullOrEmpty()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun TopMenuBar(
    menuItems: List<MenuItem>,
    selectedMenuItem: MenuItem?,
    onSelectMenuItem: (MenuItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(menuItems) { item ->
            Surface(
                onClick = { onSelectMenuItem(item) },
                selected = item == selectedMenuItem,
            ) {
                TvText(
                    text = item.title,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun CategoryRow(
    row: BrowseCategoryRow,
    onFocusItem: (VideoContentInfo) -> Unit,
    onSelectItem: (VideoContentInfo) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        TvText(
            text = row.category.category ?: "",
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .focusRestorer(),
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(row.items) { item ->
                BrowseItemCard(
                    item = item,
                    onFocus = { onFocusItem(item) },
                    onClick = { onSelectItem(item) },
                )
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
    Surface(
        onClick = onClick,
        modifier = modifier
            .width(140.dp)
            .height(210.dp)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocus()
            },
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
            ) {
                PosterIndicatorScreen(
                    state = PosterIndicatorState.Visible(
                        posterUrl = item.getImageURL() ?: "",
                        title = item.getTitle() ?: "",
                        progressFraction = if (item.duration > 0 && item.resumeOffset > 0) {
                            item.resumeOffset.toFloat() / item.duration.toFloat()
                        } else null,
                        isWatched = item.isWatched,
                        isFocused = isFocused,
                    ),
                )
            }
            Text(
                text = item.getTitle() ?: "",
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                modifier = Modifier.padding(4.dp),
            )
        }
    }
}

@Preview(name = "ImmersiveBrowseScreen — Loading")
@Composable
private fun ImmersiveBrowseScreenLoadingPreview() {
    TvMaterialTheme {
        ImmersiveBrowseScreen(
            state = BrowseState.Loading,
            onSelectMenuItem = {},
            onFocusItem = {},
            onSelectItem = {},
            onRetry = {},
        )
    }
}
