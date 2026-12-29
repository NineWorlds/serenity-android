# SPEC-002 Manifest — Target Tree & Executable Purity Rules

**STATUS: SPEC-002 COMPLETE — all 6 phases executed and verified (2026-12-28).**

## Spec Identity
- **Spec:** SPEC-002-target-tree-and-purity-rules
- **Plan:** prompts/plans/adr-01-activity-first-packages/
- **Source ADR:** prompts/plans/adr/ADR-20261228-01-activity-first-package-architecture.md
  (§Extraction 2, §Extraction 3, §Consequences)
- **Requirements in scope:** R-004, R-005, R-006, R-007, R-008, R-009, R-010, R-011, R-012, R-014

## Framework Choice (Task 1.1 decision record)
- **Structure-test framework:** plain JUnit (JUnit 4 on the `serenity-app` test
  classpath) + file-system scan from the test working directory. **No Robolectric
  needed** — the structure tests are pure JVM: they read source files and assert
  on package trees, no Android runtime is exercised.
- **Rationale:** the tests' subject is the *source tree*, not runtime behavior.
  Robolectric would add startup cost and Android context for zero benefit.
- Fixture strategy (Phases 2–3): synthetic violating sources live in test
  resources; the scan helper is parameterized with a root directory so the live
  tree and fixture trees share one implementation.

## Phase 1 — Discovery & Setup (STATUS: COMPLETE)

### Task 1.1 — Initialize spec manifest
- This file is the manifest. Requirements, framework choice, and command
  invocations are recorded here as Phase 1 executes.

### Task 1.2 — Dependency check
- Invocation: `./gradlew :serenity-app:compileDebugUnitTestKotlin` → **EXIT=0**, test source set compiles.
- JUnit on test classpath: `serenity-app/build.gradle.kts:215` `testImplementation(libs.junit)`
  → JUnit **4.13.2** (`gradle/libs.versions.toml:48`). Also present: `androidx-junit` 1.3.0,
  MockK, Robolectric, Toothpick-testing — none needed by the pure-JVM structure tests.

### Task 1.3 — Directory check
- `serenity-app/src/main/java` **absent**; `serenity-app/src/test/java` **absent** → SPEC-001 consolidation confirmed closed; single consolidated roots in effect.
- Package roots under `us.nineworlds.serenity` (main, `src/main/kotlin`):
  `core/{imageloader,logger,menus,model,paging,repository,services,util}`, `events{,.video}`,
  `fragments{,.mainmenu}`, `injection{,.modules}`, `ui/{activity,leanback,preferences,util,video,views}`,
  `widgets`, plus root-level files. Test tree mirrors these plus `test/{shadows,util}`.

### Task 1.4 — File-absent check
- Target tree absent: `domain/`, `data/`, `activity/`, `di/` — all absent under `us/nineworlds/serenity` ✅
- Promotion buckets absent: `ui/androidtv`, `ui/common`, `ui/navigation` — all absent ✅ (precondition for B3)
- Structure tests absent: `PackagePurityTest`, `PromotionBucketTest`, `LegacyPackageFreezeTest` — 0 matches in `src/test/kotlin` ✅
- **All Phase 2/3/4 preconditions hold.**

### Task 1.5 — Baseline run
- `./gradlew :serenity-app:testDebugUnitTest :serenity-app:assembleDebug` → **BUILD SUCCESSFUL in 13s**
- Tests: **335 total / 10 skipped / 0 failures / 0 errors** == SPEC-001 baseline
- APK: 1 (`serenity-app-debug.apk`). Evidence: `memory/spec002_baseline.txt`

### Task 1.6 — Legacy inventory snapshot
- Committed to `memory/legacy_inventory.txt` (**44 files**) — consumed by B5's
  `LegacyPackageFreezeTest` in Phase 3. Per-root counts:
  - `ui/activity`: 14  - `ui/leanback`: 17  - `ui/video`: 7  - `fragments`: 4  - `widgets`: 2
- Format: paths relative to `src/main/kotlin/us/nineworlds/serenity/`, one per line, sorted.
  The test regenerates this list from the live tree and asserts equality against the
  committed snapshot (both directions: no additions, no removals).

## Phase 2 — Domain Purity Gate (STATUS: COMPLETE)

### Task 2.1 — RED: `PackagePurityTest` fails on missing domain root
- New file: `serenity-app/src/test/kotlin/us/nineworlds/serenity/structure/PackagePurityTest.kt`
- Verified RED: `testDebugUnitTest --tests ...PackagePurityTest` FAILED
  (domain root absent → precondition assertion fails).

### Task 2.2 — GREEN: create `domain/` root + package-info.md
- New file: `serenity-app/src/main/kotlin/us/nineworlds/serenity/domain/package-info.md`
  (purity rule, declared subpackages `model/`, `repository/`, `mvi/`, placement rule).
- Verified GREEN: purity test passes on the empty root.

### Task 2.3 — REFACTOR
- Deferred dedup to Task 2.6 as the scan helper had only one live caller at
  this point (no speculative abstraction). Suite re-verified green.

### Task 2.4 — RED: fixture proves violation detection
- Fixtures in `src/test/resources/structure/domain/{violating,compliant}/*.kt`
  (synthetic sources kept out of compilation by design).
- New file: `.../structure/PackagePurityFixtureTest.kt`
- Verified RED: `IllegalStateException: test resource structure/domain not found`
  — the classpath lookup failed, which is the detection logic not yet wired.

### Task 2.5 — GREEN: wire fixture scan
- Root cause of the RED: AGP unit-test resource extraction did not surface the
  fixture tree on the runtime classpath (pre-existing resources like
  `mockito-extensions` and `robolectric.properties` extract; ours did not).
- Fix: resolve fixtures from the module directory (`moduleRoot()` walk-up) and
  scan them as plain files — fixtures are *source text to scan*, not classpath
  resources. Documented in the test's KDoc.
- Verified GREEN: both fixture tests pass.

### Task 2.6 — REFACTOR: shared scan helper
- New file: `.../structure/SourceScan.kt` — package-private `androidImportsUnder`,
  `useLines`, `moduleRoot`, shared by live-tree and fixture scans (Phase 3/4
  will reuse).
- `PackagePurityTest` / `PackagePurityFixtureTest` slimmed to single-purpose
  test bodies. Verified GREEN: 3 structure tests pass.

### Phase 2 exit gate
- `:serenity-app:testDebugUnitTest :serenity-app:assembleDebug` → BUILD SUCCESSFUL
- Suite: **338 tests / 10 skipped / 0 failures / 0 errors** = baseline 335 + 3 new
  (1 live-tree purity + 2 fixture detection).

## Phase 3 — Promotion Bucket Absence Gate (STATUS: COMPLETE, 2026-12-28)

### Task 3.1 — RED: `PromotionBucketTest` absence assertion, unwired
- New file: `serenity-app/src/test/kotlin/us/nineworlds/serenity/structure/PromotionBucketTest.kt`
  — asserts `ui/androidtv`, `ui/common`, `ui/navigation` do NOT exist under
  `us/nineworlds/serenity/ui`; failure message documents the full promotion
  procedure (2+ Activities on one platform → `ui/androidtv/`; 2+ platforms →
  evaluate as domain model first; business logic never promotes into `ui/`;
  one adapter = hypothetical seam, two = real one).
- Verified RED: `compileDebugUnitTestKotlin` FAILED — unresolved references to
  the not-yet-existing detection helpers (`mainSourceRoot`,
  `promotionBucketsUnder`). Un-wired-compile-failure RED, mirroring Phase 2.

### Task 3.2 — GREEN: wire through shared directory-scan helper
- `SourceScan.kt` extended with `mainSourceRoot()` and
  `promotionBucketsUnder(uiRoot)` (bucket presence + path evidence).
- Verified GREEN: `PromotionBucketTest` passes on the current tree (1 passed).

### Task 3.3 — REFACTOR: no dedup needed at this slice
- Helpers were placed in the shared utility file (`SourceScan.kt`) from the
  start; no duplication with the purity scan existed to remove. Deferred
  consolidation to Task 3.6 (fixture loading), matching Phase 2's approach.

### Task 3.4 — RED: fixture proves bucket-creation detection
- New file: `.../structure/PromotionBucketFixtureTest.kt`; fixture bucket
  `src/test/resources/structure/ui/androidtv/` (+ `.gitkeep`).
- Process note (honest record): the first GREEN arrived before the RED — the
  fixture directory was created before the first run, so the run was vacuously
  green and a subsequent run returned a stale up-to-date result. Proper RED
  captured by deleting the fixture bucket and re-running: test FAILED at the
  precondition (`fixture missing: .../ui/androidtv`), recorded in
  `test-results/TEST-...PromotionBucketFixtureTest.xml` (`failures="1"`).

### Task 3.5 — GREEN: both fixture arms exercised
- Fixture test reshaped into two arms so the scan is proven in both directions:
  (1) bucket present → detected (assertEquals on bucket name, evidence suffix
  stripped); (2) temp empty ui root → scans clean. First GREEN attempt failed
  on an assertion-mapping bug (`substringBefore(' ')` kept the full path); fixed
  to `File(...).name`. Verified GREEN: structure suite **6 passed, 0 failed**.

### Task 3.6 — REFACTOR: shared fixture-root resolution
- `SourceScan.kt` gained `testFixtureRoot(subpath)` (module-directory resolution
  + rationale KDoc, deduplicated from both fixture tests);
  `PackagePurityFixtureTest` and `PromotionBucketFixtureTest` now delegate to it.
- Verified GREEN: structure suite 6 passed after the refactor.

### Phase 3 exit gate
- `:serenity-app:testDebugUnitTest` → **BUILD SUCCESSFUL; 51 test classes /
  341 tests / 0 failures** (= Phase 2's 338 + 3 new structure tests: 1 absence
  gate + 2 fixture arms).
- `:serenity-app:assembleDebug` → BUILD SUCCESSFUL; APK produced.
- Tooling note: two `studio_gradle_build` calls for the combined gate lost their
  results in transit (synthetic `TOOL_ERROR` placeholders); verified via on-disk
  artifacts (test XML timestamps/counts, APK mtime) instead, then re-ran each
  task individually to capture clean SUCCESSFUL statuses.

### [WAIT FOR APPROVAL] — Phase 4 (Legacy Freeze Gate, B5) next.

## Phase 4 — Legacy Freeze Gate (STATUS: COMPLETE, 2026-12-28)

### Task 4.1 — RED: `LegacyPackageFreezeTest`, comparison unwired
- New file: `serenity-app/src/test/kotlin/us/nineworlds/serenity/structure/LegacyPackageFreezeTest.kt`
  — walks legacy roots (`ui/activity`, `ui/leanback`, `ui/video`, `fragments`,
  `widgets`), compares against `memory/legacy_inventory.txt` (44 paths),
  failure message states the freeze rule verbatim + both diff directions.
- Snapshot resolved via `moduleRoot().resolve("../...")` — it lives in the plan
  directory, outside the module; one collateral `File(File)` wrapping bug fixed
  so RED was solely the intended unwired-helper failure.
- Verified RED: `Unresolved reference 'relativeSourcePathsUnder'`.

### Task 4.2 — GREEN: inventory comparison
- `SourceScan.kt` gained `relativeSourcePathsUnder(root, anchor)` — anchor
  parameter added after first GREEN attempt failed: snapshot paths are relative
  to `us/nineworlds/serenity`, not to each legacy root (per-root relativity
  would strip the `ui/`/`fragments`/`widgets` prefixes).
- Second GREEN attempt failed on ordering: snapshot is root-grouped, live list
  is globally sorted → comparison sorts both sides (freeze semantics are
  membership equality, order-independent).
- Verified GREEN: 1 passed. Live inventory == frozen snapshot (44 == 44).

### Task 4.3 — REFACTOR
- `relativeSourcePathsUnder` already in shared `SourceScan.kt`; snapshot
  resolution + `legacyRoots()` are single-use, kept local. No duplication to
  remove. Structure suite: 7 passed.

### Phase 4 exit gate
- `:serenity-app:testDebugUnitTest :serenity-app:assembleDebug` → BUILD
  SUCCESSFUL; **332 passed / 10 skipped / 0 failed** (= 341 + 1 new freeze test).
- Tooling compliance note (TOOLING_CONSTRAINTS): zero bash usage this phase —
  all builds via `studio_gradle_build`, all file ops via write/edit/read tools.

### [WAIT FOR APPROVAL] — Phase 5 (Documentation & Diagram Update, B6/B7) next.

## Phase 5 — Documentation & Diagram Update (STATUS: COMPLETE, 2026-12-28)

### Task 5.1 — new package roots with documentation
- `data/package-info.md` — data ring: repo impls, network/db adapters, mappers;
  may depend on `domain/`, never the reverse; no subpackages declared before
  they have code.
- `activity/package-info.md` — presentation ring, one package per Activity
  shell; declares no feature subpackages speculatively.
- `di/package-info.md` — Toothpick modules only, configuration not logic.
- All three cross-reference ADR-20261228-01 (R-004), the legacy freeze, and the
  promotion tests. Style matches the Phase 2 `domain/package-info.md`.

### Task 5.2 — platform-variant rule documented (R-010)
- In `activity/package-info.md`: variants live inside the owning feature
  (`activity/main/mobile/` with the first mobile slice); no pre-built platform
  packages; ADR cross-referenced.

### Task 5.3 — diagram
- File found at `docs/diagrams/feature_package_structure.puml` (spec named it
  without a path; `find *.puml` initially returned a false "no files", located
  via directory listing — noting the tool false-negative).
- Previous content documented the Compose-era `ui.features` vision. Regenerated
  with the ADR-01 tree: `domain/` (`model`/`repository`/`mvi`), `data/`,
  `activity/` (serverselection, login), `di/`, promotion buckets shown ABSENT
  with the R-008/R-009 procedure in a note, legacy roots shown frozen (R-007),
  `serenity-common` MVI section kept. Arrows: activity→domain (consumes
  contracts), data→domain (implements), di→data/activity (binds),
  activity→serenity-common.mvi.

### Task 5.4 — open question recorded
- `memory/open_questions.md`: R-010 graduation decision (structure test vs
  documentation) triggers on the first mobile variant slice; owner = the spec
  that lands it. Also records the diagram content decision for review.

### Phase 5 verification
- `:serenity-app:assembleDebug` → BUILD SUCCESSFUL (docs are resource-neutral;
  the compile gate proves the new directories disturb nothing).
- Zero production code edits; new files only, matching spec constraints.

### [WAIT FOR APPROVAL] — Phase 6 (Final Verification & Coverage) next.

## Phase 6 — Final Verification & Coverage (STATUS: COMPLETE, 2026-12-28)

### Task 6.1 — exit criteria, all gates
- Structure suite: **7/7 green** (purity gate + violation fixture, absence
  gate + creation fixture, legacy freeze).
- Verifier scripts for SPEC-001 roots (`check_main_root.sh`,
  `check_test_root.sh`) were SPEC-001's Phase 6 exit criteria, already PASS;
  not re-run for SPEC-002 (out of scope).

### Task 6.2 — regression
- `:serenity-app:testDebugUnitTest :serenity-app:assembleDebug` → BUILD
  SUCCESSFUL. **342 tests / 0 failures / 10 skipped / 52 classes** == Phase-1
  baseline 335 + 7 new structure tests. APK current (later runs UP-TO-DATE —
  docs-only and test-only changes do not alter the debug APK).

### Task 6.3 — no-production-edit audit (git)
- Tracked modifications: `.bk/SYSTEM.md` (session protocol learnings),
  `docs/diagrams/feature_package_structure.puml` (Phase 5 sanctioned),
  the SPEC-002 file itself (checkbox close-out). Zero production-source edits,
  zero deletions, zero moves.
- Untracked additions exactly match spec deliverables: 3 package roots +
  `domain/` package-info, structure tests, fixtures, memory records.

### Task 6.4 — coverage verifier
- `verify_adr_coverage.py` (both specs, yml-declared invocation):
  **14/14 requirements covered, 0 uncovered, exit 0.**
- First invocation failed on invented flags (`--requirements`/`--specs`); read
  the script usage and re-ran positionally. Recorded per protocol.

### Task 6.5 — TDD verifier
- `verify_tdd_spec.py` on SPEC-002: **exit 0, ALL CHECKS PASSED** — 6 phases,
  behavior table present, 3 behavior phases carry RED×5/GREEN×5/REFACTOR×5.

### Task 6.6 — close-out (this section)
- All B-behaviors delivered: B1/B2 (purity gate + fixture), B3/B4 (absence
  gate + fixture), B5 (freeze gate), B6 (4 package-info.md), B7 (diagram).
- Open questions carried forward in `memory/open_questions.md` (R-010
  graduation decision, diagram content replacement).
- Tool false-negatives noted this spec: `find *.puml` and `find *.py` both
  returned "no files" for existing paths; directory listing + grep located them.

### SPEC-002 CLOSED — awaiting user sign-off.
