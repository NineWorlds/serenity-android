package us.nineworlds.serenity.activity.browse

import android.content.SharedPreferences
import android.content.res.Resources
import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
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
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.repository.Result
import us.nineworlds.serenity.common.rest.SerenityClient
import us.nineworlds.serenity.core.menus.MenuItem
import us.nineworlds.serenity.core.model.CategoryInfo
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.core.model.impl.MenuMediaContainer
import us.nineworlds.serenity.core.repository.CategoryRepository
import us.nineworlds.serenity.events.MainMenuEvent

/**
 * Contract tests for BrowseViewModel / BrowseContract (SPEC-003 Phase 3 Task 3.1).
 * Pure JVM, MockK fakes (no annotations per TESTING.md).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BrowseContractTest {

    private val categoryRepository: CategoryRepository = mockk()
    private val client: SerenityClient = mockk {
        every { baseURL() } returns "http://localhost:8096"
    }
    private val resources: Resources = mockk {
        every { getQuantityString(any(), any()) } returns ""
        every { getString(any()) } returns ""
    }
    private val sharedPreferencesEditor: SharedPreferences.Editor = mockk {
        every { putString(any(), any()) } propertyType SharedPreferences.Editor::class answers { sharedPreferencesEditor }
        every { putBoolean(any(), any()) } propertyType SharedPreferences.Editor::class answers { sharedPreferencesEditor }
        every { apply() } returns Unit
    }
    private val sharedPreferences: SharedPreferences = mockk {
        every { getString(any(), any()) } returns null
        every { getBoolean(any(), any()) } returns false
        every { edit() } returns sharedPreferencesEditor
    }
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        val module = Module().apply {
            bind(SerenityClient::class.java).toInstance(client)
            bind(Resources::class.java).toInstance(resources)
            bind(SharedPreferences::class.java).toInstance(sharedPreferences)
        }
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE).installTestModules(module)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        Toothpick.reset()
    }

    private fun video(id: String): VideoContentInfo = mockk {
        every { id() } returns id
        every { getTitle() } returns "Movie $id"
        every { getBackgroundURL() } returns "http://bg/$id.jpg"
    }

    private fun TestScope.underTest(): MviPresenter<BrowseIntent, BrowseState, BrowseEffect> = BrowseViewModel(
        categoryRepository = categoryRepository
    )

    private fun mockMainMenuEvent(): MainMenuEvent {
        val event = mockk<MainMenuEvent>()
        val container = mockk<us.nineworlds.serenity.common.media.model.IMediaContainer>()
        val directory = mockk<us.nineworlds.serenity.common.media.model.IDirectory>()
        every { directory.key } returns "1"
        every { directory.title } returns "Movies"
        every { directory.type } returns "movie"
        every { container.directories } returns listOf(directory)
        every { event.mediaContainer } returns container
        return event
    }

    @Test
    fun `categories loaded leads to rows listed state`() = runTest {
        val menuEvent = mockMainMenuEvent()
        val categoryInfo = CategoryInfo().apply { category = "Action" }
        val items = listOf(video("101"))

        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(listOf(categoryInfo))
        coEvery { categoryRepository.fetchItemsByCategory("Action", "1", any(), any(), any()) } returns Result.Success(items)

        val underTest = underTest()
        runCurrent()
        advanceUntilIdle()

        val state = underTest.state.value as BrowseState.Content
        assertThat(state.rows.size).isEqualTo(1)
        assertThat(state.rows[0].category.category).isEqualTo("Action")
        assertThat(state.rows[0].items).isEqualTo(items)
    }

    @Test
    fun `row focused emits hero metadata selected effect`() = runTest {
        val menuEvent = mockMainMenuEvent()
        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(emptyList())

        val underTest = underTest()
        runCurrent()
        advanceUntilIdle()

        val videoItem = video("42")
        underTest.effect.test {
            underTest.processIntent(BrowseIntent.FocusItem(videoItem))
            advanceUntilIdle()
            val effect = awaitItem()
            assertThat(effect).isInstanceOf(BrowseEffect.HeroMetadataSelected::class)
            assertThat((effect as BrowseEffect.HeroMetadataSelected).item).isEqualTo(videoItem)
        }

        val state = underTest.state.value as BrowseState.Content
        assertThat(state.focusedItem).isEqualTo(videoItem)
    }

    @Test
    fun `item selected emits navigate to detail effect`() = runTest {
        val menuEvent = mockMainMenuEvent()
        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(emptyList())

        val underTest = underTest()
        runCurrent()
        advanceUntilIdle()

        val videoItem = video("99")
        underTest.effect.test {
            underTest.processIntent(BrowseIntent.SelectItem(videoItem))
            advanceUntilIdle()
            val effect = awaitItem()
            assertThat(effect).isInstanceOf(BrowseEffect.NavigateToDetail::class)
            assertThat((effect as BrowseEffect.NavigateToDetail).item).isEqualTo(videoItem)
        }
    }

    @Test
    fun `repository failure emits error state and retry re-triggers loading`() = runTest {
        val failure = RuntimeException("Network down")
        coEvery { categoryRepository.loadMainMenu() } returns Result.Error(failure)

        val underTest = underTest()
        runCurrent()
        advanceUntilIdle()

        assertThat(underTest.state.value).isInstanceOf(BrowseState.Error::class)

        // Retry
        val menuEvent = mockMainMenuEvent()
        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(emptyList())

        underTest.processIntent(BrowseIntent.Retry)
        runCurrent()
        advanceUntilIdle()

        assertThat(underTest.state.value).isInstanceOf(BrowseState.Content::class)
    }

    @Test
    fun `switching menu item replaces stale focusedItem with first item of newly loaded section`() = runTest {
        val menuEvent = mockMainMenuEvent()
        val tvCategory = CategoryInfo().apply { category = "all" }
        val movieCategory = CategoryInfo().apply { category = "all" }
        val tvShow = video("tv-1")
        val movie = video("movie-1")

        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(listOf(movieCategory))
        coEvery { categoryRepository.fetchItemsByCategory("all", "1", "movie", any(), any()) } returns Result.Success(listOf(movie))
        coEvery { categoryRepository.retrieveCategories("2") } returns Result.Success(listOf(tvCategory))
        coEvery { categoryRepository.fetchItemsByCategory("all", "2", "tvshows", any(), any()) } returns Result.Success(listOf(tvShow))

        val underTest = underTest()
        runCurrent()
        advanceUntilIdle()

        val moviesMenuItem = (underTest.state.value as BrowseState.Content).menuItems.first { it.type == "movie" }
        val tvMenuItem = us.nineworlds.serenity.core.menus.MenuItem().apply {
            section = "2"
            title = "TV Shows"
            type = "tvshows"
        }

        // Switch to TV shows and focus a TV show
        underTest.processIntent(BrowseIntent.SelectMenuItem(tvMenuItem))
        advanceUntilIdle()
        underTest.processIntent(BrowseIntent.FocusItem(tvShow))
        advanceUntilIdle()
        assertThat((underTest.state.value as BrowseState.Content).focusedItem).isEqualTo(tvShow)

        // Switch back to Movies without navigating down into a row
        underTest.processIntent(BrowseIntent.SelectMenuItem(moviesMenuItem))
        runCurrent()
        advanceUntilIdle()

        val afterSwitch = underTest.state.value as BrowseState.Content
        assertThat(afterSwitch.focusedItem).isEqualTo(movie)
    }

    @Test
    fun `selecting settings menu item emits NavigateToSettings and preserves browse rows`() = runTest {
        val menuEvent = mockMainMenuEvent()
        val movieCategory = CategoryInfo().apply { category = "all" }
        val movie = video("movie-1")

        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(listOf(movieCategory))
        coEvery { categoryRepository.fetchItemsByCategory("all", "1", "movie", any(), any()) } returns Result.Success(listOf(movie))

        val underTest = underTest()
        runCurrent()
        advanceUntilIdle()

        val initialContent = underTest.state.value as BrowseState.Content
        val settingsMenuItem = initialContent.menuItems.first { it.type == "settings" }

        underTest.effect.test {
            underTest.processIntent(BrowseIntent.SelectMenuItem(settingsMenuItem))
            advanceUntilIdle()
            val effect = awaitItem()
            assertThat(effect).isEqualTo(BrowseEffect.NavigateToSettings)
            cancelAndIgnoreRemainingEvents()
        }

        val afterSettings = underTest.state.value as BrowseState.Content
        assertThat(afterSettings.rows).isEqualTo(initialContent.rows)
        assertThat(afterSettings.selectedMenuItem).isEqualTo(initialContent.selectedMenuItem)
    }

    @Test
    fun `selecting search menu item emits NavigateToSearch and preserves browse rows`() = runTest {
        val menuEvent = mockMainMenuEvent()
        val movieCategory = CategoryInfo().apply { category = "all" }
        val movie = video("movie-1")

        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(listOf(movieCategory))
        coEvery { categoryRepository.fetchItemsByCategory("all", "1", "movie", any(), any()) } returns Result.Success(listOf(movie))

        val underTest = underTest()
        runCurrent()
        advanceUntilIdle()

        val initialContent = underTest.state.value as BrowseState.Content
        val searchMenuItem = initialContent.menuItems.first { it.type == "search" }

        underTest.effect.test {
            underTest.processIntent(BrowseIntent.SelectMenuItem(searchMenuItem))
            advanceUntilIdle()
            val effect = awaitItem()
            assertThat(effect).isEqualTo(BrowseEffect.NavigateToSearch)
            cancelAndIgnoreRemainingEvents()
        }

        val afterSearch = underTest.state.value as BrowseState.Content
        assertThat(afterSearch.rows).isEqualTo(initialContent.rows)
        assertThat(afterSearch.selectedMenuItem).isEqualTo(initialContent.selectedMenuItem)
    }

    @Test
    fun `initial category load emits isLoadingRows true then false once rows populate`() = runTest {
        val menuEvent = mockMainMenuEvent()
        val categoryInfo = CategoryInfo().apply { category = "all" }
        val movie = video("movie-1")

        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(listOf(categoryInfo))
        coEvery { categoryRepository.fetchItemsByCategory("all", "1", "movie", any(), any()) } returns Result.Success(listOf(movie))

        val underTest = underTest()
        underTest.state.test {
            assertThat(awaitItem()).isEqualTo(BrowseState.Loading)

            val loadingRowsState = awaitItem() as BrowseState.Content
            assertThat(loadingRowsState.isLoadingRows).isTrue()
            assertThat(loadingRowsState.rows).isEqualTo(emptyList())
            assertThat(loadingRowsState.focusedItem).isNull()

            val loadedState = awaitItem() as BrowseState.Content
            assertThat(loadedState.isLoadingRows).isFalse()
            assertThat(loadedState.rows.size).isEqualTo(1)
            assertThat(loadedState.focusedItem).isEqualTo(movie)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `switching menu item emits isLoadingRows true then false after error`() = runTest {
        val menuEvent = mockMainMenuEvent()
        val movieCategory = CategoryInfo().apply { category = "all" }
        val movie = video("movie-1")

        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(listOf(movieCategory))
        coEvery { categoryRepository.fetchItemsByCategory("all", "1", "movie", any(), any()) } returns Result.Success(listOf(movie))
        coEvery { categoryRepository.retrieveCategories("2") } returns Result.Error(RuntimeException("Network error"))

        val underTest = underTest()
        runCurrent()
        advanceUntilIdle()

        val tvMenuItem = MenuItem().apply {
            title = "TV Shows"
            type = "tvshows"
            section = "2"
        }

        underTest.state.test {
            val initial = awaitItem() as BrowseState.Content
            assertThat(initial.isLoadingRows).isFalse()

            underTest.processIntent(BrowseIntent.SelectMenuItem(tvMenuItem))

            val switchingState = awaitItem() as BrowseState.Content
            assertThat(switchingState.isLoadingRows).isTrue()
            assertThat(switchingState.selectedMenuItem).isEqualTo(tvMenuItem)
            assertThat(switchingState.focusedItem).isNull()

            val errorClearedState = awaitItem() as BrowseState.Content
            assertThat(errorClearedState.isLoadingRows).isFalse()

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `spinner stops as soon as first category row arrives while remaining rows stream in`() = runTest {
        val menuEvent = mockMainMenuEvent()
        val firstCategory = CategoryInfo().apply { category = "all" }
        val secondCategory = CategoryInfo().apply { category = "recentlyAdded" }
        val movie1 = video("movie-1")
        val movie2 = video("movie-2")

        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(listOf(firstCategory, secondCategory))
        coEvery { categoryRepository.fetchItemsByCategory("all", "1", "movie", any(), any()) } returns Result.Success(listOf(movie1))
        coEvery { categoryRepository.fetchItemsByCategory("recentlyAdded", "1", "movie", any(), any()) } returns Result.Success(listOf(movie2))

        val underTest = underTest()
        underTest.state.test {
            assertThat(awaitItem()).isEqualTo(BrowseState.Loading)

            val loadingState = awaitItem() as BrowseState.Content
            assertThat(loadingState.isLoadingRows).isTrue()
            assertThat(loadingState.rows).isEqualTo(emptyList())

            val firstRowState = awaitItem() as BrowseState.Content
            assertThat(firstRowState.isLoadingRows).isFalse()
            assertThat(firstRowState.rows.size).isEqualTo(1)
            assertThat(firstRowState.rows[0].category.category).isEqualTo("recentlyAdded")
            assertThat(firstRowState.focusedItem).isEqualTo(movie2)

            val secondRowState = awaitItem() as BrowseState.Content
            assertThat(secondRowState.isLoadingRows).isFalse()
            assertThat(secondRowState.rows.size).isEqualTo(2)
            assertThat(secondRowState.rows[1].category.category).isEqualTo("all")
            assertThat(secondRowState.focusedItem).isEqualTo(movie2)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `initial fetch requests page of 10 and LoadMoreCategory appends next page`() = runTest {
        val menuEvent = mockMainMenuEvent()
        val allCategory = CategoryInfo().apply { category = "all" }
        val firstPage = (1..10).map { video("movie-$it") }
        val secondPage = (11..14).map { video("movie-$it") }

        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(listOf(allCategory))
        coEvery { categoryRepository.fetchItemsByCategory("all", "1", "movie", 0, 10) } returns Result.Success(firstPage)
        coEvery { categoryRepository.fetchItemsByCategory("all", "1", "movie", 10, 10) } returns Result.Success(secondPage)

        val underTest = underTest()
        underTest.state.test {
            assertThat(awaitItem()).isEqualTo(BrowseState.Loading)
            assertThat((awaitItem() as BrowseState.Content).isLoadingRows).isTrue()

            val firstPageState = awaitItem() as BrowseState.Content
            assertThat(firstPageState.rows[0].items.size).isEqualTo(10)
            assertThat(firstPageState.rows[0].hasMore).isTrue()
            assertThat(firstPageState.rows[0].isLoadingMore).isFalse()

            underTest.processIntent(BrowseIntent.LoadMoreCategory("all"))

            val loadingMoreState = awaitItem() as BrowseState.Content
            assertThat(loadingMoreState.rows[0].isLoadingMore).isTrue()

            val secondPageState = awaitItem() as BrowseState.Content
            assertThat(secondPageState.rows[0].items.size).isEqualTo(14)
            assertThat(secondPageState.rows[0].hasMore).isFalse()
            assertThat(secondPageState.rows[0].isLoadingMore).isFalse()

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `categories are ordered On Deck, Recently Added, All, then remaining categories`() = runTest {
        val menuEvent = mockMainMenuEvent()
        val categories = listOf(
            CategoryInfo().apply { category = "all" },
            CategoryInfo().apply { category = "Comedy" },
            CategoryInfo().apply { category = "recentlyAdded" },
            CategoryInfo().apply { category = "Action" },
            CategoryInfo().apply { category = "ondeck" },
        )
        val item = video("movie-1")

        coEvery { categoryRepository.loadMainMenu() } returns Result.Success(menuEvent)
        coEvery { categoryRepository.retrieveCategories("1") } returns Result.Success(categories)
        coEvery { categoryRepository.fetchItemsByCategory(any(), "1", "movie", any(), any()) } returns Result.Success(listOf(item))

        val underTest = underTest()
        runCurrent()
        advanceUntilIdle()

        val state = underTest.state.value as BrowseState.Content
        assertThat(state.rows.map { it.category.category })
            .isEqualTo(listOf("ondeck", "recentlyAdded", "all", "Comedy", "Action"))
    }
}
