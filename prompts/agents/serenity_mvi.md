# Pure-Core Pragmatic UDF / MVI Architecture Reference

## Overview & Philosophy

Serenity Android uses a **Pure-Core Pragmatic Unidirectional Data Flow (UDF / MVI)** architecture to replace legacy Moxy MVP. This design is built on principles endorsed by software engineering leaders:

* **Robert C. Martin (Uncle Bob - Clean Architecture):** High-level policies depend strictly on **Abstractions (Interfaces)**, never on concrete implementations (Dependency Inversion Principle). Core presentation logic contains **zero Android framework dependencies**.
* **Kent Beck (Extreme Programming & TDD):** **Composition over Inheritance** eliminates fragile base classes. Pure Kotlin state logic enables fast, reliable JVM unit tests without framework mocks.
* **Martin Fowler (Patterns of Enterprise Architecture):** Employs an immutable `ViewState` **Presentation Model** with a low "indirection tax"—streamlined into **`(I, VS, E)`** (Intents, ViewState, Effects) without requiring intermediate `PartialState` boilerplate.

## PlantUML Architecture & Sequence Diagrams
Agents and developers should consult the PlantUML diagrams in `docs/diagrams/`:
- **Feature Package Structure:** [feature_package_structure.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/feature_package_structure.puml)
- **Component & Interface Diagram:** [mvi_components.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/mvi_components.puml)
- **Class Architecture Diagram:** [mvi_architecture.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/mvi_architecture.puml)
- **StateFlow Sequence Diagram:** [mvi_stateflow_sequence.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/mvi_stateflow_sequence.puml)

---

## Architecture Topology

```
 ┌─────────────────────────────────────────────────────────────────────────────────────────┐
 │ OUTER BOUNDARY: Android Framework & Jetpack Compose                                     │
 │                                                                                         │
 │   VideoDetailsScreen (Compose TV / Material 3)                                          │
 │        │ emits User Intent Events (e.g., Load, PlayClicked)                             │
 │        ▼                                                                                │
 │   DetailsViewModel (extends androidx.lifecycle.ViewModel)                               │
 │        └── Thin Framework Adapter (Survives rotation, hosts viewModelScope)             │
 │        └── Depends ONLY on DetailsContract.Presenter (INTERFACE)                        │
 └─────────────────────────┬───────────────────────────────────────────────────────────────┘
                           │ Toothpick DI binds & injects Provider<DetailsContract.Presenter>
                           ▼
 ┌─────────────────────────────────────────────────────────────────────────────────────────┐
 │ INNER CORE: Pure Kotlin Presenter & State Machine (Zero Android Dependencies)           │
 │                                                                                         │
 │   DetailsPresenterImpl (Toothpick @InjectConstructor)                                    │
 │        ├── implements DetailsContract.Presenter (INTERFACE)                             │
 │        ├── composes   StateDelegate<VS, E>        (INTERFACE)                             │
 │        └── depends on FetchMovieDetailsUseCase   (INTERFACE)                             │
 └─────────────────────────┬───────────────────────────────────────────────────────────────┘
                           │ Toothpick DI binds & injects UseCase Interface
                           ▼
 ┌─────────────────────────────────────────────────────────────────────────────────────────┐
 │ DOMAIN & DATA LAYER                                                                     │
 │                                                                                         │
 │   FetchMovieDetailsUseCaseImpl ──implements──► FetchMovieDetailsUseCase (INTERFACE)    │
 │   MediaRepository               ──implements──► MediaRepository (INTERFACE)             │
 └─────────────────────────────────────────────────────────────────────────────────────────┘
```

---

## Golden Rules for MVI

1. **Strict Interface Contracts:** ViewModels and Views MUST depend on Presenter interfaces (`DetailsContract.Presenter`), never on concrete classes (`DetailsPresenterImpl`).
2. **Composition Over Inheritance:** DO NOT create abstract base presenter or base ViewModel classes (`BasePresenter`, `BaseMviViewModel`). Presenters compose a `StateDelegate`.
3. **Streamlined `(I, VS, E)` Types:** Use `MviIntent` (`I`), `@Immutable MviViewState` (`VS`), and `MviEffect` (`E`). Do not create intermediate `PartialState` boilerplate unless multi-stream reduction requires it.
4. **Pure Kotlin Core:** Presenter implementations MUST NOT import `android.*` or `androidx.*` packages.
5. **No Side-Effects in `init`:** Never trigger network calls or async work inside `init {}` blocks. Trigger initial loads explicitly via `processIntent(Intent.Load)`.
6. **Toothpick DI Bindings:** All interfaces are bound to implementations in Toothpick `Module()` classes.
7. **Safe Coroutine Exception Handling:** DO NOT use standard `runCatching` inside coroutine scopes, as it catches and swallows `CancellationException`, breaking structured concurrency. Use `try { ... } catch (e: CancellationException) { throw e } catch (e: Exception) { ... }`.
8. **Sealed Connection State:** Server connection is never exposed as a default-valued `ServerConnection`. `PreferencesRepository.serverConnectionState` is a `StateFlow<ServerConnectionState>` with exactly two states: `None` (nothing configured — the only unset representation) and `Connected(connection)`. UI/presenters consume the sealed state and must handle `None` explicitly; port defaulting ("8096"/"32400") is repository-internal.
9. **DataStore Persistence (Connection Preferences):** `PreferencesRepository` is implemented by `DataStorePreferencesRepository` (wiring layer, `data/` ring) and persisted in a dedicated Preference DataStore file (`server_connection.preferences_pb`). Legacy SharedPreferences (`serverclient`/`server`/`serverport`) are migrated on first read via the official `SharedPreferencesMigration` — never hand-rolled migration code. DataStore is confined to the wiring adapter: it MUST NOT be imported in `:serenity-common` or presenter/UI code, and the DataStore instance must be a single app-scoped singleton (DataStore forbids multiple instances over the same file).
10. **Result Consumption — Presenter Error Mapping:** Repositories speak the sealed `Result` contract (`Result.Success<T>` / `Result.Error(exception)`); presenters own the mapping from `Result` into `ViewState`/`Effect` — repositories and use cases MUST NOT consume a `Result.Error` as UI policy or silently drop it (an unmapped error must never collapse into a default/empty success state). The presenter maps `Result.Error` to a dedicated error state variant (e.g. `ServerSelectionState.Error`) at the coroutine boundary: every `scope.launch { ... }` that calls a `Result`-returning API wraps the call in `try { ... } catch (e: CancellationException) { throw e } catch (e: Exception) { <fold into error state> }`. Cancellation is NEVER swallowed anywhere in the stack — rethrow is mandatory at every `catch (Exception)` boundary (presentation, repository, adapter); rethrowing is non-interference, not error handling, and is not restricted to presenters. A repository MAY fold a *thrown* infrastructure failure into `Result.Error` at its port boundary, but only with a preceding `CancellationException` rethrow clause.
    *Rule-7 relationship:* Rule 7 prescribes the two-clause catch idiom; Rule 10 extends where it applies (every `catch (Exception)` boundary in the stack, not just presenter scopes) and forbids dropping a `Result.Error` on the floor.

---

## Core Interfaces & Composable State Delegate

```kotlin
package us.nineworlds.serenity.common.mvi

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/** Immutable ViewState Presentation Model */
interface MviViewState

/** User Intention / Event */
interface MviIntent

/** Single-fire Side Effect (Navigation, Messages) */
interface MviEffect

/**
 * Core generic Presenter interface.
 */
interface MviPresenter<I : MviIntent, VS : MviViewState, E : MviEffect> {
    val state: StateFlow<VS>
    val effect: Flow<E>
    fun processIntent(intent: I)
}

/**
 * Interface for composed state and effect handling.
 */
interface StateDelegate<VS : MviViewState, E : MviEffect> {
    val state: StateFlow<VS>
    val effect: Flow<E>
    val currentState: VS
    fun updateState(transform: (currentState: VS) -> VS)
    fun emitEffect(effect: E)
}

/**
 * Concrete pure-Kotlin implementation of [StateDelegate].
 */
class StateDelegateImpl<VS : MviViewState, E : MviEffect>(
    initialState: VS
) : StateDelegate<VS, E> {
    private val _state = MutableStateFlow(initialState)
    override val state: StateFlow<VS> = _state.asStateFlow()

    private val _effect = Channel<E>(Channel.BUFFERED)
    override val effect: Flow<E> = _effect.receiveAsFlow()

    override val currentState: VS get() = _state.value

    override fun updateState(transform: (currentState: VS) -> VS) {
        _state.update(transform)
    }

    override fun emitEffect(effect: E) {
        _effect.trySend(effect)
    }
}
```

---

## Feature Contract & Presenter Implementation

### 1. Feature Contract (`DetailsContract.kt`)

```kotlin
package us.nineworlds.serenity.ui.activity.leanback.details

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import us.nineworlds.serenity.common.mvi.MviEffect
import us.nineworlds.serenity.common.mvi.MviIntent
import us.nineworlds.serenity.common.mvi.MviPresenter
import us.nineworlds.serenity.common.mvi.MviViewState
import us.nineworlds.serenity.core.model.VideoContentInfo

object DetailsContract {

    @Immutable
    data class State(
        val isLoading: Boolean = true,
        val movie: VideoContentInfo? = null,
        val errorMessage: String? = null
    ) : MviViewState

    sealed interface Intent : MviIntent {
        data class Load(val itemId: String) : Intent
        data object PlayClicked : Intent
    }

    sealed interface Effect : MviEffect {
        data class NavigateToPlayer(val videoId: String) : Effect
    }

    /**
     * Feature Presenter INTERFACE — ViewModels and Views depend ONLY on this interface!
     */
    interface Presenter : MviPresenter<Intent, State, Effect> {
        fun handleIntent(intent: Intent, scope: CoroutineScope)
    }
}
```

### 2. Presenter Implementation (`DetailsPresenterImpl.kt`)

```kotlin
package us.nineworlds.serenity.ui.activity.leanback.details

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import us.nineworlds.serenity.common.mvi.StateDelegate
import us.nineworlds.serenity.common.mvi.StateDelegateImpl
import javax.inject.Inject

class DetailsPresenterImpl @Inject constructor(
    private val fetchMovieDetailsUseCase: FetchMovieDetailsUseCase,
    private val stateDelegate: StateDelegate<DetailsContract.State, DetailsContract.Effect> = 
        StateDelegateImpl(DetailsContract.State())
) : DetailsContract.Presenter, 
    StateDelegate<DetailsContract.State, DetailsContract.Effect> by stateDelegate {

    override fun handleIntent(intent: DetailsContract.Intent, scope: CoroutineScope) {
        when (intent) {
            is DetailsContract.Intent.Load -> loadDetails(scope, intent.itemId)
            is DetailsContract.Intent.PlayClicked -> onPlayClicked()
        }
    }

    override fun processIntent(intent: DetailsContract.Intent) {
        // Sync intent router if scope is bound internally
    }

    private fun loadDetails(scope: CoroutineScope, itemId: String) {
        updateState { it.copy(isLoading = true, errorMessage = null) }
        
        scope.launch {
            try {
                val movie = fetchMovieDetailsUseCase(itemId)
                updateState { it.copy(isLoading = false, movie = movie) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateState { it.copy(isLoading = false, errorMessage = e.message) }
            }
        }
    }

    private fun onPlayClicked() {
        val videoId = currentState.movie?.id ?: return
        emitEffect(DetailsContract.Effect.NavigateToPlayer(videoId))
    }
}
```

---

## ViewModel & Toothpick Module Integration

### 1. ViewModel Host (`DetailsViewModel.kt`)

```kotlin
package us.nineworlds.serenity.ui.activity.leanback.details

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import javax.inject.Inject
import javax.inject.Provider

class DetailsViewModel(
    val presenter: DetailsContract.Presenter // Programmed to INTERFACE!
) : ViewModel() {

    // Expose Presenter's StateFlow and Effect Flow to Compose UI
    val state = presenter.state
    val effect = presenter.effect

    fun processIntent(intent: DetailsContract.Intent) {
        presenter.handleIntent(intent, viewModelScope)
    }
}

/*
 * Alternative Zero-Boilerplate Delegation Option using Kotlin's `by`:
 *
 * class DetailsViewModel(
 *     val presenter: DetailsContract.Presenter
 * ) : ViewModel(), DetailsContract.Presenter by presenter
 */

class DetailsViewModelFactory @Inject constructor(
    private val presenterProvider: Provider<DetailsContract.Presenter>
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return DetailsViewModel(presenterProvider.get()) as T
    }
}
```

### 2. Toothpick Binding Module (`DetailsModule.kt`)

```kotlin
package us.nineworlds.serenity.injection.modules

import toothpick.config.Module
import us.nineworlds.serenity.ui.activity.leanback.details.DetailsContract
import us.nineworlds.serenity.ui.activity.leanback.details.DetailsPresenterImpl
import us.nineworlds.serenity.ui.activity.leanback.details.FetchMovieDetailsUseCase
import us.nineworlds.serenity.ui.activity.leanback.details.FetchMovieDetailsUseCaseImpl

class DetailsModule : Module() {
    init {
        bind(DetailsContract.Presenter::class.java).to(DetailsPresenterImpl::class.java)
        bind(FetchMovieDetailsUseCase::class.java).to(FetchMovieDetailsUseCaseImpl::class.java)
    }
}
```

---

## Composable Screen Consumption (Direct State Collection)

There is no generic screen wrapper in Serenity's architecture. Each feature screen collects the ViewModel's `state` and `effect` flows directly using lifecycle-aware Compose APIs. Effects are collected inside `LaunchedEffect` so single-fire events (navigation, messages) are handled exactly once and stop when the lifecycle leaves STARTED.

```kotlin
@Composable
fun VideoDetailsScreen(viewModel: DetailsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effect.collect { effect ->
            when (effect) {
                is DetailsContract.Effect.NavigateToPlayer -> navigateToPlayer(effect.videoId)
            }
        }
    }

    DetailsContent(state = state, onIntent = viewModel::processIntent)
}
```

---

## Pure JVM Unit Testing Standard

Because `DetailsPresenterImpl` is a pure Kotlin class programmed against interfaces, unit testing requires zero Android test runners and zero view mocks:

```kotlin
class DetailsPresenterTest {

    private val testScope = TestScope()
    private val fetchUseCase = mockk<FetchMovieDetailsUseCase>()
    
    private val presenter = DetailsPresenterImpl(
        fetchMovieDetailsUseCase = fetchUseCase
    )

    @Test
    fun `processIntent Load updates state to loaded`() = testScope.runTest {
        val movie = VideoContentInfo(id = "123", title = "Inception")
        coEvery { fetchUseCase("123") } returns movie

        presenter.handleIntent(DetailsContract.Intent.Load("123"), testScope)

        assertThat(presenter.state.value.isLoading).isFalse()
        assertThat(presenter.state.value.movie).isEqualTo(movie)
    }
}
```
