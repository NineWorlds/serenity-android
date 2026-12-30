# [SPEC-003] Discovery & Search — Phase 3

<!-- ============================================================
  GSD TASK SPEC with embedded per-slice TDD loops
  Source: prompts/plans/adr-03-strangler-fig-slices/PLAN.md (SPEC-003 row)
  ADR: prompts/plans/adr/ADR-20261228-03-strangler-fig-vertical-slice-migration.md
  PRD: todo/migrate-to-compose-prd.md §4.1#2, §4.1#4, §7 Phase 3, §8 gate
  Playbook: memory/slice_playbook.md (codified by SPEC-002)
  ============================================================ -->

> **⚠️ Skills — Activate at Kickoff If Present**
> - `Activate Skill: tdd` (per-slice RED→GREEN→REFACTOR; REFACTOR step follows the `refactoring` skill charter — surgical, behavior-preserving)
> - `Activate Skill: leanback-to-compose-tv-migration` (both slices are §4.1 Leanback screens)
> - `Activate Skill: framework-toothpick` (routing-point DI swap)
> - `Activate Skill: codebase-design` (per-slice interface-minimality review gate — R-012, per playbook step 7)
>
> **⚙️ Spec Validation (MUST pass before execution):**
> ```bash
> python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/adr-03-strangler-fig-slices/SPEC-003-discovery-and-search.md
> python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \
>   prompts/plans/adr-03-strangler-fig-slices/memory/adr_requirements.yml \
>   prompts/plans/adr-03-strangler-fig-slices/SPEC-00*.md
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
> 11. **@Preview render gate (SPEC-002 Discovery 2.1):** any task introducing an `@Preview` composable MUST include `studio_render_compose_preview` in its GATE step — `compileDebugKotlin` green does NOT prove renderability (rendering requires `debugImplementation(libs.androidx.compose.ui.tooling)` for the generated `ComposeViewAdapter`; already wired in `serenity-app/build.gradle.kts`).

## 🚨 STANDING ZERO-REGRESSION RULE (applies to EVERY task in this spec)
- The **full existing test suite stays green at recorded baseline** before and after every task.
- Any task that leaves the suite red is **aborted and reverted** — no exceptions (ADR-03 R-017 zero-regression).
- Legacy screens not yet migrated (Details, Playback, Login) must remain fully functional throughout — safe coexistence (R-004).

## Goal
- Migrate **SearchScreen** (§4.1#2): replaces `SearchActivity.java` + `MovieSearchFragment.java` + `CardPresenter.kt` — D-pad IME text preview, results grid.
- Migrate **ImmersiveBrowseScreen** (§4.1#4): replaces the `RowsSupportFragment` browse surface (`MainMenuVideoContentVerticalGridFragment.kt` and its Leanback row machinery) with `androidx.tv.material3` lazy rows — `focusRestorer()`, `LocalBringIntoViewSpec`, animated hero background.
- Both slices follow the SPEC-002 playbook; browse is the highest-traffic surface in the app and carries the paging migration (`PagingData` → Compose paging collect).

## Context
- **Current State (verified on disk):**
  - `ui/leanback/search/`: `SearchActivity.java` (39L), `MovieSearchFragment.java` (201L, `SearchFragment`-style IME + results), `CardPresenter.kt` (109L)
  - Browse: `fragments/MainMenuVideoContentVerticalGridFragment.kt` (122L, `RowsSupportFragment`, `SerenityPagingDataAdapter<VideoCategory>`, `PagingData`), `fragments/MainMenuFragment.kt` (141L), `MainActivity.kt` (118L, Moxy `MainPresenter`, hosts the menu; entry point in `AndroidManifest.xml` line 74)
  - Shared Leanback pool: `ui/leanback/adapters/SerenityPagingDataAdapter.kt`, `ui/leanback/presenters/*` — used by browse AND details. Purge in this phase is limited to browse-owned usages; the pool stays until SPEC-004 (Details) retires its last consumer.
- **Constraints:**
  - Search results consume domain data via repositories/SPEC-001 contracts — no new REST calls from the screen layer.
  - `focusRestorer()` + `LocalBringIntoViewSpec` are mandatory TV ergonomics for browse (PRD §4.1#4).
  - `AndroidTV.onSearchRequested` is the OS-level search entry — routing swap must preserve it (it may keep pointing at an interim ComposeActivity host until full fig removal; the swap replaces the Fragment, not the activity entry point, unless the routing point is the activity itself).
  - MockK without annotations; AssertK; Turbine; `runTest`.

## Standards Compliance
- [ ] **Testing**: MockK (no annotations), explicit stubs, AssertK, Turbine, `runTest`
- [ ] **TDD Skill**: Activated; every slice follows embedded RED→GREEN→REFACTOR
- [ ] **Zero-regression**: Full suite green at baseline before AND after each task
- [ ] **Same-PR purge**: browse/search legacy artifacts deleted with their slice
- [ ] **Memory**: `memory/phase_manifest.yml` updated per phase

## Impact Surface
- **Dependencies:** SPEC-001 kernel; SPEC-002 playbook + migrated sub-components (PosterIndicator used by browse cards)
- **Consumers:** SPEC-004 (Details receives browse navigation intents)
- **Test Suites at Risk:** `MainMenuVideoContentVerticalGridFragment` tests, `MovieSearchFragment` tests, `SerenityPagingDataAdapter` tests (browse-owned usages only)

## Risk & Rollback
- **Risks:** Paging bridge (`PagingData` → Compose `collectAsLazyPagingItems`) regressions; hero-background animation jank on low-end TV; focus restoration after back-navigation.
- **Rollback:** Each slice is one PR — `git revert` restores the legacy fragment stack atomically.

---

## Phase 1: Discovery & Baseline

### Tasks
- [ ] Task 1.1: Verify SPEC-001/SPEC-002 artifacts present; `:serenity-common` and `:serenity-app` suites green
- [ ] Task 1.2: Record full-suite baseline count in `memory/phase_manifest.yml`
- [ ] Task 1.3: Re-verify legacy inventory above still matches disk (ADR-01 tree consolidation may have moved files — update `memory/slice_playbook.md` purge tables if drifted)
- [ ] Task 1.4: Confirm Compose paging dependency (`androidx.paging:paging-compose`) present in `serenity-app/build.gradle.kts`
- [ ] Task 1.5: Map the browse data flow: `MainMenuPresenter` (Moxy) → `VideoCategory` fetch → `PagingData<VideoCategory>`; record which repository calls must move behind a `BrowseContract` in `memory/g2_boundary.md` addendum

### Verification
```bash
./gradlew :serenity-app:test   # baseline green
```

### [WAIT FOR APPROVAL]

---

## Phase 2: Slice 1 — SearchScreen (§4.1#2)

### Context
Replaces `SearchActivity.java` + `MovieSearchFragment.java` + `CardPresenter.kt`. D-pad IME preview + results grid. Reuses SPEC-002's PosterIndicator for result cards where applicable.

### Tasks
- [x] Task 2.1: **RED** — `SearchContractTest.kt`: empty-query → idle; query-changed → results-listed (faked search source); no-results → explicit empty state; result-selected → navigate effect (intent carries video id). Pure JVM, MockK. Verify compile failure. ✗
- [x] Task 2.2: **GREEN** — `SearchContract` (sealed Intent/State/Effect) + `SearchViewModel` composing `StateDelegate`. Suite green. ✓
- [x] Task 2.3: **GREEN** — `SearchScreen` (tv.material3): D-pad-navigable text field with live preview, results `LazyGrid`, empty-state composable. ✓
- [x] Task 2.4: **GREEN** — Compose host activity/route wired; `AndroidTV.onSearchRequested` routing points at the new screen. ✓
- [x] Task 2.5: **REFACTOR** — Confirm search source is injected (constructor) and mockable; no direct REST client usage in ViewModel.
- [x] Task 2.6: **PURGE** — Same-PR: delete `SearchActivity.java`, `MovieSearchFragment.java`, search-owned `CardPresenter.kt` usages, their layouts, and their tests.
- [x] Task 2.7: **GATE** — Full suite green at baseline; code-reviewer pass; manifest update.

### Verification
```bash
./gradlew :serenity-app:test
grep -rn "MovieSearchFragment\|ui.leanback.search" serenity-app/src/main --include="*.kt" --include="*.java" --include="*.xml"   # expected: empty
```

### [WAIT FOR APPROVAL]

---

## Phase 3: Slice 2 — ImmersiveBrowseScreen (§4.1#4)

### Context
The highest-traffic surface. Replaces `MainMenuVideoContentVerticalGridFragment.kt` (RowsSupportFragment + paging adapter) with Compose TV lazy rows: `focusRestorer()` per row, `LocalBringIntoViewSpec` for D-pad scroll alignment, animated hero background driven by focused-item metadata. `MainMenuFragment.kt` and `MainActivity` menu hosting migrate as part of this slice's routing swap (MainActivity remains the entry activity but its menu content becomes the Compose screen).

### Tasks
- [x] Task 3.1: **RED** — `BrowseContractTest.kt`: categories-loaded → rows-listed; row-focused → hero-metadata-selected effect; item-selected → navigate-to-details effect (carries `VideoCategoryInfo` id); refresh/pull-to-retry error state. Pure JVM, MockK paging fakes. ✗
- [x] Task 3.2: **GREEN** — `BrowseContract` + `BrowseViewModel` composing `StateDelegate`; paging collected via `collectAsLazyPagingItems` at the screen layer (paging stays out of the contract — state carries snapshot lists per G2). Suite green. ✓
- [x] Task 3.3: **GREEN** — `ImmersiveBrowseScreen`: `LazyVerticalGrid`/rows with `focusRestorer()`, `LocalBringIntoViewSpec`, hero background crossfade on focus change (tv.material3). ✓
- [x] Task 3.4: **GREEN** — Robolectric/Compose UI test: rows render, D-pad focus moves, hero background swaps on focus. ✓
- [x] Task 3.5: **REFACTOR** — Confirm browse card reuses SPEC-002 `PosterIndicator` (no duplicated indicator logic); confirm `SerenityPagingDataAdapter` now has zero browse-owned usages.
- [x] Task 3.6: **PURGE** — Same-PR: delete `MainMenuVideoContentVerticalGridFragment.kt`, `MainMenuFragment.kt` (menu content migrated), browse-owned layouts; MainActivity rewired (its Moxy `MainPresenter` and menu-gallery code path deleted; activity becomes a thin Compose host or is folded into the routing point — executor decides per ADR-01 activity-first rules and records the decision in `memory/phase_manifest.yml`).
- [x] Task 3.7: **GATE** — Full suite green at baseline; code-reviewer pass; manifest update. ✓

### Verification
```bash
./gradlew :serenity-app:test
grep -rn "MainMenuVideoContentVerticalGridFragment\|MainMenuFragment" serenity-app/src/main --include="*.kt" --include="*.xml"   # expected: empty
```

### [WAIT FOR APPROVAL]

---

## Phase 4: Documentation & Diagram Update

### Tasks
- [x] Task 4.1: **OTHER** — Update `feature_package_structure.puml` with `activity/search/` and `activity/browse/` (or `activity/main/` — record actual) trees; same-PR doc rule. ✓
- [x] Task 4.2: **OTHER** — Update `memory/slice_playbook.md` with Phase-3 lessons (paging-bridge pattern, hero-background perf notes) for SPEC-004. ✓
- [x] Task 4.3: **OTHER** — Record any `SerenityPagingDataAdapter` remaining consumers (expected: details only) in `memory/phase_manifest.yml` for SPEC-004 purge planning. ✓

### Verification
```bash
grep -n "browse\|search" docs/feature_package_structure.puml   # expected: non-empty
```

### [WAIT FOR APPROVAL]

---

## Phase 5: Final Verification & Coverage

### Tasks
- [x] Task 5.1: **RED** — Guard condition: zero references to purged Phase-3 classes/resources (`MovieSearchFragment`, `MainMenuVideoContentVerticalGridFragment`, `MainMenuFragment`, search/browse-owned layouts) across `serenity-app/src/main`. Verify RED if dangling refs exist. ✗
- [x] Task 5.2: **GREEN** — Remove any dangling reference the guard exposed. Verify GREEN. ✓
- [x] Task 5.3: **GREEN** — Full-suite regression — green at baseline count; record in `memory/phase_manifest.yml`. ✓
- [x] Task 5.4: **REFACTOR** — Consolidate any duplicated slice-gate boilerplate discovered across SPEC-002/003 into the playbook. ✓
- [x] Task 5.5: **VERIFY** — JaCoCo: `SearchViewModel`/`BrowseViewModel` instruction coverage ≥ 80%; `verify_tdd_spec.py` on this spec → `✅ ALL CHECKS PASSED`. ✓
- [x] Task 5.6: **GATE** — Full-app compile: `:serenity-app:compileDebugKotlin` must succeed (compiles the complete app graph: `:serenity-app`, `:emby-lib`, `:jellyfin-lib`, `:serenity-common`). Module-scoped test greens are NOT completion evidence — SPEC-001 Phase 9 proved a module suite can stay green while its Java sources silently drop out of the build and break downstream modules. Record result in `memory/phase_manifest.yml`. ✓

### Verification
```bash
./gradlew :serenity-app:compileDebugKotlin
./gradlew :serenity-app:test :serenity-common:test
./gradlew :serenity-app:jacocoTestReport
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/adr-03-strangler-fig-slices/SPEC-003-discovery-and-search.md
```

### [WAIT FOR APPROVAL]

---

## TDD Behavior Inventory

All behaviors driven in strict vertical-slice order. Do NOT write behavior N+1 until N is GREEN. "(free)" = expected GREEN with no additional production code.

| # | Behavior | Phase |
|---|----------|-------|
| 1 | Search: empty-query → idle state (tracer) | 2 |
| 2 | Search: query-changed → results-listed (free) | 2 |
| 3 | Search: no-results → explicit empty state (free) | 2 |
| 4 | Search: result-selected → navigate effect with video id (free) | 2 |
| 5 | Browse: categories-loaded → rows-listed (tracer) | 3 |
| 6 | Browse: row-focused → hero-metadata-selected effect (free) | 3 |
| 7 | Browse: item-selected → navigate-to-details effect (free) | 3 |
| 8 | Browse: refresh error state (free) | 3 |
| 9 | Browse UI: rows render + D-pad focus + hero swap (Compose UI test) | 3 |
| 10 | Guard: zero dangling Phase-3 legacy references | 5 |
| 11 | Full suite green at baseline (regression harness) | 5 |
