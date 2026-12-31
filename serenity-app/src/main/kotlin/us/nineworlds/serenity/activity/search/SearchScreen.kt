package us.nineworlds.serenity.activity.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text as TvText
import coil.compose.AsyncImage
import coil.request.ImageRequest
import us.nineworlds.serenity.ui.androidtv.PreviewVideoContentInfo
import us.nineworlds.serenity.ui.androidtv.TvLoadingIndicator
import us.nineworlds.serenity.ui.androidtv.TvPreviewPosterPlaceholder
import us.nineworlds.serenity.ui.theme.TvTheme

/**
 * SPEC-003 Phase 2 (Slice 1) — 10-foot TV Compose search screen with a
 * built-in D-pad A–Z/0–9 keyboard on the left (works with both DPAD_CENTER
 * and physical Enter, avoiding Android TV IME focus conflicts) plus direct
 * physical keyboard typing, and a live poster results grid on the right.
 */
private const val RESULT_COLUMNS = 4
private const val KEYBOARD_COLUMNS = 6
private const val POSTER_ASPECT_RATIO = 2f / 3f

private val KEYBOARD_KEYS: List<String> =
    ('A'..'Z').map { it.toString() } + ('0'..'9').map { it.toString() }

@Composable
fun SearchScreen(
    state: SearchState,
    onQueryChanged: (String) -> Unit,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onSubmit: (String) -> Unit = {},
) {
    val firstKeyFocusRequester = remember { FocusRequester() }
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    var query by remember { mutableStateOf("") }

    fun updateQuery(next: String) {
        query = next
        onQueryChanged(next)
    }

    LaunchedEffect(Unit) {
        runCatching { firstKeyFocusRequester.requestFocus() }
    }
    LaunchedEffect(isWindowFocused) {
        if (isWindowFocused) {
            withFrameNanos { }
            runCatching { firstKeyFocusRequester.requestFocus() }
        }
    }

    TvTheme {
        Row(
            modifier = modifier
                .fillMaxSize()
                .background(colorResource(android.R.color.background_dark))
                .padding(horizontal = 32.dp, vertical = 24.dp)
                .onPreviewKeyEvent { event ->
                    handleHardwareKeyEvent(
                        event = event,
                        currentQuery = query,
                        onUpdateQuery = ::updateQuery,
                        onSubmit = { onSubmit(query) },
                    )
                },
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            TvOnScreenKeyboard(
                firstKeyFocusRequester = firstKeyFocusRequester,
                onAppend = { ch -> updateQuery(query + ch) },
                onBackspace = { if (query.isNotEmpty()) updateQuery(query.dropLast(1)) },
                onClear = { if (query.isNotEmpty()) updateQuery("") },
                modifier = Modifier
                    .width(320.dp)
                    .fillMaxHeight(),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                QueryDisplayBar(query = query)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                ) {
                    SearchResultsPane(state = state, onSelect = onSelect)
                }
            }
        }
    }
}

private fun handleHardwareKeyEvent(
    event: KeyEvent,
    currentQuery: String,
    onUpdateQuery: (String) -> Unit,
    onSubmit: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    return when (event.key) {
        Key.Backspace, Key.Delete -> {
            if (currentQuery.isNotEmpty()) {
                onUpdateQuery(currentQuery.dropLast(1))
            }
            true
        }

        Key.Spacebar -> {
            if (currentQuery.isNotEmpty()) {
                onUpdateQuery("$currentQuery ")
            }
            true
        }

        Key.Search -> {
            onSubmit()
            true
        }

        else -> {
            val ch = event.utf16CodePoint.toChar()
            if (isSearchInputChar(ch)) {
                onUpdateQuery(currentQuery + ch.lowercaseChar())
                true
            } else {
                false
            }
        }
    }
}

private fun isSearchInputChar(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '-' || ch == '\''

@Composable
private fun TvOnScreenKeyboard(
    firstKeyFocusRequester: FocusRequester,
    onAppend: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KeyboardKey(
                label = "Space",
                onClick = { onAppend(" ") },
                modifier = Modifier.weight(1.4f),
            )
            KeyboardKey(
                label = "⌫",
                onClick = onBackspace,
                modifier = Modifier.weight(1f),
            )
            KeyboardKey(
                label = "Clear",
                onClick = onClear,
                modifier = Modifier.weight(1f),
            )
        }

        KEYBOARD_KEYS.chunked(KEYBOARD_COLUMNS).forEachIndexed { rowIndex, rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowKeys.forEachIndexed { colIndex, label ->
                    val keyModifier = if (rowIndex == 0 && colIndex == 0) {
                        Modifier
                            .weight(1f)
                            .focusRequester(firstKeyFocusRequester)
                    } else {
                        Modifier.weight(1f)
                    }
                    KeyboardKey(
                        label = label,
                        onClick = { onAppend(label.lowercase()) },
                        modifier = keyModifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyboardKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape = shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.12f),
            focusedContainerColor = Color.White.copy(alpha = 0.28f),
            pressedContainerColor = Color.White.copy(alpha = 0.4f),
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, Color.White),
                shape = shape,
            ),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        modifier = modifier.height(46.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            TvText(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QueryDisplayBar(
    query: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.08f), shape)
            .border(1.dp, Color.White.copy(alpha = 0.35f), shape)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        TvText(
            text = query.ifEmpty { "Search movies..." },
            color = if (query.isEmpty()) Color.White.copy(alpha = 0.5f) else Color.White,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SearchResultsPane(
    state: SearchState,
    onSelect: (Int) -> Unit,
) {
    when (state) {
        SearchState.Idle -> HintText(text = "Enter a movie title to search")

        SearchState.Searching -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            TvLoadingIndicator(color = Color.White)
        }

        is SearchState.Results -> LazyVerticalGrid(
            columns = GridCells.Fixed(RESULT_COLUMNS),
            modifier = Modifier
                .fillMaxSize()
                .focusRestorer(),
            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(state.items) { index, item ->
                SearchResultCard(
                    title = item.getTitle() ?: "",
                    posterUrl = item.getImageURL(),
                    onClick = { onSelect(index) },
                )
            }
        }

        SearchState.NoResults -> HintText(text = "No results. Try another title.")
    }
}

@Composable
private fun HintText(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        TvText(
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = Color.White.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun SearchResultCard(
    title: String,
    posterUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(8.dp)
    Surface(
        modifier = modifier,
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape = cardShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.DarkGray.copy(alpha = 0.35f),
            focusedContainerColor = Color.DarkGray.copy(alpha = 0.65f),
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(3.dp, Color.White),
                shape = cardShape,
            ),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
        ) {
            PosterImage(posterUrl = posterUrl, contentDescription = title)
            TvText(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun PosterImage(
    posterUrl: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    if (LocalInspectionMode.current) {
        TvPreviewPosterPlaceholder(
            title = contentDescription,
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(POSTER_ASPECT_RATIO),
        )
    } else {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(posterUrl)
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(POSTER_ASPECT_RATIO),
        )
    }
}

@Preview(name = "SearchScreen — Results", device = Devices.TV_1080p)
@Composable
private fun SearchScreenResultsPreview() {
    SearchScreen(
        state = SearchState.Results(
            items = listOf(
                PreviewVideoContentInfo(videoId = "1", videoTitle = "Interstellar"),
                PreviewVideoContentInfo(videoId = "2", videoTitle = "Inception"),
                PreviewVideoContentInfo(videoId = "3", videoTitle = "Arrival"),
                PreviewVideoContentInfo(videoId = "4", videoTitle = "Blade Runner 2049"),
                PreviewVideoContentInfo(videoId = "5", videoTitle = "Dune: Part Two"),
                PreviewVideoContentInfo(videoId = "6", videoTitle = "The Martian"),
            ),
        ),
        onQueryChanged = {},
        onSelect = {},
    )
}

@Preview(name = "SearchScreen — Idle", device = Devices.TV_1080p)
@Composable
private fun SearchScreenIdlePreview() {
    SearchScreen(
        state = SearchState.Idle,
        onQueryChanged = {},
        onSelect = {},
    )
}
