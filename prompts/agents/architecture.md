# Architecture Standards

## Mission
Maintain a clean, testable, and modular architecture (transitioning from legacy Moxy MVP to Pure-Core Pragmatic UDF/MVI) that scales seamlessly across media server providers (Emby and Jellyfin) and form factors (Android TV 10-foot, Android XR, and Chromebooks/Tablets).

## Architecture Standards: Pure-Core Pragmatic UDF (MVI)
New feature development and presenter refactorings MUST follow the **Pure-Core Pragmatic UDF (MVI)** standard:
- **Interface-Driven & DIP Compliant:** ViewModels and Views MUST depend strictly on Presenter interfaces (`FeatureContract.Presenter`), never on concrete classes. Toothpick injects implementations.
- **Composition over Inheritance:** DO NOT create abstract base presenter or base ViewModel classes. Presenters compose `StateDelegate`.
- **Streamlined `(I, VS, E)` Types:** Use `MviIntent` (`I`), `@Immutable MviViewState` (`VS`), and `MviEffect` (`E`). Avoid `PartialState` unless multi-stream reduction requires it.
- **Pure Kotlin Core:** Presenters MUST contain zero `android.*` or `androidx.*` dependencies.
- **Package Architecture (Feature-First):** All Compose + MVI screens MUST be organized into self-contained feature packages under `us.nineworlds.serenity.ui.features.<feature_name>` containing the feature Contract, PresenterImpl, ViewModel, Toothpick Module, and Compose Screen.
- **Toothpick DI Integration:** Interface-to-implementation bindings are declared in Toothpick `Module()` classes.
- **Detailed Reference:** See [serenity_mvi.md](file:///home/kingargyle/OpenSource/serenity-android/prompts/agents/serenity_mvi.md), [mvi_components.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/mvi_components.puml), and [feature_package_structure.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/feature_package_structure.puml) for package layout, interface boundaries, and implementation patterns.

## Module Boundaries
- **`:serenity-app`**: UI (Compose Screens, Activities, Fragments), ViewModels, Presenters, and Glue logic.
- **`:emby-lib` / `:jellyfin-lib`**: Provider-specific API communication, data sources, and DTO mapping.
- **`:serenity-common`**: Shared domain models and core interfaces (Pure Kotlin).
- **`:serenity-android-common`**: Shared Android-specific UI utilities and helper components.

## Core Rules & Non-Negotiables
- **Presenter/Repository Separation**: Presenters MUST interact with Use Cases / Repositories. Presenters are strictly prohibited from interacting with raw API clients or `SerenityClient` directly.
- **Dependency Injection**: Use Toothpick. Bind interfaces to implementations in modules.
- **Concurrency**: Use Coroutines. Never block the Main thread. Use `Dispatchers.IO` for I/O and network operations.
- **Networking**: NEVER use Retrofit's `.enqueue()`. Use `suspend` functions.

## Modern Data Flow (Golden Standard for UDF)
1. **View (Compose / Fragment)** -> Emits `MviIntent` event to **ViewModel**
2. **ViewModel** -> Delegates intent to **Presenter Interface** (`DetailsContract.Presenter`)
3. **Presenter Implementation** (`DetailsPresenterImpl`) -> Calls **UseCase / Repository** (suspend)
4. **Repository** (`Dispatchers.IO`) -> Calls **API Client** and returns Domain Model
5. **Presenter Implementation** -> Updates `StateDelegate` (`StateFlow<VS>`) / emits `MviEffect`
6. **Compose View** -> Recomposes automatically on `StateFlow` state change

## Implementation Guides & References
- **MVI Architecture Reference:** [serenity_mvi.md](file:///home/kingargyle/OpenSource/serenity-android/prompts/agents/serenity_mvi.md)
- **Repository & Core Skill:** See `architecture-core` skill for repository patterns and DI entry points.
