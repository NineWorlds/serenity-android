package us.nineworlds.serenity.core.repository

import android.content.res.Resources
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.mockk.clearAllMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import toothpick.config.Module
import us.nineworlds.serenity.common.media.model.IMediaContainer
import us.nineworlds.serenity.common.media.model.IVideo
import us.nineworlds.serenity.common.repository.Result
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.common.rest.Types
import us.nineworlds.serenity.core.model.impl.EpisodePosterInfo
import us.nineworlds.serenity.test.InjectingTest

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryRepositoryTest : InjectingTest() {

    private val mockClient = mockk<SerenityClient>(relaxed = true)
    private val mockMediaContainer = mockk<IMediaContainer>(relaxed = true)

    private lateinit var repository: CategoryRepository

    @Before
    override fun setUp() {
        super.setUp()
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repository = CategoryRepository(mockClient)
    }

    @After
    fun tearDown() {
        clearAllMocks()
        Dispatchers.resetMain()
    }

    override fun installTestModules() {
        scope.installModules(TestModule())
    }

    inner class TestModule : Module() {
        init {
            bind(SerenityClient::class.java).toInstance(mockClient)
            bind(Resources::class.java).toInstance(mockk(relaxed = true))
            bind(us.nineworlds.serenity.core.util.AndroidHelper::class.java).toInstance(mockk(relaxed = true))
        }
    }

    @Test
    fun `fetchItemsByCategory calls client with paging parameters`() = runTest {
        val categoryId = "cat1"
        val itemId = "item1"
        val type = "movies"
        val startIndex = 0
        val limit = 30

        coEvery { mockClient.retrieveItemByIdCategory(itemId, categoryId, Types.MOVIES, startIndex, limit) } returns mockMediaContainer

        val result = repository.fetchItemsByCategory(categoryId, itemId, type, startIndex, limit)

        assertThat(result).isInstanceOf(Result.Success::class)
        coVerify { mockClient.retrieveItemByIdCategory(itemId, categoryId, Types.MOVIES, startIndex, limit) }
    }

    @Test
    fun `fetchItemsByCategory maps tvshows correctly`() = runTest {
        val categoryId = "cat1"
        val itemId = "item1"
        val type = "tvshows"
        val startIndex = 30
        val limit = 15

        coEvery { mockClient.retrieveItemByIdCategory(itemId, categoryId, Types.SERIES, startIndex, limit) } returns mockMediaContainer

        val result = repository.fetchItemsByCategory(categoryId, itemId, type, startIndex, limit)

        assertThat(result).isInstanceOf(Result.Success::class)
        coVerify { mockClient.retrieveItemByIdCategory(itemId, categoryId, Types.SERIES, startIndex, limit) }
    }

    @Test
    fun `fetchItemsByCategory uses EpisodeMediaContainer for tvshows ondeck`() = runTest {
        every { mockClient.baseURL() } returns "http://emby:8096/"
        val episodeVideo = mockk<IVideo>(relaxed = true) {
            every { key } returns "ep-1"
            every { title } returns "The Homecoming"
            every { type } returns "Episode"
            every { seriesName } returns "Star Trek: Deep Space Nine"
            every { season } returns "2"
            every { episode } returns "1"
            every { thumbNailImageKey } returns "/emby/Items/ep-1/Images/Primary"
            every { backgroundImageKey } returns "/emby/Items/series-ds9/Images/Backdrop"
            every { medias } returns emptyList()
        }
        val container = mockk<IMediaContainer>(relaxed = true) {
            every { videos } returns listOf(episodeVideo)
        }
        coEvery { mockClient.retrieveItemByIdCategory("item1", "ondeck", Types.SERIES, 0, null) } returns container

        val result = repository.fetchItemsByCategory("ondeck", "item1", "tvshows")

        val items = (result as Result.Success).data
        assertThat(items.first()).isInstanceOf(EpisodePosterInfo::class)
        assertThat(items.first().getType()).isEqualTo(Types.EPISODE)
        assertThat(items.first().seriesName).isEqualTo("Star Trek: Deep Space Nine")
        assertThat(items.first().seasonNumber).isEqualTo(2)
        assertThat(items.first().episodeNumber).isEqualTo(1)
    }
}
