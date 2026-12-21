# Jetpack Compose Migration Strategy & Findings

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

All migrated screens MUST follow the **Pure-Core Pragmatic UDF / MVI Architecture Reference** specified in [prompts/agents/serenity_mvi.md](file:///home/kingargyle/OpenSource/serenity-android/prompts/agents/serenity_mvi.md).

#### Reference Diagrams:
* **Feature Package Structure:** [feature_package_structure.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/feature_package_structure.puml)
* **MVI Component & Interface Diagram:** [mvi_components.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/mvi_components.puml)
* **Class Architecture Diagram:** [mvi_architecture.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/mvi_architecture.puml)
* **StateFlow Sequence Diagram:** [mvi_stateflow_sequence.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/mvi_stateflow_sequence.puml)

#### Core Architectural Patterns & Golden Rules:
1. **Pure-Core Presenter Layer (Zero Android Imports):** Presentation and state logic reside in a pure Kotlin Presenter (`<Feature>PresenterImpl`) implementing `<Feature>Contract.Presenter`. Presenters MUST NOT import `android.*` or `androidx.*` packages.
2. **Strict Interface Contracts:** ViewModels and Views depend ONLY on Presenter interfaces (`<Feature>Contract.Presenter`), never on concrete Presenter or ViewModel implementation logic directly.
3. **Streamlined `(I, VS, E)` Types:** Feature contracts define `@Immutable data class State(...) : MviViewState`, `sealed interface Intent : MviIntent`, `sealed interface Effect : MviEffect`, and `interface Presenter : MviPresenter<Intent, State, Effect>`.
4. **StateDelegate Composition:** Presenter implementations compose `StateDelegate<VS, E>` using Kotlin's delegation pattern (`by stateDelegate`), eliminating fragile abstract base presenter classes.
5. **Framework ViewModel Host:** Android `ViewModel` classes serve strictly as thin framework adapters holding `val presenter: <Feature>Contract.Presenter` (programmed to interface) to survive activity lifecycle rotations.
6. **Toothpick DI Bindings:** Toothpick modules (`<Feature>Module`) bind Presenter interfaces to concrete implementations (e.g., `bind(ServerSelectionContract.Presenter::class.java).to(ServerSelectionPresenterImpl::class.java)`).
7. **Direct Lifecycle-Aware State Collection:** Composable views render state and consume single-fire side effects (`Flow<Effect>`) by collecting `state` via `collectAsStateWithLifecycle()` and `effect` inside `LaunchedEffect`, ensuring side-effects stop emitting when the view is stopped (`repeatOnLifecycle(Lifecycle.State.STARTED)`). There is no generic screen wrapper in Serenity's architecture.
8. **Structured Coroutine Exception Safety:** DO NOT use standard `runCatching` inside coroutines. Always preserve cancellation by explicitly catching and re-throwing `CancellationException` (`try { ... } catch (e: CancellationException) { throw e } catch (e: Exception) { ... }`).
9. **Dependency Inversion & Domain Isolation (DIP):** Presenter core MUST NOT import low-level SDKs (`FirebaseAnalytics`, `android.content.Intent`, `SharedPreferences`, `Handler`). All analytics, preferences, and discovery operations must be abstracted behind pure Kotlin domain interfaces (`AnalyticsTracker`, `PreferencesRepository`, `ServerRepository`).
10. **Elimination of Legacy Activity Result & Anti-Patterns:** Purge `onActivityResult`, `startActivityForResult`, `Handler.postDelayed`, `recreate()`, and hardcoded magic constants (`5000L`, `2000`, `"8096"`, `"32400"`). Use modern Activity Result APIs or reactive domain flows (`StateFlow`).

### Target Package Architecture: Feature-First (`ui/features/<feature_name>`)

To eliminate package-by-layer fragmentation (`fragments/`, `ui/activity/`, `injection/modules/`), all Compose + MVI screens migrate into self-contained feature packages under **`us.nineworlds.serenity.ui.features`**:

```
us.nineworlds.serenity.ui/
  ├── theme/                           (SerenityTvTheme, Colors, Typography)
  ├── components/                      (Shared App-Wide Composables: PosterCard, StatusOverlay)
  └── features/                        (Feature-First Vertical Slices)
      ├── details/                     (DetailsContract, DetailsPresenterImpl, DetailsViewModel, DetailsModule, VideoDetailsScreen)
      ├── search/                      (SearchContract, SearchPresenterImpl, SearchViewModel, SearchModule, SearchScreen)
      ├── settings/                    (SettingsContract, SettingsPresenterImpl, SettingsViewModel, SettingsModule, TvSettingsScreen)
      ├── browse/                      (ImmersiveBrowseScreen)
      ├── playback/                    (PlaybackScreen)
      └── serverselection/             (ServerSelectionContract, ServerSelectionPresenterImpl, ServerSelectionViewModel, ServerSelectionModule, ServerSelectionScreen)
```

* **PlantUML Package Diagram:** [feature_package_structure.puml](file:///home/kingargyle/OpenSource/serenity-android/docs/diagrams/feature_package_structure.puml)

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
  * Shared UI elements (e.g. focus cards, posters, indicators, overscan containers) must be extracted into reusable composables under `us.nineworlds.serenity.ui.components`.
* **Rule 4: Minimal Elements (YAGNI & Clean Purge)**
  * Migrated XML layout files, menu XMLs, legacy View presenters, array adapters, `Handler`s, `recreate()` calls, and `onActivityResult` callbacks MUST be completely deleted.
  * No speculative abstractions, dead code paths, or unused helper functions ("You Aren't Gonna Need It").

### 2. Clean Architecture & Dependency Inversion (DIP):
* **Pure Kotlin Presenter Core**
  * Presenter implementations (`<Feature>PresenterImpl`) MUST NOT import `android.*` or `androidx.*` packages. All UI and framework concerns stay in the outer boundary.
* **Strict Interface Contracts**
  * Views, ViewModels, and Presenters MUST program strictly to feature contracts (`<Feature>Contract.Presenter`), never to concrete implementation classes.
* **Domain & Framework Isolation**
  * Low-level framework SDKs (Firebase Analytics, SharedPreferences, ExoPlayer, Android System Services) MUST be isolated behind pure Kotlin domain interfaces (`AnalyticsTracker`, `PreferencesRepository`, `MediaRepository`, etc.).
* **Toothpick DI Scope Binding**
  * Every feature presenter interface is bound to its concrete implementation in a Toothpick `<Feature>Module` class (`bind(FeatureContract.Presenter::class.java).to(FeaturePresenterImpl::class.java)`).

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
* **Compose TV Target:** Migrated into package `us.nineworlds.serenity.ui.features.serverselection` using Serenity's Pure-Core MVI architecture ([serenity_mvi.md](file:///home/kingargyle/OpenSource/serenity-android/prompts/agents/serenity_mvi.md)) guided by Kent Beck's Simple Design rules and Clean Architecture:
  * **`ServerSelectionContract`**: Defines `@Immutable data class State(...) : MviViewState` (including `CheckingPreferred`, `Loading`, `ServerList`), `sealed interface Intent : MviIntent`, `sealed interface Effect : MviEffect`, and `interface Presenter : MviPresenter<Intent, State, Effect>`.
  * **`ServerSelectionPresenterImpl`**: Pure Kotlin presenter implementing `ServerSelectionContract.Presenter` and composing `StateDelegate<State, Effect>` (zero `android.*` / `androidx.*` dependencies):
    * **Pre-requisite Auto-Routing Guard**: Handles initial `serverIPPreference` check inside presenter before UI rendering, emitting immediate `Effect.NavigateToLogin` or `Effect.NavigateToMainTV` to prevent screen flicker.
    * **Structured Coroutine Exception Handling**: Wraps async discovery in `try { ... } catch (e: CancellationException) { throw e } catch (e: Exception) { ... }` to preserve coroutine cancellation.
    * **Zero Direct SDK Dependencies**: Interacts strictly with `GetServersUseCase`, `SelectServerUseCase`, `ServerRepository`, and `AnalyticsTracker` interfaces (no direct `FirebaseAnalytics`, `SharedPreferences`, or `Handler.postDelayed`).
  * **`ServerSelectionViewModel`**: Thin framework adapter (`ViewModel`) holding `val presenter: ServerSelectionContract.Presenter` (programmed to interface).
  * **`ServerSelectionModule`**: Toothpick module binding `ServerSelectionContract.Presenter` to `ServerSelectionPresenterImpl`.
  * **`ServerSelectionScreen`**: TV Compose UI collecting ViewModel state and effects directly:
    * **State & Effect Collection**: Collects `state` via `collectAsStateWithLifecycle()` and handles effects by collecting the `effect` flow inside `LaunchedEffect` (no generic screen wrapper).
    * **D-Pad Focus & TV Surface**: Uses `FocusRequester` + `LaunchedEffect` to request initial D-pad focus on the active/preferred server tile, TV overscan padding (`padding(horizontal = 48.dp, vertical = 24.dp)`), and TV Material 3 `Button` / `CompactCard` for server choices.
  * **Purge Legacy Anti-Patterns**: Remove `activity_server_selection.xml`, `button_server_manual.xml`, `button_server_refresh.xml`, `item_server_select_emby.xml`, `item_server_select_plex.xml`, `Handler.postDelayed(5000L)`, `onActivityResult`, `recreate()`, and magic numbers (`2000`, `"8096"`, `"32400"`).
  * **Kent Beck Testability Standard**: Pure JUnit unit tests (`ServerSelectionPresenterTest`) covering initial auto-redirect, server discovery success/failure, and server selection without Robolectric or Android context.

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
    P1[Phase 1: Foundation & Design System\n- TvTheme setup with androidx.tv.material3\n- Core atomic components: Cards, Badges, Indicators] --> P2
    P2[Phase 2: Standalone Views & Leaf Screens\n- StatusOverlay & PosterIndicator composables\n- SettingsScreen & ServerSelectionScreen\n- Password & About Dialogs] --> P3
    P3[Phase 3: Core Discovery & Search Screens\n- SearchScreen with D-pad IME preview handling\n- Main Catalog BrowseScreen with focusRestorer] --> P4
    P4[Phase 4: Details & Media Playback\n- VideoDetailsScreen\n- Media3 PlayerSurface PlaybackScreen] --> P5
    P5[Phase 5: Cleanup & Unification\n- Delete legacy Leanback themes, presenters, adapters\n- Purge obsolete XML layouts]
```

---

## 6. Stretch Goal Architecture: Supporting Mobile Phones, Foldables & Tablets

To enable Serenity Android to expand gracefully beyond TV to **Compact Mobile Phones**, **Foldables (Dual-screen & Tabletop postures)**, and **Tablets**, the Jetpack Compose architecture should implement adaptive layout patterns:

### A. WindowSizeClass & Hinge Posture Awareness

Use Jetpack WindowManager (`androidx.window`) to detect screen width classes and device folding postures:

| Form Factor | `WindowWidthSizeClass` | Navigation Shell | Layout Structure |
|---|---|---|---|
| **Compact Phones (Portrait)** | `Compact` (< 600dp) | Bottom `NavigationBar` | Single-column touch layout, vertical `LazyVerticalGrid(columns = GridCells.Adaptive(120.dp))`, collapsing toolbar. |
| **Foldables (Folded) / Medium Phones** | `Medium` (600dp–840dp) | `NavigationRail` | Two-column responsive grid, split details view. |
| **Foldables (Unfolded) & Tablets** | `Expanded` (> 840dp) | `PermanentNavigationDrawer` / `NavigationRail` | Dual-pane master-detail containers, multi-column media grids. |
| **Foldable Tabletop Posture (Half-Opened Hinge)** | Any | Posture-Aware Container | **Top Pane (above hinge):** Video playback canvas / backdrop hero image. <br/> **Bottom Pane (below hinge):** Playback controls, episode queue, metadata. |

### B. Adaptive Design System Abstraction

Decouple business logic and ViewModels from visual rendering by creating **Adaptive Wrapper Composables** that select the appropriate design system (`androidx.tv.material3` vs `androidx.compose.material3`) based on device capabilities:

```kotlin
@Composable
fun AdaptiveMediaCard(
    movie: Movie,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isTvDevice()) {
        // TV 10-foot experience with D-pad focus scaling
        androidx.tv.material3.CompactCard(
            onClick = onClick,
            image = { AsyncImage(model = movie.posterUrl, contentDescription = movie.title) },
            title = { Text(movie.title) },
            scale = CardDefaults.scale(focusedScale = 1.1f),
            modifier = modifier
        )
    } else {
        // Mobile / Foldable / Tablet touch card
        androidx.compose.material3.OutlinedCard(
            onClick = onClick,
            modifier = modifier
        ) {
            Column {
                AsyncImage(model = movie.posterUrl, contentDescription = movie.title)
                Text(
                    text = movie.title,
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }
    }
}
```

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

4. **Settings Screen:**
   * **TV, Tablets & Unfolded Foldables:** Dual-pane layout (Left category menu + Right preference details pane).
   * **Folded / Compact Phone:** Single-pane list with slide-in sub-screens via Navigation component (`NavHost`).

