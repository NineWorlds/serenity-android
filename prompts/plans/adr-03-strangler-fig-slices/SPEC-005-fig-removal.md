# [SPEC-005] Fig Removal — Phase 5

<!-- ============================================================
  GSD TASK SPEC with embedded per-slice TDD loops
  Source: prompts/plans/adr-03-strangler-fig-slices/PLAN.md (SPEC-005 row)
  ADR: prompts/plans/adr/ADR-20261228-03-strangler-fig-vertical-slice-migration.md (Extraction 3)
  PRD: todo/migrate-to-compose-prd.md §7 Phase 5, §11.3 same-PR rule, §11.4 skill retirement, §11.5 gate
  Cross-ADR: ADR-02 residue (:serenity-android-common remainder; ServerChannel in emby-lib/jellyfin-lib)
  Playbook: memory/slice_playbook.md (codified by SPEC-002)
  ============================================================ -->

> **⚠️ Skills — Activate at Kickoff If Present**
> - `Activate Skill: tdd` (Login slice RED→GREEN→REFACTOR + guard RED/GREEN; REFACTOR step follows the `refactoring` skill charter — surgical, behavior-preserving)
> - `Activate Skill: leanback-to-compose-tv-migration` (mandatory for Login §4.2#6 — last core TV workflow, per ADR-03 R-008)
> - `Activate Skill: framework-toothpick` (final module cleanup)
> - `Activate Skill: codebase-design` (per-slice interface-minimality review gate — R-012, per playbook step 7)
> - `Activate Skill: git-commit-msg` (conventional commits per removal PR)
>
> **⚙️ Spec Validation (MUST pass before execution):**
> ```bash
> python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/adr-03-strangler-fig-slices/SPEC-005-fig-removal.md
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

## Goal
- Migrate **Login** (§4.2#6, the final §4.2 workflow and last Moxy consumer): `LoginUserActivity.kt` → `AuthenticationScreen` (focusable profile cards, TV `Surface(scale=…)`, D-pad form navigation).
- Remove the fig: Moxy (deps + kapt), EventBus remainder (`ServerChannel` consumers in `emby-lib`/`jellyfin-lib`), `StringPreference` triad, Leanback themes/styles, `:serenity-android-common` residue.
- Consolidate the source tree; retire migration skills per PRD §11.4; pass the §11.5 zero-agent-context-drift gate.
- Close all 5 remaining ADR requirements (R-004, R-007, R-013, R-016, R-018).

## Context
- **Current State (verified on disk):**
  - **Moxy surface (all of it):** `ui/activity/login/{LoginUserActivity.kt (145L), LoginUserPresenter.kt (75L), LoginUserContract.kt (32L)}`, `fragments/mainmenu/{MainMenuPresenter.kt (124L), MainMenuView.kt (33L)}`, `MainActivity.kt` (118L, `moxy.ktx`), `ui/video/player/ExoplayerContract.kt` (70L — moxy `MvpView` interface; purged with playback slice in SPEC-004), `ui/activity/leanback/details/*` (purged in SPEC-004). Build: `libs.moxy.community.moxy`, `libs.moxy.ktx`, `kapt(libs.moxy.compiler)` in `serenity-app/build.gradle.kts`.
  - **EventBus remainder:** `serenity-common/.../channels/ServerChannel.kt` consumed by `emby-lib/.../EmbyServerDiscover.kt` and `jellyfin-lib/.../JellyfinServerDiscover.kt` (SPEC-004 removed only the app-side usage; lib-side bridge replaced by `ServerRepository` seam per SPEC-001 R-003).
  - **StringPreference triad:** `core/util/StringPreference.kt` (22L) + `injection/{ServerClientPreference,ServerIPPreference,ServerPortPreference}` qualifiers; consumers: `ServerSelectionActivity.kt`, `ManualServerSettingsFragment.kt` (both purged in SPEC-002 — post-SPEC-002 grep expected clean; this phase deletes the class + qualifiers + Toothpick bindings).
  - **Leanback themes:** `AppTheme`/`Base.AppTheme` in `res/values/themes.xml` (Leanback parents), `LeanbackPreferences` style in `app_styles.xml`, per-layout `Theme.Leanback` overrides, `leanback` `uses-library`/feature entries in `AndroidManifest.xml` — replaced by `androidx.tv.material3` theme (introduced during slices).
  - **`:serenity-android-common`:** folded by ADR-02 SPEC-2 (types moved); verify zero residue then remove any empty module declaration from `settings.gradle`.
  - **`java/` source tree:** `serenity-common` and `subtitle-converter` used `src/main/java`; post-removal `dir` may still point at `java` — consolidate to `kotlin` per PRD §11.5 "java/ source tree consolidated".
- **Constraints:**
  - Login slice reuses the `LoginUserContract` domain shape (it is Moxy-typed `MvpView` — rewrite as sealed MVI contract, do not carry Moxy types into the new contract).
  - Skill files live in `.agents/skills/` — removal is a repo-level edit gated in Phase 4 (PRD §11.4), not a code task.
  - MockK without annotations; AssertK; Turbine; `runTest`.

## Standards Compliance
- [ ] **Testing**: MockK (no annotations), explicit stubs, AssertK, Turbine, `runTest`
- [ ] **TDD Skill**: Activated; Login slice + guards follow RED→GREEN→REFACTOR
- [ ] **Zero-regression**: Full suite green at baseline before AND after each task
- [ ] **Same-PR purge**: every removal task updates code, build files, docs, and skills in the same PR (§11.3)
- [ ] **Memory**: `memory/phase_manifest.yml` updated per phase

## Impact Surface
- **Dependencies:** SPEC-001–004 all closed (verified in Phase 1)
- **Consumers:** none — final phase
- **Test Suites at Risk:** Login MVP tests, `ShadowSubtitleView` leftovers, any Robolectric suites relying on Leanback theme resources — retired with their slice

## Risk & Rollback
- **Risks:** Theme swap regressions on screens still in back-stack; lib-module `ServerChannel` refactor touching discovery behavior; skill removal breaking prompt assets referencing them (grep first).
- **Rollback:** Phase-granular PRs; `git revert` per phase. `settings.gradle` module entries trivially restorable.

---

## Phase 1: Discovery & Baseline

### Tasks
- [ ] Task 1.1: Verify SPEC-001–004 all closed; full suite green; record baseline in `memory/phase_manifest.yml`
- [ ] Task 1.2: Re-verify the legacy inventory above still matches disk; update purge tables in `memory/slice_playbook.md`
- [ ] Task 1.3: Grep the complete Moxy/EventBus/StringPreference/Leanback-theme surface and record counts in `memory/phase_manifest.yml` (pre-removal baseline for the §11.5 zero-drift check)
- [ ] Task 1.4: Confirm `androidx.tv.material3` theme exists (introduced during slices); if not, create `TvTheme` in this phase with a RED/GREEN theme-snapshot check
- [ ] Task 1.5: Initialize/refresh `memory/phase_manifest.yml` from `prompts/templates/phase_manifest.yml` (all five spec phases pre-registered); verify test deps (mockk, assertk, turbine, coroutines-test) in all touched modules; confirm target test files absent (login MVP tests retired in Phase 2 — clean slate check)

### Verification
```bash
./gradlew :serenity-app:test   # baseline green
```

### [WAIT FOR APPROVAL]

---

## Phase 2: Slice — AuthenticationScreen (§4.2#6, last Moxy consumer)

### Context
Removes the last Moxy screen so fig removal can proceed. Replaces `LoginUserActivity.kt` (profile grid over `FlexboxLayout`) with `AuthenticationScreen`: focusable profile cards, TV `Surface(scale=…)`, D-pad form navigation.

### Tasks
- [ ] Task 2.1: **RED** — `AuthenticationContractTest.kt`: profiles-loaded; profile-selected → authenticate effect; auth-failure → error state; auth-success → navigate-to-main effect. Pure JVM, MockK. ✗
- [ ] Task 2.2: **GREEN** — `AuthenticationContract` (sealed MVI types) + `AuthenticationViewModel` composing `StateDelegate`. Suite green. ✓
- [ ] Task 2.3: **GREEN** — `AuthenticationScreen` (tv.material3): focusable profile cards, D-pad form nav (per `leanback-to-compose-tv-migration` §4.2 workflow checklist). ✓
- [ ] Task 2.4: **REFACTOR** — Confirm zero `moxy.*` imports in the new contract/VM (legacy `LoginUserContract.kt` shape reused conceptually, not literally).
- [ ] Task 2.5: **PURGE** — Same-PR: delete `LoginUserActivity.kt`, `LoginUserPresenter.kt`, `LoginUserContract.kt`, login layouts + tests; rewire entry routing (`MainActivity` login redirect → new screen).
- [ ] Task 2.6: **GATE** — Full suite green at baseline; code-reviewer pass; manifest update. ✓

### Verification
```bash
./gradlew :serenity-app:test
grep -rn "LoginUser\|MvpView\|MvpPresenter" serenity-app/src/main/kotlin --include="*.kt"   # expected: empty
```

### [WAIT FOR APPROVAL]

---

## Phase 3: Fig Removal — Plumbing, Themes, Modules, Tree

### Context
Login is gone; every screen is Compose. Remove the entire legacy stack. This is the ADR-03 Extraction-3 deliverable (R-007) — the completion of the migration of all 13 screens/sub-components in PRD §4 plus their legacy plumbing (Moxy, EventBus, StringPreference triad).

### Tasks
- [ ] Task 3.1: **RED** — Guard-first RED cycle: a structure test asserting zero `moxy.*`/`MvpView`/`MvpPresenter` references in app source. Verify **RED** now (MainMenuPresenter/MainMenuView/MainActivity still carry Moxy after the Login slice — Login alone doesn't discharge these). ✗
- [ ] Task 3.2: **GREEN** — Remove Moxy from `serenity-app/build.gradle.kts` (`libs.moxy.community.moxy`, `libs.moxy.ktx`, `kapt(libs.moxy.compiler)`), from the version catalog, and delete remaining Moxy-typed leftovers (`MainMenuPresenter.kt`, `MainMenuView.kt`, `MainActivity` Moxy wiring — menu already migrated by SPEC-003). Verify the 3.1 guard **GREEN**; suite green. ✓
- [ ] Task 3.3: **GREEN** — EventBus remainder: delete `ServerChannel.kt`; refactor `EmbyServerDiscover.kt` / `JellyfinServerDiscover.kt` to expose discovery results via `ServerRepository`'s StateFlow seam (callback/flow emitter injected at construction — repositories behind SPEC-001 interface; no UI change). Remove `org.greenrobot.eventbus` deps from all modules. Suite green. ✓
- [ ] Task 3.4: **GREEN** — Delete `core/util/StringPreference.kt` + `injection/*Preference` qualifiers + their Toothpick bindings (all consumers purged in SPEC-002). Suite green. ✓
- [ ] Task 3.5: **GREEN** — Themes: delete Leanback themes — replace `AppTheme` Leanback parents with `TvTheme` (tv.material3) in `themes.xml`; delete `LeanbackPreferences` style, per-layout `Theme.Leanback` overrides, `leanback` feature/uses-library from `AndroidManifest.xml`; remove `androidx.leanback` + `leanback-preference` deps. Visual smoke check on Browse/Details/Playback/Settings. ✓
- [ ] Task 3.6: **GREEN** — Modules & tree: verify `:serenity-android-common` zero residue and remove from `settings.gradle` if present; remove `:subtitle-converter` residue if any; consolidate any remaining `src/main/java` → `src/main/kotlin` stragglers (primary consolidation happened in SPEC-001 Phase 1 per PRD §7 early-Phase-1 gate); run `verify_module_rules.sh` (ADR-02). Suite green. ✓
- [ ] Task 3.7: **REFACTOR** — Dead-resource sweep (PRD §5 "Purge Directly, Do Not Migrate"): delete dead layouts (`movie_custom_actionbar.xml`, `activity_movie_browser.xml` and friends per PRD §5 list), databinding classes, unused drawables/strings for legacy screens via lint; confirm build warnings clean.
- [ ] Task 3.8: **GATE** — Full suite green at baseline; code-reviewer pass; manifest update. ✓
- [ ] Task 3.9: **GREEN** — R-013 coexistence-dissolution check: git-log audit that each of the 13 screens/sub-components in PRD §4 was refactored exactly once (one slice PR per screen, no interim Moxy-to-Compose-with-Moxy step); record per-screen commit refs in `memory/phase_manifest.yml`. ✓

### Verification
```bash
./gradlew :serenity-app:test
grep -rn "moxy\|greenrobot\|StringPreference\|androidx.leanback\|ServerChannel" serenity-app/build.gradle.kts gradle/libs.versions.toml serenity-app/src/main serenity-common/src/main emby-lib/src/main jellyfin-lib/src/main --include="*.kt" --include="*.java" --include="*.kts" --include="*.xml" --include="*.toml"   # expected: empty
# R-018 scope check: all 13 PRD §4 screens/sub-components migrated through the slice pattern (Login was the last)
test ! -d serenity-android-common && test ! -d subtitle-converter && echo "fig modules gone"
```

### [WAIT FOR APPROVAL]

---

## Phase 4: Docs, Skills & Zero-Agent-Context-Drift (PRD §11.3/§11.4/§11.5)

### Tasks
- [ ] Task 4.1: **OTHER** — Update `feature_package_structure.puml` final state; `docs/architecture/module-structure-decision.md` (all rows → Removed/Folded); PRD §11.5 checklist item-by-item.
- [ ] Task 4.2: **OTHER** — Skill retirement (§11.4): delete legacy skills `.agents/skills/{framework-moxy, ui-leanback, ui-refactor}` (markers pointed at replacements during migration); retire migration skills `{migrate-xml-views-to-jetpack-compose, leanback-to-compose-tv-migration}` (their charters are fulfilled; remove from `available_skills` registry). Grep repo prompt assets for dangling skill references and fix same-PR.
- [ ] Task 4.3: **OTHER** — Update `prompts/agents/serenity_mvi.md` if kernel signatures drifted (expected: none); update `todo/migrate-to-compose-prd.md` §11.5 gate box as satisfied with evidence links to `memory/phase_manifest.yml`.
- [ ] Task 4.4: **REFACTOR** — Sweep remaining prompt/agent assets for references to deleted classes/modules (zero-agent-context-drift: no doc tells an agent to open a file that no longer exists).

### Verification
```bash
test ! -d .agents/skills/framework-moxy && test ! -d .agents/skills/ui-leanback && test ! -d .agents/skills/ui-refactor && echo "legacy skills removed"
grep -rn "framework-moxy\|ui-leanback\|ui-refactor" prompts/ .agents/ --include="*.md" | grep -v "adr-03-strangler-fig-slices/memory"   # expected: empty (spec/memory historical refs allowed)
```

### [WAIT FOR APPROVAL]

---

## Phase 5: Final Verification & Coverage

### Tasks
- [ ] Task 5.1: **RED** — Guard condition (the fig-removal exit test): zero references across the entire repo source to `moxy`, `greenrobot`, `StringPreference`, `androidx.leanback`, `ServerChannel`, `:serenity-android-common`, `:subtitle-converter`. Verify RED if any residual exists. ✗
- [ ] Task 5.2: **GREEN** — Remove any residual the guard exposed. Verify GREEN. ✓
- [ ] Task 5.3: **GREEN** — Coexistence closure check: confirm no screen was refactored twice (each screen exactly once via one slice PR — no interim Moxy-to-Compose-with-Moxy step anywhere in git history of this plan); legacy/Moxy stack fully gone so old/new coexistence (seams) state is dissolved. Full-suite regression — green at baseline count; final count recorded in `memory/phase_manifest.yml`. ✓
- [ ] Task 5.4: **REFACTOR** — Final playbook close-out: archive `memory/slice_playbook.md` learnings into `memory/s005_closeout.md` (ADR-02 precedent).
- [ ] Task 5.5: **VERIFY** — JaCoCo: `AuthenticationViewModel` ≥ 80%; R-016 evidence: all presenter logic 100% covered by fast pure-Kotlin JVM tests with zero Robolectric/Android dependencies in presenter test sources (`grep -L` Robolectric in presenter test files; runTest + MockK without annotations + constructor injection enforced); `verify_tdd_spec.py` on this spec → `✅ ALL CHECKS PASSED`; ADR coverage → 0 uncovered.
- [ ] Task 5.6: **GATE** — Full-app compile: `:serenity-app:compileDebugKotlin` must succeed (compiles the complete app graph: `:serenity-app`, `:emby-lib`, `:jellyfin-lib`, `:serenity-common`). Module-scoped test greens are NOT completion evidence — SPEC-001 Phase 9 proved a module suite can stay green while its Java sources silently drop out of the build and break downstream modules. Record result in `memory/phase_manifest.yml`. ✓

### Verification
```bash
./gradlew :serenity-app:compileDebugKotlin
./gradlew :serenity-app:test :serenity-common:test :emby-lib:test :jellyfin-lib:test
./gradlew :serenity-app:jacocoTestReport
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/adr-03-strangler-fig-slices/SPEC-005-fig-removal.md
python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \
  prompts/plans/adr-03-strangler-fig-slices/memory/adr_requirements.yml \
  prompts/plans/adr-03-strangler-fig-slices/SPEC-00*.md
```

### [WAIT FOR APPROVAL]

---

## TDD Behavior Inventory

All behaviors driven in strict vertical-slice order. "(free)" = expected GREEN with no additional production code.

| # | Behavior | Phase |
|---|----------|-------|
| 1 | Auth: profiles-loaded state (tracer) | 2 |
| 2 | Auth: profile-selected → authenticate effect (free) | 2 |
| 3 | Auth: auth-failure error state (free) | 2 |
| 4 | Auth: auth-success → navigate effect (free) | 2 |
| 5 | Guard RED: Moxy residue still present after Login slice (MainMenu*/MainActivity) — drives Task 3.2 | 3 |
| 6 | Discovery libs emit via ServerRepository seam after ServerChannel deletion (free — interface contract already tested) | 3 |
| 7 | Guard: zero fig-stack references repo-wide (R-007 exit test; R-018 closure — all 13 screens in PRD §4 migrated/removed via the slice pattern) | 5 |
| 8 | Full suite green at baseline (regression harness; R-017 closure) | 5 |
| 9 | Presenter tests pure-JVM evidence (R-016 closure) | 5 |
| 10 | Coexistence dissolved: each screen refactored exactly once, no interim Moxy-with-Compose step (R-013 closure, git-log audit) | 5 |
