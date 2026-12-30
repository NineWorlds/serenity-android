package us.nineworlds.serenity.ui.details

import android.content.res.Resources
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import toothpick.Toothpick
import toothpick.config.Module
import us.nineworlds.serenity.common.annotations.InjectionConstants
import us.nineworlds.serenity.common.media.model.IDirectory
import us.nineworlds.serenity.common.media.model.IMediaContainer
import us.nineworlds.serenity.common.media.model.IVideo
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.core.model.SeriesContentInfo
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.core.repository.VideoRepository

/**
 * Task 2.1 — Contract unit tests for VideoDetailsViewModel / VideoDetailsContract (SPEC-004 Phase 2).
 * Pure JVM, MockK fakes (no annotations per TESTING.md).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VideoDetailsContractTest {

    private val videoRepository: VideoRepository = mockk()
    private val client: SerenityClient = mockk(relaxed = true) {
        every { baseURL() } returns "http://localhost:8096"
    }
    private val resources: Resources = mockk(relaxed = true)

    @Before
    fun setUp() {
        val module = Module().apply {
            bind(SerenityClient::class.java).toInstance(client)
            bind(Resources::class.java).toInstance(resources)
            bind(us.nineworlds.serenity.core.util.AndroidHelper::class.java).toInstance(mockk(relaxed = true))
        }
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE).installTestModules(module)
    }

    @After
    fun tearDown() {
        Toothpick.reset()
    }

    private fun video(id: String, resumePos: Int = 0): VideoContentInfo = mockk {
        every { id() } returns id
        every { getTitle() } returns "Movie $id"
        every { getBackgroundURL() } returns "http://bg/$id.jpg"
        every { getImageURL() } returns "http://poster/$id.jpg"
        every { resumeOffset } returns resumePos
        every { castInfo } returns "Actor A, Actor B"
    }

    private fun series(id: String, title: String): SeriesContentInfo = mockk {
        every { key } returns id
        every { getTitle() } returns title
        every { getImageURL() } returns "http://poster/$id.jpg"
    }

    private fun mockMovieContainer(key: String, title: String): IMediaContainer {
        val container = mockk<IMediaContainer>(relaxed = true)
        val videoMock = mockk<IVideo>(relaxed = true)
        every { videoMock.key } returns key
        every { videoMock.title } returns title
        every { videoMock.type } returns "movie"
        every { videoMock.viewOffset } returns 12000L
        every { container.videos } returns listOf(videoMock)
        every { container.mediaTagVersion } returns 1L
        return container
    }

    private fun mockSeriesContainer(key: String, title: String): IMediaContainer {
        val container = mockk<IMediaContainer>(relaxed = true)
        val dirMock = mockk<IDirectory>(relaxed = true)
        every { dirMock.key } returns key
        every { dirMock.ratingKey } returns key
        every { dirMock.title } returns title
        every { dirMock.leafCount } returns "10"
        every { dirMock.viewedLeafCount } returns "2"
        every { dirMock.rating } returns "8.0"
        every { container.size } returns 1
        every { container.mediaTagVersion } returns 1L
        every { container.directories } returns listOf(dirMock)
        return container
    }

    private fun TestScope.underTest(): MviPresenter<VideoDetailsIntent, VideoDetailsState, VideoDetailsEffect> = VideoDetailsViewModel(
        videoRepository = videoRepository,
        scope = backgroundScope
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
}
