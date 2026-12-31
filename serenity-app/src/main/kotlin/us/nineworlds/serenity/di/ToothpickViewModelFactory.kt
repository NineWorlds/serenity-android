package us.nineworlds.serenity.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import toothpick.Scope
import toothpick.Toothpick
import us.nineworlds.serenity.common.annotations.InjectionConstants

/**
 * AndroidX [ViewModelProvider.Factory] backed by Toothpick DI (no Hilt).
 *
 * UI hosts inject `ViewModelProvider.Factory` via `@Inject` and retrieve
 * configuration-change-safe ViewModels with `by viewModels { viewModelFactory }`.
 * Each concrete `*ViewModel` declares an `@Inject constructor(...)` (or
 * `@InjectConstructor`) so Toothpick resolves all repository/use-case dependencies
 * from the active scope.
 */
class ToothpickViewModelFactory(
    private val scopeProvider: () -> Scope = {
        Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE)
    }
) : ViewModelProvider.Factory {

    override fun <T : ViewModel> create(modelClass: Class<T>): T =
        scopeProvider().getInstance(modelClass)
}
