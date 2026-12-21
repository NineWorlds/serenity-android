# Serenity Android: Compose + MVI Migration — Product Specification

> **Document status:** This is the authoritative product specification for the Leanback/XML → Compose + MVI migration. It is a restructured and expanded form of [migrate-to-compose-findings.md](migrate-to-compose-findings.md) (retained as the raw findings/audit record). Architectural decisions below are written in ADR-ready form (Context → Decision → Alternatives Considered → Consequences) so that one or more formal ADRs can be extracted from this document directly.
>
> **Resolved decision areas:** D1–D8. **Open items:** see §9 Grilling Log (G1–G7).

---

## 1. Product Overview

### 1.1 Purpose of the Migration

Transition **Serenity Android** — a free, open-source personal media client for Emby & Jellyfin — from legacy Android Views, the Leanback UI Toolkit (`androidx.leanback`), XML layouts, and Moxy MVP to **Jetpack Compose** with an **MVI (UDF) presentation architecture**, without changing product behavior.

### 1.2 Target Experiences & Form Factors

1. **10-foot TV Experience (Primary):** Android TV, Google TV, Android XR spatial canvases.
2. **Desktop & Large-Screen Form Factors (Stretch):** Chromebooks (ChromeOS Android runtime), tablets, foldables.

**Platform target shift:** Fire TV is deprioritized/dropped due to Amazon's move to Vega OS (non-Android). Strategy focuses strictly on native Android OS environments.

### 1.3 Success Criteria

- Every migrated screen is Compose-only, MVI-driven, and free of Moxy, EventBus, XML layouts, and legacy Leanback presenters.
- Zero regressions in screen behavior per vertical slice; unmigrated screens keep running on legacy MVP safely.
- By migration end (Phase 5): no Moxy dependencies, no EventBus server plumbing, no `StringPreference` triad, `:serenity-android-common` folded, `:subtitle-converter` removed, `java/` source tree consolidated into `kotlin/`.

---

## 2. Decision Log (ADR-Ready)

Each decision below is written so it can be lifted directly into a formal ADR (`Context / Decision / Alternatives Considered / Consequences`).

---

### D1. Migration Strategy: Strangler Fig via Concurrent Vertical Slices

**Context.** The app currently mixes Moxy MVP + XML + Leanback. Compose is declarative/state-driven; Moxy is imperative view-proxy based (`MvpView`, `@StateStrategyType`, `attachView`/`detachView`). Migration could be sequential (MVP→Compose first, then MVI) or concurrent (per screen, all at once).

**Decision.** **Concurrent per-screen vertical slices, executed as a Strangler Fig displacement** (Fowler): the new Compose/MVI system is built around the edges of the legacy MVP system, screen by screen, with legacy and migrated screens coexisting safely at every intermediate state. Each slice's Toothpick module swap is the routing point through which traffic is handed from the old to the new system; Phase 5 is **fig removal** — the scheduled, deliberate death of the legacy system (Moxy, EventBus, XML-era code, legacy modules) once the last screen has migrated.

**Alternatives considered.**
- *Sequential (Moxy→Compose with Moxy, then MVP→MVI):* rejected — requires refactoring every screen twice and building throwaway Moxy↔Compose adapter layers to bridge the imperative/declarative mismatch.

**Consequences.**
- Each screen is refactored exactly once.
- Toothpick scope swaps cleanly from Moxy presenter bindings to the feature's domain bindings in one PR per slice — this is the fig's routing point per slice.
- Isolated risk: legacy and migrated screens coexist safely during the transition; risk concentrates at the old/new seams, which is why the Phase 1 gates (kernel + repositories before slices) carry more weight than any individual screen.
- Cost: broader per-PR scope (UI + state + DI in one change), mitigated by the per-slice checklist (§8).
- Phase 5 reframed: not "cleanup" but fig removal — deleting the legacy system is a scheduled deliverable, not an afterthought.

---

### D2. Presentation Architecture: MVI Laid Over MVVM (ViewModel IS the Presenter)

**Context.** The legacy stack uses Moxy MVP. The migration must land on a presentation architecture that survives configuration changes, works naturally with Compose state collection, and eliminates Moxy entirely. Two candidate shapes existed: pure-Kotlin presenters hosted by thin ViewModel adapters, or the ViewModel itself implementing the presenter contract.

**Decision.** **Android `ViewModel` classes implement `<Feature>Contract.Presenter` directly.** Lifecycle and coroutine scope are owned by `viewModelScope`; the MVI contract (`MviPresenter<I, VS, E>`) is implemented on top of MVVM. There is **no separate `<Feature>PresenterImpl`**, and presenters are no longer Toothpick-bound — DI binds only the repositories/trackers the ViewModel consumes. Moxy (presenters, view proxies, `@StateStrategyType`, dependencies) is fully removed by Phase 5.

**Alternatives considered.**
- *Pure-Kotlin presenter + thin ViewModel adapter (original findings proposal):* rejected — pre-promotes a seam with only one adapter (two-adapter rule violation); every feature would carry an extra forwarding class with no second implementation to vary across.
- *Keep Moxy and wrap: * rejected — imperative proxy model fights Compose state collection; adapters would be permanently throwaway.

**Consequences.**
- One class per feature owns state/intents/effects — smaller interface, fewer indirections.
- Open boundary question: how much logic stays free of `androidx.*` imports for Robolectric-free testing (**G2**, must resolve before the first slice).
- `MviPresenter` may need an explicit scope/lifecycle hook (**G2**).

---

### D3. Shared State: StateFlow-Backed Domain Repositories (EventBus Removal)

**Context.** Server discovery and connection state today flow through ambient globals: `EventBus` + a `SerenityApplication`-held `ConcurrentHashMap` mutated by both the application and UI (`servers["Manual"] = server`), plus a `Handler.postDelayed(5000L)` hack because discovery completion is unobservable. Connection state is three named `StringPreference`s (`"server"`, `"serverport"`, client type) with port-defaulting rules living in the UI layer.

**Decision.** Replace all of it with shared, StateFlow-backed domain repositories (Clean Architecture repository pattern; interfaces in `domain/repository/`, framework implementations in `data/`):

- **`ServerRepository` (Singleton).** One instance gathers discovery information and broadcasts to subscribers. Interface exposes `servers: StateFlow<List<EmbyServer>>`, `suspend fun refresh(): Result`, and `isDiscovering: StateFlow<Boolean>`. `EmbyServerDiscover` and the interim EventBus-to-flow bridge are hidden behind the interface. (Type note: `EmbyServer` here refers to the domain model exposed by `domain/model/` and mapped from protocol-library server types — UI never sees protocol types directly; exact domain type naming confirmed during Phase 1 implementation.)
- **`PreferencesRepository`.** Replaces the `StringPreference` triad with **DataStore Preferences**, exposing a typed `ServerConnection(clientType, ipAddress, port)` value. Port-defaulting rules (`"8096"`/`"32400"`) become domain rules inside the repository, not UI logic. Per D4's resolution this repository also owns the **preferred-server** concept. Singleton-vs-not is open (**G1**).
- **Error contract.** Repositories touching external network sources return `us.nineworlds.serenity.common.repository.Result` (sealed `Success`/`Error`), which must remain free of Moxy/presentation dependencies. Presenters map `Result.Error` into `State`/`Effect`; `catch (e: CancellationException) { throw e }` applies only at the presenter coroutine boundary.
- **MVI kernel.** `StateDelegateImpl` (implementation of the existing `StateDelegate` in `serenity-common/mvi`) is a **Phase 1 deliverable**. Every feature presenter composes it via `by stateDelegate`; no feature may hand-roll state plumbing.

**Alternatives considered (design-it-twice).**
- *Candidate A′ (accepted):* minimal discovery-only `ServerRepository` + `isDiscovering` boolean; connection state lives in `PreferencesRepository`. Smallest interface that kills the EventBus, the map, and the timer.
- *Candidate B (rejected — premature breadth):* fat `ServerRepository` owning discovery + preferredConnection + select/setManual. One binding, atomic writes by construction, but two concepts in one module and a fatter seam than any current caller needs. Revisit if G1 decides `PreferencesRepository` is a general-purpose facade rather than a connection owner.
- *Candidate C (rejected, value retained as A′):* full `DiscoveryStatus` enum (`Idle/Scanning/Complete/Error`). Real progress UX, but no caller needs the full taxonomy; a boolean captures 90% of the value. Enumerate a sealed status only when a caller appears.

**Consequences.**
- The 5-second delay, EventBus subscriptions, and map mutation are deleted at the interface level.
- The synthetic "Manual"/Preferred server becomes a first-class repository/domain concept, not a fake map entry.
- `channels/ServerChannel` and legacy `annotations/` in `:serenity-common` become Phase 5 deletions.

---

### D4. Navigation: Jetpack Compose Navigation 3 Across Multiple Activities

**Context.** The app is multi-Activity (`ServerSelectionActivity` → `LoginUserActivity`/`AndroidTV` → Details/Search/Player). Screens pass typed `Server` objects through `Intent.putExtra("server", ...)` and use `onActivityResult` for return values. Navigation needed a modern replacement compatible with Compose.

**Decision.** **Jetpack Compose Navigation 3 (`androidx.navigation3`) while retaining a multiple-Activity structure.** Each Activity hosts a `NavDisplay` back stack of typed `NavKey` objects. Within an Activity, MVI `Effect`s map to back-stack manipulation; `Effect`s crossing Activity boundaries map to typed Activity launches (no string extras). Nav3's inter-destination result APIs replace `onActivityResult` (e.g., preferred-server result from Manual entry). Nav3 adaptive scenes (list-detail, two-pane, supporting pane) power the dual-pane Settings and folded/unfolded switching (§6).

**Alternatives considered.**
- *Single-Activity NavHost rewrite:* rejected — unnecessary risk for an app with distinct Activity shells and a TV entry point; multi-Activity retained deliberately.
- *Navigation 2 (`navigation-compose`):* rejected in favor of Nav3 — Nav3 is the Compose-centric successor with typed keys, result APIs, and adaptive scenes required by §6.

**Consequences.**
- `onActivityResult`, `startActivityForResult`, and extras-string coupling are purged.
- NavKey taxonomy and per-Activity graph boundaries are open (**G3**).

---

### D5. Package Architecture: Activity-First with Beck Promotion Discipline

**Context.** The current tree is fragmented by legacy mechanism (`ui/activity/`, `ui/leanback/`, `ui/video/`, `fragments/`, `widgets/`) across parallel `java/` + `kotlin/` source trees, and the first findings draft proposed pre-built `ui/features/<feature>` + `ui/<platform>` homes. The questions: how should screens, shared composables, and platform variants be organized?

**Decision.** **Activity-first packages, feature-sliced, with promotion-only shared buckets.** New code starts in `activity/<feature>/`; shared pieces are *promoted upward only when a second consumer exists* (Kent Beck's "code lives at the deepest nesting where all its users can see it"). The `java/` tree consolidates into `kotlin/` first (mechanical); legacy XML-era code is **deleted in Phase 5, not relocated**.

```
us.nineworlds.serenity/  (inside :serenity-app)
├── domain/                        ← pure Kotlin, ZERO android imports (D2 pure-core rule)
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

**Promotion discipline (rules):**
1. New code starts in `activity/<feature>/`.
2. Shared by 2+ activities on the same platform → promote to `ui/androidtv/`.
3. Shared by 2+ platforms → candidate for `ui/common/`, but first ask whether it is really a domain model (then `domain/`, not UI).
4. Business logic never promotes into `ui/` — it goes to `domain/` immediately (dependency rule overrides locality).

**Alternatives considered.**
- *Feature-first at top (`main/ui/…`, `activity/main/androidtv/…` as sibling feature roots):* considered seriously (user proposal); partially adopted. Rejected as top-level axis because (a) the domain-imports-nothing dependency rule must be visible in the first directory listing, and (b) platform-variant subpackages buried inside every feature folder make the platform seam invisible. Beck's locality is preserved *inside* `activity/<feature>/` instead.
- *Pre-built platform packages (`ui/androidTv/<feature>` + `ui/common/<feature>` from day one):* rejected — pre-promotes shared buckets before a second consumer exists; predictions become dumping grounds.
- *Single `ui/features/<feature>` tree (original findings draft):* superseded by this decision.
- *Branch-based `AdaptiveMediaCard` (`if (isTvDevice())` selecting tv.material3 vs material3 inside one composable):* rejected — couples both design systems into one interface and leaks an ambient runtime fact into call sites; the package is the seam instead.
- *Slot-based platform theming (shared screens, platform-injected slots):* rejected — hides platform semantics behind slot contracts; contradicts the platform-isolation direction.
- *Feature-first `ui/features/<feature>/{common,androidtv,…}` nesting (Candidate 2):* rejected — platform seam must be visible at the tree top; cross-platform package violations become grep work instead of glance work.

**Consequences.**
- Platform variants live inside the feature that varies: `activity/main/mobile/` appears with the first mobile slice; `androidxr`/`desktop` only when real code exists (two-adapter rule). TV-only screens (ServerSelection, Login) get no platform subpackage until needed.
- Promotion destinations for shared UI atoms are `ui/androidtv/` (per-platform shared) and `ui/common/` (cross-platform shared). The findings' earlier `ui.components` path is superseded by this discipline (see §8.1 Rule 3).
- The `feature_package_structure.puml` diagram is pending regeneration (⚠️ flagged in findings).
- Future Gradle-module split maps cleanly onto this tree (`:feature:main` from `activity/main/`).

---

### D6. Gradle Module Architecture

**Context.** Seven modules exist with uneven purpose: `:serenity-common` (mvi kernel, Result, media contract models, `rest/SerenityClient`), `:emby-lib` (Emby protocol + UDP discovery, `api()`-exposing its deps), `:jellyfin-lib` (Jellyfin protocol, WIP), `:serenity-android-common` (2 files — `mediacodec/`), `:subtitle-converter` (legacy subtitle formats), `:manager` (vendored retrofit-url-manager fork), plus build-infra modules. The question: keep everything in `:serenity-app` or split new layers into modules?

**Decision.** **All new `domain/`, `data/`, `activity/`, `ui/`, `di/` structure lives inside `:serenity-app` as packages — no new Gradle modules.** Modularization thresholds are unmet (features < 10 files, single nav graph, no cross-app sharing). Existing modules get targeted actions:

| Module | Target role | Actions |
|---|---|---|
| `:serenity-common` | Shared domain/contract kernel (pure Kotlin): `mvi/` kernel, `repository/Result`, `media/model` contract interfaces, `rest/SerenityClient` port | Keep. Phase 5: delete `channels/ServerChannel` (EventBus artifact) and `annotations/` |
| `:emby-lib` | Data adapter (Emby protocol + UDP discovery) behind `ServerRepository` | Keep. Change `api(project(...))` → `implementation(...)` unless types appear in public signatures |
| `:jellyfin-lib` | Data adapter (Jellyfin) — **WIP, intentionally not yet consumed** | Keep as-is; second adapter validating the `ServerRepository` seam; integrate when ready |
| `:serenity-android-common` | *(folded)* | Fold `mediacodec/` (2 files) into `:serenity-common`; delete module in Phase 5 (after emby-lib `api` cleanup). Deletion test fails: pass-through container |
| `:subtitle-converter` | Legacy subtitle conversion | **Remove in favor of Media3 built-in subtitle support.** Keep building until the player slice drops it; delete in Phase 5 |
| `:manager` | Vendored third-party | Untouched |
| `:lint-rules`, `:baseline-profile` | Build infra | Untouched |

**Target dependency direction:** `:serenity-app` → `:emby-lib` (or `:jellyfin-lib`) → `:serenity-common`; UI never touches protocol libs directly — only through `domain/` interfaces implemented in `data/`.

**Alternatives considered.**
- *Split `:core:model` / `:core:data` / `:feature:*` modules now:* rejected — package boundaries deliver the same seams without module ceremony at current size; revisit at threshold.
- *Fold `:serenity-android-common` contents into `:serenity-app`:* rejected in favor of `:serenity-common` — mediacodec is a shared capability, not app UI/domain; `:serenity-common` keeps it consumable by protocol libs.

**Consequences.**
- settings.gradle drops to 6 modules after Phase 5.
- `:serenity-common` is confirmed as the shared contract kernel; whether it grows into the cross-app *domain* module (absorbing `Movie`/`Series`/`VideoContentInfo`) is open (**G6**).
- How `ServerRepository` selects the Emby vs. Jellyfin adapter (DI-graph protocol binding vs. repository-level strategy) is open (**G7** — decide at integration time).

---

### D7. Adaptive Layout Doctrine (Within-Platform Sizing)

**Context.** The app targets TV now and mobile/foldable/desktop later. The original findings draft proposed per-device packages (`foldable`, `phone`, …) and a branch-based `AdaptiveMediaCard`.

**Decision.** **Per Google's adaptive guidance, within a platform all size decisions use window size classes computed once at the app-level composable and passed down as state — never physical device type checks.** Foldables/tablets/desktop are handled *inside* the platform's screens via size classes + Nav3 adaptive scenes; `foldable` is **not a package** (folded/unfolded is window state, not device identity). Composables receive full data (even fields unused at compact widths) so layouts stay stateless across resize/fold events. Individual (non-content-level) composables never read global window metrics — they adapt via `BoxWithConstraints`/modifiers to the width they are given. Size logic is confined to app-level and content-level composables only.

**Alternatives considered.**
- *Per-device-type packages for every form factor (`foldable`, `phone`, `androidxr`, `desktop` from day one):* rejected — device identity is the wrong decision axis (a tablet in split-screen is compact-width; a foldable unfolded is expanded-width); empty packages are ceremony (two-adapter rule).
- *Branch-based `AdaptiveMediaCard`:* rejected (see D5).
- *Slot-based adaptation:* rejected (see D5).

**Consequences.**
- Fold/posture behavior (tabletop split panes, fold/unfold switching) is expressed with `androidx.window` posture APIs + Nav3 adaptive scenes inside the owning platform package (§6).
- TV and XR remain genuinely distinct platforms (different design system + input model), so they keep their own package seams.

---

### D8. Error-Handling Policy (Single Contract)

**Context.** Two mechanisms existed: sealed `Result` (already in `:serenity-common`, orphaned) and per-presenter try/catch recipes. The original checklist mandated catching without saying what to do with the caught error.

**Decision.** **Repositories that access external network data sources return `Result`** (sealed `Success`/`Error`); presenters map errors into `State`/`Effect`; the explicit `catch (CancellationException) { throw e }` pattern applies only at the presenter coroutine boundary. `runCatching` inside coroutines is prohibited (swallows cancellation).

**Alternatives considered.**
- *Catch-and-map in every presenter without `Result`:* rejected — error modes become undocumented interface facts; the sealed channel already exists.
- *Full `DiscoveryStatus`-style sealed error taxonomy everywhere:* rejected until callers need it (same deferral rule as D3 Candidate C).

**Consequences.** `Result` stays free of Moxy/presentation dependencies; every feature contract's `State` must include an explicit error/failure representation (currently only ServerSelection's is spelled out — extend per slice).

---

## 3. Architectural Rules (Binding for All Migrated Screens)

All migrated screens follow the **Pure-Core Pragmatic UDF / MVI Architecture Reference** ([prompts/agents/serenity_mvi.md](../prompts/agents/serenity_mvi.md)).

**Reference diagrams:**
- Feature Package Structure: [feature_package_structure.puml](../docs/diagrams/feature_package_structure.puml) (⚠️ pending update to D5 tree; findings' package tree section retained for audit trail only)
- MVI Components & Interfaces: [mvi_components.puml](../docs/diagrams/mvi_components.puml)
- Class Architecture: [mvi_architecture.puml](../docs/diagrams/mvi_architecture.puml)
- StateFlow Sequence: [mvi_stateflow_sequence.puml](../docs/diagrams/mvi_stateflow_sequence.puml)

**Golden rules:**
1. **ViewModel is the Presenter (D2):** `ViewModel` implements `<Feature>Contract.Presenter`; no `PresenterImpl`; DI binds repositories/trackers only.
2. **Strict interface contracts:** views depend only on `<Feature>Contract.Presenter`, never concrete ViewModel logic.
3. **Streamlined `(I, VS, E)` types:** `@Immutable data class State : MviViewState`, `sealed interface Intent : MviIntent`, `sealed interface Effect : MviEffect`, `interface Presenter : MviPresenter<Intent, State, Effect>`.
4. **StateDelegate composition:** presenters compose `StateDelegate<VS, E>` via `by stateDelegate`; no abstract base presenter classes.
5. **Lifecycle-aware collection:** `collectAsStateWithLifecycle()` for state; effects collected inside `LaunchedEffect` with `repeatOnLifecycle(STARTED)` semantics. No generic screen wrapper.
6. **Structured concurrency safety:** no `runCatching` in coroutines; `catch (e: CancellationException) { throw e }` then `catch (e: Exception)` at the ViewModel boundary only (D8). Heavy IO/DB operations run explicitly on `Dispatchers.IO`; state updates are atomic via `updateState { it.copy(...) }`.
7. **Dependency inversion (DIP):** no `FirebaseAnalytics`, `android.content.Intent`, `SharedPreferences`, `Handler`, or EventBus in presentation; everything behind domain interfaces.
8. **Anti-pattern purge:** no `onActivityResult`, `startActivityForResult`, `Handler.postDelayed`, `recreate()`, or magic constants (`5000L`, `2000`, `"8096"`, `"32400"`).
9. **No side-effects in `init {}`:** presenter init blocks MUST NOT trigger network or database calls; initial data loads happen only via `processIntent(Intent.Load)`.
10. **Views and ViewModels depend on interfaces:** post-D2, the ViewModel *is* the Presenter, so both the view layer and the ViewModel depend only on `<Feature>Contract.Presenter` and the domain interfaces — never on concrete implementation classes.

---

## 4. Screen Inventory & Migration Targets

### 4.1 Leanback Support Fragment Screens (require `androidx.tv.material3` + D-pad routing)

1. **Details Screen** — `DetailsActivity.kt`/`DetailsFragment.kt` (extends `DetailsSupportFragment`; `ArrayObjectAdapter`, `FullWidthDetailsOverviewRowPresenter`, `MoviePresenter`, `EpisodeVideoPresenter`).
   → `VideoDetailsScreen`: tv.material3 poster/hero backdrop, D-pad action buttons (*Play*, *Resume*, *Watch Trailer*), horizontal `LazyRow` with `Modifier.focusRestorer()` for episodes/related.

2. **Search Screen** — `SearchActivity.java`/`MovieSearchFragment.java` (`SearchSupportFragment`, `SearchResultProvider`).
   → `SearchScreen`: `OutlinedTextField` in focusable TV `Surface` with Back-key `onPreviewKeyEvent` interception; live-filtering `LazyVerticalGrid` of `CompactCard`s.

3. **TV Settings & Preferences** — `LeanbackSettingsActivity.java`, `SettingsFragment.java`, `ManualServerActivity.kt`, `ManualServerSettingsFragment.kt`, `res/xml/preferences.xml`, `res/xml/manual_server_preferences.xml` (legacy Leanback preference fragments + XML preference screens).
   → Declarative `TvSettingsScreen` + `TvManualServerSettingsScreen`, following 10-foot design guidelines:
   - **Dual-pane:** left category pane (30–35%), right detail pane (65–70%).
   - **`ListItem`/`DenseListItem` rows:** `headlineContent` (title), `supportingContent` (summary), `trailingContent` (control).
   - **Behavior matrix:** boolean toggle → `Switch`, instant on D-pad CENTER; choice → modal list with `RadioButton`s, pre-focused via `FocusRequester`; text/network input → modal dialog with `OutlinedTextField` in TV `Surface`, `onPreviewKeyEvent` intercepting `Back`/`Escape`; screen actions → chevron `ListItem` to target screens (e.g., `OverscanSetupScreen`).
   - **D-pad rules:** Right enters detail pane; BACK returns focus to category pane; focus scaling (`focusedScale = 1.02f`) + high-contrast outlines; first item gets initial focus via `FocusRequester`.
   - **Cleanup:** eradicate `@style/LeanbackPreferences`, `preferenceTheme` from styles/themes.

4. **Main Catalog Browse** — `MainActivity.kt`, `MainMenuFragment.kt`, `MainMenuVideoContentVerticalGridFragment.kt` (`HorizontalGridView`, `RowsSupportFragment`, `ArrayObjectAdapter`, `ListRowPresenter`, `SerenityPagingDataAdapter`).
   → `ImmersiveBrowseScreen`: `LazyColumn` of categorized `LazyRow`s, `LocalBringIntoViewSpec` pivot scrolling, `focusRestorer()`, dynamic hero background.

### 4.2 Core 10-Foot TV Workflows

5. **Video Playback** — `ExoplayerVideoActivity.kt` (ExoPlayer + legacy media controller + `VideoKeyCodeHandlerDelegate`).
   → Media3 Compose `PlaybackScreen` with `PlayerSurface`, `PlayPauseButton`/`SeekBackButton`/`SeekForwardButton` (`media3-ui-compose-material3`), D-pad seeking. Subtitles via Media3 built-in support (see D6 — subtitle-converter removed).

6. **User Login & Profile Selection** — `LoginUserActivity.kt` (`FlexboxLayout` profile grid).
   → `AuthenticationScreen`: focusable profile cards, TV `Surface(scale = …)`, D-pad form navigation.

7. **Server Selection** — `ServerSelectionActivity.kt` (list view XMLs for Emby/Plex).
   → `activity/serverselection/` package (D5) with MVI architecture:
   - **`ServerSelectionContract`**: `State` includes `CheckingPreferred`, `Loading`, `ServerList` (Preferred/Manual as first-class value from `PreferencesRepository`, not a synthetic discovered-server entry — D3).
   - **`ServerSelectionViewModel`**: implements Presenter (D2); composes `StateDelegate`; auto-routing guard checks preferred-server state before first render, emitting `Effect.NavigateToLogin` or `Effect.NavigateToMainTV` (no flicker); repository calls return `Result` (D8).
   - **`ServerSelectionScreen`**: collects state/effects directly; initial D-pad focus on the preferred server tile via `FocusRequester` + `LaunchedEffect`; overscan padding; tv.material3 `Button`/`CompactCard`.
   - **Purge:** `activity_server_selection.xml`, button/item XMLs, `Handler.postDelayed(5000L)`, `onActivityResult`, `recreate()`, magic numbers.
   - **Tests:** `ServerSelectionViewModelTest` — auto-redirect, discovery success/failure (faked `ServerRepository` returning `Result`), server selection; minimal Robolectric surface (G2 boundary).

### 4.3 XML Views & Sub-Components (incremental conversion; tv.material3 primitives throughout)

1. **Status Overlay FrameLayout** (`status_overlay_view.xml`, `movie_status_overlay.xml`) → TV `CompactCard`/`ClassicCard` with `CardDefaults.scale(focusedScale = 1.1f)`, overlay slots for watched badges/progress.
2. **Poster Indicator Views** (`poster_indicator_view.xml`, `poster_tvshow_indicator_view.xml`) → metadata card composable with TV typography/shape standards.
3. **TV Clock** (`clock_layout.xml`, `TextClock.java`) → `TvClock` composable with `LaunchedEffect` ticks.
4. **Password Input Dialog** (`dialog_password_input.xml`) → TV dialog wrapping `OutlinedTextField` in TV `Surface`, `onPreviewKeyEvent` for D-pad Back/Escape, `ImeAction.Done`.
5. **About Dialog** (`about.xml`) → TV modal: version, credits, open-source licensing.
6. **Overscan Calibration** (`overscan_setup.xml`, `OverscanSetupActivity.java`) → full-screen alignment overlay composable.
7. **Audio/Subtitle Track Selection** (`chooser_row.xml`, `track_listview_layout.xml`, `audio_playback.xml`) → TV modal sheet with `ListItem`/`DenseListItem`, `FocusRequester` on the selected track.

---

## 5. Dead / Obsolete Layouts (Purge Directly — Do Not Migrate)

| File Path | Status | Notes |
|---|---|---|
| `res/layout/movie_custom_actionbar.xml` | **Dead Code** | Only included in unused `activity_movie_browser.xml`/`activity_episode_browser.xml` |
| `res/layout/season_custom_actionbar.xml` | **Dead Code** | Unreferenced |
| `res/layout/tvshow_custom_actionbar.xml` | **Dead Code** | Unreferenced |
| `res/layout-large/activity_movie_browser.xml` | **Dead Code** | Unreferenced (ignored in `lint.xml`) |
| `res/layout-large/activity_episode_browser.xml` | **Dead Code** | Unreferenced |

---

## 6. Form-Factor Architecture

**Target focus:** 10-foot TV / Android XR (primary, `androidx.tv.material3` — D-pad spatial focus routing, `focusRestorer()`, `focusedScale`, high-contrast palettes); ChromeOS/Books/tablets (stretch, `androidx.compose.material3` + `WindowSizeClass`, `NavigationSuiteScaffold`, hover states, keyboard shortcuts — no TV focus scaling).

**Canonical screen-by-screen form-factor specs live in findings §6.D** (browse, details, playback, settings across TV / unfolded foldables / compact phone / tabletop posture); this section governs the architecture that makes them possible, per D7:

- Size classes computed once at the app-level composable (via `androidx.window` adaptive info), passed down as state — never device-type checks.
- Width-class mapping: Compact (< 600dp) → bottom `NavigationBar`, single-column grids; Medium (600–840dp) → `NavigationRail`, two-column; Expanded (> 840dp) → `PermanentNavigationDrawer`/dual-pane master-detail; Tabletop posture → split panes across the hinge (top: playback canvas/backdrop; bottom: controls/metadata).
- Fold/unfold and posture changes switch layouts in real time without losing user state or playback position (stateless layouts + full-data models per D7).
- Nav3 adaptive scenes (list-detail, two-pane, supporting pane) implement the two-pane Settings layout and folded/unfolded switching.
- Subtitles: Media3 built-in support (see D6).

---

## 7. Phased Migration Roadmap

```mermaid
flowchart TD
    P1[Phase 1: Foundation & MVI Kernel\n- Consolidate java/ source tree into kotlin/ (early, unblocks all moves)\n- TvTheme setup with androidx.tv.material3\n- StateDelegateImpl + MVI kernel in serenity-common\n- ServerRepository (StateFlow) & PreferencesRepository (DataStore)\n- Core atomic components: Cards, Badges, Indicators] --> P2
    P2[Phase 2: Standalone Views & Leaf Screens\n- StatusOverlay & PosterIndicator composables\n- SettingsScreen & ServerSelectionScreen\n- Password & About Dialogs] --> P3
    P3[Phase 3: Core Discovery & Search Screens\n- SearchScreen with D-pad IME preview handling\n- Main Catalog BrowseScreen with focusRestorer] --> P4
    P4[Phase 4: Details & Media Playback\n- VideoDetailsScreen\n- Media3 PlayerSurface PlaybackScreen\n- Media3 native subtitles (drop subtitle-converter)] --> P5
    P5[Phase 5: Cleanup & Unification\n- Delete legacy Leanback themes, presenters, adapters\n- Purge obsolete XML layouts\n- Remove Moxy & legacy MVP plumbing (EventBus server map, StringPreference triad)\n- Fold serenity-android-common into serenity-common\n- Remove subtitle-converter module\n- Consolidate java/ source tree into kotlin/]
```

**Gating:** Phase 1 must deliver `StateDelegateImpl` and both repositories before any feature slice; G2 must be resolved before the first feature slice. The `java/`→`kotlin/` consolidation is an **early Phase 1 step** (D5 says it precedes all moves; it is not deferred to P5 — P5's consolidation line covers any stragglers introduced during migration).

---

## 8. Mandatory Quality Gate: Per-Slice Verification Checklist

Before any screen migration specification, PR, or implementation slice is considered complete, the implementation MUST undergo a Critical Code Review using the `@code-reviewer` persona — evaluated against Kent Beck's 4 Rules of Simple Design, Clean Architecture (DIP), Kotlin/Coroutines best practices, Serenity MVI architecture, and Compose TV 10-foot ergonomics. This checklist is the authoritative input for migration plans, feature specs, and agent guidance (`@leanback-to-compose-tv-migration`, `@migrate-xml-views-to-jetpack-compose`, `@code-reviewer`, `@tdd`).

**Skill selection:**

| Skill | Selection Criteria | Target Components |
|---|---|---|
| `@leanback-to-compose-tv-migration` | Screens inheriting from Leanback Support Fragments (`DetailsSupportFragment`, `SearchSupportFragment`, `LeanbackSettingsFragment`, `RowsSupportFragment`) or 10-foot workflows needing tv.material3, D-pad focus routing, Media3 TV playback | Catalog Browse, Details, Search, TV Settings, Video Playback, User Login, Server Selection |
| `@migrate-xml-views-to-jetpack-compose` | Individual XML layouts, custom compound views, dialogs, overlays migrated incrementally via Compose interoperability (`ComposeView`) | `StatusOverlayFrameLayout`, `PosterIndicatorView`, `TextClock`, password/about dialogs, overscan setup, popup overlays |

### 8.1 Kent Beck's 4 Rules of Simple Design
1. **Passes all tests (testability first):** presenter logic 100% covered by fast pure-Kotlin JUnit tests on the JVM (zero Robolectric/Android dependencies); `state` updates, intent processing, and single-fire effects verified via `kotlinx.coroutines.test.runTest`. Unit tests use MockK (no annotations) with constructor injection / InjectingTest patterns.
2. **Reveals intent (expressive domain modeling):** strongly typed domain entities, sealed interfaces, and value classes replace raw strings, untyped maps, and magic constants; names describe business domain intent with no legacy prefixes (`Moxy`, `Leanback`, `Fragment`, `LB`).
3. **No duplication (DRY & single source of truth):** single source of truth for business rules, state transformations, and UI-state mapping; shared UI elements (focus cards, posters, indicators, overscan containers) promoted per D5's discipline — to `ui/androidtv/` when 2+ activities share them, to `domain/` when they're really models (this supersedes the findings' original `ui.components` path; see D5).
4. **Minimal elements (YAGNI & clean purge):** migrated XML layouts, menu XMLs, legacy View presenters, array adapters, `Handler`s, `recreate()` calls, and `onActivityResult` callbacks are completely deleted — no speculative abstractions, dead code paths, or unused helpers.

### 8.2 Clean Architecture & DIP
- Zero `android.*` imports in `domain/`; ViewModels' `androidx.lifecycle` usage confined to the framework boundary (final split per G2).
- Framework SDKs (Firebase Analytics, SharedPreferences, ExoPlayer, Android system services) isolated behind domain interfaces (`AnalyticsTracker`, `PreferencesRepository`, `MediaRepository`, …).
- Toothpick `<Feature>Module` binds the domain dependencies the ViewModel consumes — never presenter interfaces (D2).

### 8.3 Kotlin & Structured Coroutines
- No `runCatching` in coroutine scopes; explicit `catch (e: CancellationException) { throw e }` then `catch (e: Exception)` (D8).
- Coroutine jobs execute within the ViewModel's `viewModelScope`; heavy IO/DB on `Dispatchers.IO`.
- Atomic state updates via `updateState { it.copy(...) }`; no side-effects in `init {}` — initial loads only via `processIntent(Intent.Load)`.

### 8.4 Serenity MVI Presentation Model
- `(I, VS, E)` contract types per Rule 3 of §3; `StateDelegate` composition via `by stateDelegate`.
- Views observe via `collectAsStateWithLifecycle()`; effects collected inside `LaunchedEffect` with `repeatOnLifecycle(STARTED)` semantics; no generic screen wrapper.

### 8.5 Compose TV 10-Foot Ergonomics
- Design system: `androidx.tv.material3` primitives (`Surface`, `Button`, `CompactCard`, `ClassicCard`, `ListItem`).
- Initial D-pad focus on the primary interactive element via `FocusRequester` + `LaunchedEffect(stateKey)` on screen entry/content load.
- `Modifier.focusRestorer()` on category rows (`LazyRow`) to restore last-focused item when moving vertically across catalog lists.
- Root overscan padding (`padding(horizontal = 48.dp, vertical = 24.dp)` or `32.dp`); text columns constrained with `Modifier.widthIn(max = 600.dp)`.
- Input fields in TV `Surface` attach `Modifier.onPreviewKeyEvent` to intercept `Key.Back`/`Key.Escape` on `KeyUp` (dismiss virtual keyboard without leaving the screen).

### 8.6 Remediation & Verification Protocol
If a review identifies ANY violation:
1. The migrating agent/developer MUST NOT mark the task complete.
2. All defects are remediated immediately.
3. The checklist is re-executed until 100% compliance is verified.

---

## 9. Grilling Log & Open Items

> G4 and G5 are **RESOLVED** via the improve-architecture round; their decisions are D3 (alternatives section) and D5/D6/D7 respectively. G1–G3 are committed grilling sessions; G6/G7 are candidates. The original G-numbering maps to the Gap Analysis (codebase-design pass): G1–G5 correspond to Gaps 3, 5, 6, 2, 8.
>
> This log doubles as the **last-responsible-moment register** (see §10): each G-item is a deliberately deferred decision with a stated drop-dead gate ("before first slice," "at Jellyfin integration"), not unfinished work. The associated documentation lifecycle impact of each decision is tracked in §11.2.

| # | Topic | Type | Notes |
|---|---|---|---|
| G1 | `PreferencesRepository` scoping (singleton vs. not) and DataStore Preferences migration strategy (coexistence with legacy SharedPreferences, typed `ServerConnection` value) | **Grilling session** (explicitly requested) | Per D3's resolution (G4), this repository also owns the preferred-server/`ServerConnection` concept |
| G2 | MVVM/MVI split: how much logic stays `androidx`-free for Robolectric-free testing; whether `MviPresenter` needs a lifecycle/scope hook | **Grilling session** | ViewModel-is-presenter decided (D2); pure-core/testing boundary must resolve before the first feature slice |
| G3 | Nav3 across multiple activities: `NavKey` taxonomy, per-Activity graph boundaries, cross-Activity effect mapping, return-results adoption | **Grilling session** (optional; may resolve via findings) | Nav3 direction confirmed (D4); details open |
| G4 | `ServerRepository` interface design | **RESOLVED** | Decision: Candidate A′ (minimal discovery interface + `isDiscovering`); connection state in `PreferencesRepository`; Candidates B/C rejected — see D3 |
| G5 | Platform package structure & composable isolation | **RESOLVED** | Decision: activity-first packages + promotion discipline + within-platform size classes — see D5/D7 |
| G6 | Do feature domain models (`Movie`, `Series`, `VideoContentInfo`) move from `serenity-app` `domain/model/` into `:serenity-common` (making it the true cross-app domain module) or stay app-local? | **Grilling session** (candidate — interacts with G1/G2) | Affects whether `:serenity-common` grows into a shared domain module across app variants |
| G7 | `:jellyfin-lib` integration: how `ServerRepository` selects/serves the Emby vs. Jellyfin adapter (DI-graph protocol binding vs. repository-level strategy) | **Grilling session** (candidate — at Jellyfin integration time) | jellyfin-lib confirmed WIP and needed; second adapter validating the seam. Decide the mechanism at integration, not now |

---

## 10. ADR Extraction Plan (Last-Responsible-Moment Sequencing)

Formal ADRs are extracted from this document (target: `.github/prompts/plans/adr/ADR-<YYYYMMDD>-<kebab-case>.md`, per the improve-architecture skill's ADR template) — but **sequenced by the last responsible moment, not up front** (Fowler/Sadalage: make irreversible decisions late, only when a coincidence of needs forces them). An ADR describing an undecided decision is fiction; ADRs for pending grilling items are written only after their grilling resolves.

| ADR | Source | Title | When to write |
|---|---|---|---|
| ADR-5 | §D5 | Activity-first package architecture with promotion discipline | **Now** — gates Phase 1 and every slice |
| ADR-6 | §D6 | Gradle module roles, folds, and removals | **Now** — gates Phase 1 module actions |
| ADR-3 | §D3 | StateFlow-backed domain repositories replacing EventBus/globals | **Phase 1 start** — written when the repositories are first implemented |
| ADR-1 | §D1 | Strangler-fig vertical-slice Moxy-to-MVI/Compose migration | **With the first slice** — the routing-point decision materializes then |
| ADR-2 | §D2 | ViewModel-as-Presenter: MVI laid over MVVM, Moxy eliminated | **After G2 resolves** — the pure-core split is undecided; premature ADR would be fiction |
| ADR-4 | §D4 | Navigation 3 across retained multiple activities | **After G3 resolves / at the first NavKey** — NavKey taxonomy is an LRM decision |
| ADR-7 | §D7 | Within-platform window-size-class adaptive doctrine | **When the first mobile slice lands** — adaptive doctrine with zero mobile code violates YAGNI for planning artifacts too |

Rejected alternatives are already recorded per decision (§2) so each extracted ADR satisfies the 'Alternatives considered' gate. The Grilling Log (§9) doubles as the **last-responsible-moment register**: G-items are deliberately deferred decisions with stated drop-dead gates, not unfinished work.

---

## 11. Documentation, Skill & Agent-Context Lifecycle

Agent-facing instructions (skills, `prompts/agents/*`, diagrams) are **production assets**: they steer every agent that touches this codebase. Stale instructions actively mislead — they are a defect, not clutter (Fowler: docs drift is worse than docs absence).

### 11.1 Document Hierarchy (Non-SDD Status of This Document)

This document is a **product specification**, not an SDD spec. Real SDD phases (per `prompts/plans/sdd_implementation_v1.md` / `SPEC_WRITER.md`) are created downstream:

```
migrate-to-compose-findings.md   (raw audit — historical record)
        ↓ distilled into
migrate-to-compose-prd.md        (this document — decisions D1–D8, ADR-ready)
        ↓ extracted into
ADR-1…ADR-7                      (formal decision records — sequenced per §10 LRM)
        ↓ implemented through
TASK_SPECs / SDD phases          (actual implementation specs, one per slice)
```

§7's roadmap is a **sequencing plan**, not an SDD phase structure.

### 11.2 Staleness Map

| Artifact | Goes stale at | Action |
|---|---|---|
| `prompts/agents/serenity_mvi.md` | **Now — before first slice** | ⚠️ Written against the original pure-core `PresenterImpl` model; D2 supersedes it pending G2. Review against D2 before the first slice (update is G2-informed, not phase-driven) |
| `framework-toothpick` skill | Phase 1 | Update: binding examples move from presenter interfaces to repositories/trackers (D2) |
| `architecture-core` skill | Phase 1 | Update: add repository/MVI-kernel data-flow vocabulary (StateFlow repos, Result contract) |
| `framework-moxy` skill | First feature slice (Phase 2) | **Deprecate** (mark + point at spec §D2); remove at fig removal |
| `ui-leanback` skill | Phase 1–2 | **Deprecate** (mark + point at migration skills); remove at fig removal |
| `ui-refactor` skill | Phase 1–2 | **Deprecate** (mark + point at migration skills); remove at fig removal |
| `prompts/agents/architecture.md`, `ui-standards.md`, `CODE_REVIEW.md`, `FRAMEWORKS.md` | Phase 1–2 | Update Golden Standards to Compose/MVI as each migration PR lands |
| `docs/diagrams/feature_package_structure.puml` | Phase 1 | Regenerate to the D5 activity-first tree |
| `leanback-to-compose-tv-migration`, `migrate-xml-views-to-jetpack-compose` skills | Valid throughout; retire at **fig removal (Phase 5)** | These are the active adapter layer of the strangler fig — keep until the last legacy screen dies |
| `testing-mockk` skill | Phase 2 | Minor update: presenter-test examples move from Moxy presenters to ViewModel-as-presenter |

### 11.3 Same-PR Rule (Fowler: docs change in the changeset that changes the world)

The rule that supersedes any "staged per-phase" or "end-of-project" cleanup batch:

> **Any change that invalidates a skill, prompt, or diagram updates that asset in the same PR that changes the world it describes.**

Deferring context-doc updates to a later phase is a big-batch integration of documentation — the same anti-pattern as long-lived feature branches, producing semantic merge hell at the end. A PR that migrates a screen to ViewModel-as-presenter but leaves `serenity_mvi.md` describing `PresenterImpl` leaves the repo in a broken state for the next agent, exactly like committing code that doesn't compile.

### 11.4 Deprecation Protocol for Legacy Skills

Legacy-world skills are **deprecated, not deleted, not silently retained** (Fowler's API-evolution stance):

1. The moment a decision is implemented that invalidates a skill (e.g., D2 lands → `framework-moxy` stale), the skill gets a **deprecation marker** at the top pointing at its replacement ("ViewModel-as-presenter: see spec §D2") — readable but marked, because during migration an agent may still legitimately need to understand the legacy code being strangled.
2. Removal happens at **fig removal (Phase 5)**, when the last consumer of the knowledge disappears.
3. The migration workhorse skills are not legacy — they retire when the fig is gone, not before.

### 11.5 Phase 5 Gate Addition

Fig removal (Phase 5) is complete only when:
- Legacy skills (`framework-moxy`, `ui-leanback`, `ui-refactor`) are removed (not just marked), and the two migration skills are retired;
- All `prompts/agents/*` documents describe the Compose/MVI end-state with zero Moxy/MVP/XML/Leanback references;
- `feature_package_structure.puml` matches the shipped tree;
- Zero agent-context drift is verified: no skill, prompt, or diagram instructs patterns that the codebase no longer contains.
