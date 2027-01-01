package us.nineworlds.serenity.activity.videodetails

import android.content.res.Resources
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import toothpick.Toothpick
import toothpick.config.Module
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.common.media.model.IMediaContainer
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.core.model.SeriesContentInfo
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.core.repository.VideoRepository
import us.nineworlds.serenity.test.fakes.FakeDirectory
import us.nineworlds.serenity.test.fakes.FakeMediaContainer
import us.nineworlds.serenity.test.fakes.FakeVideo

/**
 * Task 2.1 — Contract unit tests for VideoDetailsViewModel / VideoDetailsContract (SPEC-004 Phase 2).
 * Pure JVM, MockK fakes (no annotations per TESTING.md).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VideoDetailsContractTest {

    private val videoRepository: VideoRepository = mockk()
    private val client: SerenityClient = mockk {
        every { baseURL() } returns "http://localhost:8096"
    }
    private val resources: Resources = mockk {
        every { getString(any()) } returns ""
        every { getString(any(), any()) } returns ""
        every { getQuantityString(any(), any()) } returns ""
        every { getQuantityString(any(), any(), any()) } returns ""
    }

    private val testDispatcher = StandardTestDispatcher()

    private val androidHelper: us.nineworlds.serenity.core.util.AndroidHelper = mockk {
        every { isAndroidTV() } returns true
        every { isAmazonFireTV() } returns false
        every { enableTunneling() } returns false
        every { buildNumber() } returns 30
    }

    private val codecCapabilityResolver: us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver = mockk {
        every { isVideoSupported(any()) } returns true
        every { isAudioSupported(any()) } returns true
        every { resolveAudioSupport(any()) } returns "aac"
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val module = Module().apply {
            bind(SerenityClient::class.java).toInstance(client)
            bind(Resources::class.java).toInstance(resources)
            bind(us.nineworlds.serenity.core.util.AndroidHelper::class.java).toInstance(androidHelper)
            bind(us.nineworlds.serenity.domain.repository.DeviceCodecCapabilityResolver::class.java)
                .toInstance(codecCapabilityResolver)
        }
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE).installTestModules(module)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        Toothpick.reset()
    }

    private fun video(id: String, resumePos: Int = 0): VideoContentInfo = mockk {
        every { id() } returns id
        every { getTitle() } returns "Movie $id"
        every { getBackgroundURL() } returns "http://bg/$id.jpg"
        every { getImageURL() } returns "http://poster/$id.jpg"
        every { resumeOffset } returns resumePos
        every { castInfo } returns "Actor A, Actor B"
        every { audioCodec } returns "aac"
        every { videoCodec } returns "h264"
        every { contentRating } returns "PG"
        every { videoResolution } returns "1080"
        every { aspectRatio } returns "1.78"
        every { audioChannels } returns "2"
    }

    private fun series(id: String, title: String): SeriesContentInfo = mockk {
        every { key } returns id
        every { getTitle() } returns title
        every { getImageURL() } returns "http://poster/$id.jpg"
    }

    private fun mockMovieContainer(key: String, title: String): IMediaContainer {
        val container = FakeMediaContainer(
            size = 1,
            mediaTagVersion = 1L
        )
        container.videos = mutableListOf(
            FakeVideo(
                key = key,
                title = title,
                type = "movie",
                summary = "A test movie summary",
                viewOffset = 12000L,
                duration = 1800000L,
                rating = 8.0,
                year = "2021",
                contentRating = "PG-13",
                thumbNailImageKey = "/poster.jpg"
            )
        )
        return container
    }

    private fun mockSeriesContainer(key: String, title: String): IMediaContainer {
        val container = FakeMediaContainer(
            size = 1,
            mediaTagVersion = 1L
        )
        container.directories = mutableListOf(
            FakeDirectory(
                key = key,
                ratingKey = key,
                title = title,
                type = "show",
                leafCount = "10",
                viewedLeafCount = "2",
                rating = "8.0"
            )
        )
        return container
    }

    private fun TestScope.underTest(): MviPresenter<VideoDetailsIntent, VideoDetailsState, VideoDetailsEffect> = VideoDetailsViewModel(
        videoRepository = videoRepository,
        codecCapabilityResolver = codecCapabilityResolver
    )

    @Test
    fun `loadDetails for movie sets Content state with poster backdrop and cast metadata`() = runTest {
        val videoItem = video("101", resumePos = 12000)
        val container = mockMovieContainer("101", "Movie 101")

        coEvery { videoRepository.fetchItemById("101") } returns container
        coEvery { videoRepository.fetchSimilarItemsList("101", any()) } returns listOf(video("102"))

        val underTest = underTest()
        underTest.processIntent(VideoDetailsIntent.LoadDetails(itemId = "101", itemType = "movies", initialVideo = videoItem))
        runCurrent()
        advanceUntilIdle()

        val state = underTest.state.value
        assertThat(state).isInstanceOf(VideoDetailsState.Content::class)
        val content = state as VideoDetailsState.Content
        assertThat(content.resumePosition).isEqualTo(12000L)
        assertThat(content.similarItems.size).isEqualTo(1)
    }

    @Test
    fun `loadDetails for tvshows loads seasons and episode lists`() = runTest {
        val seriesItem = series("s1", "Season 1")
        val episodeItem = video("e1")
        val seriesContainer = mockSeriesContainer("show1", "Show 1")
        val seasonContainer = mockSeriesContainer("s1", "Season 1")

        coEvery { videoRepository.fetchItemById("show1") } returns seriesContainer
        coEvery { videoRepository.fetchSeasons("show1") } returns seasonContainer
        coEvery { videoRepository.fetchEpisodes("s1", any(), any()) } returns listOf(episodeItem)

        val underTest = underTest()
        underTest.processIntent(VideoDetailsIntent.LoadDetails(itemId = "show1", itemType = "tvshows"))
        runCurrent()
        advanceUntilIdle()

        val state = underTest.state.value
        assertThat(state).isInstanceOf(VideoDetailsState.Content::class)
        val content = state as VideoDetailsState.Content
        assertThat(content.seasons.size).isEqualTo(1)
        assertThat(content.seasonEpisodes["Season 1"]).isEqualTo(listOf(episodeItem))
    }

    @Test
    fun `playVideo intent emits PlayVideoEffect carrying resume position`() = runTest {
        val videoItem = video("201", resumePos = 45000)
        val underTest = underTest()

        underTest.effect.test {
            underTest.processIntent(VideoDetailsIntent.PlayVideo(videoItem, resumeFromPosition = true))
            advanceUntilIdle()

            val effect = awaitItem()
            assertThat(effect).isInstanceOf(VideoDetailsEffect.PlayVideoEffect::class)
            val playEffect = effect as VideoDetailsEffect.PlayVideoEffect
            assertThat(playEffect.video).isEqualTo(videoItem)
            assertThat(playEffect.position).isEqualTo(45000L)
        }
    }

    @Test
    fun `episodeSelected intent emits PlayVideoEffect`() = runTest {
        val episodeItem = video("e10")
        val underTest = underTest()

        underTest.effect.test {
            underTest.processIntent(VideoDetailsIntent.SelectEpisode(episodeItem))
            advanceUntilIdle()

            val effect = awaitItem()
            assertThat(effect).isInstanceOf(VideoDetailsEffect.PlayVideoEffect::class)
            val playEffect = effect as VideoDetailsEffect.PlayVideoEffect
            assertThat(playEffect.video).isEqualTo(episodeItem)
        }
    }

    @Test
    fun `addToQueue intent emits AddedToQueueEffect`() = runTest {
        val videoItem = video("301")
        val underTest = underTest()

        underTest.effect.test {
            underTest.processIntent(VideoDetailsIntent.AddToQueue(videoItem))
            advanceUntilIdle()

            val effect = awaitItem()
            assertThat(effect).isInstanceOf(VideoDetailsEffect.AddedToQueueEffect::class)
            assertThat((effect as VideoDetailsEffect.AddedToQueueEffect).video).isEqualTo(videoItem)
        }
    }

    @Test
    fun `loadDetails with SERIES itemType loads series info, seasons, and episodes`() = runTest {
        val seriesContainer = mockSeriesContainer("s99", "The Boys")
        val seasonsContainer = mockSeriesContainer("season-1", "Season 1")
        val episodeItem = video("ep-1")

        coEvery { videoRepository.fetchItemById("s99") } returns seriesContainer
        coEvery { videoRepository.fetchSeasons("s99") } returns seasonsContainer
        coEvery { videoRepository.fetchEpisodes("season-1") } returns listOf(episodeItem)

        val underTest = underTest()
        underTest.processIntent(VideoDetailsIntent.LoadDetails(itemId = "s99", itemType = "SERIES"))
        runCurrent()
        advanceUntilIdle()

        val state = underTest.state.value as VideoDetailsState.Content
        assertThat(state.videoInfo?.getTitle()).isEqualTo("The Boys")
        assertThat(state.seasons.size).isEqualTo(1)
        assertThat(state.seasonEpisodes["Season 1"]).isEqualTo(listOf(episodeItem))
    }

    @Test
    fun `series load defaults focusedEpisode to first episode and FocusEpisode updates it`() = runTest {
        val seriesContainer = mockSeriesContainer("s99", "The Boys")
        val seasonsContainer = mockSeriesContainer("season-1", "Season 1")
        val ep1 = video("ep-1")
        val ep2 = video("ep-2")

        coEvery { videoRepository.fetchItemById("s99") } returns seriesContainer
        coEvery { videoRepository.fetchSeasons("s99") } returns seasonsContainer
        coEvery { videoRepository.fetchEpisodes("season-1") } returns listOf(ep1, ep2)

        val underTest = underTest()
        underTest.processIntent(VideoDetailsIntent.LoadDetails(itemId = "s99", itemType = "tvshows"))
        runCurrent()
        advanceUntilIdle()

        assertThat((underTest.state.value as VideoDetailsState.Content).focusedEpisode).isEqualTo(ep1)

        underTest.processIntent(VideoDetailsIntent.FocusEpisode(ep2))
        runCurrent()

        assertThat((underTest.state.value as VideoDetailsState.Content).focusedEpisode).isEqualTo(ep2)
    }

    @Test
    fun `MediaBadgeInfo model holds media format and content rating metadata`() {
        val badgeInfo = MediaBadgeInfo(
            contentRating = "PG-13",
            videoCodec = "hevc",
            videoResolution = "1080",
            aspectRatio = "1.78",
            audioCodec = "aac",
            audioChannels = "6",
            isDirectPlay = true
        )
        val content = VideoDetailsState.Content(mediaBadges = badgeInfo)

        assertThat(content.mediaBadges?.contentRating).isEqualTo("PG-13")
        assertThat(content.mediaBadges?.videoCodec).isEqualTo("hevc")
        assertThat(content.mediaBadges?.videoResolution).isEqualTo("1080")
        assertThat(content.mediaBadges?.aspectRatio).isEqualTo("1.78")
        assertThat(content.mediaBadges?.audioCodec).isEqualTo("aac")
        assertThat(content.mediaBadges?.audioChannels).isEqualTo("6")
        assertThat(content.mediaBadges?.isDirectPlay).isEqualTo(true)
    }

    @Test
    fun `loadDetails for movie computes device-aware MediaBadgeInfo with resolved audio fallback`() = runTest {
        val movieItem = video("105")
        every { movieItem.videoCodec } returns "hevc"
        every { movieItem.audioCodec } returns "truehd"
        every { movieItem.contentRating } returns "PG-13"

        every { codecCapabilityResolver.resolveAudioSupport(listOf("truehd")) } returns "aac"
        every { codecCapabilityResolver.isAudioSupported(listOf("truehd")) } returns true
        every { codecCapabilityResolver.isVideoSupported("hevc") } returns true

        val fakeMedia: us.nineworlds.serenity.common.media.model.IMedia = mockk {
            every { videoCodec } returns "hevc"
            every { audioCodec } returns "truehd"
            every { videoResolution } returns "1080"
            every { aspectRatio } returns "1.78"
            every { audioChannels } returns "6"
            every { container } returns "mkv"
            every { videoPart } returns null
        }
        val fakeVideo = FakeVideo(
            key = "105",
            title = "HEVC Movie",
            type = "movie",
            contentRating = "PG-13"
        ).apply {
            mediaList = mutableListOf(fakeMedia)
        }
        val container = FakeMediaContainer(size = 1, mediaTagVersion = 1L).apply {
            videos = mutableListOf(fakeVideo)
        }
        coEvery { videoRepository.fetchItemById("105") } returns container
        coEvery { videoRepository.fetchSimilarItemsList("105", any()) } returns emptyList()

        val underTest = underTest()
        underTest.processIntent(VideoDetailsIntent.LoadDetails(itemId = "105", itemType = "movies", initialVideo = movieItem))
        runCurrent()
        advanceUntilIdle()

        val state = underTest.state.value as VideoDetailsState.Content
        val badges = state.mediaBadges
        assertThat(badges?.contentRating).isEqualTo("PG-13")
        assertThat(badges?.videoCodec).isEqualTo("hevc")
        assertThat(badges?.audioCodec).isEqualTo("aac")
        assertThat(badges?.isDirectPlay).isEqualTo(true)
    }

    @Test
    fun `FocusEpisode updates mediaBadges to reflect focused episode effective audio video format`() = runTest {
        val seriesContainer = mockSeriesContainer("s99", "The Boys")
        val seasonsContainer = mockSeriesContainer("season-1", "Season 1")
        val ep1 = video("ep-1")
        val ep2 = video("ep-2")
        every { ep2.videoCodec } returns "av1"
        every { ep2.audioCodec } returns "flac"
        every { ep2.contentRating } returns "TV-MA"
        every { ep2.videoResolution } returns "2160"
        every { ep2.aspectRatio } returns "1.78"
        every { ep2.audioChannels } returns "6"

        coEvery { videoRepository.fetchItemById("s99") } returns seriesContainer
        coEvery { videoRepository.fetchSeasons("s99") } returns seasonsContainer
        coEvery { videoRepository.fetchEpisodes("season-1") } returns listOf(ep1, ep2)

        val underTest = underTest()
        underTest.processIntent(VideoDetailsIntent.LoadDetails(itemId = "s99", itemType = "tvshows"))
        runCurrent()
        advanceUntilIdle()

        underTest.processIntent(VideoDetailsIntent.FocusEpisode(ep2))
        runCurrent()

        val state = underTest.state.value as VideoDetailsState.Content
        assertThat(state.focusedEpisode).isEqualTo(ep2)
        val badges = state.mediaBadges
        assertThat(badges?.contentRating).isEqualTo("TV-MA")
        assertThat(badges?.videoCodec).isEqualTo("av1")
    }
}
