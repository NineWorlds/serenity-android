# ADR-20270101-10-compose-state-recomposition-and-lazy-layout-architecture

> Source audit: `todo/compose-performance-audit.md` (Findings 1.1, 1.2, 1.3, 1.4, 2.1, 2.2, 2.3, 2.4, 2.5, 2.7, 2.8, 2.9, 2.14, 2.15, 2.16, 3.1, 3.2, 3.3, 3.4, 3.5, 3.6, 3.7, 3.9, 3.10, 3.11 keyboard, 3.12, 3.13, Section 5, and Section 7).
> Companion ADRs: ADR-20270101-08 (release optimization and Baseline Profiles), ADR-20270101-09 (image loading and graphics pipeline).

## Status
Proposed

## Context
The Compose screens in `:serenity-app` run on Compose BOM `2026.12.00` (Compose 1.13.x, with `computedStateOf`, keyed `SideEffect`, and Strong Skipping Mode). The performance audit identified systemic recomposition, lazy-list recycling, and concurrency issues that break the 16 ms frame budget on low-end Android TV devices: `TvTheme` allocates a fresh `ColorScheme` on every recomposition; high-frequency state (`focusedItem`, `focusedEpisode`, `currentPosition`, clock ticks, per-row loading flags, and `actionOverlayEpisodeId`) is bundled at parent or root scopes; lazy containers omit Bundle-saveable `key` and `contentType` or use prohibited index keys; unstable lambdas and per-item `CompositionLocal` reads defeat skipping; repositories re-allocate `VideoContentInfo` instances across fetches; and ViewModels run sequential category loads or uncanceled search jobs.

## Analysis findings
| Metric | Value |
|--------|-------|
| File(s) | `TvTheme.kt`, `MainActivity.kt`, `ImmersiveBrowseScreen.kt`, `BrowseViewModel.kt`, `TvClockViewModel.kt`, `VideoDetailsScreen.kt`, `SearchScreen.kt`, `SearchViewModel.kt`, `PlaybackScreen.kt`, `PlaybackViewModel.kt`, `PlaybackComposeActivity.kt`, `PosterIndicatorScreen.kt`, `ServerSelectionScreen.kt`, `AuthenticationScreen.kt`, `TvSettingsScreen.kt`, `TvSettingsComposeActivity.kt`, `AboutDialog.kt`, all 6 Compose Activities, and media repositories |
| Audit findings covered | 1.1, 1.2, 1.3, 1.4 (Critical); 2.1, 2.2, 2.3, 2.4, 2.5, 2.7, 2.8, 2.9, 2.14, 2.15, 2.16 (High); 3.1, 3.2, 3.3, 3.4, 3.5, 3.6, 3.7, 3.9, 3.10, 3.11 keyboard, 3.12, 3.13 (Medium); Sections 5 and 7 |
| Guardrails | No `@Stable`/`@Immutable`/`ImmutableList` on domain/collection models; no index lazy keys; retain `collectAsState()` for in-memory ViewModel `StateFlow`s; no snapshot state values in `remember` keys around `computedStateOf` |

**Key issues:**
- Whole-tree invalidation from `TvTheme` allocating `tvDarkColorScheme()` on every recomposition (1.1), root-level clock collection and 3x/min formatting (1.4), and bundled `BrowseState.Content` / `PlaybackState.Playing` / `VideoDetailsState.Content` state (2.3, 2.5, 2.7).
- Lazy list rebinds and lost slot reuse across 7 screens due to missing `key`/`contentType` or index-based keys (1.3, 3.4), per-item `CompositionLocal` reads (2.16), and positional-index click callbacks in search (2.4).
- Unmemoized lambdas in `CategoryRow` (1.2) and all 6 Compose Activities (2.9), plus fresh `VideoContentInfo` allocations defeating Strong Skipping `===` checks (2.8).
- Sequential category loading (2.1), uncanceled search jobs (3.13), `CategoryRow` `LaunchedEffect` + `snapshotFlow` restart churn (3.12), non-suspending `LaunchedEffect` focus calls (3.9), repeated `setContent` in `TvSettingsComposeActivity` (2.15), and main-thread `PackageManager.getPackageInfo` Binder IPC in `AboutDialog` (3.10).

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why this order |
|---|-------|---------------|----------|----------------|
| 1 | `TvTheme` constant hoisting and framework color routing | UI / Theme | P1 | 1-line fix stopping whole-tree recomposition on every screen |
| 2 | Bundle-saveable `key` and `contentType` across all lazy layouts and `TopMenuBar` `Row` | UI / Lazy | P1 | Unblocks incremental row publishing, scroll anchors, and slot reuse |
| 3 | Root and leaf state splitting (Clock, Browse, Details, Playback) with Compose 1.13 `computedStateOf` | State / MVI | P1 | Isolates high-frequency updates to leaf composables |
| 4 | Strong Skipping instance reuse (`VideoContentInfo`), lambda stabilization, and hoisted `CompositionLocal` reads | Data / UI | P1 | Enables O(1) `===` skipping without stability annotations |
| 5 | ViewModel concurrency, deduplication, and job cancellation (`BrowseViewModel`, `SearchViewModel`) | State / Async | P2 | Cuts home load time (2 to 5 s) and prevents stale search overwrites |
| 6 | Compose 1.13 keyed `SideEffect`, `TvSettingsComposeActivity` state fix, `AboutDialog` IPC removal, and screen hygiene | UI / Effects | P2 | Eliminates tree teardown, main-thread IPC, redundant effects, and minor allocations |

## Extraction details

### 1. `TvTheme` constant hoisting and framework color routing (P1)
**Covers:** Audit Findings 1.1 and 3.3.
Hoist `tvDarkColorScheme()` in `TvTheme.kt` to a top-level `private val SerenityDarkColorScheme` so `MaterialTheme` receives a stable instance without a `remember` slot-table entry. Replace hardcoded `colorResource(android.R.color.*)` calls in `ImmersiveBrowseScreen.kt` (line 100), `VideoDetailsScreen.kt` (lines 91, 257, 584, 653), `SearchScreen.kt` (line 109), and `ServerSelectionScreen.kt` (lines 59, 124, 155, 179, 192) with `MaterialTheme.colorScheme` tokens or top-level `Color` constants to eliminate resource lookups during composition and inside lazy items.

### 2. Bundle-saveable `key` and `contentType` across all lazy layouts and `TopMenuBar` `Row` (P1)
**Covers:** Audit Findings 1.3 and 3.4.
Add Bundle-saveable `Int`, `Long`, or `String` `key` and explicit `contentType` parameters to every lazy item block, and remove all list-index keys and index fallbacks:
- `ImmersiveBrowseScreen.kt`: outer `LazyColumn` `items(state.rows)` (line 249), `CategoryRow` `itemsIndexed(row.items)` and `item(key = "loading_more_$categoryId")` (lines 465 to 480). Replace `TopMenuBar`'s `LazyRow` (lines 348 to 358, which holds 3 to 6 bounded items and embedded `$index`) with a standard `Row`.
- `VideoDetailsScreen.kt` (lines 321 to 421): outer `LazyColumn` Cast, seasons, and Similar Movies blocks; inner `cast`, `similarItems`, and episode `itemsIndexed` (replace `ep.id() ?: index` with a derived stable string key such as `"${seriesId}_S${season}_E${episode}"`).
- `SearchScreen.kt` (line 338): `LazyVerticalGrid` `itemsIndexed(state.items)`.
- `PlaybackScreen.kt` (lines 514 to 535): `TrackPickerItemList` `items(tracks)` and `item(key = "track_item_off")`.
- `ServerSelectionScreen.kt` (lines 152 to 195): remove `:$index` from `"${server.ipAddress}:${server.port}:$index"` and add `contentType` to all 4 item blocks.
- `AuthenticationScreen.kt` (lines 138 to 141, Finding 3.4): replace `profile.userId ?: profile.userName ?: index` with a derived stable string key and add `contentType = { _, _ -> "profile" }`.
- `TvSettingsScreen.kt` (line 86): add `contentType` to `items(state.items, key = { it.key })`.
Non-lazy `Column` and `Row` loops do not require `key` or `contentType`.

### 3. Root and leaf state splitting with Compose 1.13 `computedStateOf` (P1)
**Covers:** Audit Findings 1.2, 1.4, 2.3, 2.5, 2.7, 2.14, 3.12, and Section 5 (5.1, 5.2, 5.3).
Retain `collectAsState()` for in-memory ViewModel `StateFlow`s (Finding 3.6, withdrawn: `collectAsStateWithLifecycle()` is 3 to 4 times slower to subscribe and dispatch and is reserved for cold flows, database streams, sensors, and polling). Split high-frequency fields out of root state classes into leaf-collected `StateFlow`s and apply Compose 1.13 `computedStateOf` strictly where appropriate:
- **Clock (1.4):** Pass `clockViewModel.state` into a leaf composable around `TvClockScreen` instead of reading `clockState.value` at `MainActivity.setContent`. Guard `setFormat` and `setTimeZone` in `TvClockViewModel` to return early when unchanged so `Calendar.getInstance()` does not run three times per minute.
- **Browse (1.2, 2.7, 3.12, 5.1):** Split `focusedItem` and per-row loading flags out of `BrowseState.Content` into separate leaf-collected `StateFlow`s, keeping `menuItems` and `rows` in main state. In `CategoryRow`, replace the `LaunchedEffect(listState, row.items.size, row.hasMore, row.isLoadingMore)` + `snapshotFlow` prefetch loop with a `computedStateOf` boolean (`shouldPrefetch`) keyed on `remember(listState)` with `rememberUpdatedState` for `row` and `onLoadMoreCategory`, and remove the duplicate prefetch check from `BrowseItemCard.onFocus`. Optionally apply `computedStateOf` in `TopMenuBar` for `selectedMenuItemState` (5.1 item 4, lower priority due to 3 to 6 items).
- **Video details (2.3, 2.14, 5.1, 5.3):** Split `focusedEpisode` into a leaf-collected `StateFlow` at the details header and wrap `formatFocusedEpisodeHeader(focusedEp)` and `formatResumeTime(...)` in `remember(focusedEp)`. Pass `expandedEpisodeIdState: State<String?>` into `EpisodeCardItem` and derive `isActionsExpanded` inside the leaf using `computedStateOf` keyed on `remember(episodeId, expandedEpisodeIdState)`.
- **Playback HUD (2.5, 5.1, 5.3):** Split `currentPosition` and `duration` out of `PlaybackState.Playing` into a separate leaf-collected `StateFlow`. Dampen the time readout to 1 Hz with `computedStateOf { (positionMsState.value / 1000L).coerceAtLeast(0L) }` inside `remember(positionMsState)`, and wrap `formatPlaybackTitle(state.video)` and `formatTime(state.duration)` in `remember`.
- **`computedStateOf` guardrails (5.1, 5.2):** Never pass snapshot state values (such as `scrollState.firstVisibleItemIndex` or `positionMsState.value`) as `remember(...)` keys around `computedStateOf` or `derivedStateOf`; pass only the state-holder reference. Do not wrap `QueryDisplayBar`'s `query.isEmpty()` or O(1) `.size`/`.isEmpty()` reads in `computedStateOf`; use `derivedStateOf` only when caching heavy multi-read calculations within one composition pass.

### 4. Strong Skipping instance reuse, lambda stabilization, and hoisted `CompositionLocal` reads (P1)
**Covers:** Audit Findings 1.2, 2.4, 2.8, 2.9, and 2.16.
- **Instance reuse without stability annotations (2.8, Section 7):** Under Strong Skipping Mode, Compose compares unstable parameters in O(1) via `===`. Cache and reuse identical `VideoContentInfo` instances by ID across repository fetches when fields are unchanged. Do not add `@Stable`, `@Immutable`, or `ImmutableList` annotations to collection or domain models, because doing so switches comparisons to O(N) structural `.equals()`.
- **Stable callbacks (1.2, 2.4, 2.9):** Pass stable `(VideoContentInfo) -> Unit` callbacks into `BrowseItemCard` instead of closing over `row`, `categoryId`, `index`, and `item`. Across all 6 Compose Activities (`MainActivity`, `ServerSelectionComposeActivity`, `AuthenticationComposeActivity`, `SearchComposeActivity`, `VideoDetailsComposeActivity`, and `TvSettingsComposeActivity`), replace inline lambdas capturing unstable `viewModel` delegates with `viewModel::processIntent` (matching `PlaybackComposeActivity`) or `remember(viewModel)`. In `SearchScreen` and `SearchViewModel`, pass the item or item ID to `onSelect` instead of positional `index`.
- **Hoist `CompositionLocal` reads out of lazy items (2.16):** Read `LocalInspectionMode.current` and theme or progress colors once in the parent list container and pass them as parameters into `PosterIndicatorScreen`, `VideoDetailsScreen`, `SearchScreen`, and `AuthenticationScreen` items. (ADR-09 removes `LocalContext.current` via `model = url`.)

### 5. ViewModel concurrency, deduplication, and job cancellation (P2)
**Covers:** Audit Findings 2.1, 2.2, 3.1, 3.7, and 3.13.
- **Browse concurrency and deduplication (2.1, 2.2, 3.1, 3.7):** In `BrowseViewModel.loadCategoriesForMenuItem`, replace the sequential `for` loop with concurrent `async` fetches bounded by `Semaphore(3)`. Keep incremental `publishLoadedRows` (3.1) because `rows.toList()` is cheap once stable keys, `contentType`, and instance reuse are in place. In `BrowseViewModel.focusItem`, return early when `current.focusedItem?.id() == item.id()` (2.2) and delete the dead `BrowseEffect.HeroMetadataSelected` emission that `MainActivity` maps to `Unit` (3.7).
- **Search job cancellation (3.13):** In `SearchViewModel.executeSearch`, track `private var searchJob: Job? = null` and cancel the prior job before launching a new search, or switch `queryFlow` to `flatMapLatest`, so slow earlier responses cannot overwrite newer results.

### 6. Keyed `SideEffect`, `TvSettingsComposeActivity` state fix, `AboutDialog` IPC removal, and screen hygiene (P2)
**Covers:** Audit Findings 2.15, 3.2, 3.5, 3.6 (residual), 3.9, 3.10, 3.11 (keyboard), and 5.3.
- **Single `setContent` in settings (2.15):** In `TvSettingsComposeActivity`, replace the plain `var showManualServer` field and repeated `renderContent()`/`setContent` calls with `mutableStateOf(false)` and a single `setContent` in `onCreate` (matching `ServerSelectionComposeActivity`) so scroll state survives navigation between Settings and Manual Server.
- **Keyed `SideEffect` for synchronous focus (3.9):** Replace the 5 non-suspending `LaunchedEffect` focus blocks in `PlaybackScreen.kt` (lines 142 to 149, 395 to 400), `SearchScreen.kt` (lines 95 to 103), and `ServerSelectionScreen.kt` (lines 104 to 106, 142 to 144) with Compose 1.13 keyed `SideEffect(keys)` (or add `withFrameNanos { }` only where waiting a frame is required), and delete the redundant `LaunchedEffect(Unit)` at `SearchScreen.kt` line 95.
- **Remove main-thread Binder IPC (3.10):** In `AboutDialog.kt` (lines 27 to 29), replace `context.packageManager.getPackageInfo(...)` during composition with `BuildConfig.VERSION_NAME`, or offload with `produceState` on `Dispatchers.IO`.
- **Keyboard and screen hygiene (3.2, 3.5, 3.6 residual, 3.11, 5.3):** Hoist `KEYBOARD_KEYS.chunked(KEYBOARD_COLUMNS)` in `SearchScreen.kt` (line 225) to top-level `private val KEYBOARD_ROWS` and hoist `updateQuery` (line 90). Drop the redundant `update = { subtitleViewRef.value = view }` lambda on `SubtitleView` `AndroidView` in `PlaybackScreen.kt` (lines 175 to 186). Remove the dead `.let { mod -> mod }` in `TvSettingsScreen.kt` (line 151). In `PlaybackComposeActivity.kt` (lines 54 to 55), hoist conditional `playerProvider?.player?.collectAsState()` to an unconditional slot if `surfaceHandle` can ever change type.

## Mandatory skills and skill consideration
- **Mandatory, `jetpack-compose-performance` (all extractions).** Governs Strong Skipping `===` instance reuse without `@Stable`, `@Immutable`, or `ImmutableList`, Bundle-saveable lazy `key` and `contentType` without index fallbacks, Compose 1.13 `computedStateOf` and keyed `SideEffect` rules, retaining `collectAsState()` for in-memory ViewModel `StateFlow`s, and hoisting `CompositionLocal` reads.
- **Mandatory, `tdd` (all extractions).** Enforces the red-green-refactor loop for ViewModel, repository, and Compose state and effect changes.
- **Mandatory, `testing-mockk` (Extractions 3, 4, and 5).** Governs JVM unit tests for `BrowseViewModel`, `TvClockViewModel`, `SearchViewModel`, `PlaybackViewModel`, and repository `VideoContentInfo` instance reuse using explicit `mockk()` (no annotations, no `relaxed = true`) and `runTest`/`TestScope`.
- **Mandatory, `architecture-core` (Extractions 3, 4, and 5).** Governs MVI `StateFlow` boundaries, Coroutines concurrency (`Semaphore(3)`, job cancellation or `flatMapLatest`), and repository instance-reuse cache scoping.
- **Mandatory, `refactoring` (Extractions 1, 2, 4, and 6).** Governs surgical, behavior-preserving Compose UI refactors (`TvTheme`, lazy keys, lambda stabilization, `CompositionLocal` hoisting, keyed `SideEffect`, `TvSettingsComposeActivity` state, `AboutDialog`, and screen hygiene).
- **Mandatory, `leanback-to-compose-tv-migration` (Extractions 2, 3, and 6).** Governs Android TV D-pad focus behavior, `focusRestorer` preservation, and synchronous focus requests via keyed `SideEffect`.
- **Mandatory, `code-reviewer` (pre-commit and final review).** Validates architecture, concurrency, testing, and Compose performance compliance before merging.

## Consequences
**Enables:**
- Leaf-scoped recompositions for D-pad focus moves, clock ticks, episode action toggles, and playback position updates.
- O(1) Strong Skipping across unchanged poster cards and episode items without structural `.equals()` overhead.
- 2 to 5 second faster home-screen category population and race-free search results.

**Risks:**
- Splitting `StateFlow`s out of monolithic MVI state classes increases the number of streams observed by screens. Mitigation: limit splits strictly to high-frequency fields (`focusedItem`, `focusedEpisode`, `currentPosition`/`duration`, per-row loading flags) and keep structural screen states unified.
- Instance-reuse caches in repositories could retain stale references if cleared improperly on server switch or logout. Mitigation: scope the ID cache to the active repository session and clear it on server/profile change.

## Alternatives considered
- **Annotate `VideoContentInfo` and UI list models with `@Immutable`, `@Stable`, or `kotlinx.collections.immutable.ImmutableList`.** Rejected (Audit Finding 2.8 and Section 7): under Strong Skipping Mode, stability annotations replace O(1) `===` checks with O(N) structural `.equals()`, which can cost more than recomposing on Cortex-A53 CPUs.
- **Migrate all ViewModel `StateFlow` collections from `collectAsState()` to `collectAsStateWithLifecycle()`.** Rejected (Audit Finding 3.6): `collectAsStateWithLifecycle()` is 3 to 4 times slower to subscribe and dispatch than `collectAsState()` and offers no benefit for lightweight in-memory ViewModel `StateFlow`s.
- **Use list index or `id ?: index` fallbacks for lazy keys where server IDs can be null.** Rejected (Audit Finding 1.3 and Section 7): index keys shift on insertion, filtering, or pagination, breaking scroll anchors and forcing full item rebinds. Derived stable string keys preserve item identity.

## Testing strategy
Add JVM unit tests for `BrowseViewModel` (concurrent `Semaphore(3)` category loading, `focusItem` deduplication, split `StateFlow` emissions, dead effect removal), `TvClockViewModel` (`setFormat` and `setTimeZone` no-op guards), `SearchViewModel` (ID-based selection and prior `searchJob` cancellation), `PlaybackViewModel` (split position/duration flow), and repository `VideoContentInfo` instance reuse by ID. Validate UI frame-time improvements on release builds via ADR-08 Macrobenchmark `FrameTimingMetric` and `dumpsys gfxinfo`, verifying no `.equals()` regressions.
