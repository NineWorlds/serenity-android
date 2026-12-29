# SPEC-001 Manifest — Source-Root Consolidation (java/ → kotlin/)

**STATUS: COMPLETE — all 6 phases executed and verified (see Phase 6 record below).**

## Spec Identity
- **Spec:** SPEC-001-source-root-consolidation
- **Plan:** prompts/plans/adr-01-activity-first-packages/
- **Source ADR:** prompts/plans/adr/ADR-20261228-01-activity-first-package-architecture.md (§Extraction 1)
- **Requirements in scope:** R-001, R-002, R-003, R-011, R-012, R-013

## Phase 1 — Discovery & Setup (COMPLETE — user approved Phase 2 entry)

### Tooling availability (Task 1.2)
- `git mv`: available (`/usr/bin/git`); `./gradlew` wrapper present.
- Test task for `serenity-app`: `./gradlew :serenity-app:test` (testOptions: returnDefaultValues, includeAndroidResources, heap 1512m, forkEvery 100, maxParallelForks 2).
- Baseline build task: `./gradlew :serenity-app:assembleDebug`.
- **Build config names java roots explicitly** (`sourceSets` in `serenity-app/build.gradle.kts` adds `src/main/java` and `src/test/java` to both `kotlin` and `java` directory lists) → Phase 4 gate will be genuinely RED; build-file edit is the only permitted change there.

### Source inventory commands (used in Tasks 1.3–1.4, 1.6)
```bash
# File counts per root
for d in serenity-app/src/main/java serenity-app/src/main/kotlin \
         serenity-app/src/test/java serenity-app/src/test/kotlin; do
  echo "$d: $(find $d -type f 2>/dev/null | wc -l)"
done
```

### Task 1.3 — Directory check (counts per root)
| Root | Source files | Total files | Note |
|---|---|---|---|
| `serenity-app/src/main/java` | 97 | 97 | legacy mechanism + UI code |
| `serenity-app/src/main/kotlin` | 55 | 55 | |
| `serenity-app/src/test/java` | 2 | 3 | 2 `android.database.sqlite` shims (`SQLiteCustomFunction.java`, `SQLiteConnection.java`) + `.gitignore` |
| `serenity-app/src/test/kotlin` | 55 | 55 | |

### Task 1.4 — File-absent check (precondition + duplicate audit)
- ✅ Precondition holds: `src/main/java` still populated (97 files) — consolidation has not yet occurred.
- ⚠️ **Package-dir duplication across roots is expected** (17 packages split across `main/java` and `main/kotlin`, incl. `moxy` and root `us/nineworlds/serenity/...`) — normal for parallel roots, NOT a consolidation artifact.
- ✅ **No file-level collisions**: zero identical relative paths between the two main roots → `git mv` merge will not overwrite anything.
- ✅ No prior consolidation artifacts (no `.orig`/`.rej`/`.gitkeep` strays in java roots).

### Task 1.5 — Baseline run (pre-consolidation)
- Command: `./gradlew :serenity-app:test :serenity-app:assembleDebug`
- **Result: BUILD SUCCESSFUL in 1m 46s** (Gradle 9.6.0, 132 actionable tasks)
- Test baseline: **335 tests, 0 failures, 0 errors** (`testDebugUnitTest`)
- APK produced: 1 file in `serenity-app/build/outputs/apk/debug/`
- Gate snapshot: both `check_tests.sh` and `check_build.sh` GREEN at baseline.

### Task 1.6 — Baseline inventory (per-package, `src/main/java`, 97 files)
| Package (relative) | Files |
|---|---|
| `moxy` | 1 (`MvpAppCompatActivity.kt`) |
| `us/nineworlds/serenity` (root) | 11 |
| `us/nineworlds/serenity/core` | 3 |
| `us/nineworlds/serenity/core/imageloader` | 1 |
| `us/nineworlds/serenity/core/model` | 5 |
| `us/nineworlds/serenity/core/model/impl` | 15 |
| `us/nineworlds/serenity/core/services` | 3 |
| `us/nineworlds/serenity/core/util` | 2 |
| `us/nineworlds/serenity/events` | 2 |
| `us/nineworlds/serenity/events/video` | 3 |
| `us/nineworlds/serenity/fragments` | 2 |
| `us/nineworlds/serenity/injection` | 16 |
| `us/nineworlds/serenity/injection/modules` | 5 |
| `us/nineworlds/serenity/injection/modules/providers` | 7 |
| `us/nineworlds/serenity/ui/activity` | 2 |
| `us/nineworlds/serenity/ui/leanback/search` | 3 |
| `us/nineworlds/serenity/ui/preferences` | 2 |
| `us/nineworlds/serenity/ui/util` | 5 |
| `us/nineworlds/serenity/ui/video/player` | 1 |
| `us/nineworlds/serenity/ui/views` | 1 |
| `us/nineworlds/serenity/ui/views/mvp` | 1 |
| `us/nineworlds/serenity/ui/views/statusoverlayview` | 3 |
| `us/nineworlds/serenity/ui/views/viewholders` | 1 |
| `us/nineworlds/serenity/widgets` | 2 |
| **Total** | **97** ✅ (matches Task 1.3) |

## Phase 2 — Consolidate Main Sources (B2, B5)

### Task 2.1 — RED: java-root population gate
- Gate script: `memory/check_main_root.sh` (exit 0 = `src/main/java` has 0 files; exit 1 = fail).
- Pre-move run: **FAIL — 97 files (exit 1)** → gate live, RED verified.

### Task 2.2 — GREEN: main-source move executed
- `git mv` all 97 files `src/main/java/**` → `src/main/kotlin/**`, verbatim, structure preserved. No content edits.
- Gate post-move: **PASS — 0 files (exit 0)**; `src/main/java` directory removed (no empty dirs remain).
- Build: `:serenity-app:assembleDebug` **BUILD SUCCESSFUL**; then `compileDebugKotlin` + `testDebugUnitTest` re-run with `--rerun-tasks` (full forced recompile) → **BUILD SUCCESSFUL in 2m**.
- Suite: **335 tests, 0 failures, 0 errors** == baseline. GREEN verified.
- Note: first post-move gradle invocation was fully UP-TO-DATE (identical merged source inputs) — treated as insufficient proof; forced `--rerun-tasks` rebuild used as authoritative evidence.

### Task 2.3 — Composability checkpoint
- `git diff --cached` filtered for modified (non-rename) files: **0 import-line edits (`^[-+]import`), 0 package-declaration edits (`^[-+]package`)**.
- Only non-rename worktree changes: this manifest + gate script (expected, not code).
- ✅ No new module or package seams introduced; package declarations untouched.

### Task 2.4 — REFACTOR (verify-only sweep)
- Swept `serenity-app/**` for stale `src/main/java` references (build files, properties, xml, pro). Findings:
  - `serenity-app/build.gradle.kts:47-48` — `sourceSets` still lists `"src/main/java"` (dangling; Gradle tolerates missing dirs). **Deliberately NOT edited here**: the spec reserves the build-file change for Phase 4's RED/GREEN cycle (`check_build_config.sh`) — editing now would pre-empt that gate.
  - `serenity-app/lint.xml:5,9,11` — three `<ignore path="src/main/java/...">` entries for `MediaController.java`, `SerenitySurfaceViewVideoActivity.java`, `VideoPlayerPrepareListener.java`. These files were **already deleted pre-spec** (commit `6b4a2504`, "Remove a bunch of legacy code") → stale-before-change, not orphaned by the move. Left untouched per surgical-change rules; flagged here for a future cleanup.
- ✅ No code changes required; zero edits made in this task.

### Task 2.5 — RED_FREE confirmation
- Gate re-run: **PASS (exit 0)** — `src/main/java` does not exist; 152 files in `src/main/kotlin` (55 original + 97 moved).
- Invariant holds; Phase 2 complete.

## Phase 3 — Consolidate Test Sources (B3, B5)

### Task 3.1 — RED: test-root population gate
- Gate script: `memory/check_test_root.sh` (exit 0 = `src/test/java` has 0 files; exit 1 = fail).
- Pre-move run: **FAIL — 3 files (exit 1)** → gate live, RED verified.
- Contents: `android/database/sqlite/SQLiteCustomFunction.java`, `android/database/sqlite/SQLiteConnection.java` (Robolectric shims), plus a 0-byte `.gitignore` (no path-relative patterns → safe to move verbatim; moved per spec).

### Task 3.2 — GREEN: test-source move executed
- `git mv` all 3 files `src/test/java/**` → `src/test/kotlin/**`, verbatim. `src/test/java` directory removed.
- Gate post-move: **PASS (exit 0)**.
- Suite: `./gradlew :serenity-app:testDebugUnitTest --rerun-tasks` → **BUILD SUCCESSFUL in 2m 1s, 335 tests / 0 failures / 0 errors** == baseline. GREEN verified.

### Task 3.3 — Composability checkpoint
- Worktree shows renames only; **0 import/package edits**. Suite count == 335 baseline (semantic equivalence confirmed by forced re-run).

### Task 3.4 — REFACTOR (verify-only sweep) + final confirmation
- Swept `serenity-app/**` for stale `src/test/java` references: only `build.gradle.kts:51-52` (`sourceSets`, dangling) — **deliberately deferred to Phase 4 gate**, same rationale as Phase 2.
- Final state: both `check_main_root.sh` and `check_test_root.sh` **PASS**; `src/main/java` and `src/test/java` absent; 210 files total under `src/{main,test}/kotlin`.

## Phase 4 — Build Config Gate (B4)

### Task 4.1 — RED: source-set reference gate
- Gate script: `memory/check_build_config.sh` (greps `src/main/java|src/test/java` in `serenity-app/build.gradle.kts`; exit 1 = fail).
- Pre-edit run: **FAIL — 4 refs at lines 47-52 (exit 1)** → gate live, RED verified.

### Task 4.2 — GREEN: build-file edit (the spec's single permitted change)
- First attempt: removed `java.directories` entries entirely, keeping only `kotlin.directories`. Gate PASS, but **build FAILED**: kapt stub generation errored with `NonExistentClass cannot be converted to Annotation`.
- Root cause: **71 `.java` files live inside `src/main/kotlin`** (+9 in `src/test/kotlin`). With `java.directories` emptied, those Java files fell off the Java source path; Kotlin compilation couldn't resolve classes defined in them, poisoning kapt.
- Minimal fix satisfying both the gate invariant and reality: **redirect `java.directories` to the kotlin roots** (`java.directories += "src/main/kotlin"` / `"src/test/kotlin"`). Zero references to `src/*/java` remain.
- Gate post-edit: **PASS (exit 0)**.
- Build: `:serenity-app:assembleDebug` + `:serenity-app:testDebugUnitTest` → **BUILD SUCCESSFUL**; forced `--rerun-tasks` suite → **335 tests / 0 failures / 0 errors** == baseline. GREEN verified.

### Task 4.3 — REFACTOR: minimality check (no further edits)
- Swept all modules for `sourceSets` declarations. Other modules (`jellyfin-lib`, `manager`, `emby-lib`) also name `src/main/java` — but their java roots **still contain live sources** (manager: 11 files, emby-lib: 14), i.e. live declarations, NOT dangling refs. Out of SPEC-001 scope; belongs to SPEC-002 (target tree / purity rules). Left untouched per surgical-change rules.
- `serenity-app/build.gradle.kts` sourceSets block is now minimal: 2 kotlin entries + 2 java entries pointing at kotlin roots.

## Phase 5 — Documentation & Diagram Update (B6) — COMPLETE

### Task 5.1 — feature_package_structure.puml audit (no-op with finding)
- Audited `docs/diagrams/feature_package_structure.puml`. **Finding: the diagram contains NO source-root entries** (no `src/main/java`, no `src/main/kotlin`, no root-level layout of any kind).
- The diagram is the *target-state* Feature-First package architecture (Compose feature packages, MVI contracts) — it depicts the post-SPEC-002 end state, not the current source-root layout. There are no "root-level entries to regenerate."
- ✅ No edit made: nothing in the diagram describes the java/kotlin split, so consolidation has nothing to update there. Editing it to add root annotations would be speculative (violates surgical-change rules).
- Other diagrams in `docs/diagrams/` (`mvi_architecture.puml`, `mvi_components.puml`, `mvi_stateflow_sequence.puml`) audited by grep: none reference source roots either.

### Task 5.2 — Manifest outcomes recorded (this section)
- Phase 2-4 outcomes and all unexpected findings were recorded in this manifest as they occurred:
  - **Task 2.2:** first `git mv` loop had a path bug (dropped `java/` prefix); corrected before any file moved — no partial state.
  - **Task 1.4/Phase 2:** 17 packages split across parallel roots (normal, not artifacts); zero file-level collisions.
  - **Task 2.4:** `lint.xml` has 3 stale `<ignore path>` entries for files deleted *pre-spec* (commit `6b4a2504`) — flagged, not touched.
  - **Task 4.2:** dropping `java.directories` broke kapt because 71 `.java` files live inside `src/main/kotlin`; fixed by redirecting `java.directories` to the kotlin roots.
  - **Task 4.3:** other modules (`manager`, `emby-lib`) have LIVE java roots — out of scope, SPEC-002 territory.

### Task 5.3 — Cross-check doc references (run below)
- Full-repo cross-check (`**/*.md`, `docs/**`, `**/*.puml`, adoc/rst) classified every `src/main/java` reference into: (1) SPEC-001 spec + this manifest (the migration's own record), (2) the ADR discovery doc (historical record, unchanged per task rule). **No stale layout descriptions found elsewhere** — zero edits required.

## Phase 6 — Final Verification & Coverage (COMPLETE)

### Task 6.1 — Exit criteria: all three gates
- `check_main_root.sh` → **PASS** (src/main/java absent)
- `check_test_root.sh` → **PASS** (src/test/java absent)
- `check_build_config.sh` → **PASS** (0 java-root refs in build.gradle.kts)

### Task 6.2 — Regression: clean build + suite vs baseline.txt
- Created `memory/baseline.txt` (missing deliverable; values from Phase 1 Task 1.5 record: 335/0/0, 1 APK).
- `./gradlew clean :serenity-app:assembleDebug :serenity-app:testDebugUnitTest` → **BUILD SUCCESSFUL in 21s** (66 executed, 72 cache, 4 up-to-date).
- Suite: **335 tests / 0 failures / 0 errors** == baseline. APK: 1.

### Task 6.3 — Coverage verifier
- Correct invocation per yml `# Run:` header (both spec files): **14/14 requirements covered, 0 uncovered** (SPEC-001: R-001/002/003/007/011/012/013; SPEC-002: R-004..R-006, R-008..R-010, R-014).
- Note: passing only SPEC-001 reports 6 "uncovered" (R-004..R-010 minus R-007) — those are SPEC-002's declared scope, not gaps.

### Task 6.4 — Worktree audit
- Non-plan changes: exactly **100 renames** (97 main + 3 test) + **1 modified file** (`serenity-app/build.gradle.kts`, the Phase 4 permitted edit). No stray edits, no deletions, no content changes to moved files.
