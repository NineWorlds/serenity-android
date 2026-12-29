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

### Tasks (per playbook — TDD loop embedded)
- [ ] Task 2.1: **RED** — `StatusOverlayContractTest.kt`: state machine (idle / visible(message) / dismissed), pure JVM, runTest+MockK. Verify compile failure → RED. ✗
- [ ] Task 2.2: **GREEN** — `StatusOverlayContract` (sealed Intent/State/Effect) + `StatusOverlayViewModel` composing `StateDelegate`. Suite green. ✓
- [ ] Task 2.3: **GREEN** — `StatusOverlayScreen` Compose TV composable (androidx.tv.material3) rendering the visible state. ✓
- [ ] Task 2.4: **GREEN** — ComposeView interop wrapper (`StatusOverlayComposeView`) hostable from legacy XML; Robolectric test asserting inflation without crash. ✓
- [ ] Task 2.5: **PURGE** — Same-PR: delete replaced files under `ui/views/statusoverlayview/` per inventory table; rehost remaining legacy consumers on the ComposeView wrapper.
- [ ] Task 2.6: **GATE** — Full suite green at baseline; `code-reviewer` pass; update `memory/phase_manifest.yml`.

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
- [ ] Task 4.1: **RED** — `TvClockContractTest.kt`: time-tick state emission (fake clock source injected). ✗ → ✓
- [ ] Task 4.2: **GREEN** — Contract + ViewModel + `TvClockScreen` (tv.material3). ✓
- [ ] Task 4.3: **GREEN** — ComposeView wrapper for legacy hosts. ✓
- [ ] Task 4.4: **PURGE** — Delete `ui/views/TextClock.java`; rehost consumers on wrapper.
- [ ] Task 4.5: **REFACTOR** — Confirm no remaining time-formatting logic outside `TvClockScreen`/ViewModel.
- [ ] Task 4.6: **GATE** — Full suite green; code-reviewer; manifest update.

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
- [ ] Task 5.1: **RED** — `ServerSelectionContractTest.kt`: idle→discovering→servers-listed states; server-selected → saveConnection + navigate effect; refresh-failure error state. Pure JVM, MockK fakes for both repositories. ✗
- [ ] Task 5.2: **GREEN** — `ServerSelectionContract` + `ServerSelectionViewModel` (composes `StateDelegate`; injects both repositories via constructor). Suite green. ✓
- [ ] Task 5.3: **GREEN** — `ServerSelectionScreen`: focusable server cards (TV `Surface(scale=…)`), D-pad navigation, refresh button, manual-entry entry point (per leanback-to-compose-tv-migration). ✓
- [ ] Task 5.4: **DI SWAP** — New `ServerSelectionModule` (Toothpick): binds repositories only. Routing point: activity launch routes to the new screen; `ServerSelectionActivity.kt` deleted same-PR with its 5 layouts.
- [ ] Task 5.5: **PURGE** — Delete `ServerSelectionActivity.kt` + layouts; remove its `StringPreference` reads (repository now owns prefs); delete its tests.
- [ ] Task 5.6: **REFACTOR** — Confirm `ServerConnection` save/reload flows through `PreferencesRepository` only (no residual `StringPreference` reads in the new screen's call path).
- [ ] Task 5.7: **GATE** — Full suite green at baseline; `StringPreference` references reduced (count recorded in manifest); code-reviewer pass. ✓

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
- [ ] Task 6.1: **RED** — `TvSettingsContractTest.kt`: preference load/save round-trips via `PreferencesRepository`; settings-changed effect. ✗ → ✓
- [ ] Task 6.2: **GREEN** — Contract + ViewModel + `TvSettingsScreen` (dual-pane list/detail 30/70, `ListItem`/`DenseListItem` rows per the PRD §4.1#3 behavior matrix, D-pad rules: Right enters detail pane, BACK returns focus to category pane, `focusedScale = 1.02f`). ✓
- [ ] Task 6.3: **RED** — `TvManualServerSettingsContractTest.kt`: form-state round-trip via `PreferencesRepository`; connection-test intent → Result state; save → navigate-back effect. ✗ → ✓
- [ ] Task 6.4: **GREEN** — `TvManualServerSettingsScreen` (TV `Surface` `OutlinedTextField`s, `onPreviewKeyEvent` Back/Escape interception, chevron entry from TvSettings). ✓
- [ ] Task 6.5: **DI SWAP** — `TvSettingsModule` (repositories only); routing point swap.
- [ ] Task 6.6: **PURGE** — Delete `LeanbackSettingsActivity.java`, `SettingsFragment.java`, `ManualServerActivity.kt`, `ManualServerSettingsFragment.kt`, `activity_settings.xml`, `activity_manual_server_settings.xml`, `manual_server_preferences.xml`, `preferences.xml` (migrated), + their tests.
- [ ] Task 6.7: **REFACTOR** — Confirm settings persistence routes exclusively through `PreferencesRepository` (no direct SharedPreferences/PreferenceManager usage remains in migrated settings code).
- [ ] Task 6.8: **GATE** — Full suite green; code-reviewer; manifest update. ✓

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
- [ ] Task 7.1: **RED** — `PasswordDialogContractTest.kt`: input state, submit effect, D-pad-Back-dismiss effect (not screen-exit). ✗ → ✓
- [ ] Task 7.2: **GREEN** — `PasswordInputDialog` composable (TV dialog + `OutlinedTextField` + key interception). ✓
- [ ] Task 7.3: **RED** — `OverscanContractTest.kt`: calibration-offset load/save via `PreferencesRepository`; reset intent. ✗ → ✓
- [ ] Task 7.4: **GREEN** — `OverscanSetupScreen` composable (alignment overlay, corner markers, D-pad nudge). ✓
- [ ] Task 7.5: **GREEN** — `AboutDialog` composable (static content — version/credits/licensing; no contract needed; screenshot test only). ✓
- [ ] Task 7.6: **REFACTOR** — Confirm dialogs reuse `TvTheme` + atomic components from SPEC-001 (no duplicated styling).
- [ ] Task 7.7: **PURGE** — Same-PR: delete `dialog_password_input.xml`, `about.xml`, `overscan_setup.xml`, `OverscanSetupActivity.java` + its tests; rehost consumers on the composables.
- [ ] Task 7.8: **GATE** — Full suite green; code-reviewer; manifest update. ✓

### Verification
```bash
./gradlew :serenity-app:test
test ! -f serenity-app/src/main/res/layout/dialog_password_input.xml && test ! -f serenity-app/src/main/res/layout/overscan_setup.xml && echo "purged"
```

### [WAIT FOR APPROVAL]

---

## Phase 8: Documentation & Diagram Update

### Tasks
- [ ] Task 8.1: **OTHER** — Update `feature_package_structure.puml` with the new `activity/serversselection/`, `activity/tvsettings/`, `activity/overscan/`, and `ui/compose/{statusoverlay,posterindicator,tvclock,dialogs}/` trees (same-PR doc rule).
- [ ] Task 8.2: **OTHER** — Update `memory/slice_playbook.md` with lessons learned (any playbook amendments recorded for SPEC-003/004).
- [ ] Task 8.3: **OTHER** — Update `testing-mockk` skill per §11.2 (presenter-test examples move from Moxy presenters to ViewModel-as-presenter).
- [ ] Task 8.4: **OTHER** — Update `prompts/agents/serenity_mvi.md` if any kernel signature drifted during slice implementation (expected: none; verify only).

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
- [ ] Discovery 1.1: `ExoplayerContract.kt` / `LoginUserContract.kt` already exist — prior contract-extraction groundwork; slices reuse rather than re-invent (recorded Phase 1).
- [ ] Discovery 1.2: Exact purge file lists confirmed on disk at authoring time (see Context); executor re-verifies — files may have moved under ADR-01 tree consolidation.
- [ ] Additional discoveries recorded with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm any legacy Robolectric tests exercising migrated views are retired with their slice's purge (not silently kept green against wrappers).
- [ ] Confirm `StringPreference` reference-count delta after Slice 4 is acceptable progress toward SPEC-005 full removal.
