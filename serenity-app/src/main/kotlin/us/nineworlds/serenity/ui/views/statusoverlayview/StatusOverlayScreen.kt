package us.nineworlds.serenity.ui.views.statusoverlayview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/**
 * SPEC-002 Task 2.3 (Phase 2) — Compose re-implementation of the poster
 * status overlay (was statusoverlayview/movie_status_overlay.xml +
 * StatusOverlayFrameLayout.java).
 *
 *  - Poster fills the card (was ImageView with Glide fitCenter).
 *  - Watched checkmark / partial progress bar overlaid at the bottom-left
 *    (was toggleWatchedIndicator / toggleProgressIndicator).
 *  - Title lines bottom-left (was episodeInfo / populatePosterImage text).
 */
@Composable
fun StatusOverlayScreen(state: StatusOverlayState) {
    when (state) {
        StatusOverlayState.Idle -> Unit

        is StatusOverlayState.Visible -> StatusOverlayContent(
            state = state,
        )
    }
}

@Composable
private fun StatusOverlayContent(state: StatusOverlayState.Visible) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f)),
    ) {
        AsyncImage(
            model = state.posterUrl,
            contentDescription = state.titleLines.lastOrNull(),
            modifier = Modifier.fillMaxSize(),
            alignment = Alignment.Center,
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(8.dp),
        ) {
            if (state.isWatched) {
                Text(
                    text = "✓",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.End),
                )
            }

            state.progressPercent?.let { percent ->
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                )
            }

            state.titleLines.forEach { line ->
                Text(
                    text = line,
                    color = Color.White,
                    textAlign = TextAlign.Start,
                )
            }
        }
    }
}

@Preview(name = "StatusOverlay — Episode Visible")
@Composable
private fun StatusOverlayEpisodePreview() {
    StatusOverlayScreen(
        state = StatusOverlayState.Visible(
            posterUrl = "https://example.com/episode.jpg",
            titleLines = listOf("Serenity", "Pilot"),
            isWatched = false,
            progressPercent = 42,
        ),
    )
}
