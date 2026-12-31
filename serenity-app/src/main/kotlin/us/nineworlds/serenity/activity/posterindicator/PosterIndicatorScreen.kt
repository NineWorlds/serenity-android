package us.nineworlds.serenity.activity.posterindicator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import us.nineworlds.serenity.R
import us.nineworlds.serenity.ui.androidtv.TvLinearProgressBar
import us.nineworlds.serenity.ui.androidtv.TvPreviewPosterPlaceholder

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
        if (LocalInspectionMode.current) {
            TvPreviewPosterPlaceholder(
                title = state.title,
                alpha = brightness,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(state.posterUrl)
                    .crossfade(false)
                    .build(),
                contentDescription = state.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                alpha = brightness,
            )
        }

        if (state.isWatched) {
            Text(
                text = "✓",
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(
                        color = Color.Black.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(4.dp),
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }

        state.progressFraction?.let { fraction ->
            TvLinearProgressBar(
                progress = { fraction },
                color = colorResource(R.color.emby_green),
                trackColor = Color.Black.copy(alpha = 0.6f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(5.dp),
            )
        }
    }
}

@Preview(name = "PosterIndicator — Partially Watched (Focused)", widthDp = 160, heightDp = 240, showBackground = true, backgroundColor = 0xFF121212)
@Composable
private fun PosterIndicatorPartialPreview() {
    PosterIndicatorScreen(
        state = PosterIndicatorState.Visible(
            posterUrl = "https://preview.local/interstellar.jpg",
            title = "Interstellar",
            progressFraction = 0.4f,
            isWatched = false,
            isFocused = true,
        ),
    )
}

@Preview(name = "PosterIndicator — Watched (Unfocused)", widthDp = 160, heightDp = 240, showBackground = true, backgroundColor = 0xFF121212)
@Composable
private fun PosterIndicatorWatchedPreview() {
    PosterIndicatorScreen(
        state = PosterIndicatorState.Visible(
            posterUrl = "https://preview.local/blade-runner.jpg",
            title = "Blade Runner 2049",
            progressFraction = null,
            isWatched = true,
            isFocused = false,
        ),
    )
}

@Preview(name = "PosterIndicator — Unwatched", widthDp = 160, heightDp = 240, showBackground = true, backgroundColor = 0xFF121212)
@Composable
private fun PosterIndicatorUnwatchedPreview() {
    PosterIndicatorScreen(
        state = PosterIndicatorState.Visible(
            posterUrl = "https://preview.local/arrival.jpg",
            title = "Arrival",
            progressFraction = null,
            isWatched = false,
            isFocused = false,
        ),
    )
}
