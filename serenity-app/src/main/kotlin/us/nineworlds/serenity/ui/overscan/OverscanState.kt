package us.nineworlds.serenity.ui.overscan

import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviViewState

/**
 * SPEC-002 Phase 7 (Task 7.4) — MVI contract for the overscan-alignment
 * screen, strangling legacy `OverscanSetupActivity` +
 * `res/layout/overscan_setup.xml`.
 */
data class OverscanState(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val isSaving: Boolean = false,
) : MviViewState {

    companion object {
        /** Legacy SharedPreferences defaults from `OverscanSetupActivity`. */
        const val DEFAULT_OFFSET = 50
        const val MIN_OFFSET = 0
    }
}

sealed interface OverscanIntent : MviIntent {

    /** Move the marked corner in by [decrement] pixels (clamped ≥ 0). */
    data class NudgeLeft(val decrement: Int = 1) : OverscanIntent
    data class NudgeTop(val decrement: Int = 1) : OverscanIntent
    data class NudgeRight(val decrement: Int = 1) : OverscanIntent
    data class NudgeBottom(val decrement: Int = 1) : OverscanIntent

    /** Restore the legacy defaults (50/50/50/50) without persisting. */
    data object Reset : OverscanIntent

    /** Persist all four offsets and dismiss the setup screen. */
    data object Save : OverscanIntent
}

sealed interface OverscanEffect : MviEffect {

    /** Host pops back after a successful save. */
    data object NavigateBack : OverscanEffect
}
