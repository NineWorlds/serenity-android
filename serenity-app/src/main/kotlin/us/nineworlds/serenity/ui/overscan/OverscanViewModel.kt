package us.nineworlds.serenity.ui.overscan

import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import us.nineworlds.serenity.core.repository.SettingsRepository

/**
 * SPEC-002 Phase 7 (Task 7.4) — overscan kernel, strangling legacy
 * `OverscanSetupActivity`. Persistence is repository-only (Task 7.7).
 *
 * SPEC-01 — implements the kernel presenter contract directly (one class per
 * feature owns state, intents, effects); [StateDelegateImpl] delegation
 * supplies the [MviPresenter] surface.
 */
class OverscanViewModel(
    private val settingsRepository: SettingsRepository,
    private val delegate: StateDelegate<OverscanState, OverscanEffect> =
        StateDelegateImpl(
            OverscanState(
                left = OverscanState.DEFAULT_OFFSET,
                top = OverscanState.DEFAULT_OFFSET,
                right = OverscanState.DEFAULT_OFFSET,
                bottom = OverscanState.DEFAULT_OFFSET
            )
        )
) : MviPresenter<OverscanIntent, OverscanState, OverscanEffect>,
    StateDelegate<OverscanState, OverscanEffect> by delegate {

    override fun processIntent(intent: OverscanIntent) {
        when (intent) {
            is OverscanIntent.NudgeLeft -> updateState { it.copy(left = clamp(it.left - intent.decrement)) }

            is OverscanIntent.NudgeTop -> updateState { it.copy(top = clamp(it.top - intent.decrement)) }

            is OverscanIntent.NudgeRight -> updateState { it.copy(right = clamp(it.right - intent.decrement)) }

            is OverscanIntent.NudgeBottom -> updateState { it.copy(bottom = clamp(it.bottom - intent.decrement)) }

            is OverscanIntent.Reset -> updateState {
                it.copy(
                    left = OverscanState.DEFAULT_OFFSET,
                    top = OverscanState.DEFAULT_OFFSET,
                    right = OverscanState.DEFAULT_OFFSET,
                    bottom = OverscanState.DEFAULT_OFFSET
                )
            }

            is OverscanIntent.Save -> save()
        }
    }

    private fun save() {
        val ready = currentState
        settingsRepository.setInt("overscan_left", ready.left)
        settingsRepository.setInt("overscan_top", ready.top)
        settingsRepository.setInt("overscan_right", ready.right)
        settingsRepository.setInt("overscan_bottom", ready.bottom)
        emitEffect(OverscanEffect.NavigateBack)
    }

    private fun clamp(value: Int): Int = value.coerceAtLeast(OverscanState.MIN_OFFSET)
}
