# Architecture Standards

## Mission
Maintain a clean, testable, and modular architecture (transitioning from legacy Moxy MVP to Pure-Core Pragmatic UDF/MVI) that scales seamlessly across media server providers (Emby and Jellyfin) and form factors (Android TV 10-foot, Android XR, and Chromebooks/Tablets).

## Architecture Standards: Pure-Core Pragmatic UDF (MVI)
New feature development and presenter refactorings MUST follow the **Pure-Core Pragmatic UDF (MVI)** standard:
- **Interface-Driven & DIP Compliant:** ViewModels and Views MUST depend strictly on Presenter interfaces (`FeatureContract.Presenter`), never on concrete classes. Toothpick injects implementations.
- **Composition over Inheritance:** DO NOT create abstract base presenter or base ViewModel classes. Presenters compose `StateDelegate`.
- **Streamlined `(I, VS, E)` Types:** Use `MviIntent` (`I`), `@Immutable MviViewState` (`VS`), and `MviEffect` (`E`). Avoid `PartialState` unless multi-stream reduction requires it.
- **Pure Kotlin Core:** Presenters MUST contain zero `android.*` or `androidx.*` dependencies.
- **Package Architecture (Activity-First):** All Compose + MVI screens, domain contracts, data adapters, and Toothpick modules MUST follow the Activity-First package architecture defined below. This supersedes the earlier `ui.features.<feature_name>` layout.
- **Toothpick DI Integration:** Interface-to-implementation bindings are declared in Toothpick `Module()` classes under `us.nineworlds.serenity.di`.
- **Detailed Reference:** See [serenity_mvi.md](file:///home/kingargyle/OpenSource/serenity-android/prompts/agents/serenity_mvi.md), [mvi_components.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/mvi_components.puml), and [feature_package_structure.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/feature_package_structure.puml) for package layout, interface boundaries, and implementation patterns.

## Package Architecture (Activity-First with Beck Promotion Discipline)

All new and migrated code inside `:serenity-app` MUST follow the Activity-First package tree below (all new layers live as packages inside `:serenity-app` rather than separate Gradle modules):

```
us.nineworlds.serenity/  (inside :serenity-app)
├── domain/                        ← pure Kotlin, ZERO android imports (pure-core rule)
│   ├── model/                     (Movie, Series, VideoCategory, ServerConnection…)
│   ├── repository/                (ServerRepository, VideoRepository, PreferencesRepository,
│   │                               LoginRepository, AnalyticsTracker)
│   └── mvi/                       (MviPresenter contract — lives in :serenity-common)
│
├── data/                          ← repository implementations + sources
│   ├── <feature>/                 (ServerRepositoryImpl [bridges :emby-lib discovery to StateFlow],
│   │                               PreferencesRepositoryImpl [DataStore], VideoRepositoryImpl…)
│   └── mapper/                    (IMediaContainer → domain model mappers, one place)
│
├── activity/                      ← one package per Activity shell (change locality)
│   ├── main/                      (MainActivity [NavDisplay + NavKeys], MainContract,
│   │   │                           MainViewModel, screens/ destinations)
│   │   └── mobile/                (added with the first mobile slice — see platform rule)
│   ├── serverselection/           (Activity + Contract + ViewModel + Screen)
│   ├── login/
│   ├── player/
│   └── manualserver/
│
├── ui/                            ← PROMOTED shared pieces ONLY (empty until earned)
│   ├── androidtv/                 (created when 2+ activities share TV components: TvTheme,
│   │                               MediaCard, focus atoms)
│   ├── common/                    (created when 2+ platforms share — rare; most "shared"
│   │                               belongs in domain/ as models instead)
│   └── navigation/                (NavKey definitions, per-Activity NavDisplay hosts)
│
├── di/                            (Toothpick modules — bind repositories/trackers, not presenters)
└── app/                           (SerenityApplication, Activity shells at manifest level)
```

### Why This Structure Exists
- **Visible dependency boundaries:** Placing `domain/`, `data/`, `activity/`, `ui/`, and `di/` at the top level makes the dependency rule (`domain/` imports nothing from Android or outer layers; `data/` never imports `activity/` or `ui/`) glanceable in the first directory listing instead of hidden inside feature folders.
- **Change locality per Activity shell:** The legacy tree fragmented a single feature across mechanism packages (`ui/activity/`, `ui/leanback/`, `ui/video/`, `fragments/`, `widgets/`). Colocating Activity + Contract + ViewModel + Screen inside `activity/<feature>/` keeps edits for a screen in one place and maps cleanly onto future `:feature:*` Gradle modules if modularization thresholds are ever met.
- **Beck promotion discipline (no speculative dumping grounds):** Pre-built shared packages (`ui/components/`, `ui/theme/`, `ui/androidTv/<feature>`) turn into dumping grounds before a second consumer exists. Code starts in `activity/<feature>/` and promotes upward only when earned:
  1. New code starts in `activity/<feature>/`.
  2. Shared by 2+ activities on the same platform → promote to `ui/androidtv/`.
  3. Shared by 2+ platforms → candidate for `ui/common/`, but first check whether it is really a domain model (then `domain/`, not `ui/`).
  4. Business logic never promotes into `ui/` — it goes to `domain/` immediately (dependency rule overrides locality).
- **Package as the platform seam:** Platform variants live inside the owning feature (e.g., `activity/main/mobile/` appears only with the first mobile slice) rather than branching on `isTvDevice()` inside a single composable or mixing `androidx.tv.material3` and `androidx.compose.material3` in one file.
- **Toothpick DI Integration (No Hilt):** Interface-to-implementation bindings live in Toothpick `Module()` classes under `us.nineworlds.serenity.di`. ViewModels extend `androidx.lifecycle.ViewModel`, declare `@Inject constructor(...)` (`javax.inject.Inject`, preferred for DIP) or `@InjectConstructor` so Toothpick injects all repository/use-case dependencies, and use `viewModelScope` directly (never taking `CoroutineScope` or `Lifecycle` in the constructor; unit tests control `viewModelScope` via `Dispatchers.setMain`). Activities/Fragments inject `@Inject lateinit var viewModelFactory: ViewModelProvider.Factory` (provided by `ViewModelModule` / `ToothpickViewModelFactory`) and retrieve configuration-change-safe `ViewModel`s via `by viewModels { viewModelFactory }` — never instantiating `*ViewModel(...)` manually or accessing repositories/ServiceLocator from UI code.
- **Automated enforcement (`:lint-rules`):** Enforced as `ERROR` by `PackageArchitectureDetector` (`DomainPackagePurity`, `FeatureOutsideActivityPackage`, `RepositoryOutsideDomainOrDataPackage`, `UnpromotedUiPackage`, `DataLayerDependencyViolation`, `DiModuleOutsideDiPackage`, and `MixedPlatformDesignSystem`) and `CleanArchitectureDetector` (`RepositoryInUiLayer`, `DataLayerInPresentation`, `ApiClientInPresentation`, `AndroidFrameworkInViewModel`, `ViewModelNotInjected`, `ViewModelMissingInjectConstructor`, and `ViewModelCoroutineScopeInConstructor`), blocking non-compliant staged edits at commit time and in CI.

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
