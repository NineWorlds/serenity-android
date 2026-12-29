package us.nineworlds.serenity.ui.views.posterindicator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * SPEC-002 Task 3.2 (Phase 3) — Compose re-implementation of the poster
 * progress/focus indicator extracted from legacy
 * `AbstractPosterImageViewHolder.toggleProgressIndicator` /
 * `toggleWatchedIndicator` + `poster_indicator_view.xml`.
 *
 *  - Poster fills the card (was RoundedImageView with Glide).
 *  - Partial progress bar pinned to the bottom edge with the legacy 10% floor
 *    (was toggleProgressIndicator).
 *  - Watched checkmark when fully watched (was toggleWatchedIndicator).
 *  - Focus brightens the card for TV browsing (was focus-change handlers).
 */
@Composable
fun PosterIndicatorScreen(state: PosterIndicatorState) {
    when (state) {
        PosterIndicatorState.Hidden -> Unit

        is PosterIndicatorState.Visible -> PosterIndicatorContent(
            state = state,
        )
    }
}

@Composable
private fun PosterIndicatorContent(state: PosterIndicatorState.Visible) {
    val brightness = if (state.isFocused) 1f else 0.55f

    Box(modifier = Modifier.fillMaxSize()) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(state.posterUrl)
                .crossfade(false)
                .build(),
            contentDescription = state.title,
            modifier = Modifier.fillMaxSize(),
            alpha = brightness,
        )

        if (state.isWatched) {
            Text(
                text = "✓",
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp),
            )
        }

        state.progressFraction?.let { fraction ->
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp),
            )
        }
    }
}

@Preview(name = "PosterIndicator — Partially Watched")
@Composable
private fun PosterIndicatorPartialPreview() {
    PosterIndicatorScreen(
        state = PosterIndicatorState.Visible(
            posterUrl = "https://example.com/movie.jpg",
            title = "The Movie",
            progressFraction = 0.4f,
            isWatched = false,
        ),
    )
}
