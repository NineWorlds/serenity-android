package us.nineworlds.serenity.activity.videodetails

import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState
import us.nineworlds.serenity.core.model.ContentInfo
import us.nineworlds.serenity.core.model.SeriesContentInfo
import us.nineworlds.serenity.core.model.VideoContentInfo

/**
 * SPEC-004 Phase 2 (Slice 1) — MVI contract for VideoDetailsScreen,
 * strangling legacy `DetailsActivity.kt` + `DetailsFragment.kt` + `DetailsMVPPresenter.kt`.
 */

sealed interface VideoDetailsState : MviViewState {

    data object Loading : VideoDetailsState

    data class Content(
        val videoInfo: ContentInfo? = null,
        val resumePosition: Long = 0L,
        val seasons: List<SeriesContentInfo> = emptyList(),
        val seasonEpisodes: Map<String, List<VideoContentInfo>> = emptyMap(),
        val similarItems: List<VideoContentInfo> = emptyList(),
        val cast: List<String> = emptyList(),
        val focusedEpisode: VideoContentInfo? = null,
        val mediaBadges: MediaBadgeInfo? = null
    ) : VideoDetailsState

    data class Error(val message: String) : VideoDetailsState
}

data class MediaBadgeInfo(
    val contentRating: String? = null,
    val videoCodec: String? = null,
    val videoResolution: String? = null,
    val aspectRatio: String? = null,
    val audioCodec: String? = null,
    val audioChannels: String? = null,
    val isDirectPlay: Boolean = true
)

sealed interface VideoDetailsIntent : MviIntent {

    data class LoadDetails(val itemId: String, val itemType: String, val initialVideo: ContentInfo? = null) : VideoDetailsIntent

    data class PlayVideo(val video: VideoContentInfo, val resumeFromPosition: Boolean = false) : VideoDetailsIntent

    data class SelectEpisode(val episode: VideoContentInfo) : VideoDetailsIntent

    data class FocusEpisode(val episode: VideoContentInfo) : VideoDetailsIntent

    data class AddToQueue(val video: VideoContentInfo) : VideoDetailsIntent

    data class SelectSeason(val season: SeriesContentInfo) : VideoDetailsIntent

    data object Retry : VideoDetailsIntent
}

sealed interface VideoDetailsEffect : MviEffect {

    data class PlayVideoEffect(val video: VideoContentInfo, val position: Long = 0L) : VideoDetailsEffect

    data class AddedToQueueEffect(val video: VideoContentInfo) : VideoDetailsEffect

    data class ShowError(val message: String) : VideoDetailsEffect
}
