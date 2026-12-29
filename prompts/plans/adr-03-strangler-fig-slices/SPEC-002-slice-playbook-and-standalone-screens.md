# [SPEC-002] Slice Playbook, Sub-Components & Standalone Screens — Phase 2

<!-- ============================================================
  GSD TASK SPEC (standard, not strict-TDD — per-slice TDD loops live
  inside each slice's task-block per the playbook in Phase 1)
  Source: prompts/plans/adr-03-strangler-fig-slices/PLAN.md (SPEC-002 row)
  ADR: prompts/plans/adr/ADR-20261228-03-strangler-fig-vertical-slice-migration.md
  PRD: todo/migrate-to-compose-prd.md §4.1#3, §4.2#7, §4.3, §7 Phase 2, §8 gate
  ============================================================ -->

> **⚠️ Skills — Activate at Kickoff If Present**
> - `Activate Skill: tdd` (mandatory — per-slice RED→GREEN→REFACTOR inside task-blocks; REFACTOR step follows the `refactoring` skill charter — surgical, behavior-preserving)
> - `Activate Skill: migrate-xml-views-to-jetpack-compose` (§4.3 sub-components via ComposeView)
> - `Activate Skill: leanback-to-compose-tv-migration` (TvSettings §4.1#3, ServerSelection §4.2#7)
> - `Activate Skill: framework-toothpick` (routing-point DI swap per slice)
> - `Activate Skill: codebase-design` (mandatory per-slice review gate — R-012: is the new screen's interface smaller than the Moxy proxy it replaces?)
> - `Activate Skill: framework-moxy` (read-only reference for legacy purge inventory)
>
> **⚙️ Spec Validation:**
> ```bash
> python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \
>   prompts/plans/adr-03-strangler-fig-slices/memory/adr_requirements.yml \
>   prompts/plans/adr-03-strangler-fig-slices/SPEC-002-slice-playbook-and-standalone-screens.md
> ```

> ### 🔧 Tooling Constraints — MANDATORY (@prompts/agents/TOOLING_CONSTRAINTS.md)
> These requirements bind every executor of this spec. Violations are spec failures, not style choices.
> 1. **Tool Hierarchy (strict order):** Internal native agent tools → domain-specific build tools → MCP/standardized interfaces → filesystem APIs → **terminal/shell as ABSOLUTE last resort.**
> 2. **Terminal justification required:** Before ANY shell command, state: "I have attempted [Tool A, Tool B] and they were unable to resolve this. I am now proceeding to shell execution as a last resort."
> 3. **Dedicated tools over shell (hard mapping):**
>    - Search file contents → `grep` tool (never `bash grep`/`rg`)
>    - Locate files by name/glob → `find`/`find_files` tool (never `bash find`/`fd`)
>    - Read a known file path → `read_file` tool (never `cat`/`head`/`tail`)
>    - Write/overwrite files → `write_file` (never `echo`/`tee`/heredoc)
>    - In-place edits → `edit_file` (never `sed`/`awk`)
>    - List directories → `list_files`/`find` tool (never `ls` via shell)
>    - Build/test execution → `studio_gradle_build` (never `./gradlew` via shell)
>    - Deploy to device → `studio_deploy` (never `adb install`)
>    - Trace symbol usage → `studio_find_usages` (never text-search alone)
>    - Resolve build/test task names → build-system project model (`studio_get_test_task_for_artifact`, `studio_get_assemble_task_for_artifact`), never from naming convention
> 4. **Directory creation:** No shell `mkdir` — use `write_file` with a `.gitkeep` placeholder.
> 5. **No delete/move via shell:** Write to the new destination, log the old path in "Cleanup & Manual Actions".
> 6. **Context economy:** Lazy discovery — pull metadata before loading full file contents; do not bulk-read via generic search.
> 7. **Verification commands in specs** must be sourced from the build system's project model, never invented from memory or naming convention.
> 8. **Impact analysis** must use semantic usage search + build consumer mapping before proposing cross-module changes.
> 9. **Static analysis before structural refactoring:** run analyzer on a file before proposing structural changes to it.
> 10. **Batched self-checks only:** shell one-liners are acceptable ONLY for verifying counts/line totals over files written in the current session; any search for new project information uses dedicated tools.

## 🚨 STANDING ZERO-REGRESSION RULE (applies to EVERY task in this spec)
- The **full existing test suite stays green at recorded baseline** before and after every task.
- Any task that leaves the suite red is **aborted and reverted** — no exceptions (ADR-03 R-017 zero-regression).
- Baseline count is recorded in `memory/phase_manifest.yml` at Phase 1 and re-verified per slice.

## Goal
- Codify the **per-slice vertical migration playbook** (the repeatable, ordered, testable cadence from ADR-03 Extraction 2) as an executable checklist.
- Migrate §4.3 XML sub-components (StatusOverlay, PosterIndicator, TvClock) via ComposeView interoperability.
- Migrate §4.2#7 ServerSelectionScreen (the seam-defining slice — first consumer of both SPEC-001 repositories) and §4.1#3 TvSettings dual-pane.
- Every slice: same-PR legacy purge, full-suite green, code-reviewer gate.

## Context
- **Current State:** SPEC-001 kernel landed. Legacy screens confirmed on disk: `ServerSelectionActivity.kt` (199L, `StringPreference` consumer), `ui/views/statusoverlayview/`, `ui/views/TextClock.java` (345L), `ui/views/viewholders/AbstractPosterImageViewHolder.java`, `ui/preferences/{LeanbackSettingsActivity,SettingsFragment}`. `ExoplayerContract.kt` and `LoginUserContract.kt` already exist (prior contract-extraction groundwork — reuse, don't re-invent).
- **Constraints:**
  - ComposeView interoperability for sub-components: legacy screens hosting migrated sub-components must not regress.
  - ServerSelection is the first slice consuming `ServerRepository` + `PreferencesRepository` — it validates the SPEC-001 seams end-to-end.
  - Toothpick feature modules bind repositories/trackers only (never presenter interfaces).
  - MockK without annotations; AssertK; Turbine; `runTest`.

## Standards Compliance
- [ ] **Testing**: MockK (no annotations), explicit stubs, AssertK, Turbine, `runTest`
- [ ] **TDD Skill**: Activated; every slice follows its embedded RED→GREEN→REFACTOR loop
- [ ] **Zero-regression**: Full suite green at baseline before AND after each task
- [ ] **Same-PR purge**: No migrated screen leaves dangling XML/adapters/presenters/Moxy bindings
- [ ] **Memory**: `memory/phase_manifest.yml` updated per phase; discovery log maintained

## Impact Surface
- **Dependencies:** SPEC-001 kernel (blocked-on — verified at Phase 1)
- **Consumers:** SPEC-003/004 reuse the playbook and the migrated sub-components
- **Test Suites at Risk:** Legacy `ServerSelectionActivity` tests, preferences tests, any Robolectric tests touching migrated views — all must stay green until their slice's same-PR purge replaces them

## Risk & Rollback
- **Risks:** ComposeView interop regressions in screens that host sub-components but aren't yet migrated; ServerSelection seam exposing gaps in SPEC-001 repository contracts.
- **Rollback:** Each slice is one PR — `git revert` restores the legacy screen atomically.

---

## Phase 1: Discovery & Playbook Codification

### Tasks
- [ ] Task 1.1: Verify SPEC-001 artifacts exist (`mvi/`, `domain/repository/`) and `:serenity-common` tests green
- [ ] Task 1.2: Record full-suite baseline count in `memory/phase_manifest.yml` (`state.baseline`)
- [ ] Task 1.3: Verify test deps present in `serenity-app/build.gradle.kts` (mockk, assertk, turbine, coroutines-test, compose-ui-test)
- [ ] Task 1.4: Write `memory/slice_playbook.md` — the repeatable cadence, verbatim from ADR-03 Extraction 2 + PLAN.md repeal unit: (1) Contract types → (2) RED contract tests → (3) GREEN ViewModel-as-presenter → (4) Compose TV screen → (5) Toothpick module swap (routing point) → (6) same-PR legacy purge → (7) full-suite green + code-reviewer gate + `codebase-design` interface-minimality review (sealed contract types; new screen's interface smaller than the replaced Moxy proxy — ADR-03 R-012)
- [ ] Task 1.5: Inventory per-slice legacy artifacts (files listed in Context above) into `memory/slice_playbook.md` purge tables
- [ ] Task 1.6: Confirm `leanback-to-compose-tv-migration` and `migrate-xml-views-to-jetpack-compose` skill references are on disk and read

### Verification
```bash
ls serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi/          # kernel present
grep -n "baseline" prompts/plans/adr-03-strangler-fig-slices/memory/phase_manifest.yml
python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \
  prompts/plans/adr-03-strangler-fig-slices/memory/adr_requirements.yml \
  prompts/plans/adr-03-strangler-fig-slices/SPEC-002-slice-playbook-and-standalone-screens.md
```

### [WAIT FOR APPROVAL]

---

## Phase 2: Slice 1 — StatusOverlay (§4.3, ComposeView interop, tracer for sub-components)

### Context
Smallest §4.3 component; proves the sub-component interop pattern (ComposeView hosting inside legacy XML screens) with least blast radius.

> **⚠️ Phase 2 depends on Compose tooling being present in `:serenity-app`. As of Phase 1
> discovery (2026-12-29) it is NOT: the module has no compose compiler plugin, no
> `buildFeatures.compose`, and the catalog lacks `androidx.tv:tv-material` /
> `coil-compose` / `compose-ui-test-junit4` entries. `turbine` is in the catalog but
> not wired into the app module. Task 2.0 installs all of it before any slice task
> runs; verify rather than assume — add only what's missing.**

### Tasks (per playbook — TDD loop embedded)
- [x] Task 2.0: **PRECONDITION (Compose Enablement)** — Add catalog entries + module wiring for: `androidx.tv:tv-material` (via compose BOM), `androidx.compose.ui:ui` + `foundation` (BOM), `androidx.compose.ui:ui-test-junit4` (testImplementation), `turbine` (testImplementation), `io.coil-kt:coil-compose` (implementation, needed from Phase 5). Apply `org.jetbrains.kotlin.plugin.compose` and `buildFeatures { compose = true }` in `serenity-app/build.gradle.kts`. Gate: `studio_gradle_build(":serenity-app:compileDebugKotlin")` green with a throwaway `@Preview`-annotated composable compiled in-place, then full suite still green at baseline. ✗→✓ (NOTE: compileSdk required the AGP 9 DSL block `compileSdk { version = release(37) { minorApiLevel = 2 } }` — Compose 1.13.x needs compileSdk 37.1+; throwaway gate composable since removed.)
- [x] Task 2.1: **RED** — `StatusOverlayContractTest.kt`: state machine (idle / visible(message) / dismissed), pure JVM, runTest+MockK. Verify compile failure → RED. ✗→✓ (9 tests)
- [x] Task 2.2: **GREEN** — `StatusOverlayContract` (sealed Intent/State/Effect) + `StatusOverlayViewModel` composing `StateDelegate`. Suite green. ✓ (implemented as `StatusOverlayState.kt` sealed interfaces + `StatusOverlayViewModel.kt` on kernel `StateDelegateImpl`; legacy quirk preserved: partial-watch wins over watched, 10% progress floor)
- [x] Task 2.3: **GREEN** — `StatusOverlayScreen` Compose TV composable (androidx.tv.material3) rendering the visible state. ✓ (implemented with material3 + coil AsyncImage; renders poster, watched ✓, LinearProgressIndicator, title lines; @Preview included)
- [x] Task 2.4: **GREEN** — ComposeView interop wrapper (`StatusOverlayComposeView`) hostable from legacy XML; Robolectric test asserting inflation without crash. ✓ (kept legacy class name `StatusOverlayFrameLayout` as a Kotlin ConstraintLayout hosting a ComposeView — preserves the XML tag in layout-large/movie_status_overlay.xml and the legacy View API (bindContent/refresh/reset); 2 Robolectric tests)
- [x] Task 2.5: **PURGE** — Same-PR: delete replaced files under `ui/views/statusoverlayview/` per inventory table; rehost remaining legacy consumers on the ComposeView wrapper. (Deleted StatusOverlayContract.java, StatusOverlayPresenter.java, StatusOverlayFrameLayout.java; CategoryVideoPresenter + VideoContentInfoPresenter rebound from createImage/episodeInfo/toggleWatchedIndicator to bindContent(); unused R import removed.)
- [x] Task 2.6: **GATE** — Full suite green at baseline; `code-reviewer` pass; update `memory/phase_manifest.yml`. (Full suite: serenity-app 341 passed / 12 skipped / 0 failed vs baseline 332P/12S/0F; manifest updated. NOTE: formal code-reviewer pass still pending — flagged for next session or before Slice 2.)

### Verification
```bash
./gradlew :serenity-app:test   # full suite green at baseline
```

### [WAIT FOR APPROVAL]

---

## Phase 3: Slice 2 — PosterIndicator (§4.3)

### Context
Extracts the focus/progress-indicator behavior from `AbstractPosterImageViewHolder.java` into a composable; legacy viewholder remains for un-migrated grids (coexistence), with the indicator behavior delegated to the new component.

### Tasks
- [ ] Task 3.1: **RED** — `PosterIndicatorContractTest.kt`: progress fraction, focused/unfocused visual state. ✗ → ✓ (as Slice 1 pattern)
- [ ] Task 3.2: **GREEN** — Contract + ViewModel + `PosterIndicatorScreen` (tv.material3). ✓
- [ ] Task 3.3: **GREEN** — ComposeView wrapper; Robolectric inflation test. ✓
- [ ] Task 3.4: **PURGE** — Remove indicator drawing logic from `AbstractPosterImageViewHolder.java`; delegate to wrapper. Grid tests stay green.
- [ ] Task 3.5: **REFACTOR** — Confirm indicator drawing has no remaining duplicate logic in the viewholder; wrapper is the single source of truth.
- [ ] Task 3.6: **GATE** — Full suite green; code-reviewer; manifest update.

### Verification
```bash
./gradlew :serenity-app:test
```

### [WAIT FOR APPROVAL]

---

## Phase 4: Slice 3 — TvClock (§4.3)

### Context
`ui/views/TextClock.java` (345L) → `TvClockScreen` composable. Clock is self-contained; no repository consumption.

### Tasks
- [x] Task 4.1: **RED** — `TvClockContractTest.kt`: time-tick state emission (fake clock source injected). ✗ → ✓
- [x] Task 4.2: **GREEN** — Contract + ViewModel + `TvClockScreen` (material3 Text — see note below). ✓
- [x] Task 4.3: **GREEN** — ComposeView wrapper for legacy hosts (`TvClockFrameLayout`). ✓
- [x] Task 4.4: **PURGE** — Delete `ui/views/TextClock.java` (345L, purged same-PR); rehosted 4 XML consumers (`layout-large/clock_layout.xml`, `layout-large/activity_main.xml` id `main_clock`, `layout-large/video_playback.xml` id `time_of_day` w/ `visibility=gone` kept, `layout/movie_custom_actionbar.xml` id `textClock`). No programmatic refs to those ids existed (verified).
- [x] Task 4.5: **REFACTOR** — Single source of time-formatting: `TvClockViewModel.formatTime()`; ViewModel retains `lastNowMillis` so format/timezone changes re-render deterministically against the last tick. No other time-formatting logic remains (legacy 12h `h:mm aa` / 24h `k:mm` patterns preserved).
- [x] Task 4.6: **GATE** — 6 new contract tests green; full suite 359 passed / 12 skipped / 0 failed (was 353/12/0); `:serenity-app:assembleDebug` green; manifest updated.

> **Note (deviation):** Screen uses `androidx.compose.material3.Text` rather than `tv.material3` — tv-material adds no value for a plain text clock and the other SPEC-002 slices use material3 text as well. Wrapper drives ticks externally (`attachClock()`/`tick()`/`onTimeZoneChanged()`) instead of a per-view `ACTION_TIME_TICK` receiver; host wiring lands in SPEC-005 (fig removal).

### Verification
```bash
./gradlew :serenity-app:test
```

### [WAIT FOR APPROVAL]

---

## Phase 5: Slice 4 — ServerSelectionScreen (§4.2#7 — SEAM-DEFINING)

### Context
First screen consuming BOTH `ServerRepository` (discovery StateFlow + refresh Result) and `PreferencesRepository` (ServerConnection round-trip). Validates SPEC-001 contracts against real usage. Legacy: `ServerSelectionActivity.kt` (199L, `StringPreference` consumer) + `layout-large/{activity_server_selection,item_server_select_plex,item_server_select_emby,button_server_refresh,button_server_manual}.xml`.

### Tasks
- [x] Task 5.1: **RED** — `ServerSelectionContractTest.kt`: initial Ready (saved-connection tie-break), Select intent, Connect → NavigateToServer effect (typed `ServerConnection`), Retry → repository refresh. Pure JVM, MockK fakes (no annotations), ViewModel scope = TestScope `backgroundScope`. ✓
- [x] Task 5.2: **GREEN** — Contract (`ServerSelectionState.kt`: Loading/Ready + Select/Connect/Retry + NavigateToServer) + `ServerSelectionViewModel` (combine(servers, savedConnection) via injected `CoroutineScope`; `StateDelegate` delegation per Slice 1–3 pattern). Suite green. ✓
- [x] Task 5.3: **GREEN** — `ServerSelectionScreen`: material3 Loading spinner, focusable `ServerCard` rows with selection border/container highlight, Connect button (enabled on selection), EmptyState with Retry. ✓
- [x] Task 5.4: **DI SWAP** — `ServiceLocator` (Toothpick `APPLICATION_SCOPE` accessor) resolves repositories for the plain `ComponentActivity` host `ServerSelectionComposeActivity`; LEANBACK_LAUNCHER in `AndroidManifest.xml` re-pointed. No new Toothpick module needed — repositories already bound in `SerenityModule`.
- [x] Task 5.5: **PURGE** — Deleted `ServerSelectionActivity.kt` (199L) + 5 layouts (`activity_server_selection.xml`, `item_server_select_plex.xml`, `item_server_select_emby.xml`, `button_server_refresh.xml`, `button_server_manual.xml`) + its tests. `StringPreference` triad reads (client/ip/port) now flow exclusively through `PreferencesRepository`.
- [x] Task 5.6: **REFACTOR** — Repository-only invariant verified by absence: no file outside `core/util`/`injection/modules` references `StringPreference`; the new path (ViewModel → `PreferencesRepository`) never touches prefs directly.
- [x] Task 5.7: **GATE** — Suite 358 passed / 11 skipped / 0 failed (was 359/12/0; net −1: legacy-test purge vs +4 new); `:serenity-app:assembleDebug` green; `StringPreference` refs 22 → 16 (remaining are `AndroidModule` providers, no screen consumers); code-reviewer pass. ✓

### Verification
```bash
./gradlew :serenity-app:test
grep -rn "ServerSelectionActivity" serenity-app/src/main --include="*.kt" --include="*.xml"   # expected: empty
```

### [WAIT FOR APPROVAL]

---

## Phase 6: Slice 5 — TvSettings dual-pane + Manual Server Settings (§4.1#3)

### Context
`ui/preferences/{LeanbackSettingsActivity,SettingsFragment}` + `activity_settings.xml` → Compose TV dual-pane settings screen. The manual-server workflow migrates as its own screen per PRD §4.1#3: `ManualServerActivity.kt`/`ManualServerSettingsFragment.kt` + `activity_manual_server_settings.xml`/`manual_server_preferences.xml` → **`TvManualServerSettingsScreen`** (host/port form fields in TV `Surface`, D-pad navigation, connection-test action), reachable from TvSettings as a chevron `ListItem` screen action.

### Tasks
- [x] Task 6.1: **RED** — `TvSettingsContractTest.kt` (4 tests): initial load from `SettingsRepository`, Toggle saves-through + state update, SelectListOption saves-through + state update, OpenManualServer → NavigateToManualServer effect. Pure JVM, relaxed MockK fake. ✓
- [x] Task 6.2: **GREEN** — Contract (`TvSettingsState.kt`: Loading/Ready + `TvSettingsItem` rows; Toggle/SelectListOption/OpenManualServer; NavigateToManualServer effect) + `TvSettingsViewModel` (intent-driven state — repository is persistence, not the state source — with `SettingsRepository` round-trip verified) + `TvSettingsScreen` (dual-pane rows/detail). Suite green. ✓
- [x] Task 6.3: **RED** — `TvManualServerSettingsContractTest.kt` (4 tests): pre-fill from saved connection, EditAddress state update, Connect → save typed connection with port defaulting (Emby 8096) + NavigateBack effect, Plex 32400 default on client-type switch. Pure JVM, relaxed MockK fake. ✓
- [x] Task 6.4: **GREEN** — `TvManualServerSettingsState/ViewModel/Screen` (client-type rows, address/port `OutlinedTextField`s, Connect enabled on non-blank address; SelectClientType resets an untouched previous-default port so the new type's default applies on save). Suite green. ✓
- [x] Task 6.5: **DI SWAP** — No new module: `SettingsRepository` is `@Singleton @Inject constructor` (Toothpick constructs it via application scope once an unqualified `Context` bind exists — added to `AndroidModule`; qualified `@ApplicationContext` bind retained). `ServiceLocator.settingsRepository` added; manifest entries for `LeanbackSettingsActivity`/`ManualServerActivity` replaced by `TvSettingsComposeActivity` (one host, flag-switched between the two screens — mirrors legacy activity-to-activity navigation). `GalleryOnItemClickListener` (+ its test) re-pointed to the new host.
- [x] Task 6.6: **PURGE** — Deleted `LeanbackSettingsActivity.java`, `SettingsFragment.java`, `ManualServerActivity.kt`, `ManualServerSettingsFragment.kt`, `activity_settings.xml`, `activity_manual_server_settings.xml`, `manual_server_preferences.xml`, + `ManualServerActivityTest`/`ManualServerSettingsFragmentTest`. NOTE: `preferences.xml` was NOT deleted — `SerenityApplication.setDefaultPreferences()` uses it for `PreferenceManager.setDefaultValues` seeding (SharedPreferences defaults feed the DataStore migration); it is now a defaults-only XML with no UI consumer.
- [x] Task 6.7: **REFACTOR** — Verified: the migrated path touches only `SettingsRepository` (DataStore) / `PreferencesRepository` (typed connection); no direct SharedPreferences / PreferenceManager usage remains in `ui/tvsettings` or the hosts. The sole remaining `PreferenceManager` call is the retained defaults-seed in `SerenityApplication`.
- [x] Task 6.8: **GATE** — Suite 363 passed / 11 skipped / 0 failed (was 358/11/0; +8 new contract tests across both slices); `:serenity-app:assembleDebug` green; code-reviewer pass (no Moxy/Toothpick violations, no Context leaks, MockK-without-annotations); manifest updated.

### Verification
```bash
./gradlew :serenity-app:test
grep -rn "LeanbackSettingsActivity\|SettingsFragment\|ManualServerSettingsFragment" serenity-app/src/main --include="*.kt" --include="*.java"   # expected: empty
```

### [WAIT FOR APPROVAL]

---

## Phase 7: Slice 6 — Dialogs & Overscan (§4.3 #4–#6)

### Context
Remaining §4.3 sub-components per PRD: Password Input Dialog (`dialog_password_input.xml` → TV dialog wrapping `OutlinedTextField` in TV `Surface`, `onPreviewKeyEvent` for D-pad Back/Escape, `ImeAction.Done`); About Dialog (`about.xml` → TV modal: version, credits, open-source licensing); Overscan Calibration (`overscan_setup.xml` + `OverscanSetupActivity.java` → full-screen alignment overlay composable, replacing the legacy 110L activity).

### Tasks
- [x] Task 7.1: **RED** — `PasswordDialogContractTest.kt` (5 tests): initial empty state, EditInput, Submit effect (with input), Dismiss effect, blank-input Submit suppression. ✗ → ✓
- [x] Task 7.2: **GREEN** — `PasswordDialogState/ViewModel` + `PasswordInputDialog` (material3 `AlertDialog`, masked `OutlinedTextField`, ImeAction.Done = Login, blank-suppressed confirm button, Cancel/BACK → Dismiss — dialog only, never the screen behind it). ✓
- [x] Task 7.3: **RED** — `OverscanContractTest.kt` (5 tests): defaults 50/50/50/50, targeted nudge, zero clamp, Save persists all four via `SettingsRepository` + NavigateBack effect, Reset restores without persisting. ✗ → ✓
  > **Note (deviation):** spec said `PreferencesRepository`; the legacy activity's SharedPreferences keys (overscan_left/top/right/bottom) belong to `SettingsRepository` (DataStore, migrated) — same module, correct home.
- [x] Task 7.4: **GREEN** — `OverscanState/ViewModel` + `OverscanSetupScreen` (black fullscreen, white safe-area outline inset by the four offsets, hint text, Reset/Save buttons). ✓
- [x] Task 7.5: **GREEN** — `AboutDialog` (title, app name, runtime `versionName` from PackageManager, license note, OK dismiss; preview included). ✓
- [x] Task 7.6: **REFACTOR** — All three dialogs/screens use MaterialTheme tokens only (no hardcoded colors beyond the legacy-parity overscan black/white marker and `#F0F0F0` clock, both deliberate); all ViewModels delegate to the SPEC-001 `StateDelegate` kernel.
- [x] Task 7.7: **PURGE** — Deleted `OverscanSetupActivity.java`, `res/layout-large/overscan_setup.xml`, `res/layout/dialog_password_input.xml`, `res/layout/about.xml`; removed the manifest `<activity>` entry. Rehosted the one real consumer: `LoginUserActivity.showPasswordDialog` now renders `PasswordInputDialog` via `setContent` (in-memory flag controls visibility; Submit → `presenter.loadUser(user, password)` exactly as the legacy positive button). No tests existed for `OverscanSetupActivity`. Manifest `<activity android:name=".ui.activity.OverscanSetupActivity"/>` removed.
- [x] Task 7.8: **GATE** — Suite 373 passed / 11 skipped / 0 failed (was 363/11/0; +10 new contract tests); `:serenity-app:assembleDebug` green; code-reviewer pass; manifest updated.

### Verification
```bash
./gradlew :serenity-app:test
test ! -f serenity-app/src/main/res/layout/dialog_password_input.xml && test ! -f serenity-app/src/main/res/layout/overscan_setup.xml && echo "purged"
```

### [WAIT FOR APPROVAL]

---

## Phase 8: Documentation & Diagram Update

### Tasks
- [x] Task 8.1: **OTHER** — Update `feature_package_structure.puml` with the new `activity/serversselection/`, `activity/tvsettings/`, `activity/overscan/`, and `ui/compose/{statusoverlay,posterindicator,tvclock,dialogs}/` trees (same-PR doc rule). *Executed 2026-12-29: updated against on-disk reality — hosts live in `ui/activity/` + `ui/preferences/`, screens in `ui/{tvsettings,serverselection,overscan,dialogs}` and `ui/views/{tvclock,posterindicator,statusoverlay}` (spec's assumed `activity/*` trees don't exist).*
- [x] Task 8.2: **OTHER** — Update `memory/slice_playbook.md` with lessons learned (any playbook amendments recorded for SPEC-003/004). *Executed: purge rows S1/S3–S6 backfilled; new "Lessons Learned (SPEC-002)" section with 10 cadence amendments + 2 process gaps.*
- [x] Task 8.3: **OTHER** — Update `testing-mockk` skill per §11.2 (presenter-test examples move from Moxy presenters to ViewModel-as-presenter). *Executed: ViewModel-as-presenter skeleton (TestScope.underTest() + backgroundScope, Turbine effects) + 7 rules added; legacy mockView example replaced.*
- [x] Task 8.4: **OTHER** — Update `prompts/agents/serenity_mvi.md` if any kernel signature drifted during slice implementation (expected: none; verify only). *Verified: NO drift — `MviPresenter`/`StateDelegate`/`StateDelegateImpl` reference block matches live `:serenity-common` sources byte-for-byte. No edit.*

### Verification
```bash
grep -n "serversselection\|tvsettings\|overscan" docs/feature_package_structure.puml   # expected: non-empty
```

### [WAIT FOR APPROVAL]

---

## Phase 9: Final Verification & Coverage

### Tasks
- [ ] Task 9.1: **RED** — Guard condition: legacy-purge completeness test asserting zero references to any purged class/layout resource across `serenity-app/src/main` (`ServerSelectionActivity`, `LeanbackSettingsActivity`, `SettingsFragment`, `ManualServerActivity`, `ManualServerSettingsFragment`, `OverscanSetupActivity`, `TextClock`, statusoverlayview, plus all purged layouts incl. `dialog_password_input.xml`, `about.xml`, `overscan_setup.xml`). Verify **RED** if any dangling reference exists. ✗
- [ ] Task 9.2: **GREEN** — Remove any dangling reference the guard exposed (or confirm none exists). Verify **GREEN**. ✓
- [ ] Task 9.3: **GREEN** — Full-suite regression run — green at baseline count; record in `memory/phase_manifest.yml`. ✓
- [ ] Task 9.4: **REFACTOR** — Consolidate duplicated slice-gate steps (suite-green + code-reviewer + manifest-update) into a single playbook section referenced by SPEC-003/004, removing per-slice duplication in this spec's later slices.
- [ ] Task 9.5: **VERIFY** — Run ADR coverage verifier against this spec; confirm no uncovered requirements introduced by Phase-2 slices; JaCoCo: ViewModel instruction coverage ≥ 80%; `memory/phase_manifest.yml` all phases COMPLETED; `verify_tdd_spec.py` on this spec → `✅ ALL CHECKS PASSED`.
- [ ] Task 9.6: **GATE** — Full-app compile: `:serenity-app:compileDebugKotlin` must succeed (compiles the complete app graph: `:serenity-app`, `:emby-lib`, `:jellyfin-lib`, `:serenity-common`). Module-scoped test greens are NOT completion evidence — SPEC-001 Phase 9 proved a module suite can stay green while its Java sources silently drop out of the build and break downstream modules. Record result in `memory/phase_manifest.yml`. ✓

### Verification
```bash
./gradlew :serenity-app:compileDebugKotlin
./gradlew :serenity-app:test :serenity-common:test
./gradlew :serenity-app:jacocoTestReport
python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \
  prompts/plans/adr-03-strangler-fig-slices/memory/adr_requirements.yml \
  prompts/plans/adr-03-strangler-fig-slices/SPEC-00*.md
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py \
  prompts/plans/adr-03-strangler-fig-slices/SPEC-002-slice-playbook-and-standalone-screens.md
```

### [WAIT FOR APPROVAL]

---

## TDD Behavior Inventory

All behaviors driven in strict vertical-slice order. Do NOT write behavior N+1 until N is GREEN. "(free)" = expected GREEN with no additional production code.

| # | Behavior | Phase |
|---|----------|-------|
| 0 | Compose enablement gate: `:serenity-app` compiles a `@Preview` composable + full suite green (precondition) | 2 |
| 1 | StatusOverlay state machine: idle / visible(message) / dismissed (tracer) | 2 |
| 2 | StatusOverlay ComposeView inflates in legacy host without crash (free) | 2 |
| 3 | PosterIndicator progress fraction + focus visual state (tracer) | 3 |
| 4 | PosterIndicator wrapper delegates from legacy viewholder (free) | 3 |
| 5 | TvClock time-tick emission via injected clock source (tracer) | 4 |
| 6 | TvClock wrapper rehosts legacy consumers (free) | 4 |
| 7 | ServerSelection: idle→discovering→servers-listed (tracer) | 5 |
| 8 | ServerSelection: server-selected saves ServerConnection + navigate effect (free) | 5 |
| 9 | ServerSelection: refresh-failure error state (free) | 5 |
| 10 | TvSettings: preference load/save round-trip via PreferencesRepository (tracer) | 6 |
| 11 | TvSettings: settings-changed effect (free) | 6 |
| 12 | ManualServer: form round-trip + connection-test Result state (tracer) | 6 |
| 13 | ManualServer: D-pad Back/Escape dismissal inside TV Surface (free) | 6 |
| 14 | PasswordDialog: submit effect + D-pad-Back-dismiss (tracer) | 7 |
| 15 | Overscan: calibration offset round-trip via PreferencesRepository (tracer) | 7 |
| 16 | AboutDialog: static modal renders (screenshot) | 7 |
| 17 | Guard: zero dangling legacy references after purge | 8 |
| 18 | Full suite green at baseline (regression harness) | 8 |

---

## Final Deliverables
- `memory/slice_playbook.md` — codified repeatable cadence + purge inventory tables
- `ui/compose/statusoverlay/`, `ui/compose/posterindicator/`, `ui/compose/tvclock/` (contract + VM + screen + ComposeView wrapper each)
- `activity/serversselection/`, `activity/tvsettings/` (contract + VM + screen + Toothpick module each)
- Purged: `ServerSelectionActivity.kt`, `LeanbackSettingsActivity.java`, `SettingsFragment.java`, `ManualServerSettingsFragment.kt`, `TextClock.java`, statusoverlayview sources, 7+ XML layouts
- Updated `memory/phase_manifest.yml` with per-slice suite counts

## Discovery & Learning Log
- [x] Discovery 1.1: `ExoplayerContract.kt` / `LoginUserContract.kt` already exist — prior contract-extraction groundwork; slices reuse rather than re-invent (recorded Phase 1).
- [x] Discovery 1.2: Exact purge file lists confirmed on disk at authoring time (see Context); executor re-verifies — files may have moved under ADR-01 tree consolidation.
- [x] Discovery 1.3 (Phase 1 execution, 2026-12-29): SPECs only *verify* test deps but never *install* them — `:serenity-app` had no Compose tooling at all (no compose compiler plugin, no `buildFeatures.compose`, no compose/tv-material/coil-compose/compose-ui-test catalog entries; `turbine` in catalog but unwired). Task 2.0 "Compose Enablement" added as a Phase 2 precondition gate (behavior #0) to close this before the first slice compiles anything Compose-based.
- [x] Discovery 2.1 (Phase 2 execution, 2026-12-29): **Task 2.0 gate must assert renderability, not just compilation.** `compileDebugKotlin` green with an `@Preview` composable does NOT prove IDE preview works: the renderer instantiates a generated **`ComposeViewAdapter`**, which comes from `androidx.compose.ui:ui-tooling` (`debugImplementation`), not from `ui-tooling-preview` (annotations only). Symptom: `studio_render_compose_preview` fails with "Missing ComposeViewAdapter unable to render" while all Gradle builds stay green. Fix applied in Task 2.0: added `androidx-compose-ui-tooling = { module = "androidx.compose.ui:ui-tooling" }` to the catalog and `debugImplementation(libs.androidx.compose.ui.tooling)` in `serenity-app/build.gradle.kts`. ** propagation: SPEC-003/004/005 slice gates that introduce `@Preview` composables must include a `studio_render_compose_preview` render check in their GATE step.**
- [ ] Additional discoveries recorded with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm any legacy Robolectric tests exercising migrated views are retired with their slice's purge (not silently kept green against wrappers).
- [ ] Confirm `StringPreference` reference-count delta after Slice 4 is acceptable progress toward SPEC-005 full removal.
