package us.nineworlds.serenity.common.mvi

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.coroutines.test.runTest
import org.junit.Test

class StateDelegateImplTest {

    private data class TestState(
        val initial: String,
        val secondary: Int,
    ) : MviViewState

    private sealed interface TestEffect : MviEffect {
        data object Navigate : TestEffect
    }

    @Test
    fun `constructed with initialState, currentState returns that state`() {
        val delegate = StateDelegateImpl<TestState, TestEffect>(TestState(initial = "a", secondary = 0))

        assertThat(delegate.currentState.initial).isEqualTo("a")
    }

    @Test
    fun `updateState applies transform to currentState`() {
        val delegate = StateDelegateImpl<TestState, TestEffect>(TestState(initial = "a", secondary = 0))

        delegate.updateState { it.copy(initial = "b") }

        assertThat(delegate.currentState.initial).isEqualTo("b")
    }

    @Test
    fun `updateState exposes new value to StateFlow subscribers`() = runTest {
        val delegate = StateDelegateImpl<TestState, TestEffect>(TestState(initial = "a", secondary = 0))

        delegate.state.test {
            awaitItem() // initial

            delegate.updateState { it.copy(initial = "c") }

            assertThat(awaitItem().initial).isEqualTo("c")
        }
    }

    @Test
    fun `updateState preserves prior fields not touched by transform`() {
        val delegate = StateDelegateImpl<TestState, TestEffect>(
            TestState(initial = "a", secondary = 7)
        )

        delegate.updateState { it.copy(initial = "b") }

        assertThat(delegate.currentState.secondary).isEqualTo(7)
    }

    @Test
    fun `emitEffect delivers effect to subscriber`() = runTest {
        val delegate = StateDelegateImpl<TestState, TestEffect>(TestState(initial = "a", secondary = 0))

        delegate.effect.test {
            delegate.emitEffect(TestEffect.Navigate)

            assertThat(awaitItem()).isEqualTo(TestEffect.Navigate)
        }
    }

    @Test
    fun `emitEffect before subscription buffers and delivers on subscribe`() = runTest {
        val delegate = StateDelegateImpl<TestState, TestEffect>(TestState(initial = "a", secondary = 0))

        delegate.emitEffect(TestEffect.Navigate)

        delegate.effect.test {
            assertThat(awaitItem()).isEqualTo(TestEffect.Navigate)
        }
    }

    @Test
    fun `effect does not replay to a second subscriber`() = runTest {
        val delegate = StateDelegateImpl<TestState, TestEffect>(TestState(initial = "a", secondary = 0))

        delegate.effect.test {
            delegate.emitEffect(TestEffect.Navigate)
            awaitItem()
        }

        delegate.effect.test {
            expectNoEvents()
        }
    }

    @Test
    fun `state Flow emits initialState`() = runTest {
        val delegate = StateDelegateImpl<TestState, TestEffect>(TestState(initial = "seed", secondary = 0))

        delegate.state.test {
            assertThat(awaitItem().initial).isEqualTo("seed")
            expectNoEvents()
        }
    }
}
