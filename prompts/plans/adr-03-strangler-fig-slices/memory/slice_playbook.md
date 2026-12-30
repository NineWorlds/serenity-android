# Slice Playbook — Per-Slice Cadence for SPEC-002

**ADR:** ADR-03 Strangler Fig Slice Migration
**Scope:** All slices within SPEC-002 (Slice Playbook, Sub-Components & Standalone Screens)
**Baseline:** serenity-app 332 passed / 12 skipped / 0 failed · serenity-common 16 passed / 0 failed
**Status:** Active playbook. This file is the canonical repeatable procedure for executing any individual slice in SPEC-002.

---

## Purpose

Each "slice" migrates one UI surface (screen, dialog, card, or row component) from
legacy Views/Leanback XML + Moxy/Presenter + static lists into a MVI-based Compose
implementation, keeping the app shippable after every slice. The playbook below is
the loop the executing agent must follow, verbatim, for **every** slice in SPEC-002,
regardless of slice type (standalone screen, sub-component, or adapter/row migration).

---

## The Repeatable Cadence (Apply to Every Slice)

1. **Preconditions**
   - Confirm the SPEC-001 kernel (`us.nineworlds.serenity.common.mvi.*`, `us.nineworlds.serenity.common.domain.repository.*`) exists and `:serenity-common:test` is green.
   - Confirm the baseline counts above are still met (run `:serenity-app:testDebugUnitTest` and `:serenity-common:test`).
   - Confirm test deps (MockK, Robolectric, AssertK, Turbine) are wired in the target module.

2. **RED** — Write the failing test(s) for the slice's MVI contract:
   - Use `tdd` skill, `testing-mockk` skill (MockK only, no annotations), constructor injection, and `InjectingTest` patterns where DI is involved.
   - Test the presenter/view-model contract via [MviPresenter](file:///home/kingargyle/OpenSource/serenity-android/serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi/MviPresenter.kt) — Intents in, ViewState/Effects out.
   - Cover happy path + one failure path minimum.

3. **GREEN** — Implement just enough to pass:
   - New MVI presenter/view-model for the slice under `us.nineworlds.serenity.<feature>.mvi`.
   - New Compose UI (screen or sub-component) consuming ViewState via [StateDelegate](file:///home/ strangler target file path omitted — see SPEC-001 for StateDelegate usage)
   - Wire Toothpick bindings in the slice's own binding module; no app-wide graph mutation for slice-local deps.

4. **REFACTOR** — Clean up while staying green:
   - Extract shared sub-components only when a **second** consumer exists (rule of three applies at 3).
   - Extract only what this slice needs; no speculative abstractions.

5. **Purge** — Remove legacy artifacts belonging to this slice:
   - Delete the legacy Fragment/Activity/Presenter/Adapter/XML layout (see per-slice purge tables).
   - Remove now-unused Toothpick bindings for the deleted legacy class.
   - Run the full suite again to confirm no references break.

6. **Verify** — Run the full suite:
   - `:serenity-app:testDebugUpperCase` and `:serenity-common:test` both green.
   - Count matches or exceeds baseline.
   - **@Preview render gate (SPEC-002 Discovery 2.1):** if the slice introduced any `@Preview` composable, run `studio_render_compose_preview` on at least one of them and require success. `compileDebugKotlin` green does NOT prove renderability — rendering requires `debugImplementation(libs.androidx.compose.ui.tooling)` (generates the `ComposeViewAdapter` the IDE renderer instantiates; wired in `serenity-app/build.gradle.kts` since SPEC-002 Phase 2).

7. **Log** — Append to `memory/phase_log.md` (or create it). All four items are mandatory before the slice closes:
   - Slice id, files created, files deleted, test counts before/after, and any deviations.
   - **Purge-table row** appended to the table below (was a gap: S1/S3–S6 rows were missing until backfilled in Phase 8).
   - **Diagram update**: `docs/diagrams/feature_package_structure.puml` refreshed in the same PR if the slice added/removed packages or classes.
   - **Manifest update**: `memory/phase_manifest.yml` phase entry set to COMPLETED with evidence.

---

## Slice Gate (single source of truth — referenced by SPEC-003/004)

Every slice, regardless of type, closes only when ALL of the following hold. SPEC-003/004 specs must reference this section by pointer ("see slice_playbook.md § Slice Gate") instead of copying the checklist per slice.

1. **Suite green at or above baseline** — full `:serenity-app:testDebugUnitTest` + `:serenity-common:test` (and any other module touched) pass with counts at or above the current recorded baseline. Record before/after counts in the purge table row.
2. **Compile gate on the full graph** — `:serenity-app:compileDebugKotlin` (or the equivalent for the touched module) succeeds. Module-scoped test greens alone are NOT completion evidence: SPEC-001 Phase 9 proved a module suite can stay green while its sources silently drop out of the build and break downstream modules.
3. **Code review against Golden Standards** — run the `code-reviewer` skill on the slice diff (architecture, security, performance, testing) before merge.
4. **@Preview render gate** — if the slice introduced any `@Preview`, at least one renders successfully via `studio_render_compose_preview` (requires `debugImplementation(libs.androidx.compose.ui.tooling)` in the module).
5. **Purge completeness** — no dangling code references to purged legacy classes/layouts remain in `src/main`; enforced by `LegacyPurgeGuardTest` (SPEC-002 Task 9.1).
6. **Manifest of record updated** — purge-table row + `phase_manifest.yml` entry + diagram refresh (see cadence step 7).
7. **Guard test updated** — new purged class and layout tokens registered in `LegacyPurgeGuardTest.kt` to ensure ongoing zero-regression enforcement across future slices.

## Per-Slice Types & Their Cadence Adjustments

### Type A: Standalone Screen (e.g., Settings, About, Search)
- Compose screen + new MVI presenter; legacy Activity/Fragment deleted in the same slice.
- Toothpick: register the new presenter binding in a slice-local module; remove legacy binding in purge step.

### Type B: Sub-Component (e.g., Row, Card, Header, Banner)
- Compose composable under a new or existing compose package; no MVI of its own unless it owns state.
- May be extracted to `:serenity-common-ui` later, but only after second consumer exists (rule of three).

### Type C: Adapter/Row Migration (e.g., content grid/row adapters)
- Legacy RecyclerView/Leanback adapter deleted; rows become Compose composables in a `LazyColumn`/`LazyRow`.
- Purge step deletes the adapter class + its item layouts.

---

## Purge Table (Per-Slice Legacy Artifacts)

> Populated per slice during execution. Each slice must append its own row before closing the slice.

| Slice | Type | Legacy Files to Purge | MVI Artifacts Created | Test Counts (before → after) |
|-------|------|----------------------|----------------------|-------------------------------|
| S0 (pre-slice inventory, Phase 1) | — | *inventory only; nothing purged yet* | — | 332P/12S/0F · common 16P/0F |
| S1 (StatusOverlay, Phase 2) | Sub-component | `ui/views/statusoverlayview/*` (StatusOverlayContract.java, StatusOverlayPresenter.java, legacy StatusOverlayFrameLayout.java); consumers (CategoryVideoPresenter, VideoContentInfoPresenter) rebound to `bindContent()` | ui/views/statusoverlay/{StatusOverlayState,StatusOverlayViewModel,StatusOverlayScreen,StatusOverlayFrameLayout}.kt | 332P/12S/0F → 341P/12S/0F (+9 contract, +2 Robolectric) |
| S2 (PosterIndicator, Phase 3) | Sub-component | `AbstractPosterImageViewHolder.toggleProgressIndicator` math (drawing logic removed; method delegates to PosterIndicatorFrameLayout); `layout-large/poster_indicator_view.xml` re-rooted to PosterIndicatorFrameLayout. Legacy viewholder retained (coexistence) — no subclasses found in :serenity-app. | ui/views/posterindicator/{PosterIndicatorState,PosterIndicatorViewModel,PosterIndicatorScreen,PosterIndicatorFrameLayout}.kt | 341P/12S/0F → 353P/12S/0F (+9 contract, +3 Robolectric) |
| S3 (TvClock, Phase 4) | Sub-component | `ui/views/TextClock.java` (345L); 4 XML hosts rehosted to TvClockFrameLayout — layout-large/{clock_layout.xml, activity_main.xml (id main_clock kept), video_playback.xml (id time_of_day, visibility=gone kept), layout/movie_custom_actionbar.xml (id textClock)} | ui/views/tvclock/{TvClockState,TvClockViewModel,TvClockScreen,TvClockFrameLayout}.kt | 353P/12S/0F → 359P/12S/0F (+6 contract) |
| S4 (ServerSelection, Phase 5) | Standalone screen | `ServerSelectionActivity.kt` (199L) + 5 layouts (activity_server_selection, item_server_select_plex/emby, button_server_refresh/manual) + its test class; StringPreference refs 22 → 16 | ui/serverselection/{ServerSelectionState,ServerSelectionViewModel,ServerSelectionScreen}.kt + ServerSelectionComposeActivity (ui/activity/) | 359P/12S/0F → 358P/11S/0F (net −1 legacy test, +4 new) |
| S5 (TvSettings + ManualServer, Phase 6) | Standalone screen | LeanbackSettingsActivity.java, SettingsFragment.java, ManualServerActivity.kt, ManualServerSettingsFragment.kt, activity_settings.xml, activity_manual_server_settings.xml, manual_server_preferences.xml + 2 test classes. KEPT: preferences.xml (defaults-only seed for DataStore migration path) | ui/tvsettings/{TvSettingsState,TvSettingsViewModel,TvSettingsScreen,TvManualServerSettingsState,TvManualServerSettingsViewModel,TvManualServerSettingsScreen}.kt + TvSettingsComposeActivity (ui/preferences/) | 358P/11S/0F → 363P/11S/0F (+8 contract) |
| S6 (Dialogs + Overscan, Phase 7) | Standalone screens | OverscanSetupActivity.java (110L, manifest-only dead-end), layout-large/overscan_setup.xml, dialog_password_input.xml, about.xml + manifest entry. REHOST: LoginUserActivity.showPasswordDialog renders PasswordInputDialog via setContent | ui/dialogs/{PasswordDialogState,PasswordDialogViewModel,PasswordInputDialog,AboutDialog}.kt + ui/overscan/{OverscanState,OverscanViewModel,OverscanSetupScreen}.kt | 363P/11S/0F → 373P/11S/0F (+10 contract) |
| S7 (SearchScreen, SPEC-003 Phase 2) | Standalone screen | SearchActivity.java, MovieSearchFragment.java, CardPresenter.kt, CardPresenterTest.kt, activity_movie_search_browser.xml, movie_search_leanback.xml | ui/search/{SearchContract,SearchViewModel,SearchScreen}.kt + SearchComposeActivity (ui/activity/) | 373P/11S/0F → 375P/11S/0F (+4 contract) |
| S8 (ImmersiveBrowseScreen, SPEC-003 Phase 3) | Standalone screen | MainMenuVideoContentVerticalGridFragment.kt, MainMenuFragment.kt, MainMenuPresenter.kt, MainMenuView.kt, MainPresenter.java, MainView.java, MainPresenterModule.kt, GalleryOnItemClickListener.java, GalleryOnItemSelectedListener.kt, IGalleryOnItemSelectedListener.java, MainMenuTextViewAdapter.java, main_menu_view.xml, item_mainmenu.xml, activity_main.xml + 4 test files | ui/browse/{BrowseContract,BrowseViewModel,ImmersiveBrowseScreen}.kt | 375P/11S/0F → 369P/11S/0F (net −10 legacy, +4 new) |
| S9 (VideoDetailsScreen, SPEC-004 Phase 2) | Standalone screen | DetailsActivity.kt, DetailsFragment.kt, DetailsMVPPresenter.kt, DetailsView.kt, 6 layouts, DetailsMVPPresenterTest, SerenityPagingDataAdapter + test, 12 presenter pool files | ui/details/{VideoDetailsContract,VideoDetailsViewModel,VideoDetailsScreen}.kt + VideoDetailsComposeActivity (ui/activity/) | 369P/11S/0F → 364P/11S/0F (net −10 legacy, +5 new) |
| S10 (PlaybackScreen, SPEC-004 Phase 3) | Standalone screen | ExoplayerVideoActivity.kt, ExoplayerContract.kt, ExoplayerPresenter.kt, SerenityPlayerListener.kt, VideoKeyCodeHandlerDelegate.kt, EventLogger.java, 3 player layouts, ExoplayerVideoActivityTest, ShadowSubtitleView.java, ServerChannel.kt, :subtitle-converter module | ui/playback/{PlaybackContract,PlaybackViewModel,PlaybackScreen}.kt + PlaybackComposeActivity (ui/activity/) | 364P/11S/0F → 360P/11S/0F (net −5 legacy, +6 new) |
| S11 (AuthenticationScreen, SPEC-005 Phase 2) | Standalone screen | LoginUserActivity.kt, LoginUserPresenter.kt, LoginUserContract.kt, LoginUserAdapter.kt, LoginUserViewHolder.kt, LoginModule.kt, 4 test files, 2 layouts | ui/login/{AuthenticationContract,AuthenticationViewModel,AuthenticationScreen}.kt + AuthenticationComposeActivity (ui/activity/) | 296P/9S/0F → 278P/7S/0F (net −22 legacy, +4 new) |

### Inventory of Legacy Surfaces (candidate slices, from `:serenity-app` survey — 2026-12-29)

**Moxy/MVP presenter pairs (15 files, 5 feature clusters):**
1. **Main / home entry** — [MainPresenter.java](file:///home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/MainPresenter.java), [MainView.java](file:///home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/MainView.java), [MainMenuFragment.kt](file:///home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/fragments/MainMenuFragment.kt), `fragments/mainmenu/*` (MainMenuPresenter/MainMenuView), [MainMenuVideoContentVerticalGridFragment.kt](file:///home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/fragments/MainMenuVideoContentVerticalGridFragment.kt), [MainMenuTextViewAdapter.java](file:///home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/MainMenuTextViewAdapter.java)
2. **Server selection / login** — `ui/activity/login/*` (LoginUserActivity, LoginUserAdapter, LoginUserContract, LoginUserPresenter, LoginUserViewHolder), [ServerSelectionActivity.kt](file:///home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/activity/ServerSelectionActivity.kt), `ui/activity/manualentry/*`
3. **Details screen** — `ui/activity/leanback/details/*` (DetailsActivity, DetailsFragment, DetailsMVPPresenter, DetailsView) + leanback presenters `DetailsOverviewRow`, `FullWidthDetailsOverviewRowPresenter`, `DetailsOverviewLogoPresenter`, `ActionPresenterSelector`
4. **Playback** — `ui/video/player/*` (ExoplayerContract/Presenter/VideoActivity + helpers)
5. **Status overlay** — `ui/views/statusoverlayview/*` + `ui/views/mvp/MvpFrameLayout.java`

**Leanback browse/search surfaces (Type C adapter candidates):**
- `ui/leanback/adapters/CustumArrayObjectAdapter.java`, `SerenityPagingDataAdapter.kt`, `ui/leanback/presenters/*` (CategoryVideoPresenter, EpisodeVideoPresenter, MoviePresenter(+ViewHolder), SeriesPresenter(+ViewHolder), VideoContentInfoPresenter, NonOverlappingFrameLayout)
- `ui/leanback/search/*` (MovieSearchFragment.java, SearchActivity.java, CardPresenter.kt)

**Other legacy UI:** `ui/preferences/*` (LeanbackSettingsActivity.java, SettingsFragment.java), `ui/activity/OverscanSetupActivity.java`, `ui/views/viewholders/AbstractPosterImageViewHolder.java`, `injection/Injecting*` base classes (purge bindings as each consumer slice lands)

**XML layouts (9):** `about.xml`, `dialog_password_input.xml`, `exo_player_control_view.xml`, `exo_player_view.xml`, `include_guidelines.xml`, `movie_custom_actionbar.xml`, `season_custom_actionbar.xml`, `serenity_menudrawer_listview_textview.xml`, `tvshow_custom_actionbar.xml`

**No Compose exists yet** in `:serenity-app` — every surface above is a greenfield Compose+MVI conversion target. Slice assignment/order is governed by SPEC-002 Phase 2+ tasks.

---

## Skill References (read & verified on 2026-12-29)

- [tdd](file:///home/kingargyle/OpenSource/serenity-android/.agents/skills/tdd/SKILL.md) — red/green/refactor cadence. **Key rules: vertical tracer-bullet slices (one test → one impl), no horizontal slicing; test behavior through public interfaces only; never refactor while RED.**
- [testing-mockk](file:///home/kingargyle/OpenSource/serenity-android/.agents/skills/testing-mockk/SKILL.md) — MockK, no annotations, constructor injection. **Key rules: `mockk(relaxed = true)` explicit init; `InjectingTest` base with inner `TestModule` for Toothpick; teardown with `clearAllMocks()` + `Toothpick.reset()`; `coEvery`/`coVerify` for suspend boundaries; mock at system boundaries only (APIs/DB/time/FS).**
- [migrate-xml-views-to-jetpack-compose](file:///home/kingargyle/OpenSource/serenity-android/.agents/skills/migrate-xml-views-to-jetpack-compose/SKILL.md) — ComposeView interop for sub-components (StatusOverlay, PosterIndicator, TvClock). **Key rules: 10-step methodology; Step 5 (Compose deps + compiler) must complete before any ComposeView wrapper work; Step 8 uses Compose-in-Views interop (`ComposeView` inside legacy XML host); Step 10 deletes XML same-PR; maintain existing themes for interop; Compose Preview required per composable.**
- [leanback-to-compose-tv-migration](file:///home/kingargyle/OpenSource/serenity-android/.agents/skills/leanback-to-compose-tv-migration/SKILL.md) — Compose TV migration specifics. **Key rules: use `androidx.tv.material3` (not mobile M3); explicit imports only (no wildcards); 5-phase migration (leaf/standalone first, details/playback later); `FocusRequester` initial focus on primary element; `focusRestorer()` on every catalog `LazyRow`; Media3 `PlayerSurface` (never `AndroidView { PlayerView }`) with `PlayPauseButton`/`SeekBackButton`/`SeekForwardButton`; Coil `AsyncImage` needs `io.coil-kt:coil-compose` — **NOTE: not yet in catalog; add when first needed (Phase 5 ServerSelection server-card icons).**
- [framework-moxy](file:///home/kingargyle/OpenSource/serenity-android/.agents/skills/framework-moxy/SKILL.md) — for purging Moxy presenter patterns (read on demand per slice, when a Moxy cluster is being strangled).
- [framework-toothpick](file:///home/kingargyle/OpenSource/serenity-android/.agents/skills/framework-toothpick/SKILL.md) — for binding modules and DI rules (read on demand per slice, when new bindings are needed).
- [CONSTRAINTS.md](file:///home/kingargyle/OpenSource/serenity-android/prompts/agents/CONSTRAINTS.md) and [TOOLING_CONSTRAINTS.md](file:///home/kingargyle/OpenSource/serenity-android/prompts/agents/TOOLING_CONSTRAINTS.md) — binding rules.

---

## Hard Constraints (from CONSTRAINTS.md / TOOLING_CONSTRAINTS.md)

- MockK only (no Mockito in new tests). Existing Mockito tests may remain until their slice.
- Toothpick DI — no Hilt/Dagger/Koin introduction.
- Moxy → MVI strangler: new MVI code in `us.nineworlds.serenity.<feature>.mvi`, legacy Moxy deleted per-slice.
- No speculative abstractions; rule of three governs shared component extraction.
- Every slice ends with the full suite green at or above baseline counts.

---

## Lessons Learned (SPEC-002, recorded Phase 8 — carry into SPEC-003/004)

### Cadence amendments (apply these in SPEC-003/004 slices)

1. **Compose enablement is a per-module gate, not a one-time project gate.** Task 2.0 proved `:serenity-app` needed compose compiler plugin, `buildFeatures.compose`, BOM deps, tv-material, coil-compose, compose-ui-test AND `debugImplementation(libs.androidx.compose.ui.tooling)`. Any module in SPEC-003/004 introducing its first `@Preview` composable repeats this check.
2. **@Preview render gate (from Discovery 2.1):** `compileDebugKotlin` green ≠ IDE preview renderable. Render requires `ui-tooling` debugImplementation (generates `ComposeViewAdapter`). Add a `studio_render_compose_preview` check to the GATE step of any slice that introduces a `@Preview` composable.
3. **Relaxed MockK + round-trip assertions fight each other.** When a ViewModel applies a save-then-re-read flow, the relaxed fake returns defaults on re-read, so `verify` on the round-trip fails. Pattern that works: apply state from the intent, and verify persistence with `coVerify` on the repository call instead of asserting re-read state (TvSettings slice, Phase 6).
4. **Externally-injected scopes need `backgroundScope`, not just `Dispatchers.setMain`.** ServerSelection VM tests (Phase 5): `Dispatchers.setMain + StandardTestDispatcher` alone does NOT drive a ViewModel that collects repos on an injected scope; pass a `TestScope` and collect on `backgroundScope`.
5. **Wall-clock re-derivation breaks deterministic tests.** TvClock VM (Phase 4) keeps `lastNowMillis` so `SetFormat`/`SetTimeZone` re-render against the last tick instead of calling `System.currentTimeMillis()` mid-test — inject or freeze time sources.
6. **Compile-gate as archaeology.** The Phase 7 purge of `dialog_password_input.xml` failed the compile gate until `LoginUserActivity.showPasswordDialog` was identified as the real (undocumented) consumer and rehosted to `PasswordInputDialog`. Purge steps must run the compile gate BEFORE deleting resources, and expect undocumented consumers.
7. **Rehost beats rewrite for manifest-dead-end screens.** OverscanSetupActivity had no in-app launcher; full rewrite was pointless — legacy SharedPreferences keys (`overscan_left/top/right/bottom`) were preserved as-is via SettingsRepository (DataStore) rather than migrating key names.
8. **Platform quirk preservation is a test, not a comment.** Partial-watched-beats-watched + 10% floor progress (Phase 2) is asserted in contract tests so the quirk can't silently regress.
9. **Module wiring surprises are expected:** AndroidModule needed an unqualified `Context` bind (was `@ApplicationContext`-only) for SettingsRepository constructor injection (Phase 6); `ServiceLocator` bridging to Toothpick `APPLICATION_SCOPE` was the pattern for plain `ComponentActivity` hosts (Phase 5) — no new module needed when repos were already bound.
10. **Wrapper adapters own external timing.** TvClockFrameLayout drives ticks externally (`attachClock()/tick()/onTimeZoneChanged()`) rather than per-view `ACTION_TIME_TICK` receivers — one lifecycle can drive many clocks; host wiring deferred to SPEC-005.
11. **Paging-Bridge Boundary Rule (SPEC-003 Phase 3).** Keep `collectAsLazyPagingItems()` at the screen composable boundary. `MviViewState` should hold domain list snapshots or state data rather than reactive paging flows, preserving pure JVM testability for `BrowseViewModel`.
12. **TV Hero Background Crossfade & Focus Performance (SPEC-003 Phase 3).** Smooth hero background transitions (`Crossfade` / `AnimatedContent`) driven by `state.focusedItem` coupled with `focusRestorer()` on lazy rows and `LocalBringIntoViewSpec` ensure zero focus drop during D-pad navigation on 10-foot interfaces.
13. **Media3 Compose Lifecycle & Surface Attachment (SPEC-004 Phase 3).** Use Media3 `PlayerSurface` with `rememberPlayer` state hooks. Ensure proper surface attachment timing and release lifecycle management when composing playback UI on 10-foot TV interfaces.
14. **D-Pad Seek Delta Preservation (SPEC-004 Phase 3).** Preserve exact 10s/30s D-pad seek deltas from legacy `VideoKeyCodeHandlerDelegate` behavior when handling key events on the playback seek bar.
15. **Native Media3 Subtitle Selection via `TrackSelectionParameters` (SPEC-004 Phase 3).** Map preferred subtitle/audio language settings from `PreferencesRepository` directly into Media3 `TrackSelectionParameters`, enabling native Media3 parsing (SRT/TTML) and safely discharging the `:subtitle-converter` legacy module removal (ADR-02 R-4).

### Playbook process gaps found

- The purge table was declared "each slice must append a row" but S1/S3–S6 rows were missing until backfilled in Phase 8 — **cadence step 7 (Log) must include the purge-table row as an explicit checklist item** in SPEC-003/004.
- Diagram updates (`docs/diagrams/feature_package_structure.puml`) are a same-PR doc rule that was not in the cadence; **added as part of step 7 (Log)** going forward.
- **Adoption rule for SPEC-003/004:** reference this file's *Cadence amendments* section in each spec's slice-gate step rather than copying the list per slice (per Task 9.4 consolidation intent).
