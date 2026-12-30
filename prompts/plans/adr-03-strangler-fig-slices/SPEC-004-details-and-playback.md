# [SPEC-004] Details & Playback — Phase 4

<!-- ============================================================
  GSD TASK SPEC with embedded per-slice TDD loops
  Source: prompts/plans/adr-03-strangler-fig-slices/PLAN.md (SPEC-004 row)
  ADR: prompts/plans/adr/ADR-20261228-03-strangler-fig-vertical-slice-migration.md
  PRD: todo/migrate-to-compose-prd.md §4.1#1, §4.2#5, §7 Phase 4, §8 gate
  Cross-ADR: ADR-02 R-1 (ServerChannel) + R-4 (:subtitle-converter) both gate on this phase
  Playbook: memory/slice_playbook.md (codified by SPEC-002)
  ============================================================ -->

> **⚠️ Skills — Activate at Kickoff If Present**
> - `Activate Skill: tdd` (per-slice RED→GREEN→REFACTOR; REFACTOR step follows the `refactoring` skill charter — surgical, behavior-preserving)
> - `Activate Skill: leanback-to-compose-tv-migration` (Details is §4.1)
> - `Activate Skill: framework-toothpick` (routing-point DI swap)
> - `Activate Skill: codebase-design` (per-slice interface-minimality review gate — R-012, per playbook step 7)
>
> **⚙️ Spec Validation (MUST pass before execution):**
> ```bash
> python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/adr-03-strangler-fig-slices/SPEC-004-details-and-playback.md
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
- Login (the last unmigrated §4.2 workflow) must remain fully functional throughout — safe coexistence (R-004).

## Goal
- Migrate **VideoDetailsScreen** (§4.1#1): replaces `DetailsActivity.kt` + `DetailsFragment.kt` + `DetailsMVPPresenter.kt` — poster/backdrop hero, cast row, seasons/episodes navigation, play/resume/queue actions.
- Migrate **PlaybackScreen** (§4.2#5): replaces `ExoplayerVideoActivity.kt` with Media3 `PlayerSurface` (media3-ui-compose) — D-pad seeking, transport controls, Media3 **native subtitle rendering**.
- Execute the two cross-ADR removals gated on this phase: **`ServerChannel`** (EventBus artifact, ADR-02 R-1) and the **`:subtitle-converter` module drop trigger** (ADR-02 R-4 — Media3 native formats replace it).
- Retire the shared Leanback adapter/presenter pool (`SerenityPagingDataAdapter`, `ui/leanback/presenters/`) whose last consumer was Details.

## Context
- **Current State (verified on disk):**
  - Details: `ui/activity/leanback/details/{DetailsActivity.kt (27L), DetailsFragment.kt (273L), DetailsMVPPresenter.kt (114L), DetailsView.kt (28L)}`
  - Player: `ui/video/player/{ExoplayerVideoActivity.kt (563L), ExoplayerContract.kt (70L), ExoplayerPresenter.kt (205L), PlaybackRepository.kt (37L), SerenityPlayerListener.kt (51L), VideoKeyCodeHandlerDelegate.kt, EventLogger.java (228L)}` — already on `androidx.media3.exoplayer.ExoPlayer`; legacy XML player views (`activity_exoplayer_video.xml`, `exo_player_view.xml`, `exo_player_control_view.xml` with `SubtitleView`)
  - Subtitles (app side): `core/model/impl/Subtitle.kt`, `SubtitleMediaContainer.kt`, `VideoContentInfo.availableSubtitles`; disabled subtitle prefs in `preferences.xml`
  - `:subtitle-converter` module: pure-Java legacy format parsers (`FormatASS/SCC/SRT/STL/TTML`), included in `settings.gradle` with removal marker
  - EventBus: `serenity-common/channels/ServerChannel` (ADR-02 R-1: delete source + call-sites in the player slice)
  - Tests at risk: `ExoplayerVideoActivityTest.kt` (383L), `ShadowSubtitleView.java`
- **Constraints:**
  - `ExoplayerContract.kt` (70L) is prior contract-extraction groundwork — reuse its shape for `PlaybackContract`, don't re-invent.
  - Media3 `PlayerSurface` + `media3-ui-compose` state hooks (`rememberPlayer`) replace the XML `PlayerView`; subtitle button/track selection via Media3 `TrackSelectionParameters`, not the legacy `:subtitle-converter` parsers.
  - D-pad seeking: skip/seek deltas per PRD §4.2#5 (10s/30s convention — confirm exact at execution from legacy `VideoKeyCodeHandlerDelegate` behavior and preserve).
  - MockK without annotations; AssertK; Turbine; `runTest`.

## Standards Compliance
- [ ] **Testing**: MockK (no annotations), explicit stubs, AssertK, Turbine, `runTest`
- [ ] **TDD Skill**: Activated; every slice follows embedded RED→GREEN→REFACTOR
- [ ] **Zero-regression**: Full suite green at baseline before AND after each task
- [ ] **Same-PR purge**: details/playback legacy artifacts deleted with their slices
- [ ] **Memory**: `memory/phase_manifest.yml` updated per phase

## Impact Surface
- **Dependencies:** SPEC-001 kernel; SPEC-002 playbook; SPEC-003 (browse navigates to details)
- **Consumers:** SPEC-005 (fig removal — this phase deletes the last Moxy presenters and the shared Leanback pool)
- **Test Suites at Risk:** `ExoplayerVideoActivityTest.kt` (383L), `ShadowSubtitleView.java`, details fragment tests, `SerenityPagingDataAdapter` tests — retired with their slice's purge, replaced by ViewModel contract tests

## Risk & Rollback
- **Risks:** Media3 `PlayerSurface` lifecycle differences vs `PlayerView` (surface attachment timing, audio-focus); subtitle track selection UX regression; seek-bar D-pad focus traps.
- **Rollback:** Each slice is one PR — `git revert` restores the legacy activity/fragment stack atomically. The `:subtitle-converter` settings.gradle entry is restored by reverting the playback PR.

---

## Phase 1: Discovery & Baseline

### Tasks
- [ ] Task 1.1: Verify SPEC-001–003 artifacts present; full suite green at baseline; record count in `memory/phase_manifest.yml`
- [ ] Task 1.2: Re-verify legacy inventory above still matches disk; update `memory/slice_playbook.md` purge tables if ADR-01 tree consolidation moved files
- [ ] Task 1.3: Confirm `androidx.media3:media3-ui-compose` and `media3-exoplayer` versions aligned in version catalog; note the exact seek-delta values from `VideoKeyCodeHandlerDelegate` (preserve behavior verbatim)
- [ ] Task 1.4: Grep `ServerChannel` usages; list call-sites for the playback slice purge table
- [ ] Task 1.5: Map subtitle data flow: `VideoContentInfo.availableSubtitles` → Media3 track selection; record in `memory/phase_manifest.yml`

### Verification
```bash
./gradlew :serenity-app:test   # baseline green
```

### [WAIT FOR APPROVAL]

---

## Phase 2: Slice 1 — VideoDetailsScreen (§4.1#1)

### Context
Replaces the details MVP quartet. Consumes the browse navigate-effect payload (video/category id). This slice retires the last consumer of the shared Leanback pool.

### Tasks
- [ ] Task 2.1: **RED** — `VideoDetailsContractTest.kt`: details-loaded (poster/backdrop/cast metadata); seasons-loaded for series; episode-selected → play effect; queue-added effect; play/resume intent carries position. Pure JVM, MockK fakes. Verify compile failure. ✗
- [ ] Task 2.2: **GREEN** — `VideoDetailsContract` + `VideoDetailsViewModel` composing `StateDelegate`. Suite green. ✓
- [ ] Task 2.3: **GREEN** — `VideoDetailsScreen` (tv.material3): hero backdrop, poster, cast `LazyRow`, season/episode rows with `focusRestorer()`, action buttons (play/resume/queue). ✓
- [ ] Task 2.4: **REFACTOR** — Confirm the shared `SerenityPagingDataAdapter`/presenters pool has zero remaining consumers (details was the last).
- [ ] Task 2.5: **PURGE** — Same-PR: delete `DetailsActivity.kt`, `DetailsFragment.kt`, `DetailsMVPPresenter.kt`, `DetailsView.kt`, details layouts, their tests; delete the now-orphaned shared pool (`ui/leanback/adapters/SerenityPagingDataAdapter.kt`, `ui/leanback/presenters/*`) and its tests; rewire browse navigation intent to the new screen.
- [ ] Task 2.6: **GATE** — Full suite green at baseline; code-reviewer pass; manifest update. ✓

### Verification
```bash
./gradlew :serenity-app:test
grep -rn "DetailsFragment\|DetailsMVPPresenter\|SerenityPagingDataAdapter" serenity-app/src/main --include="*.kt" --include="*.java" --include="*.xml"   # expected: empty
```

### [WAIT FOR APPROVAL]

---

## Phase 3: Slice 2 — PlaybackScreen (§4.2#5) + Media3 Subtitles + Cross-ADR Removals

### Context
The heaviest slice. Replaces `ExoplayerVideoActivity.kt` (563L) with a Compose Media3 screen. Landing Media3 native subtitle rendering is what makes the `:subtitle-converter` module removable; deleting the player's EventBus `ServerChannel` usage discharges ADR-02 R-1.

### Tasks
- [x] Task 3.1: **RED** — `PlaybackContractTest.kt`: playback-prepared → playing state; position-tick state updates; seek-intent applies delta; pause/play toggle; track-selected (subtitle/audio) → Media3 track parameters effect; playback-error → error state with retry. Pure JVM, MockK (mock the Player at the boundary — it wraps native A/V). ✗
- [x] Task 3.2: **GREEN** — `PlaybackContract` (reusing `ExoplayerContract.kt` shape) + `PlaybackViewModel` composing `StateDelegate`; `PlaybackRepository` (37L, existing) consumed via constructor. Suite green. ✓
- [x] Task 3.3: **GREEN** — `PlaybackScreen`: Media3 `PlayerSurface` + `rememberPlayer`; D-pad seek bar + transport controls; **Audio/Subtitle track-selection modal** (PRD §4.3: `AudioTrackDialog`/`SubtitleTrackDialog` composables backed by `TrackSelectionParameters` — native formats: SRT/TTML served by Media3 directly, replacing the legacy `:subtitle-converter` parsers); subtitle preference (preferred language) read from `PreferencesRepository`. ✓
- [x] Task 3.4: **GREEN** — Compose UI/Robolectric test: screen renders with a faked Player; D-pad seek events update state. Replace `ShadowSubtitleView` Robolectric shadow with media3-compose equivalents. ✓
- [x] Task 3.5: **REFACTOR** — Confirm no direct `ExoPlayer` construction in the ViewModel (Player injected via boundary); confirm subtitle prefs mapping (preferred language → `TrackSelectionParameters`) lives in the ViewModel, not the screen.
- [x] Task 3.6: **PURGE** — Same-PR: delete `ExoplayerVideoActivity.kt`, `ExoplayerPresenter.kt`, `SerenityPlayerListener.kt`, `VideoKeyCodeHandlerDelegate.kt`, `EventLogger.java`, legacy player XML views (`activity_exoplayer_video.xml`, `exo_player_view.xml`, `exo_player_control_view.xml` incl. its `SubtitleView`), `ExoplayerVideoActivityTest.kt`, `ShadowSubtitleView.java`; delete `ServerChannel` source + all call-sites (ADR-02 R-1); remove `:subtitle-converter` include from `settings.gradle` and delete the module (ADR-02 R-4 trigger — Media3 native formats now authoritative); delete `SubtitleMediaContainer.kt` parser path if `:subtitle-converter`-coupled (keep `Subtitle.kt` data class if Media3 track mapping still uses it — executor records the decision).
- [x] Task 3.7: **GATE** — Full suite green at baseline; code-reviewer pass; `:subtitle-converter` absent from build; EventBus grep clean; manifest update. ✓

### Verification
```bash
./gradlew :serenity-app:test
grep -rn "ServerChannel\|ExoplayerVideoActivity" serenity-app/src/main serenity-common/src/main --include="*.kt" --include="*.java"   # expected: empty
grep -n "subtitle-converter" settings.gradle   # expected: empty
test ! -d subtitle-converter && echo "module removed"
```

### [WAIT FOR APPROVAL]

---

## Phase 4: Documentation & Diagram Update

### Tasks
- [x] Task 4.1: **OTHER** — Update `feature_package_structure.puml` with `activity/details/`, `activity/playback/` trees; note `:subtitle-converter` module removal (same-PR doc rule).
- [x] Task 4.2: **OTHER** — Update `docs/architecture/module-structure-decision.md` row for `:subtitle-converter` (Scheduled → Removed, gated by this phase per ADR-02).
- [x] Task 4.3: **OTHER** — Update `prompts/plans/adr-02-gradle-module-roles/memory/adr02_scheduled_removals.md` R-1/R-4 entries: executed-in phase recorded.
- [x] Task 4.4: **OTHER** — Update `memory/slice_playbook.md` with Phase-4 lessons (Media3 compose lifecycle, seek-delta preservation) for SPEC-005.

### Verification
```bash
grep -n "playback\|details" docs/feature_package_structure.puml   # expected: non-empty
grep -n "Removed" docs/architecture/module-structure-decision.md  # subtitle-converter row
```

### [WAIT FOR APPROVAL]

---

## Phase 5: Final Verification & Coverage

### Tasks
- [x] Task 5.1: **RED** — Guard condition: zero references to purged Phase-4 artifacts (`DetailsFragment`, `DetailsMVPPresenter`, `SerenityPagingDataAdapter`, `ExoplayerVideoActivity`, `ServerChannel`, `:subtitle-converter` imports) across all module sources. Verify RED if dangling refs exist. ✗
- [x] Task 5.2: **GREEN** — Remove any dangling reference the guard exposed. Verify GREEN. ✓
- [x] Task 5.3: **GREEN** — Full-suite regression — green at baseline count; record in `memory/phase_manifest.yml`. ✓
- [x] Task 5.4: **REFACTOR** — Consolidate duplicated slice-gate boilerplate into the playbook for SPEC-005's final-sweep reuse.
- [x] Task 5.5: **VERIFY** — JaCoCo: `VideoDetailsViewModel`/`PlaybackViewModel` instruction coverage ≥ 80%; `verify_tdd_spec.py` on this spec → `✅ ALL CHECKS PASSED`.
- [x] Task 5.6: **GATE** — Full-app compile: `:serenity-app:compileDebugKotlin` must succeed (compiles the complete app graph: `:serenity-app`, `:emby-lib`, `:jellyfin-lib`, `:serenity-common`). Module-scoped test greens are NOT completion evidence — SPEC-001 Phase 9 proved a module suite can stay green while its Java sources silently drop out of the build and break downstream modules. Record result in `memory/phase_manifest.yml`. ✓

### Verification
```bash
./gradlew :serenity-app:compileDebugKotlin
./gradlew :serenity-app:test :serenity-common:test
./gradlew :serenity-app:jacocoTestReport
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/adr-03-strangler-fig-slices/SPEC-004-details-and-playback.md
```

### [WAIT FOR APPROVAL]

---

## TDD Behavior Inventory

All behaviors driven in strict vertical-slice order. Do NOT write behavior N+1 until N is GREEN. "(free)" = expected GREEN with no additional production code.

| # | Behavior | Phase |
|---|----------|-------|
| 1 | Details: details-loaded metadata state (tracer) | 2 |
| 2 | Details: seasons-loaded for series (free) | 2 |
| 3 | Details: episode-selected → play effect with position (free) | 2 |
| 4 | Details: queue-added effect (free) | 2 |
| 5 | Playback: playback-prepared → playing (tracer) | 3 |
| 6 | Playback: position-tick state updates (free) | 3 |
| 7 | Playback: seek-intent applies preserved delta (free) | 3 |
| 8 | Playback: pause/play toggle (free) | 3 |
| 9 | Playback: track-selected → TrackSelectionParameters effect (free) | 3 |
| 10 | Playback: error state with retry (free) | 3 |
| 11 | Playback UI: renders with faked Player; D-pad seek updates state | 3 |
| 12 | Cross-ADR: ServerChannel deleted + grep clean (R-1) | 3 |
| 13 | Cross-ADR: :subtitle-converter module absent from build (R-4 trigger) | 3 |
| 14 | Guard: zero dangling Phase-4 legacy references | 5 |
| 15 | Full suite green at baseline (regression harness) | 5 |
