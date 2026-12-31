package us.nineworlds.serenity.di

import androidx.lifecycle.ViewModelProvider
import toothpick.config.Module

/**
 * Binds [ViewModelProvider.Factory] to [ToothpickViewModelFactory] in the
 * Toothpick application scope so Activities and Fragments can inject the
 * factory with `@Inject` and obtain ViewModels via `by viewModels { viewModelFactory }`.
 */
class ViewModelModule : Module() {
    init {
        bind(ViewModelProvider.Factory::class.java)
            .toInstance(ToothpickViewModelFactory())
    }
}
