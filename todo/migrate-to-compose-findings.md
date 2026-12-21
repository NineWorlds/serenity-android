# Jetpack Compose Migration Strategy & Findings

> **SUPERSEDED NOTICE (partially):** This document is retained as the raw findings/audit record. The authoritative, restructured product specification is [migrate-to-compose-prd.md](migrate-to-compose-prd.md) — read that first. This file preserves the original screen-by-screen audit, codebase exploration notes, and the Grilling Log (which both documents keep in sync).

## Executive Summary

This document details the architectural exploration and migration strategy for transitioning **Serenity Android** from legacy Android Views and the Leanback UI Toolkit (`androidx.leanback`) to **Jetpack Compose**.

### Project Context & Target
* **Project Purpose:** A free, open-source personal media client (Emby & Jellyfin backends).
* **Target Experiences & Form Factors:**
  1. **10-foot TV Experience (Primary):** Android TV, Google TV, and Android XR spatial canvases.
  2. **Desktop & Large-Screen Form Factors:** Chromebooks (ChromeOS Android runtime) and Google Books / E-Readers / Tablets.
* **Platform Target Shift:** **Fire TV is deprioritized/dropped** as a primary target due to Amazon's transition of newer Fire TV hardware away from Android OS to Vega OS (a Linux-based, non-Android OS). Target platform strategy focuses strictly on native Android OS environments.
* **Core UI Priorities:** Spatial D-pad remote control navigation for TV/XR, adaptive multi-window layouts for Chromebooks, clear focused state indicators, and seamless media playback controls.

---

## State Management & Moxy MVP Migration Strategy

### Decision: Vertical-Slice Concurrent Migration (Migrate Moxy MVP -> MVI + Compose AT THE SAME TIME per screen)

**Verdict:** **DO IT AT THE SAME TIME (Screen-by-Screen Vertical Slices).**

#### Why Concurrent Migration is Mandatory:
1. **Moxy & Compose Imperative/Declarative Mismatch:** Moxy is built around imperative view-proxy interfaces (`MvpView`, `@StateStrategyType`, manual `attachView`/`detachView`). Jetpack Compose is declarative and state-driven (`StateFlow`). Bridging Moxy to Compose requires writing ugly, temporary adapter layers that would immediately be thrown away.
2. **Eliminates Double Refactoring:** Sequential migration (Moxy MVP $\rightarrow$ Compose with Moxy $\rightarrow$ MVI) requires refactoring every screen **twice**. Concurrent vertical-slice migration refactors each screen **once**.
3. **Clean Toothpick Scope Swap:** When a screen is migrated (e.g., `DetailsScreen`), Toothpick module bindings are cleanly swapped from legacy Moxy presenters to the new `DetailsContract.Presenter` interface in one PR.
4. **Isolated Risk:** Unmigrated screens continue running on legacy Moxy MVP safely, while newly migrated screens run on pure MVI + Compose.

### Architecture Reference Specifications & Diagrams

All migrated screens MUST follow the **Pure-Core Pragmatic UDF / MVI Architecture Reference** specified in [prompts/agents/serenity_mvi.md](file:///home/kingargyle/OpenSource/serenity-android/prompts/agents/serenity_mvi.md). (Canonical spec: [migrate-to-compose-prd.md](migrate-to-compose-prd.md) §3.)

#### Reference Diagrams:
* **Feature Package Structure:** [feature_package_structure.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/feature_package_structure.puml)
* **MVI Component & Interface Diagram:** [mvi_components.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/mvi_components.puml)
* **Class Architecture Diagram:** [mvi_architecture.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/mvi_architecture.puml)
* **StateFlow Sequence Diagram:** [mvi_stateflow_sequence.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/mvi_stateflow_sequence.puml)

#### Core Architectural Patterns & Golden Rules:
1. **Presenter Layer (MVVM/MVI Combination):** Feature presenters are Android `ViewModel` classes implementing `<Feature>Contract.Presenter` — lifecycle and coroutine scope are owned by `viewModelScope` while the MVI contract is laid over the top. The ViewModel *is* the presenter; there is no separate `<Feature>PresenterImpl`. The degree to which domain logic stays free of `androidx.*` imports for Robolectric-free testing is a pending grilling item (Grilling Log G2).
2. **Strict Interface Contracts:** ViewModels and Views depend ONLY on Presenter interfaces (`<Feature>Contract.Presenter`), never on concrete Presenter or ViewModel implementation logic directly.
3. **Streamlined `(I, VS, E)` Types:** Feature contracts define `@Immutable data class State(...) : MviViewState`, `sealed interface Intent : MviIntent`, `sealed interface Effect : MviEffect`, and `interface Presenter : MviPresenter<Intent, State, Effect>`.
4. **StateDelegate Composition:** Presenter implementations compose `StateDelegate<VS, E>` using Kotlin's delegation pattern (`by stateDelegate`), eliminating fragile abstract base presenter classes.
5. **MVVM/MVI Combination (ViewModel as Presenter):** Android `ViewModel` classes own lifecycle management (coroutines run in `viewModelScope`, state survives configuration changes), and the MVI `MviPresenter<I, VS, E>` contract is implemented on top of them — MVI is laid over MVVM, not beside it. The legacy Moxy presenter concept is eliminated entirely by the end of migration: no Moxy presenter classes, view proxies, `@StateStrategyType` strategies, or Moxy dependencies remain. NOTE: the exact split between ViewModel-owned lifecycle code and pure-Kotlin presenter logic (given `androidx.lifecycle` imports vs. the Pure-Core rule) is a pending grilling item — see Grilling Log (G2).
6. **Toothpick DI Bindings:** Toothpick modules (`<Feature>Module`) bind the domain dependencies the ViewModel consumes (repositories, trackers). Since the ViewModel implements the Presenter (Golden Rule 5), presenters are no longer Toothpick-bound — the Moxy presenter concept is removed entirely by migration end.
7. **Direct Lifecycle-Aware State Collection:** Composable views render state and consume single-fire side effects (`Flow<Effect>`) by collecting `state` via `collectAsStateWithLifecycle()` and `effect` inside `LaunchedEffect`, ensuring side-effects stop emitting when the view is stopped (`repeatOnLifecycle(Lifecycle.State.STARTED)`). There is no generic screen wrapper in Serenity's architecture.
8. **Structured Coroutine Exception Safety:** DO NOT use standard `runCatching` inside coroutines. Always preserve cancellation by explicitly catching and re-throwing `CancellationException` (`try { ... } catch (e: CancellationException) { throw e } catch (e: Exception) { ... }`).
9. **Dependency Inversion & Domain Isolation (DIP):** Presenter core MUST NOT import low-level SDKs (`FirebaseAnalytics`, `android.content.Intent`, `SharedPreferences`, `Handler`). All analytics, preferences, and discovery operations must be abstracted behind pure Kotlin domain interfaces (`AnalyticsTracker`, `PreferencesRepository`, `ServerRepository`).
10. **Elimination of Legacy Activity Result & Anti-Patterns:** Purge `onActivityResult`, `startActivityForResult`, `Handler.postDelayed`, `recreate()`, and hardcoded magic constants (`5000L`, `2000`, `"8096"`, `"32400"`). Use modern Activity Result APIs or reactive domain flows (`StateFlow`).

### Shared Domain Repositories (MVI Migration End State)

The migration replaces the legacy shared-state plumbing (EventBus, the `ForMediaServers` `ConcurrentHashMap`, named `StringPreference` qualifiers, `Handler.postDelayed` polling) with shared, StateFlow-backed domain repositories following the Clean Architecture repository pattern: interfaces in the domain layer, framework implementations as adapters.

1. **`ServerRepository` (Singleton):** Replaces `EventBus` server discovery, the `ForMediaServers` injected map, and the 5-second display delay. The interface exposes an observable `StateFlow<List<Server>>` of discovered servers, a `suspend refresh()` operation, and the preferred-server concept. There is ever only one instance that gathers discovery information and communicates it out to subscribers. Implementation details (`EmbyServerDiscover`, the EventBus receive-to-flow bridge during interim coexistence) are hidden behind the interface. The synthetic "Manual"/Preferred server entry is modeled as a first-class repository concept, not a fake map entry.
2. **`PreferencesRepository`:** Replaces the `StringPreference` triad (`"server"`, `"serverport"`, client type) with **DataStore Preferences** behind a repository interface exposing typed values (e.g., a `ServerConnection(clientType, ipAddress, port)` value type). Port-defaulting rules (`"8096"`/`"32400"`) move into the repository implementation as domain rules rather than UI-layer logic. This removes the qualifier-based Toothpick injection of `StringPreference` entirely. Whether this repository should be a singleton is an open grilling item — see Grilling Log (G1).
3. **Error Contract:** Repositories that access external network data sources MUST return `us.nineworlds.serenity.common.repository.Result` (sealed `Success`/`Error`) from suspend operations. `Result` must remain free of Moxy (and any other presentation-framework) dependencies. Presenters map `Result.Error` into `State`/`Effect`; the catch-rethrow `CancellationException` pattern applies only at the presenter coroutine boundary.
4. **MVI Kernel (`StateDelegateImpl`):** `StateDelegate<VS, E>` already exists in `serenity-common/mvi`; its implementation is a **Phase 1 deliverable** of this migration (not yet in the codebase). Every feature presenter composes it via `by stateDelegate`. No feature slice may hand-roll its own state plumbing — the MVP-to-MVI migration lands on this shared kernel as its end state.

### Navigation Architecture (Navigation 3)

Navigation uses **Jetpack Compose Navigation 3** (`androidx.navigation3`) while retaining a **multiple-Activity structure** (no single-Activity rewrite).

- Each Activity hosts a `NavDisplay` back stack of typed `NavKey` objects; screens resolve keys to content.
- MVI `Effect` navigation within an Activity maps to back-stack manipulation; `Effect`s that cross Activity boundaries (e.g., `ServerSelection` → `LoginUserActivity` / `AndroidTV`) map to Activity launches with typed arguments instead of string extras.
- Nav3's inter-destination result APIs (return results) replace legacy `onActivityResult` patterns (e.g., the preferred-server result returned from Manual Server entry).
- Nav3's adaptive scenes (list-detail, two-pane, supporting pane) are the mechanism for the dual-pane Settings layout and folded/unfolded form-factor switching described in Sections 3 & 6.
- NavKey taxonomy and per-Activity graph boundaries are pending — see Grilling Log (G3).

### Target Package Architecture (improve-architecture findings — G5 RESOLVED)

To eliminate package-by-layer fragmentation (`fragments/`, `ui/activity/`, `injection/modules/`, the parallel `java/`+`kotlin/` source trees), the app is restructured per the improve-architecture round (ADR: package design, Kent Beck discipline + Clean Architecture dependency rules). The **`java/` tree consolidates into `kotlin/` first** (mechanical, unblocks all moves); legacy XML-era code is **deleted in Phase 5, not relocated**.

```
us.nineworlds.serenity/  (inside :serenity-app)
├── domain/                        ← pure Kotlin, ZERO android imports (G2 pure-core rule)
│   ├── model/                     (Movie, Series, VideoCategory, ServerConnection…)
│   ├── repository/                (interfaces: ServerRepository, VideoRepository,
│   │                               PreferencesRepository, LoginRepository, AnalyticsTracker)
│   └── mvi/                       (MviPresenter contract — stays in :serenity-common)
│
├── data/                          ← repository implementations + sources
│   ├── <feature>/                 (ServerRepositoryImpl [bridges :emby-lib discovery to StateFlow],
│   │                               PreferencesRepositoryImpl [DataStore], VideoRepositoryImpl…)
│   └── mapper/                    (IMediaContainer → domain model mappers, one place)
│
├── activity/                      ← one package per Activity shell (Beck: change locality)
│   ├── main/                      (AndroidTV browser host: MainActivity [NavDisplay + NavKeys],
│   │                               MainContract, MainViewModel, screens/ destinations)
│   ├── serverselection/           (Activity + Contract + ViewModel + Screen)
│   ├── login/
│   ├── player/
│   └── manualserver/
│
├── ui/                            ← PROMOTED shared pieces ONLY (stay empty until earned)
│   ├── androidtv/                 (created when 2+ activities share TV components: TvTheme, MediaCard, focus atoms)
│   └── common/                    (created when 2+ platforms share something — rare;
│                                   most "shared" belongs in domain/ as models instead)
│   └── navigation/                (NavKey definitions, per-Activity NavDisplay hosts — see Navigation Architecture)
│
├── di/                            (Toothpick modules — binds repositories/trackers, NOT presenters)
└── app/                           (SerenityApplication, Activity shells at manifest level)
```

**Kent Beck promotion discipline (made explicit):**
1. New code starts in `activity/<feature>/` — code lives at the deepest nesting where all its users can see it.
2. Shared by 2+ activities on the same platform → promote to `ui/androidtv/`.
3. Shared by 2+ platforms → promote to `ui/common/`, but only after asking whether it's really a domain model (then it belongs in `domain/`).
4. Business logic never promotes into `ui/` — it goes to `domain/` immediately (dependency rule overrides locality).

**Adaptive layout rule (Google guidance, G5 reconciliation):** within a platform, size decisions use **window size classes computed once at the app-level composable and passed down as state** — never physical device type checks. Foldables/tablets/desktop are handled *inside* the platform's screens via size classes + Nav3 adaptive scenes; `foldable` is **not** a package (folded/unfolded is window state, not device identity). Composables must receive full data (even fields unused at compact sizes) so layouts stay stateless across resize/fold events. Individual (non-content-level) composables never read global window metrics — they adapt via `BoxWithConstraints` or modifiers to the width they're given.

**Platform packages only exist with 2+ real adapters (two-adapter seam rule):** `activity/main/mobile/` appears with the first mobile slice; `androidxr`/`desktop` only when real code exists. TV-only screens (ServerSelection, Login) get no platform subpackage until they need one.

* **PlantUML Package Diagram:** [feature_package_structure.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/feature_package_structure.puml) (⚠️ pending update to the activity-first tree above)

---

## Migration Framework & Skill Selection

Two complementary skills guide the transition:

| Skill | Selection Criteria | Target Components |
|---|---|---|
| **`@leanback-to-compose-tv-migration`** | Screens inheriting from Leanback Support Fragments (`DetailsSupportFragment`, `SearchSupportFragment`, `LeanbackSettingsFragment`, `RowsSupportFragment`) or major 10-foot TV workflows requiring `androidx.tv.material3.*`, D-pad focus routing (`FocusRequester`, `focusRestorer`), and Media3 TV playback (`PlayerSurface`). | Catalog Browse, Details Screen, Search, TV Settings, Video Playback, User Login, Server Selection. |
| **`@migrate-xml-views-to-jetpack-compose`** | Individual XML layout files, custom compound View subclasses, dialogs, overlays, and sub-view components migrated incrementally step-by-step using Compose interoperability (`ComposeView`). | Custom View subclasses (`StatusOverlayFrameLayout`, `PosterIndicatorView`, `TextClock`), dialogs (`dialog_password_input.xml`, `about.xml`), overscan setup, and popup overlays. |

---

## Mandatory Quality Gate: Generalized Migration & Architecture Specification Checklist

Before any screen migration specification, PR, or implementation slice is considered complete, the implementation MUST undergo a **Critical Code Review** using the `@code-reviewer` persona—evaluated against **Kent Beck's 4 Rules of Simple Design**, **Clean Architecture (DIP)**, **Kotlin/Coroutines Best Practices**, **Serenity MVI Architecture**, and **Compose TV 10-Foot Ergonomics**.

This checklist serves as the authoritative specification input for creating migration plans, feature specifications, and guiding AI agents (`@leanback-to-compose-tv-migration`, `@migrate-xml-views-to-jetpack-compose`, `@code-reviewer`, `@tdd`) across all screen conversions.

### 1. Kent Beck's 4 Rules of Simple Design:
* **Rule 1: Passes All Tests (Testability First)**
  * Presenter logic must be 100% covered by fast, pure Kotlin JUnit unit tests running in milliseconds on the JVM (zero Robolectric or Android OS dependencies required).
  * StateFlow updates (`state`), intent processing, and single-fire side effects (`effect`) must be fully verified using `kotlinx.coroutines.test.runTest`.
* **Rule 2: Reveals Intent (Expressive Domain Modeling)**
  * Strongly typed domain entities, sealed interfaces, and value classes replace raw strings, untyped maps, or magic constants (e.g., hardcoded delays, ports, request codes).
  * Component, class, function, and state names must explicitly describe business domain intent without technical boilerplate or legacy prefixes (`Moxy`, `Leanback`, `Fragment`, `LB`).
* **Rule 3: No Duplication (DRY & Single Source of Truth)**
  * Single source of truth for business rules, state transformations, and UI state mapping.
  * Shared UI elements (e.g. focus cards, posters, indicators, overscan containers) must be extracted into reusable composables — superseded path: promotion per the spec's D5 discipline (`ui/androidtv/` when 2+ activities share, `ui/common/` for cross-platform; the original `us.nineworlds.serenity.ui.components` path is superseded).
* **Rule 4: Minimal Elements (YAGNI & Clean Purge)**
  * Migrated XML layout files, menu XMLs, legacy View presenters, array adapters, `Handler`s, `recreate()` calls, and `onActivityResult` callbacks MUST be completely deleted.
  * No speculative abstractions, dead code paths, or unused helper functions ("You Aren't Gonna Need It").

### 2. Clean Architecture & Dependency Inversion (DIP):
* **Presenter Core & Framework Boundary**
  * ViewModels implementing `<Feature>Contract.Presenter` own lifecycle via `viewModelScope`. Domain logic consumed by the ViewModel MUST stay free of `android.*` imports; the ViewModel's own `androidx.lifecycle` usage is confined to the framework boundary. Final pure-core split pending Grilling Log G2.
* **Strict Interface Contracts**
  * Views MUST program strictly to feature contracts (`<Feature>Contract.Presenter`), never to concrete ViewModel implementation classes.
* **Domain & Framework Isolation**
  * Low-level framework SDKs (Firebase Analytics, SharedPreferences, ExoPlayer, Android System Services) MUST be isolated behind pure Kotlin domain interfaces (`AnalyticsTracker`, `PreferencesRepository`, `MediaRepository`, etc.).
* **Toothpick DI Scope Binding**
  * Every feature's Toothpick `<Feature>Module` binds the domain dependencies its ViewModel consumes (repositories, trackers) — not presenter interfaces, since the ViewModel implements the Presenter.

### 3. Kotlin & Structured Coroutines Best Practices:
* **Structured Coroutine Exception Safety**
  * Standard `runCatching` inside coroutine scopes is strictly banned. All async blocks MUST explicitly preserve coroutine cancellation by catching and re-throwing `CancellationException` (`try { ... } catch (e: CancellationException) { throw e } catch (e: Exception) { ... }`).
* **Explicit Coroutine Scopes & Context**
  * Coroutine jobs inside Presenters must execute within the passed `CoroutineScope` or `viewModelScope`.
  * Heavy IO or database operations must explicitly run on `Dispatchers.IO`.
* **Atomic State Updates**
  * State Flow updates must be atomic via `updateState { currentState -> currentState.copy(...) }`.

### 4. Serenity MVI Presentation Model & Lifecycle:
* **Streamlined `(I, VS, E)` Contracts**
  * Feature contracts MUST define `@Immutable data class State(...) : MviViewState`, `sealed interface Intent : MviIntent`, `sealed interface Effect : MviEffect`, and `interface Presenter : MviPresenter<Intent, State, Effect>`.
* **StateDelegate Composition**
  * Presenters compose state and effect management via `StateDelegate<VS, E>` (`StateDelegateImpl`) using Kotlin delegation (`by stateDelegate`).
* **No Side-Effects in `init {}`**
  * Presenter `init {}` blocks MUST NOT trigger network or database calls. All initial data loads must be triggered explicitly via `processIntent(Intent.Load)`.
* **Direct Lifecycle-Aware State Collection**
  * Views observe state via `collectAsStateWithLifecycle()` and handle effects by collecting the `effect` flow inside `LaunchedEffect`, ensuring side-effects stop emitting when the view is stopped (`repeatOnLifecycle(Lifecycle.State.STARTED)`). There is no generic screen wrapper in Serenity's architecture.

### 5. Jetpack Compose for TV (10-Foot UI Ergonomics):
* **Primary Design System Standard**
  * 10-foot TV screens MUST use **`androidx.tv.material3.*`** primitives (`androidx.tv.material3.Surface`, `Button`, `CompactCard`, `ClassicCard`, `ListItem`).
* **Initial D-Pad Focus**
  * Assign initial focus explicitly to the primary interactive element using `FocusRequester` + `LaunchedEffect(stateKey)` upon entering a screen or loading content.
* **Focus Memory (`Modifier.focusRestorer`)**
  * Attach `Modifier.focusRestorer()` to category rows (`LazyRow`) to remember and restore the last focused item when navigating vertically across catalog lists.
* **Overscan Padding & Reading Width**
  * Apply root horizontal overscan padding (`padding(horizontal = 48.dp, vertical = 24.dp)` or `32.dp`) to prevent screen clipping on TV displays, and constrain text columns using `Modifier.widthIn(max = 600.dp)`.
* **IME & Back-Key Interception**
  * Input fields (`OutlinedTextField`) wrapped in a TV `Surface` MUST attach `Modifier.onPreviewKeyEvent` to intercept `Key.Back` and `Key.Escape` on `KeyUp`, allowing users to dismiss virtual keyboard focus without navigating away from the screen.

### 6. Mandatory Remediation & Verification Protocol:
If a review identifies ANY violation of the checklist:
1. The migrating agent/developer **MUST NOT mark the task complete**.
2. All identified defects must be remediated immediately.
3. The review checklist must be re-executed until 100% compliance is verified.

---

## 1. Components for `@leanback-to-compose-tv-migration`

These components represent full TV screens or direct Leanback Support Fragment subclasses where the 10-foot TV design system (`androidx.tv.material3`) and D-pad spatial routing are required.

### A. Leanback Support Fragment Screens

#### 1. Details Screen
* **Classes:** `DetailsActivity.kt` & `DetailsFragment.kt`
* **Current Implementation:** Extends `DetailsSupportFragment`, using `ArrayObjectAdapter`, `FullWidthDetailsOverviewRowPresenter`, `MoviePresenter`, and `EpisodeVideoPresenter`.
* **Compose TV Target:** `VideoDetailsScreen` using `androidx.tv.material3` for poster/hero backdrop, D-pad action buttons (*Play*, *Resume*, *Watch Trailer*), and horizontal `LazyRow` with `Modifier.focusRestorer()` for episodes and related items.

#### 2. Search Screen
* **Classes:** `SearchActivity.java` & `MovieSearchFragment.java`
* **Current Implementation:** Extends `SearchSupportFragment` with `SearchResultProvider`, `ArrayObjectAdapter`, and `CardPresenter`.
* **Compose TV Target:** `SearchScreen` using `OutlinedTextField` wrapped in a focusable TV `Surface` with Back-key D-pad preview interception (`onPreviewKeyEvent`) and a live-filtering `LazyVerticalGrid` using `CompactCard`s.

#### 3. TV Settings & Preferences
* **Classes & XML Resources:** `LeanbackSettingsActivity.java`, `SettingsFragment.java`, `ManualServerActivity.kt`, `ManualServerSettingsFragment.kt`, `res/xml/preferences.xml`, & `res/xml/manual_server_preferences.xml`.
* **Current Implementation:** Extends legacy `LeanbackSettingsFragment`, `LeanbackPreferenceFragment`, `LeanbackSettingsFragmentCompat`, and `LeanbackPreferenceFragmentCompat`, inflating XML preference screens (`PreferenceCategory`, `ListPreference`, `CheckBoxPreference`, `EditTextPreference`).
* **Compose TV Best Practice Target:** Declarative `TvSettingsScreen` and `TvManualServerSettingsScreen` following Android TV 10-foot design guidelines:
  * **Dual-Pane (Split-Screen) Layout:**
    * **Left Category Pane (30–35% width):** Vertical list of preference categories (*Video Library*, *Display & Overscan*, *Server Connection*, *Android TV Recommendations*).
    * **Right Preference Detail Pane (65–70% width):** Displays setting items for the currently focused category.
  * **Component Architecture (`androidx.tv.material3.ListItem`):**
    * Each setting row uses `ListItem` / `DenseListItem` with `headlineContent` (Title), `supportingContent` (Summary), and `trailingContent` (Control widget).
  * **Behavior Matrix by Preference Type:**
    * **Boolean Toggles (`CheckBoxPreference`):** `ListItem` + trailing `Switch`. D-pad **CENTER** toggles state instantly without popups.
    * **Choice Options (`ListPreference`):** `ListItem` with trailing current value text. Clicking opens a TV Modal Dialog / Choice List with `RadioButton` options, using `FocusRequester` to pre-focus the active choice.
    * **Text/Network Inputs (`EditTextPreference` for Server IP/Port):** `ListItem` opening a TV Modal Input Dialog with `OutlinedTextField` wrapped in a TV `Surface`. Intercepts remote `Back`/`Escape` key via `onPreviewKeyEvent` so users don't get trapped in virtual keyboard mode.
    * **Screen/Activity Actions:** `ListItem` with trailing chevron (`>`) navigating directly to target screens (e.g., `OverscanSetupScreen`).
  * **D-Pad & Navigation Rules:**
    * **Predictable Back Navigation:** D-pad **Right** enters the right detail pane. D-pad **BACK** returns focus to the left category pane (no soft on-screen back buttons).
    * **Focus Highlight:** Setting rows use D-pad focus scaling (`ClickableSurfaceDefaults.scale(focusedScale = 1.02f)`) and high-contrast border outlines.
    * **Initial Focus:** First preference item in the active category receives initial focus via `FocusRequester`.
  * **Cleanup:** Eradicate legacy Leanback preference themes (`@style/LeanbackPreferences`, `preferenceTheme`) from `styles.xml` and `themes.xml`.

#### 4. Main Catalog Browse Screen
* **Classes:** `MainActivity.kt`, `MainMenuFragment.kt`, & `MainMenuVideoContentVerticalGridFragment.kt`
* **Current Implementation:** `MainMenuFragment` with `HorizontalGridView` + `MainMenuVideoContentVerticalGridFragment` using `RowsSupportFragment`, `ArrayObjectAdapter`, `ListRowPresenter`, `HeaderItem`, and `SerenityPagingDataAdapter`.
* **Compose TV Target:** TV `ImmersiveBrowseScreen` using `LazyColumn` containing categorized `LazyRow`s with `LocalBringIntoViewSpec` pivot scrolling, `focusRestorer()`, and dynamic background hero rendering.

### B. Core 10-Foot TV Workflows

#### 5. Video Playback Screen
* **Classes:** `ExoplayerVideoActivity.kt`
* **Current Implementation:** ExoPlayer wrapped in `activity_exoplayer_video.xml` with legacy media controller layouts (`serenity_media_controller.xml`) and `VideoKeyCodeHandlerDelegate`.
* **Compose TV Target:** Media3 Compose `PlaybackScreen` using `PlayerSurface` (`androidx.media3.ui.compose.PlayerSurface`) with `PlayPauseButton`, `SeekBackButton`, and `SeekForwardButton` from `androidx.media3:media3-ui-compose-material3` and remote D-pad seeking controls.

#### 6. User Login & Profile Selection
* **Classes:** `LoginUserActivity.kt`
* **Current Implementation:** `FlexboxLayout` grid displaying user profile cards (`activity_login_user.xml`, `item_user_profile.xml`).
* **Compose TV Target:** TV `AuthenticationScreen` with focusable user profile cards using TV `Surface(scale = ...)` and D-pad form navigation.

#### 7. Server Selection
* **Classes:** `ServerSelectionActivity.kt`
* **Current Implementation:** Server list view (`activity_server_selection.xml`, `item_server_select_emby.xml`, `item_server_select_plex.xml`).
* **Compose TV Target:** Migrated into package `us.nineworlds.serenity.activity.serverselection` using Serenity's Pure-Core MVI architecture ([serenity_mvi.md](file:///home/kingargyle/OpenSource/serenity-android/prompts/agents/serenity_mvi.md)) guided by Kent Beck's Simple Design rules and Clean Architecture:
  * **`ServerSelectionContract`**: Defines `@Immutable data class State(...) : MviViewState` (including `CheckingPreferred`, `Loading`, and `ServerList` — with the Preferred/Manual server modeled as a first-class value sourced from `ServerRepository`, not a synthetic discovered-server entry), `sealed interface Intent : MviIntent`, `sealed interface Effect : MviEffect`, and `interface Presenter : MviPresenter<Intent, State, Effect>`.
  * **`ServerSelectionViewModel`**: Android `ViewModel` that **implements** `ServerSelectionContract.Presenter` (MVVM lifecycle ownership with the MVI contract laid on top — see Golden Rule 5). Because the ViewModel *is* the presenter, there is **no separate `PresenterImpl` class and no Toothpick presenter binding**; the Toothpick module binds the repositories the ViewModel consumes. Internally it composes `StateDelegate<State, Effect>` and delegates domain decisions to pure-Kotlin logic to keep the surface testable (final pure-core split pending Grilling Log G2).
    * **Pre-requisite Auto-Routing Guard**: Checks the initial preferred-server state (via `PreferencesRepository`) before UI rendering, emitting immediate `Effect.NavigateToLogin` or `Effect.NavigateToMainTV` to prevent screen flicker.
    * **Structured Coroutine Exception Handling**: Coroutines run in `viewModelScope`; repository calls return `Result` (see Shared Domain Repositories, Error Contract). The `catch (e: CancellationException) { throw e }` pattern guards the ViewModel's coroutine boundary only.
    * **Zero Direct SDK Dependencies**: Interacts strictly with the `ServerRepository`, `PreferencesRepository`, and `AnalyticsTracker` domain interfaces (no direct `FirebaseAnalytics`, `SharedPreferences`, `EventBus`, or `Handler.postDelayed`). Use cases may compose repositories where orchestration warrants; pass-through use cases over a single repository method are prohibited.
  * **`ServerSelectionScreen`**: TV Compose UI collecting ViewModel state and effects directly:
    * **State & Effect Collection**: Collects `state` via `collectAsStateWithLifecycle()` and handles effects by collecting the `effect` flow inside `LaunchedEffect` (no generic screen wrapper).
    * **D-Pad Focus & TV Surface**: Uses `FocusRequester` + `LaunchedEffect` to request initial D-pad focus on the active/preferred server tile, TV overscan padding (`padding(horizontal = 48.dp, vertical = 24.dp)`), and TV Material 3 `Button` / `CompactCard` for server choices.
  * **Purge Legacy Anti-Patterns**: Remove `activity_server_selection.xml`, `button_server_manual.xml`, `button_server_refresh.xml`, `item_server_select_emby.xml`, `item_server_select_plex.xml`, `Handler.postDelayed(5000L)`, `onActivityResult`, `recreate()`, and magic numbers (`2000`, `"8096"`, `"32400"`).
  * **Kent Beck Testability Standard**: Unit tests (`ServerSelectionViewModelTest`) covering initial auto-redirect, server discovery success/failure (via faked `ServerRepository` returning `Result` values), and server selection — minimizing Robolectric surface per the final pure-core split (Grilling Log G2).

---

## 2. Components for `@migrate-xml-views-to-jetpack-compose`

These sub-views, custom views, and standalone layouts should be converted step-by-step. Even though they are migrated as individual XML layouts, their Composable implementations should **leverage Compose for TV (`androidx.tv.material3`) primitives** to support D-pad remote interactions.

### A. Custom Compound Views & Overlays

1. **Status Overlay Frame Layout (`StatusOverlayFrameLayout`)**
   * **Layouts:** `status_overlay_view.xml`, `movie_status_overlay.xml`
   * **Compose TV Target:** Convert to a custom Composable or leverage Compose TV `CompactCard` / `ClassicCard` (`androidx.tv.material3`) with `CardDefaults.scale(focusedScale = 1.1f)` to provide native D-pad focus zoom and overlay slots for watched badges and progress bars.

2. **Poster Indicator Views (`PosterIndicatorView`)**
   * **Layouts:** `poster_indicator_view.xml`, `poster_tvshow_indicator_view.xml`
   * **Compose TV Target:** Composable metadata detail card leveraging TV Material 3 typography and shape standards.

3. **TV Clock Display (`TextClock`)**
   * **Layouts:** `clock_layout.xml`, `TextClock.java`
   * **Compose TV Target:** Lightweight `TvClock` composable utilizing `LaunchedEffect` and coroutine ticks.

### B. Dialogs & Sub-Views

4. **Password Input Dialog**
   * **Layout:** `dialog_password_input.xml`
   * **Compose TV Target:** TV Dialog composable wrapping `OutlinedTextField` inside a TV `Surface` with `onPreviewKeyEvent` interception for D-pad `Back`/`Escape` handling and `ImeAction.Done`.

5. **About Screen Dialog**
   * **Layout:** `about.xml`
   * **Compose TV Target:** TV Modal Dialog presenting app version, credits, and open-source licensing.

6. **Overscan Calibration Setup**
   * **Layout:** `overscan_setup.xml` (`OverscanSetupActivity.java`)
   * **Compose TV Target:** Full-screen alignment overlay composable for setting TV screen overscan margins.

7. **Audio & Subtitle Track Selection Overlays**
   * **Layouts:** `chooser_row.xml`, `track_listview_layout.xml`, `audio_playback.xml`
   * **Compose TV Target:** TV Modal sheet/dialog using `androidx.tv.material3.ListItem` / `DenseListItem` with `FocusRequester` attached to the selected track.

---

## 3. Dead / Obsolete Layouts (Purge Candidates)

During the codebase audit, several XML layout files were identified as dead code (not referenced by any Kotlin/Java activity, fragment, or active XML layout). These files **should not be migrated** and can be removed directly:

| File Path | Status | Notes |
|---|---|---|
| `res/layout/movie_custom_actionbar.xml` | **Dead Code** | Only included in unused layout files `activity_movie_browser.xml` and `activity_episode_browser.xml`. |
| `res/layout/season_custom_actionbar.xml` | **Dead Code** | Unreferenced in code and layouts. |
| `res/layout/tvshow_custom_actionbar.xml` | **Dead Code** | Unreferenced in code and layouts. |
| `res/layout-large/activity_movie_browser.xml` | **Dead Code** | Unreferenced in manifest or code (ignored in `lint.xml`). |
| `res/layout-large/activity_episode_browser.xml` | **Dead Code** | Unreferenced in manifest or code. |

### Gradle Module Architecture (improve-architecture findings — module map)

Current modules (settings.gradle) and their target roles. **Decision: all new `domain/`, `data/`, `activity/`, `ui/`, `di/` structure lives inside `:serenity-app` as packages — no new Gradle modules** (modularization guide thresholds not met: <10 files per feature, single nav graph, no cross-app sharing yet; revisit when a feature earns `:feature:*` or the UI tree earns `:ui:androidtv` / `:ui:mobile` modules).

| Module | Target role | Actions |
|---|---|---|
| `:serenity-common` | **Shared domain/contract kernel** (pure Kotlin): `mvi/` kernel, `repository/Result`, `media/model` contract interfaces, `rest/SerenityClient` port | Keep. Declutter: delete `channels/ServerChannel` (EventBus artifact, replaced by `ServerRepository`) and `annotations/` in Phase 5 |
| `:emby-lib` | **Data adapter (Emby protocol + UDP discovery)** behind `ServerRepository` interface | Keep. Change `api(project(...))` → `implementation(...)` for serenity-common/serenity-android-common/manager unless types appear in public signatures |
| `:jellyfin-lib` | **Data adapter (Jellyfin)** — WIP, intentionally not yet consumed by `:serenity-app` | Keep as-is. It is the second adapter proving the `ServerRepository` seam; integrate when ready |
| `:serenity-android-common` | *(folded)* | **Fold `mediacodec/` (2 files) into `:serenity-common` and delete the module in Phase 5.** Deletion test fails: pass-through container, zero information loss. Must follow the emby-lib `api`→`implementation` cleanup |
| `:subtitle-converter` | Legacy subtitle format conversion | **Legacy — remove in favor of Media3's built-in subtitle support.** Interim: keep building; delete in Phase 5 when the player slice drops it |
| `:manager` | Vendored third-party (retrofit-url-manager fork) | Untouched |
| `:lint-rules`, `:baseline-profile` | Build infra | Untouched |

**Target dependency direction:** `:serenity-app` → `:emby-lib` (or `:jellyfin-lib`) → `:serenity-common`, with UI never touching protocol libs directly — only through `domain/` interfaces implemented in `data/`, which may consume the protocol libs.

---

## 4. Form-Factor & Target OS Architecture (Android TV vs. XR vs. Chromebooks / Mobile)

* **Target Platform Focus:**
  * **10-Foot TV / Android XR (Primary 10-foot):** Android TV, Google TV, and Android XR spatial canvases. (Fire TV deprioritized due to Amazon's move to Vega OS).
  * **Chromebooks (ChromeOS) & Google Books / E-Readers:** Devices running the Android runtime on ChromeOS (Chromebooks/Chromeboxes) or large-screen reading form factors.
* **Compose Targeting & Component Selection:**
  * **10-Foot TV / Android XR Spatial Canvas:** Use **`androidx.tv.material3`** to leverage 2D D-pad spatial focus routing, `focusRestorer()`, D-pad focus zoom (`focusedScale = 1.1f`), and high-contrast TV palettes.
  * **Chromebooks, Google Books, Mobile & Tablets:** Use **`androidx.compose.material3`** with `WindowSizeClass` and standard adaptive layouts (`NavigationSuiteScaffold`, mouse/trackpad hover states, keyboard shortcuts, window resizing), avoiding TV D-pad focus scaling (`focusedScale`) that can interfere with pointer/mouse and touch interactions.

---

## 5. Recommended Phased Migration Roadmap

```mermaid
flowchart TD
    P1[Phase 1: Foundation & MVI Kernel\n- Consolidate java/ source tree into kotlin/ (early step)\n- TvTheme setup with androidx.tv.material3\n- StateDelegateImpl + MVI kernel in serenity-common\n- ServerRepository (StateFlow) & PreferencesRepository (DataStore)\n- Core atomic components: Cards, Badges, Indicators] --> P2
    P2[Phase 2: Standalone Views & Leaf Screens\n- StatusOverlay & PosterIndicator composables\n- SettingsScreen & ServerSelectionScreen\n- Password & About Dialogs] --> P3
    P3[Phase 3: Core Discovery & Search Screens\n- SearchScreen with D-pad IME preview handling\n- Main Catalog BrowseScreen with focusRestorer] --> P4
    P4[Phase 4: Details & Media Playback\n- VideoDetailsScreen\n- Media3 PlayerSurface PlaybackScreen] --> P5
    P5[Phase 5: Cleanup & Unification\n- Delete legacy Leanback themes, presenters, adapters\n- Purge obsolete XML layouts\n- Remove Moxy & legacy MVP plumbing (EventBus server map, StringPreference triad)\n- Fold serenity-android-common into serenity-common\n- Remove subtitle-converter (Media3 native subtitles)\n- Consolidate java/ source tree into kotlin/]
```

---

## 6. Stretch Goal Architecture: Supporting Mobile Phones, Foldables & Tablets

> **STATUS: RESOLVED — see spec §D5/§D7 (Grilling Log G5).** Composables are **isolated by platform** via activity-first packages with promotion discipline; `foldable`/`phone` are not packages (window-size-class adaptivity within a platform instead). Final package design in spec §D5.

To enable Serenity Android to expand gracefully beyond TV to **Compact Mobile Phones**, **Foldables (Dual-screen & Tabletop postures)**, and **Tablets**, the Jetpack Compose architecture should implement adaptive layout patterns:

### A. WindowSizeClass & Hinge Posture Awareness

Use Jetpack WindowManager (`androidx.window`) to detect screen width classes and device folding postures:

| Form Factor | `WindowWidthSizeClass` | Navigation Shell | Layout Structure |
|---|---|---|---|
| **Compact Phones (Portrait)** | `Compact` (< 600dp) | Bottom `NavigationBar` | Single-column touch layout, vertical `LazyVerticalGrid(columns = GridCells.Adaptive(120.dp))`, collapsing toolbar. |
| **Foldables (Folded) / Medium Phones** | `Medium` (600dp–840dp) | `NavigationRail` | Two-column responsive grid, split details view. |
| **Foldables (Unfolded) & Tablets** | `Expanded` (> 840dp) | `PermanentNavigationDrawer` / `NavigationRail` | Dual-pane master-detail containers, multi-column media grids. |
| **Foldable Tabletop Posture (Half-Opened Hinge)** | Any | Posture-Aware Container | **Top Pane (above hinge):** Video playback canvas / backdrop hero image. <br/> **Bottom Pane (below hinge):** Playback controls, episode queue, metadata. |

### B. Platform-Isolated Composables (Replacing `AdaptiveMediaCard`)

> **RESOLVED — see spec §D5/§D7 and Grilling Log (G5).** The branch-based `AdaptiveMediaCard` pattern originally specified here (a single composable branching between `androidx.tv.material3` and `androidx.compose.material3` inside one function) is **superseded**. It coupled both design systems into one interface and leaked an ambient `isTvDevice()` runtime fact into every call site.

The replacement direction (final): composables are **isolated by platform** — activity-first packages (`activity/<feature>/` with platform subpackages only when a second adapter exists), shared pieces promoted to `ui/androidtv/` or `ui/common/` per the promotion discipline, and within-platform sizing handled by window size classes passed as state (no `foldable` package; folded/unfolded is window state, not device identity). The old candidate roots (`phone`, `foldable`, `androidxr`, `desktop` as first-class packages) are superseded — see spec §D5.

### C. Dynamic Fold/Unfold Reactive Adaptation

Compose automatically observes screen dimension and posture changes, seamlessly switching UI layouts in real-time without losing user state or video playback position:

* **Unfolded State (`Expanded` Width / Unfolded Posture):** Dynamically switches to the **Android TV Layout Interface** to maximize screen utility—activating large cinematic hero backdrops, side navigation rail, horizontal category browsing rows, and dual-pane settings/details panels.
* **Folded State (`Compact` Width / Folded Posture):** Dynamically collapses back to the compact mobile layout—activating bottom navigation bar, single-column vertical grids, and single-pane stacked navigation screens.

### D. Screen-Specific Multi-Form-Factor Adaptation

1. **Browse & Discovery Screen:**
   * **TV / Android XR:** Pivot-scrolling `LazyColumn` of `LazyRow`s with background hero image and D-pad spatial focus.
   * **Unfolded Foldables & Large Tablets (TV Layout):** Automatically adopts the **TV Layout Interface**: large hero backdrops, left navigation rail, and horizontal category rows (`LazyRow`), utilizing touch/gesture-optimized cards (`androidx.compose.material3`).
   * **Folded / Compact Phone:** Collapses to vertical touch `LazyVerticalGrid` with bottom navigation and top search bar.

2. **Video Details Screen:**
   * **TV & Unfolded Foldables:** Full-width cinematic hero backdrop with dual-pane details and horizontal episode lists.
   * **Folded / Compact Phone:** Vertical scroll `LazyColumn` with sticky hero backdrop, action buttons, summary, and episode list.
   * **Foldable Tabletop Posture:** `TwoPane` layout split across the horizontal hinge (top: backdrop/trailer; bottom: play actions & episode list).

3. **Video Playback Screen:**
   * **TV:** `PlayerSurface` + Media3 TV transport controls + remote D-pad seeking.
   * **Mobile / Foldables:** `PlayerSurface` + Touch gesture controls (pinch-to-zoom, double-tap to seek) + Picture-in-Picture (PiP) support + Tabletop posture controls on bottom half of fold.
   * **Subtitles:** Rely on **Media3's built-in subtitle support** (track selection + rendering); `:subtitle-converter` is legacy and removed in Phase 5 rather than migrated.

4. **Settings Screen:**
   * **TV, Tablets & Unfolded Foldables:** Dual-pane layout (Left category menu + Right preference details pane).
   * **Folded / Compact Phone:** Single-pane list with slide-in sub-screens via Navigation 3 sub-screens.

---

## 7. Grilling Log & Pending Findings Reviews

> Per the user's review of the Gap Analysis (codebase-design pass): G1, G2, and G3 require dedicated grilling sessions; G4 and G5 went through the `improve-architecture` findings round (both now **RESOLVED** — decisions folded into this document and exported as ADRs). G6/G7 are new grilling candidates surfaced by the module-map round. Items G1–G5 correspond to Gaps 3, 5, 6, 2, and 8 from that review respectively.

Items that require a dedicated grilling session or an `improve-architecture` findings pass **before** their slice is specified:

| # | Topic | Type | Notes |
|---|---|---|---|
| G1 | `PreferencesRepository` scoping (singleton vs. not) and DataStore Preferences migration strategy (coexistence with legacy SharedPreferences, typed `ServerConnection` value) | **Grilling session** (explicitly requested) | Repository pattern confirmed; lifetime/scope is the open question. Per G4's resolution, this repository also owns the preferred-server/`ServerConnection` concept (canonical decision record: spec §D3) |
| G2 | MVVM/MVI split: ViewModel implements `MviPresenter` — how much domain logic stays `androidx`-free for Robolectric-free testing, and whether `MviPresenter` needs a lifecycle/scope hook | **Grilling session** | Decision so far: the ViewModel *is* the presenter and Toothpick no longer binds presenters (Golden Rule 5). The remaining question is the pure-core/testing boundary — must be resolved before the first feature slice |
| G3 | Navigation 3 across multiple activities: `NavKey` taxonomy, per-Activity graph boundaries, cross-Activity effect mapping, adoption of return-results APIs | **Grilling session** (optional; may resolve via findings) | Nav3 direction confirmed; details undecided |
| G4 | `ServerRepository` interface design: `StateFlow<List<Server>>` shape, refresh semantics, discovery-to-flow bridging, preferred-server modeling | **RESOLVED via improve-architecture (design-it-twice)** | Decision: Candidate A (+A′) — minimal discovery-only interface (`servers: StateFlow<List<EmbyServer>>`, `refresh(): Result`, plus `isDiscovering: StateFlow<Boolean>`); preferred/selected server and typed `ServerConnection` live in `PreferencesRepository` (pending G1 scoping). Full status enum deferred until a caller needs it. Candidates B (fat interface) and C rejected — see ADR |
| G5 | Platform package structure & composable isolation | **RESOLVED via improve-architecture findings review** | Decision: activity-first packages (`activity/<feature>/` with platform subpackages only when a second adapter exists), promotion discipline into `ui/androidtv/` & `ui/common/` when earned; window-size-class adaptivity within a platform (no `foldable` package); see Target Package Architecture + ADR |
| G6 | Whether feature domain models (`Movie`, `Series`, `VideoContentInfo`) move from `serenity-app` `domain/model/` into `:serenity-common` (making it the true cross-app domain module) or stay app-local | **Grilling session** (candidate — interacts with G1/G2) | Affects whether `:serenity-common` grows into a shared domain module across app variants |
| G7 | `:jellyfin-lib` integration point: how `ServerRepository` selects/serves the Emby vs. Jellyfin adapter (protocol selection at DI graph vs. repository-level strategy) | **Grilling session** (candidate — when Jellyfin integration work begins) | jellyfin-lib confirmed WIP and needed; second adapter validating the seam. Decide the protocol-selection mechanism at integration, not now |

