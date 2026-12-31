package us.nineworlds.serenity.ui.androidtv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.core.model.impl.Subtitle

/**
 * Shared placeholder artwork rendered inside Compose `@Preview` (`LocalInspectionMode.current`)
 * when remote Coil images are unavailable, keeping poster and backdrop previews visually
 * representative across TV screens and shared components.
 */
@Composable
fun TvPreviewPosterPlaceholder(
    title: String,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    accentColor: Color = Color(0xFF2B3A4A),
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = alpha),
                        Color(0xFF141B24).copy(alpha = alpha),
                    ),
                ),
            )
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            color = Color.White.copy(alpha = alpha),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TvPreviewBackdropPlaceholder(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF1B2A38),
                        Color(0xFF101820),
                        Color(0xFF0A0E14),
                    ),
                ),
            ),
    )
}

/**
 * Lightweight, Toothpick-free [VideoContentInfo] implementation for Compose `@Preview` data.
 */
internal class PreviewVideoContentInfo(
    private var videoId: String? = "preview-1",
    private var videoTitle: String? = "Sample Movie",
    private var videoSummary: String? = null,
    private var videoImageUrl: String? = "https://preview.local/poster.jpg",
    private var videoBackgroundUrl: String? = "https://preview.local/backdrop.jpg",
    private var videoType: Types? = Types.MOVIES,
    override var year: String? = "2024",
    override var rating: Double = 8.4,
    override var duration: Int = 7_200_000,
    override var resumeOffset: Int = 0,
    override var viewCount: Int = 0,
    override var seriesName: String? = null,
    override var seasonNumber: Int = 0,
    override var episodeNumber: Int = 0,
) : VideoContentInfo {
    override val longTitle: String? get() = videoTitle
    override var directPlayUrl: String? = null
    override var actors: List<String>? = null
    override var audioCodec: String? = null
    override var castInfo: String? = null
    override var contentRating: String? = null
    override var directors: List<String>? = null
    override var genres: List<String>? = null
    override var videoCodec: String? = null
    override var videoResolution: String? = null
    override var writers: List<String>? = null
    override var aspectRatio: String? = null
    override var container: String? = null
    override var parentPosterURL: String? = null
    override var grandParentPosterURL: String? = null
    override val audioChannels: String? = null
    override val season: String? get() = if (seasonNumber > 0) "Season $seasonNumber" else null
    override val episode: String? get() = if (episodeNumber > 0) "Episode $episodeNumber" else null
    override var originalAirDate: String? = null
    override var seriesTitle: String? = seriesName
    override var subtitle: Subtitle? = null
    override var studio: String? = null
    override var parentKey: String? = null
    override val isPartiallyWatched: Boolean get() = resumeOffset > 0 && !isWatched
    override val isWatched: Boolean get() = viewCount > 0
    override val isUnwatched: Boolean get() = !isWatched && !isPartiallyWatched
    override var availableSubtitles: List<Subtitle>? = null
    override var tagLine: String? = null

    override fun id(): String? = videoId
    override fun getType(): Types? = videoType
    override fun setType(type: Types?) {
        videoType = type
    }
    override fun getSummary(): String? = videoSummary
    override fun getBackgroundURL(): String? = videoBackgroundUrl
    override fun getImageURL(): String? = videoImageUrl
    override fun getTitle(): String? = videoTitle
    override fun setTitle(title: String?) {
        videoTitle = title
    }
    override fun setImageURL(imageURL: String?) {
        videoImageUrl = imageURL
    }
    override fun setSummary(summary: String?) {
        videoSummary = summary
    }
    override fun setBackgroundURL(backgroundURL: String?) {
        videoBackgroundUrl = backgroundURL
    }
    override fun setId(id: String?) {
        videoId = id
    }
    override fun getMediaTagIdentifier(): String? = null
    override fun setMediaTagIdentifier(mediaTagIdentifier: String?) = Unit
    override fun viewedPercentage(): Float =
        if (duration > 0) (resumeOffset.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
    override fun toggleWatchStatus() = Unit
    override fun hasTrailer(): Boolean = false
    override fun setTrailer(trailer: Boolean) = Unit
    override fun trailerId(): String? = null
    override fun setTrailerId(id: String?) = Unit
}
