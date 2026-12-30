package us.nineworlds.serenity.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.Text as TvText
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * SPEC-003 Phase 2 (Slice 1) — Compose re-implementation of the TV search
 * screen, strangling legacy `SearchActivity.java` + `MovieSearchFragment.java`
 * + `CardPresenter.kt`.
 *
 * D-pad first: the search text field takes initial focus (remote keyboard/IME
 * entry); D-pad DOWN moves to the results grid; selecting a poster re-emits
 * [SearchIntent.Select] via the [onSelect] callback (hoisted to the
 * [SearchViewModel] by the hosting activity).
 */
private const val RESULT_COLUMNS = 4
@Composable
fun SearchScreen(
    state: SearchState,
    onQueryChanged: (String) -> Unit,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    when (state) {
        SearchState.Idle -> SearchChrome(
            query = query,
            onQueryChanged = { query = it; onQueryChanged(it) },
            focusRequester = focusRequester,
            modifier = modifier,
        ) {
            HintText(text = "Enter a movie title to search")
        }

        SearchState.Searching -> SearchChrome(
            query = query,
            onQueryChanged = { query = it; onQueryChanged(it) },
            focusRequester = focusRequester,
            modifier = modifier,
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is SearchState.Results -> SearchChrome(
            query = query,
            onQueryChanged = { query = it; onQueryChanged(it) },
            focusRequester = focusRequester,
            modifier = modifier,
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(RESULT_COLUMNS),
                modifier = Modifier.fillMaxSize(),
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
        }

        SearchState.NoResults -> SearchChrome(
            query = query,
            onQueryChanged = { query = it; onQueryChanged(it) },
            focusRequester = focusRequester,
            modifier = modifier,
        ) {
            HintText(text = "No results. Try another title.")
        }
    }
}

@Composable
private fun SearchChrome(
    query: String,
    onQueryChanged: (String) -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxSize().padding(24.dp)) {
        SearchTextField(
            query = query,
            onQueryChanged = onQueryChanged,
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
        )
        Box(modifier = Modifier.padding(top = 16.dp)) { content() }
    }
}

@Composable
private fun SearchTextField(
    query: String,
    onQueryChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChanged,
        modifier = modifier,
        singleLine = true,
        label = { Text("Search") },
    )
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
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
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
    Surface(
        modifier = modifier,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
        ) {
            PosterImage(posterUrl = posterUrl, contentDescription = title)
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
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
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(posterUrl)
            .crossfade(false)
            .build(),
        contentDescription = contentDescription,
        modifier = modifier.fillMaxWidth(),
    )
}

@Preview(name = "SearchScreen — Idle")
@Composable
private fun SearchScreenIdlePreview() {
    androidx.tv.material3.MaterialTheme {
        SearchScreen(
            state = SearchState.Idle,
            onQueryChanged = {},
            onSelect = {},
        )
    }
}

