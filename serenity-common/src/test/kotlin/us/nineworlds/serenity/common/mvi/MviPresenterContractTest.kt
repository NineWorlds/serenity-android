package us.nineworlds.serenity.common.mvi

import app.cash.turbine.test
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Test

class MviPresenterContractTest {

    sealed interface TestIntent : MviIntent {
        data object Increment : TestIntent
        data object EmitEffect : TestIntent
    }

    data class TestState(val counter: Int = 0) : MviViewState

    sealed interface TestEffect : MviEffect {
        data object SideEffect : TestEffect
    }

    private class TestFeaturePresenter(
        private val stateDelegate: StateDelegateImpl<TestState, TestEffect> =
            StateDelegateImpl(TestState())
    ) : StateDelegate<TestState, TestEffect> by stateDelegate,
        MviPresenter<TestIntent, TestState, TestEffect> {

        override val state: StateFlow<TestState>
            get() = stateDelegate.state

        override val effect: Flow<TestEffect>
            get() = stateDelegate.effect

        override val currentState: TestState
            get() = stateDelegate.currentState

        override fun processIntent(intent: TestIntent) {
            when (intent) {
                TestIntent.Increment -> stateDelegate.updateState { it.copy(counter = it.counter + 1) }
                TestIntent.EmitEffect -> stateDelegate.emitEffect(TestEffect.SideEffect)
            }
        }
    }

    @Test
    fun `feature presenter via StateDelegate delegation exposes state and processes intent`() {
        val presenter = TestFeaturePresenter()

        presenter.processIntent(TestIntent.Increment)

        assertThat(presenter.currentState.counter).isEqualTo(1)
    }

    @Test
    fun `effect flow from composed presenter is the delegated channel`() = runTest {
        val presenter = TestFeaturePresenter()

        presenter.effect.test {
            presenter.processIntent(TestIntent.EmitEffect)

            assertThat(awaitItem()).isEqualTo(TestEffect.SideEffect)
        }
    }
}
