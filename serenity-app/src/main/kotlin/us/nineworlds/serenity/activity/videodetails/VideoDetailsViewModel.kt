package us.nineworlds.serenity.activity.videodetails

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import toothpick.InjectConstructor
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.core.model.ContentInfo
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.core.model.impl.MovieMediaContainer
import us.nineworlds.serenity.core.model.impl.SeasonsMediaContainer
import us.nineworlds.serenity.core.model.impl.SeriesMediaContainer
import us.nineworlds.serenity.core.repository.VideoRepository
import us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver

/**
 * SPEC-004 Phase 2 (Slice 1) — MVI kernel for VideoDetailsScreen,
 * strangling legacy `DetailsActivity.kt` + `DetailsFragment.kt` + `DetailsMVPPresenter.kt`.
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
@InjectConstructor
class VideoDetailsViewModel(private val videoRepository: VideoRepository, private val codecCapabilityResolver: DeviceCodecCapabilityResolver) :
    ViewModel(),
    MviPresenter<VideoDetailsIntent, VideoDetailsState, VideoDetailsEffect>,
    StateDelegate<VideoDetailsState, VideoDetailsEffect> by StateDelegateImpl(VideoDetailsState.Loading) {

    private var lastLoadIntent: VideoDetailsIntent.LoadDetails? = null

    override fun processIntent(intent: VideoDetailsIntent) {
        when (intent) {
            is VideoDetailsIntent.LoadDetails -> loadDetails(intent)
            is VideoDetailsIntent.PlayVideo -> playVideo(intent)
            is VideoDetailsIntent.SelectEpisode -> selectEpisode(intent)
            is VideoDetailsIntent.FocusEpisode -> focusEpisode(intent)
            is VideoDetailsIntent.AddToQueue -> addToQueue(intent)
            is VideoDetailsIntent.SelectSeason -> selectSeason(intent)
            is VideoDetailsIntent.Retry -> retry()
        }
    }

    private fun loadDetails(intent: VideoDetailsIntent.LoadDetails) {
        lastLoadIntent = intent
        val initialContent = if (intent.initialVideo != null) {
            val videoInfo = intent.initialVideo as? VideoContentInfo
            val resumePos = videoInfo?.resumeOffset?.toLong() ?: 0L
            val castList = videoInfo?.castInfo
                ?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
            val badges = videoInfo?.let { buildMediaBadges(it) }
            VideoDetailsState.Content(
                videoInfo = intent.initialVideo,
                resumePosition = resumePos,
                cast = castList,
                mediaBadges = badges
            )
        } else {
            VideoDetailsState.Loading
        }
        updateState { initialContent }

        viewModelScope.launch {
            try {
                val result = videoRepository.fetchItemById(intent.itemId)
                val isSeries = intent.itemType.lowercase() in setOf("tvshows", "series", "show", "season")
                if (isSeries) {
                    val seriesList = SeriesMediaContainer(result).createSeries()
                    val seriesInfo = seriesList.firstOrNull()

                    val seasonsResult = videoRepository.fetchSeasons(intent.itemId)
                    val seasons = SeasonsMediaContainer(seasonsResult).createSeries()

                    val seasonEpisodesMap = mutableMapOf<String, List<VideoContentInfo>>()
                    seasons.forEach { season ->
                        val seasonKey = season.key.orEmpty()
                        if (seasonKey.isNotEmpty()) {
                            val episodes = videoRepository.fetchEpisodes(seasonKey)
                            seasonEpisodesMap[season.getTitle().orEmpty()] = episodes
                        }
                    }

                    val firstEpisode = seasons
                        .firstNotNullOfOrNull { season ->
                            seasonEpisodesMap[season.getTitle().orEmpty()]?.firstOrNull()
                        }
                    val badges = firstEpisode?.let { buildMediaBadges(it) }

                    updateState {
                        VideoDetailsState.Content(
                            videoInfo = seriesInfo ?: intent.initialVideo,
                            seasons = seasons,
                            seasonEpisodes = seasonEpisodesMap,
                            focusedEpisode = firstEpisode,
                            mediaBadges = badges
                        )
                    }
                } else {
                    val movies = MovieMediaContainer(result).createVideos()
                    val videoInfo = movies.firstOrNull() ?: (intent.initialVideo as? VideoContentInfo)
                    val resumePos = videoInfo?.resumeOffset?.toLong() ?: 0L
                    val castList = videoInfo?.castInfo
                        ?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
                    val badges = videoInfo?.let { buildMediaBadges(it) }

                    val similarItems = try {
                        videoRepository.fetchSimilarItemsList(intent.itemId, Types.MOVIES)
                    } catch (ex: Exception) {
                        emptyList()
                    }

                    updateState {
                        VideoDetailsState.Content(
                            videoInfo = videoInfo,
                            resumePosition = resumePos,
                            similarItems = similarItems,
                            cast = castList,
                            mediaBadges = badges
                        )
                    }
                }
            } catch (ex: Exception) {
                val msg = ex.message ?: "Failed to load details"
                updateState { VideoDetailsState.Error(msg) }
                emitEffect(VideoDetailsEffect.ShowError(msg))
            }
        }
    }

    private fun buildMediaBadges(video: VideoContentInfo): MediaBadgeInfo {
        val effectiveAudio = video.audioCodec?.let { codec ->
            codecCapabilityResolver.resolveAudioSupport(listOf(codec)) ?: codec
        }
        val videoSupported = codecCapabilityResolver.isVideoSupported(video.videoCodec)
        val audioSupported = codecCapabilityResolver.isAudioSupported(listOf(video.audioCodec))
        return MediaBadgeInfo(
            contentRating = video.contentRating,
            videoCodec = video.videoCodec,
            videoResolution = video.videoResolution,
            aspectRatio = video.aspectRatio,
            audioCodec = effectiveAudio,
            audioChannels = video.audioChannels,
            isDirectPlay = videoSupported && audioSupported
        )
    }

    private fun playVideo(intent: VideoDetailsIntent.PlayVideo) {
        viewModelScope.launch {
            val pos = if (intent.resumeFromPosition) intent.video.resumeOffset.toLong() else 0L
            emitEffect(VideoDetailsEffect.PlayVideoEffect(intent.video, position = pos))
        }
    }

    private fun selectEpisode(intent: VideoDetailsIntent.SelectEpisode) {
        viewModelScope.launch {
            val pos = intent.episode.resumeOffset.toLong()
            emitEffect(VideoDetailsEffect.PlayVideoEffect(intent.episode, position = pos))
        }
    }

    private fun focusEpisode(intent: VideoDetailsIntent.FocusEpisode) {
        val current = currentState as? VideoDetailsState.Content ?: return
        val badges = buildMediaBadges(intent.episode)
        updateState { current.copy(focusedEpisode = intent.episode, mediaBadges = badges) }
    }

    private fun addToQueue(intent: VideoDetailsIntent.AddToQueue) {
        viewModelScope.launch {
            emitEffect(VideoDetailsEffect.AddedToQueueEffect(intent.video))
        }
    }

    private fun selectSeason(intent: VideoDetailsIntent.SelectSeason) {
        // Option to filter/focus season
    }

    private fun retry() {
        lastLoadIntent?.let { loadDetails(it) }
    }
}
