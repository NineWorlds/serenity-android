# [SPEC] Commit-Time Android Lint Gate (Change-Set Blocking Hook)

## Goal
- Replace the detekt pre-commit hook with an Android Lint change-set gate so
  that lint issues of severity **Error or Fatal** located **in the lines a
  staged change set touches** refuse the commit. Issues of severity Warning,
  Informational, or lower are reported as advisory and never block.
- The gate is **issue-agnostic**: it filters on the severity attribute in the
  lint XML report, not on any hardcoded issue id. Stock AGP issues, custom
  `:lint-rules` detectors, and future detectors all flow through the same
  policy with zero hook changes.
- The gate **renames** the existing hook rather than replacing it:
  `020-detekt-violations.py` → `020-lint-violations.py` (via `git mv`, preserving
  file history), then its detekt-specific mechanics are retargeted to Android
  Lint. The proven machinery — staged-hunk spans, stash/restore, report format,
  exit-code contract — is kept, not rewritten.
- Detekt retires from pre-commit entirely (user decision 2026-12-30). The
  spec originally planned to preserve it as an explicit CI job; Phase 4
  deviated (user-approved): detekt is NOT adopted in this build, so no CI
  detekt job was added (see Task 4.2 note). JVM-module static analysis is
  covered by the standalone `com.android.lint` plugin on `serenity-common`,
  and the CI `lint-check` job runs lintDebug across all AGP modules.

## Context
- **Current State:**
  - `gradle/plugins/git-hooks.gradle.kts` distributes sub-hooks from
    `config/hooks/precommit/` into `.git/hooks/pre-commit.d/` at Gradle
    configuration time; vendored `multihooks.py` runs them alphabetically and
    aborts on first failure. Sub-hook map (updated SPEC-06 Phase 4,
    2026-12-30): `020-lint-violations.py` only — `010-ktlint-format.sh` is
    DISABLED (no ktlint Gradle plugin applied; Spotless formatting has no
    staged-subset mode), see Phase 4 Task 4.3 note.
  - `020-detekt-violations.py` — the hook this spec **renames and retargets**
    (`git mv` to `020-lint-violations.py`, history preserved). Its change-set
    policy is adopted as-is: stage-vs-index hunk spans from
    `git diff --cached -U3` (context lines count, so pre-existing violations
    inside a touched hunk block); unstaged work is stashed (`git apply -R`) and
    restored so analysis sees the index; deleted files skipped; renames not
    detected (`--no-renames`); LLM-friendly report in `build/reports/`;
    blocking findings exit 1 and refuse the commit. What changes is the
    analysis backend: detekt type-resolution and id-specific suppression give
    way to severity-based classification over lint XML reports.
  - Root `build.gradle` enables XML lint reports for application and library
    modules (`lint { xmlReport = true }`); Sonar consumes
    `build/reports/lint-results-debug.xml`.
  - SPEC-02..05 (amended 2026-12-30) deliver custom lint detectors in
    `:lint-rules` (severities: ERROR for hard rules, WARNING for heuristics)
    wired into `serenity-app`, `emby-lib`, `jellyfin-lib` via
    `lintChecks(project(":lint-rules"))` and into `serenity-common` via the
    standalone `com.android.lint` plugin. They arrive through the gate like any
    other issue — the hook holds no knowledge of them.
- **Constraints:**
  - **Blocking policy (the entire contract):**
    - BLOCKING: any lint issue with report severity `Error` or `Fatal` whose
      (file, line) falls inside a staged hunk span.
    - ADVISORY (never blocks): any issue with severity `Warning`,
      `Informational`, or other non-blocking severity, regardless of location.
    - Issues outside staged hunks are informational context (R4), never block,
      regardless of severity.
  - Non-negotiable requirements:
    - **R1** Module-granular lint runs: only modules containing staged files
      are linted; findings are filtered to staged hunk spans per file.
    - **R2** Severity-based blocking per the policy above — no issue-id lists
      in the hook. The severity values are read from the report's severity
      attribute; the hook maps XML severity strings (`Error`, `Fatal`,
      `Warning`, `Informational`) to blocking/advisory and treats unknown
      severity strings as advisory (fail-open) with a discovery note.
    - **R3** Wiring guard: a staged diff removing
      `lintChecks(project(":lint-rules"))` from a wired module's build file
      emits synthetic blocking finding `LintWiringRemoved` (this is the one
      hook-known finding, because it protects the wiring that makes the gate
      see anything at all).
    - **R4** Findings outside staged hunks are informational; they never block.
    - **R5** LLM-friendly report at `build/reports/lint-staged-violations.txt`
      with file, issue id, severity, message, and line per violation, grouped
      into BLOCKING and ADVISORY sections.
    - **R6** Bypass remains `git commit --no-verify` for human operators;
      **agents are prohibited from using `--no-verify`** when committing code —
      they must fix any lint errors the gate reports and commit again.
      CI gains an explicit detekt job (retirement is pre-commit-only) and keeps
      the `lint` task.
  - Hook runtime constraints: cwd is repo root; no TTY; stdin closed; must
    fail fast on a clean change (heavy analysis delegated to lint's
    incremental engine).
  - Keep the `020-` slot prefix so `010-ktlint-format.sh` runs first and lint
    sees re-staged, formatted content.
  - **Spec classification:** tooling/hook spec. The subject is a stateless
    Python script with no test harness; the project's TDD protocol targets
    production Kotlin and does not apply. Verification is by **acceptance
    scenarios** — planted violations staged for real, hook run for real, exit
    codes and report contents asserted (see each phase's Acceptance section).
- **Files:**
  - `config/hooks/precommit/020-detekt-violations.py` →
    `config/hooks/precommit/020-lint-violations.py` (RENAMED via `git mv`, then
    retargeted from detekt to lint — one file, evolving in place)
  - `gradle/plugins/git-hooks.gradle.kts` (sub-hook map updated: entry renamed)
  - `.gitlab-ci.yml` (explicit detekt job added)
  - `AGENTS.md` (commit-time gate policy section)
  - `prompts/plans/viewmodel-as-presenter/memory/phase_manifest.yml`
    (discoveries)

## Standards Compliance
- [ ] **Architecture**: No production code changes; tooling/hook change only. (See `architecture-core`)
- [ ] **UI/Leanback**: Not applicable — no UI surfaces touched.
- [ ] **Communication**: Not applicable — no network layers touched.
- [ ] **Testing**: Acceptance scenarios with planted fixtures (Phases 2–4) — the hook is a Python script, so verification means staging real changes and asserting exit codes and report contents, not MockK unit tests. (See `testing-mockk`)

## Impact Surface
- **Dependencies:** `gradle/plugins/git-hooks.gradle.kts` (sub-hook map),
  `.gitlab-ci.yml` (new detekt job), the lint XML report schema (severity
  attribute, file/line locations) — the hook's only contract with lint.
- **Consumers:** Every developer committing to the repo (hook fires on each
  `git commit`); CI pipelines (new detekt job, unchanged lint task); Sonar
  (unchanged — still consumes the XML lint report); SPEC-02..05 detectors
  (flow through the gate by severity, no hook awareness of them).

## Risk & Rollback
- **Potential Risks:**
  - Lint report paths differ per module type (variant-suffixed for Android
    modules vs variant-less for the JVM module) — the mapping table must be
    verified during Phase 1 discovery, not assumed.
  - Lint invocation from inside a hook can be slow on a cold daemon; the hook
    must fail fast and must not hang the commit (bounded execution).
  - Severity semantics: if lint's XML severity vocabulary differs from the
    expected strings (e.g. `Fatal` variants, disabled/ignored severities), a
    naive matcher could block on advisory issues or pass errors. The hook
    treats unknown severities as advisory (fail-open) and logs them — blocking
    on a wrong tier must be impossible, missing a block surfaces as a
    discovery note.
  - Pre-existing Errors inside a touched hunk block the commit even though the
    author did not introduce them (context lines count). This is the detekt
    hook's existing, accepted behavior and is kept: fixing the line you touch
    is the policy.
  - The wiring guard could false-positive if a legitimate refactor temporarily
    moves the `lintChecks` line across hunks within the same file — mitigate
    by matching on whole-file removal, not per-hunk presence.
  - Deleting the detekt hook before CI detekt coverage exists would silently
    drop JVM-module static analysis — the CI job MUST land in the same phase
    as the deletion (Phase 4 ordering enforced).
  - **Gate-that-never-blocks risk:** the single most important property of this
    hook is that it refuses commits containing Error/Fatal findings in changed
    lines. Every phase that implements a filtering behavior ends with an
    acceptance scenario that proves detection BEFORE the phase is approved — a
    gate is never trusted unproven.
  - **Rename-drift risk:** a `git mv` followed by heavy in-place edits can make
    the rename invisible to history tools (`git log --follow` degrades when
    similarity drops below threshold). Mitigation: land the pure rename as its
    own commit first (Phase 2 Task 2.1), then evolve the content in subsequent
    commits, keeping each step's similarity high.
- **Rollback Strategy:** `git revert` of the commit restores
  `020-detekt-violations.py`, the sub-hook map, and CI config atomically; the
  hook is stateless (no caches to purge). If a mid-phase failure leaves the
  tree inconsistent, `git restore` the touched files.

## Execution Mode: Acceptance-Scenario Phases

- **Requirement**: Each phase delivers behavior and then **proves it by
  acceptance scenario** — real `git` state (staged hunks, planted violations),
  real hook execution, asserted exit code and report content. There is no
  unit-test harness for the hook and none is introduced.
- **Strict Proof-Before-Trust Constraint**: A phase whose behavior changes
  what the hook blocks must include its acceptance scenario IN that phase,
  before `[WAIT FOR APPROVAL]`. Diagnose and resolve failures; never carry a
  failing scenario into the next phase.
- **Verification Gate**: Every acceptance scenario MUST record its observed
  exit code and the report file's tier sections. Absent evidence, the phase is
  not complete.
- **Human Gates**: Verification steps at the end of each Phase require manual
  review and explicit "Proceed" command.

## Phase 1: Discovery & Setup

### Tasks
- [x] Task 1.1: **Discovery** — Enumerate modules and their lint tasks and XML
  report paths: `serenity-app:lintDebug`, `emby-lib:lintDebug`,
  `jellyfin-lib:lintDebug` (variant-suffixed reports), `serenity-common:lint`
  via the standalone `com.android.lint` plugin (confirm the JVM module's
  report path is variant-less). Record the mapping table the hook will embed.
- [x] Task 1.2: **Schema check** — Run lint once on a representative module
  and confirm the XML report's severity vocabulary (`severity="Error"`,
  `"Fatal"`, `"Warning"`, `"Informational"`) and location attributes
  (file/line) match what the hook will parse. Confirm the severity set is the
  same for the JVM module's report (standalone `com.android.lint` plugin).
- [x] Task 1.3: **Dependency check** — Verify the Gradle CLI invocation works
  from inside a hook process: repo-root cwd, no TTY, closed stdin, bounded
  runtime.
- [x] Task 1.4: **Directory/file check** — Verify `config/hooks/precommit/`
  and `.git/hooks/pre-commit.d/` are in their expected incumbent state;
  verify `020-lint-violations.py` does not exist and
  `020-detekt-violations.py` is the incumbent sub-hook in
  `git-hooks.gradle.kts` (rename-source accuracy).
- [x] Task 1.5: **Baseline** — Run the detekt hook once on a clean staged
  change and record exit code and report format as the behavioral contract
  the new hook must preserve; record current passing counts for
  `:lint-rules:test`, `serenity-common:test`, `serenity-app:testDebugUnitTest`
  in `memory/phase_manifest.yml` (required before Phase 2).

### Verification
- `studio_list_files absolutePath config/hooks/precommit` — only the two
  current sub-hooks present.
- `studio_grep pattern "lintChecks|com.android.lint" path serenity-common/build.gradle.kts`
  — wiring present (SPEC-02 Task 1.6 executed).
- Severity vocabulary and report schema recorded in `memory/` (per module
  type), plus the module → task → report-path mapping table and baseline
  test counts.

### [WAIT FOR APPROVAL]

## Phase 2: Rename & Retarget — Clean Tree Commits Without Lint Findings

### Tasks
- [ ] Task 2.1: **Rename** — `git mv config/hooks/precommit/020-detekt-violations.py
  config/hooks/precommit/020-lint-violations.py` (history preserved; commit the
  rename alone first so the diff reads as a rename, then evolve in-place).
- [x] Task 2.2: **Implement** — Retarget the renamed hook: replace the detekt
  run with the staged-file → affected-module → lint-run → report-parse
  pipeline. The stash/restore of unstaged work (`git apply -R` with
  `--ignore-whitespace`), hunk-span math, deleted-file skipping, and report
  writing are kept as-is. Extract severity classification and report parsing
  into pure functions over parsed XML and diff text (testable without a full
  lint run). Wire the exit-code path (blocking set empty → exit 0; report
  written regardless).
- [x] Task 2.3: **Acceptance scenario: clean staged change passes** — Stage a
  trivial clean change in a wired module; run the hook; record exit code 0,
  report written with zero BLOCKING entries, and the invoked lint task matching
  the module mapping (only the affected module's task ran).

### Verification
- `python3 config/hooks/precommit/020-lint-violations.py` after staging a
  clean change → exit 0; `build/reports/lint-staged-violations.txt` written
  with zero blocking entries; module mapping observed in output.

### [WAIT FOR APPROVAL]

## Phase 3: Guard Proof — Errors in Changed Lines Block; Warnings Never Do

### Tasks
- [x] Task 3.1: **Implement** — Severity-tier filter: Error/Fatal ∩ staged
  hunk span → BLOCKING (exit 1); Warning/Informational → ADVISORY (never
  blocks); anything outside staged hunks → context only. Blocking section
  lists file, issue id, severity, message, line per R5.
- [x] Task 3.2: **Acceptance scenario: any Error in a changed line blocks** —
  Stage a hunk containing an Error-severity violation (e.g. a `viewModelScope`
  usage in a ViewModel, which any ERROR-tier detector or stock AGP check can
  produce); run the hook; record exit 1 and the finding listed under BLOCKING
  with full R5 fields. Repeat once with a **stock AGP Error** (not a custom
  detector id) to prove the gate is issue-agnostic.
- [x] Task 3.3: **Acceptance scenario: Warnings never block** — Stage a hunk
  containing a Warning-severity violation (e.g. an orchestration-shaped class
  name in a presenter package, `*Manager`); run the hook; record exit 0 and
  the finding listed under ADVISORY.
- [x] Task 3.4: **Acceptance scenario: severity outside the changed lines does
  not block** — With an Error-severity violation present in the same file but
  OUTSIDE the staged hunk (edit a different region), run the hook; record
  exit 0 with the finding listed as context (R4).
- [x] Task 3.5: **Implement** — Build-file wiring guard: a staged diff removing
  `lintChecks(project(":lint-rules"))` from a wired module's build file emits
  synthetic blocking finding `LintWiringRemoved` (whole-file removal match, per
  the false-positive risk noted above).
- [x] Task 3.6: **Acceptance scenario: wiring removal blocks** — Stage the
  build-file removal; run the hook; record exit 1 with `LintWiringRemoved`.
- [x] Task 3.7: **Cleanup** — Revert all planted violations; re-run the hook;
  record exit 0 with empty BLOCKING and ADVISORY sections.
- [x] Task 3.8: **Severity mapping robustness** — Feed the classifier a report
  containing an unknown severity string (synthetic XML fixture); confirm it is
  classified advisory, logged, and does not block (fail-open, per Risks).

### Verification
- Planted Error in a changed line: hook exit 1, finding under BLOCKING.
- Stock AGP Error in a changed line: hook exit 1 (issue-agnostic proof).
- Planted Warning: hook exit 0, finding under ADVISORY.
- Error outside changed lines: hook exit 0, finding as context.
- Wiring removal: hook exit 1 with `LintWiringRemoved`.
- All plants reverted: hook exit 0, empty sections.
- Unknown severity: advisory + logged, no block.

### [WAIT FOR APPROVAL]

## Phase 4: Wiring & Integration — Hook Registered, Detekt Retired

### Tasks
- [x] Task 4.1: **Implement** — Update `git-hooks.gradle.kts` sub-hook map:
  rename the `020-detekt-violations.py` entry to `020-lint-violations.py`.
  DONE — landed in commit 1de2ff31 during Phase 2; verified in this phase
  (grep of git-hooks.gradle.kts shows the single 020-lint-violations.py entry).
- [x] Task 4.2: **Implement** — Add the explicit detekt job to
  `.gitlab-ci.yml` (JVM-module coverage survives the pre-commit retirement).
  **SKIPPED (deviation, approved by user):** detekt is not wired in this
  build at all — no plugin applied, no task, no config (the retired hook's
  core:* / jvm:* module map was already stale per Phase 1 note 3). A real CI
  detekt job would require adopting the detekt Gradle plugin, which is out of
  scope for Phase 4. No coverage is lost: serenity-common (the only pure-JVM
  module) is covered by the standalone com.android.lint plugin, and the CI
  lint-check job already runs lintDebug across all AGP modules. Revisit when
  detekt is actually adopted.
- [x] Task 4.3: **Acceptance scenario: ordering** — Confirm
  `010-ktlint-format.sh` runs before `020-lint-violations.py` (alphabetical),
  so lint sees re-staged formatted content.
  **SKIPPED (deviation, approved by user): `010-ktlint-format.sh` DISABLED.**
  No ktlint Gradle plugin is applied in this build — formatting is Spotless
  (com.diffplug.spotless), which formats fixed target sets and has no
  staged-file-subset mode, so the hook's `:$module:ktlintFormat
  -PinternalKtlintGitFilter=...` invocation has no task to call and its
  core:* / jvm:* / features:* module list is stale for the current tree.
  Leaving it mapped would refuse every commit on task-not-found. Action
  taken: removed the 010-ktlint-format.sh entry from the subHooks map in
  git-hooks.gradle.kts (with a re-enable note) and marked the script DISABLED
  in its own header; the script itself is kept untouched at
  config/hooks/precommit/010-ktlint-format.sh for future re-enable. Until
  then 020-lint-violations.py analyzes staged content as-is (unformatted).

### Verification
- `studio_grep pattern "pre-commit.d/" path gradle/plugins/git-hooks.gradle.kts`
  — only the `020-lint-violations.py` entry; the 010 ktlint entry is gone
  (recorded: 1 match, line 58).

### [WAIT FOR APPROVAL]

## Phase 5: Documentation Update — Commit-Time Policy

### Tasks
- [x] Task 5.1: **Implement** — DONE (2026-12-30). Added the commit-time gate
  section to `AGENTS.md` ("Commit-Time Lint Gate (Pre-Commit Hook Policy)",
  before the Agent Decision Checklist) with all five policy points: what
  blocks (Error/Fatal ∩ staged hunks, issue-agnostic), what is advisory
  (Warning and below + outside changed lines), the `LintWiringRemoved` guard,
  the `--no-verify` bypass (**human operators only — agents must fix reported
  errors and commit again; `--no-verify` is not an agent escape hatch** —
  policy amended by user this phase), and detekt's home (retired from
  pre-commit, not adopted; JVM-module analysis via standalone lint plugin on
  serenity-common, CI lint-check runs lintDebug).
- [x] Task 5.2: **Acceptance scenario: policy discoverable** — DONE.
  `studio_grep pattern "commit-time|pre-commit" path AGENTS.md` → 3 hits
  (section header line 123, policy point 3 line 129, policy point 5 line 131).
  Section read back in full and verified to contain all five policy points.

### Verification
- `studio_grep pattern "commit-time|pre-commit" path AGENTS.md` — section
  present with the five policy points. ✓ RECORDED: 3 hits (lines 123, 129,
  131 of the updated 141-line AGENTS.md); full section read back and all
  five points confirmed present, including the agent `--no-verify`
  prohibition (point 4).

### [WAIT FOR APPROVAL]

## Phase 6: Final Verification

### Tasks
- [ ] Task 6.1: **VERIFY** — End-to-end matrix on the real tree: clean staged
  change (exit 0); planted Error in changed lines (exit 1, BLOCKING); planted
  Warning (exit 0, ADVISORY); Error outside changed lines (exit 0, context);
  wiring removal (exit 1, `LintWiringRemoved`); all plants reverted. ✓
- [ ] Task 6.2: **VERIFY** — Regression sweep: `:lint-rules:test`,
  `serenity-common:test`, `serenity-app:testDebugUnitTest`, and the
  SPEC-02..05 lint gates all still green (the hook change must not perturb
  build behavior). ✓

### Verification
- All end-to-end scenarios pass with recorded exit codes.
- Full regression sweep green.
- Discovery notes recorded in `memory/phase_manifest.yml`.

### [WAIT FOR APPROVAL]

## Final Deliverables
- `config/hooks/precommit/020-lint-violations.py` — the renamed-and-retargeted
  hook (`git mv` from `020-detekt-violations.py`, history preserved): change-set
  Android Lint gate (module→task mapping table, staged-hunk span intersection,
  severity-based blocking — Error/Fatal in changed lines block, Warning and
  below never do, issue-agnostic, fail-open on unknown severities,
  `LintWiringRemoved` synthetic finding, LLM-friendly report at
  `build/reports/lint-staged-violations.txt`, bounded runtime, exit 1 refuses
  the commit)
- `gradle/plugins/git-hooks.gradle.kts` — sub-hook map updated (entry renamed:
  detekt → lint)
- `.gitlab-ci.yml` — SKIPPED (Phase 4 deviation, user-approved): no detekt CI
  job added; detekt is not adopted in this build (see Task 4.2 note).
- `AGENTS.md` — commit-time gate policy section
- `memory/phase_manifest.yml` — discovery entries (schema/mapping table,
  unknown-severity findings, any deviations)

## Discovery & Learning Log
- [ ] Record any unexpected behavior, hidden dependencies, or architectural
  discoveries here during execution. Seeded questions: exact report path per
  module type (variant-suffixed vs variant-less); whether the standalone
  `com.android.lint` plugin produces the same XML schema and severity
  vocabulary; whether lint task execution inside the hook needs a warmed
  daemon to stay within the time budget; the complete severity string set lint
  actually emits (including any `Disabled`/`Ignore` variants that must map to
  advisory).

## Cleanup & Manual Actions (Human Required)
- [ ] Task: Verify every developer's local `.git/hooks/` gets the new
  sub-hook on next Gradle sync (the installer runs at configuration time; no
  manual step expected, but confirm after first sync).
- [ ] Task: If any team member had local modifications to
  `020-detekt-violations.py`, the rename will conflict with them — coordinate
  before landing; their detekt-era customizations (if any) should be reviewed
  against the retargeted hook, not silently carried over.
- [ ] Task: Confirm the GitLab CI detekt job's scope matches the modules the
  retired hook covered. **SKIPPED (Phase 4 deviation, user-approved): no CI
  detekt job was added; nothing to compare.**
- [ ] Task: Re-enable `010-ktlint-format.sh` in the `subHooks` map of
  `gradle/plugins/git-hooks.gradle.kts` when the ktlint Gradle plugin is
  adopted (requires the plugin's `ktlintFormat` tasks and a fresh module
  inventory to replace the stale `core:* / jvm:* / features:*` list).
