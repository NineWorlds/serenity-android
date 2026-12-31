package us.nineworlds.serenity.activity.search

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.repository.Result
import us.nineworlds.serenity.core.model.VideoContentInfo
import us.nineworlds.serenity.core.repository.SearchRepository

/**
 * RED contract tests for the Search MVI state machine (SPEC-003 Phase 2,
 * Slice 1). Pure JVM; the repository and result models are MockK fakes (no
 * annotations, per TESTING.md); the ViewModel scope is the TestScope's
 * backgroundScope so repository collection runs on the test scheduler
 * deterministically.
 *
 * Behaviors under test (spec §4.1#2):
 *  1. query  -> debounced search -> results state
 *  2. query  -> no results       -> NoResults state
 *  3. query  -> repo failure     -> ErrorMessage effect
 *  4. select -> item             -> NavigateToDetail effect
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchContractTest {

    private val searchRepository: SearchRepository = mockk()
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun movie(id: String): VideoContentInfo = mockk {
        every { getTitle() } returns "Movie $id"
        every { getImageURL() } returns "http://img/$id.jpg"
    }

    private fun TestScope.underTest(): MviPresenter<SearchIntent, SearchState, SearchEffect> = SearchViewModel(
        searchRepository = searchRepository
    )

    @Test
    fun `query emits debounced results state`() = runTest {
        val results = listOf(movie("1"), movie("2"))
        coEvery { searchRepository.search("bat") } returns Result.Success(results)
        val underTest = underTest()
        runCurrent()

        underTest.processIntent(SearchIntent.Query("bat"))
        advanceTimeBy(SEARCH_DEBOUNCE_MS - 1) // debounce window not yet elapsed
        coVerify(exactly = 0) { searchRepository.search(any()) }

        advanceTimeBy(SEARCH_DEBOUNCE_MS)
        runCurrent()

        val ready = underTest.state.value as SearchState.Results
        assertThat(ready.items).isEqualTo(results)
    }

    @Test
    fun `empty results emit NoResults state`() = runTest {
        coEvery { searchRepository.search("nothing") } returns Result.Success(emptyList())
        val underTest = underTest()
        runCurrent()

        underTest.processIntent(SearchIntent.Query("nothing"))
        advanceTimeBy(SEARCH_DEBOUNCE_MS)
        runCurrent()

        assertThat(underTest.state.value).isInstanceOf(SearchState.NoResults::class)
    }

    @Test
    fun `repository failure emits ErrorMessage effect`() = runTest {
        val failure = RuntimeException("server unreachable")
        coEvery { searchRepository.search("bad") } returns Result.Error(failure)
        val underTest = underTest()
        runCurrent()

        underTest.effect.test {
            underTest.processIntent(SearchIntent.Query("bad"))
            advanceUntilIdle()
            val effect = awaitItem()
            assertThat(effect).isInstanceOf(SearchEffect.ErrorMessage::class)
        }
        assertThat(underTest.state.value).isInstanceOf(SearchState.NoResults::class)
    }

    @Test
    fun `selecting a result emits NavigateToDetail effect`() = runTest {
        val results = listOf(movie("42"))
        coEvery { searchRepository.search("find") } returns Result.Success(results)
        val underTest = underTest()
        runCurrent()
        underTest.processIntent(SearchIntent.Query("find"))
        advanceTimeBy(SEARCH_DEBOUNCE_MS)
        runCurrent()

        underTest.effect.test {
            underTest.processIntent(SearchIntent.Select(0))
            advanceUntilIdle()
            val effect = awaitItem()
            assertThat(effect).isInstanceOf(SearchEffect.NavigateToDetail::class)
            val navigation = effect as SearchEffect.NavigateToDetail
            assertThat(navigation.item).isEqualTo(results[0])
        }
    }

    @Test
    fun `blank query resets state to Idle`() = runTest {
        coEvery { searchRepository.search("nothing") } returns Result.Success(emptyList())
        val underTest = underTest()
        runCurrent()

        underTest.processIntent(SearchIntent.Query("nothing"))
        advanceTimeBy(SEARCH_DEBOUNCE_MS)
        runCurrent()
        assertThat(underTest.state.value).isInstanceOf(SearchState.NoResults::class)

        underTest.processIntent(SearchIntent.Query(""))
        advanceTimeBy(SEARCH_DEBOUNCE_MS)
        runCurrent()
        assertThat(underTest.state.value).isInstanceOf(SearchState.Idle::class)
    }

    @Test
    fun `submit intent executes search immediately without waiting for debounce`() = runTest {
        val results = listOf(movie("7"))
        coEvery { searchRepository.search("amigos") } returns Result.Success(results)
        val underTest = underTest()
        runCurrent()

        underTest.processIntent(SearchIntent.Submit("amigos"))
        runCurrent()

        val ready = underTest.state.value as SearchState.Results
        assertThat(ready.items).isEqualTo(results)
    }
}
