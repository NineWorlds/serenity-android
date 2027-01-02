# [SPEC] ADR-11 Spec 1: Compose and App Performance Lint Rules

> **TDD Spec: Activate TDD Skill If Present**
> Attempt skill activation before executing any phase:
> `Activate Skill: tdd` and read `.agents/skills/tdd/SKILL.md` if available.
> All behavior phases in this spec follow strict RED -> GREEN -> REFACTOR.
> Horizontal slicing (all tests then all code) is **prohibited**.
>
> **Spec Validation (run before submitting each phase for approval)**
> ```bash
> python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py \
>   prompts/plans/adr-11-compose-performance-lint-rules/adr-11-spec-1-compose-performance-lint-rules.md
> ```
> Expected: `ALL CHECKS PASSED`. A failing verification blocks phase approval.

---

## Goal
- Implement four cohesive Android Lint detectors in `:lint-rules` (`ComposeLazyPerformanceDetector`, `ComposeRuntimePerformanceDetector`, `ComposeDrawPerformanceDetector`, and `ConcurrencyAndAppPerformanceDetector`) covering all 22 performance and concurrency rules from `ADR-20270101-11-compose-performance-lint-rules.md`.
- Register all 22 issues in `PreferenceMigrationIssueRegistry` with zero duplication against `com.slack.lint.compose:compose-lint-checks:1.6.1` (`libs.compose.lints`) or AndroidX Compose built-in lint checks.
- Enforce deterministic AST violations as `Severity.ERROR` (commit-blocking on staged hunks via `.git/hooks/pre-commit.d/020-lint-violations.py`) and heuristic rules as `Severity.WARNING` (advisory).
- Keep all existing `:lint-rules:test` suites green and verify `:serenity-app:lintDebug` flags existing audit findings accurately.

## Context
- **Current State:** `:lint-rules` contains five UAST detectors (`LegacyPreferenceDetector`, `TestingMatrixDetector`, `SemanticsPurityDetector`, `PackageArchitectureDetector`, `CleanArchitectureDetector`) registered in `PreferenceMigrationIssueRegistry` and wired into `:serenity-app` via `lintChecks(project(":lint-rules"))`. During `SPEC-001` through `SPEC-004`, 36 Compose performance defects and non-Compose main-thread blocking defects landed in `:serenity-app` because `.agents/skills/jetpack-compose-performance/SKILL.md` was advisory only. `AGENTS.md` retires Detekt in favor of Android Lint (`:lint-rules` plus `com.android.lint`).
- **ADR:** `prompts/plans/adr/ADR-20270101-11-compose-performance-lint-rules.md`
- **Constraints:**

---

> ### ADR Reference Policy (MANDATORY)
>
> The ADR listed above is the **authoritative source of truth** for this spec.
> When in doubt, READ THE ADR FIRST.
>
> Specifically, consult the ADR when:
> - An issue ID, severity level, or detector class name needs confirmation
> - A scope guard or false-positive exclusion rule needs exact AST matching details
> - An audit finding reference from `todo/compose-performance-audit.md` or `ADR-20270101-12` needs fixture alignment
>
> Do NOT infer or guess when the ADR provides an explicit answer.

---
  - MockK without annotations if any mock is ever needed (`mockk<T>()` only; NO `@MockK`; NEVER `relaxed = true`). For `:lint-rules`, zero MockK mocks are required because `TestLintTask` runs real UAST/Gradle parsing on in-memory fixtures.
  - Pure JVM Android Lint `TestLintTask` (`lint().files(...).testModes(TestMode.DEFAULT).allowMissingSdk().allowCompilationErrors().issues(...).run()`) with JUnit 4 (`org.junit.Test`).
  - **Strict vertical TDD**: one RED -> minimal GREEN -> REFACTOR, repeat.
  - **NO horizontal slicing**: never write test N+1 before test N is GREEN.
  - Keep all detector logic on stable `UastHandler`, `GradleScanner`, and `LintClient` APIs already used by `CleanArchitectureDetector` and `PackageArchitectureDetector`.
  - Keep heuristic rules (such as `CompositionLocalInLazyItem` and `SequentialSuspendInLoop`) at `Severity.WARNING`, never `Severity.ERROR`, to avoid noisy `@Suppress` churn.
  - Static AST lint cannot replace runtime benchmarks for state-granularity decisions, `===` object-identity reuse, or P50/P90/P99 frame times.
  - All new code lives in `:lint-rules` (`lint-rules/src/main/java/us/nineworlds/serenity/lint/` and `lint-rules/src/test/java/us/nineworlds/serenity/lint/`).
- **Files:**
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt` (to be modified)
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeLazyPerformanceDetector.kt` (NEW)
  - `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeLazyPerformanceDetectorTest.kt` (NEW)
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeRuntimePerformanceDetector.kt` (NEW)
  - `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeRuntimePerformanceDetectorTest.kt` (NEW)
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeDrawPerformanceDetector.kt` (NEW)
  - `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeDrawPerformanceDetectorTest.kt` (NEW)
  - `lint-rules/src/main/java/us/nineworlds/serenity/lint/ConcurrencyAndAppPerformanceDetector.kt` (NEW)
  - `lint-rules/src/test/java/us/nineworlds/serenity/lint/ConcurrencyAndAppPerformanceDetectorTest.kt` (NEW)

## Standards Compliance
- [ ] **Architecture**: Pure JVM `:lint-rules` module using Android Lint `Detector`, `SourceCodeScanner`, `GradleScanner`, `UastHandler`, and `LintClient` APIs (no Detekt; Detekt is retired per `AGENTS.md`).
- [ ] **Testing**: Pure JVM `TestLintTask` with JUnit 4; positive violation fixtures and negative compliant fixtures for every issue ID; no `@MockK` annotations and no `relaxed = true`.
- [ ] **TDD Skill**: Activated before execution; Hard Rules enforced throughout.
- [ ] **Vertical TDD**: Each behavior driven RED -> GREEN before the next test is written.
- [ ] **Mandatory Skills**: `tdd`, `jetpack-compose-performance`, `codebase-design`, and `code-reviewer` applied per ADR-20270101-11.
- [ ] **Memory**: `prompts/plans/adr-11-compose-performance-lint-rules/memory/phase_manifest.yml` initialized; discovery log maintained.

## Impact Surface
- **Dependencies:** `:lint-rules` depends on `com.android.tools.lint:lint-api:32.4.1`, `lint-checks:32.4.1`, `lint:32.4.1`, `lint-tests:32.4.1`, and `junit:4.13.2`.
- **Consumers:** `:serenity-app` consumes `:lint-rules` via `lintChecks(project(":lint-rules"))`; `.git/hooks/pre-commit.d/020-lint-violations.py` enforces `Severity.ERROR` findings on staged hunks; CI runs `lintDebug`.
- **Test Suites at Risk:** Existing suites in `lint-rules/src/test/java/us/nineworlds/serenity/lint/` (`CleanArchitectureDetectorTest`, `PackageArchitectureDetectorTest`, `SemanticsPurityDetectorTest`, `TestingMatrixDetectorTest`, `LegacyPreferenceDetectorTest`).

## Risk & Rollback
- **Potential Risks:** False positives on `Severity.ERROR` rules could block valid commits under `020-lint-violations.py`; duplicate rules against `com.slack.lint.compose:compose-lint-checks:1.6.1` could emit redundant warnings in `lintDebug`.
- **Rollback Strategy:** `git revert` the wiring commit in `PreferenceMigrationIssueRegistry.kt` to disable all 22 rules immediately while keeping tested detector classes intact, or revert the entire `:lint-rules` commit set.

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Initialize `prompts/plans/adr-11-compose-performance-lint-rules/memory/phase_manifest.yml` from `prompts/templates/phase_manifest.yml` with `plan.name = "adr-11-compose-performance-lint-rules"` and `state.current_phase = 1`.
- [ ] Task 1.2: Verify test dependencies present in `lint-rules/build.gradle.kts`: `com.android.tools.lint:lint-api`, `lint-checks`, `lint`, `lint-tests`, and `junit:4.13.2`.
- [ ] Task 1.3: Confirm source and test package directories exist: `lint-rules/src/main/java/us/nineworlds/serenity/lint/` and `lint-rules/src/test/java/us/nineworlds/serenity/lint/`.
- [ ] Task 1.4: Confirm none of the four target detector or test files exist yet (`ComposeLazyPerformanceDetector*`, `ComposeRuntimePerformanceDetector*`, `ComposeDrawPerformanceDetector*`, `ConcurrencyAndAppPerformanceDetector*`).
- [ ] Task 1.5: Run baseline `:lint-rules:test` suite via `studio_gradle_build`; record the passing test count in `memory/phase_manifest.yml`.

### Verification
```bash
./gradlew :lint-rules:test
```
Expected: All existing `:lint-rules` tests pass; dependencies confirmed; all four target detector/test pairs absent; baseline count recorded in `memory/phase_manifest.yml`.

### [WAIT FOR APPROVAL]

---

## Phase 2: Tracer Bullet — Lazy List Missing Key or ContentType

### Context
Proves the `TestLintTask` harness, UAST visitor wiring, and `:lint-rules` compilation work end-to-end with `ComposeLazyPerformanceDetector` using stable `UastHandler` and `LintClient` APIs matching `CleanArchitectureDetector` and `PackageArchitectureDetector` (ADR §1, Audit Findings 1.3, 2.16).

### Tasks
- [ ] Task 2.1: **RED** — Create `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeLazyPerformanceDetectorTest.kt` with one test for `LazyListMissingKeyOrContentType` (`Severity.ERROR`): a `LazyColumn`/`LazyRow`/`LazyVerticalGrid`/`LazyHorizontalGrid` fixture calling `items(...)` and `itemsIndexed(...)` without `key` or `contentType` reports expected errors via `TestLintTask`. Confirm the test fails to compile because `ComposeLazyPerformanceDetector` does not exist yet.
- [ ] Task 2.2: **GREEN** — Create `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeLazyPerformanceDetector.kt` extending `Detector()` and `SourceCodeScanner`, defining `ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE` (`id = "LazyListMissingKeyOrContentType"`, `Severity.ERROR`) and a `UastHandler` checking `items`/`itemsIndexed` inside lazy scopes for missing `key` or `contentType` named/positional parameters. Verify **GREEN** with `:lint-rules:test`.
- [ ] Task 2.3: **RED** — Add compliant negative `TestLintTask` fixture in `ComposeLazyPerformanceDetectorTest.kt` verifying zero errors when both `key` and `contentType` are provided and verifying non-lazy `Column` and `Row` loops are excluded (per `compose-performance-audit.md` and ADR Testing Strategy). Verify **GREEN** with no additional code (or minimal scope guard if needed).
- [ ] Task 2.4: **REFACTOR** — Confirm package name (`us.nineworlds.serenity.lint`), stable `UastHandler` and `LintClient` usage matching `CleanArchitectureDetector` and `PackageArchitectureDetector`, and clear remediation message. No speculative code.

### Verification
```bash
./gradlew :lint-rules:test --tests "us.nineworlds.serenity.lint.ComposeLazyPerformanceDetectorTest.*"
```
Expected: All `ComposeLazyPerformanceDetectorTest` tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 3: Lazy List Index Keys and CompositionLocal Hoisting

### Context
Completes `ComposeLazyPerformanceDetector` (ADR §1, Audit Findings 3.3 and 3.4) by enforcing stable keys in `itemsIndexed` (`Severity.ERROR`) and advisory hoisting of `CompositionLocal` reads inside lazy items (`Severity.WARNING`).

### Tasks
- [ ] Task 3.1: **RED** — Add `TestLintTask` tests in `ComposeLazyPerformanceDetectorTest.kt` for `LazyListIndexKey` (`Severity.ERROR`): flags `itemsIndexed` `key = { index, item -> ... }` referencing `index` as bare `index`, `item.id ?: index`, and string template `"prefix_$index"`; asserts clean when key uses only `item.id`. Verify **RED**.
- [ ] Task 3.2: **GREEN** — Add `ISSUE_LAZY_LIST_INDEX_KEY` (`id = "LazyListIndexKey"`, `Severity.ERROR`) to `ComposeLazyPerformanceDetector` inspecting the first lambda parameter of `itemsIndexed`'s `key` lambda across identifiers and string templates. Verify **GREEN**.
- [ ] Task 3.3: **RED** — Add `TestLintTask` tests in `ComposeLazyPerformanceDetectorTest.kt` for `CompositionLocalInLazyItem` (`Severity.WARNING`): flags `LocalContext.current`, `LocalInspectionMode.current`, and `colorResource(...)` reads inside lazy item lambdas; asserts clean when hoisted above the lazy container. Verify **RED**.
- [ ] Task 3.4: **GREEN** — Add `ISSUE_COMPOSITION_LOCAL_IN_LAZY_ITEM` (`id = "CompositionLocalInLazyItem"`, `Severity.WARNING`) to `ComposeLazyPerformanceDetector` detecting those reads within lazy item content lambdas while keeping heuristic severity at `Severity.WARNING`. Verify **GREEN**.
- [ ] Task 3.5: **REFACTOR** — Extract shared lazy-scope detection helper (`isInsideLazyScope`) inside `ComposeLazyPerformanceDetector` to eliminate duplication across all three issues; re-run tests.

### Verification
```bash
./gradlew :lint-rules:test --tests "us.nineworlds.serenity.lint.ComposeLazyPerformanceDetectorTest.*"
```
Expected: All positive and negative `TestLintTask` tests for `LazyListMissingKeyOrContentType`, `LazyListIndexKey`, and `CompositionLocalInLazyItem` pass.

### [WAIT FOR APPROVAL]

---

## Phase 4: Compose Runtime Recomposition, Coil, and Effect Rules

### Context
Implements the first four `Severity.ERROR` rules in `ComposeRuntimePerformanceDetector` (ADR §2, Audit Findings 1.1, 1.5, 2.15, 3.9, 3.10, and Skill Categories 1, 2, 5, 7) targeting whole-tree recomposition, inline Coil requests, non-suspending `LaunchedEffect`, and snapshot-state `remember` keys.

### Tasks
- [ ] Task 4.1: **RED** — Create `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeRuntimePerformanceDetectorTest.kt` with `TestLintTask` tests for `InlineColorSchemeInComposable` (`Severity.ERROR`): flags `tvDarkColorScheme()`, `darkColorScheme()`, and `lightColorScheme()` inside `@Composable` bodies; asserts clean when hoisted to a top-level `val` or wrapped in `remember`. Verify **RED**.
- [ ] Task 4.2: **GREEN** — Create `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeRuntimePerformanceDetector.kt` with `ISSUE_INLINE_COLOR_SCHEME_IN_COMPOSABLE` (`id = "InlineColorSchemeInComposable"`, `Severity.ERROR`) and minimal `UastHandler` logic. Verify **GREEN**.
- [ ] Task 4.3: **RED** — Add `TestLintTask` tests for `InlineImageRequestInComposable` (`Severity.ERROR`): flags `ImageRequest.Builder(LocalContext.current)` inside `@Composable` functions; asserts clean when passing `model = url`. Verify **RED**.
- [ ] Task 4.4: **GREEN** — Add `ISSUE_INLINE_IMAGE_REQUEST_IN_COMPOSABLE` (`id = "InlineImageRequestInComposable"`, `Severity.ERROR`) to `ComposeRuntimePerformanceDetector`. Verify **GREEN**.
- [ ] Task 4.5: **RED** — Add `TestLintTask` tests for `NonSuspendingLaunchedEffect` (`Severity.ERROR`): flags `LaunchedEffect(...) { ... }` whose lambda body contains zero `suspend` calls; asserts clean when a `suspend` call is present and when using Compose 1.13 keyed `SideEffect(keys)`. Verify **RED**.
- [ ] Task 4.6: **GREEN** — Add `ISSUE_NON_SUSPENDING_LAUNCHED_EFFECT` (`id = "NonSuspendingLaunchedEffect"`, `Severity.ERROR`) to `ComposeRuntimePerformanceDetector` checking resolved calls inside `LaunchedEffect` lambdas for `suspend` modifiers. Verify **GREEN**.
- [ ] Task 4.7: **RED** — Add `TestLintTask` tests for `SnapshotStateInRememberKey` (`Severity.ERROR`): flags `remember(key1, ...) { computedStateOf { ... } }` and `remember(key1, ...) { derivedStateOf { ... } }` when a `remember` key reads `.value` or a snapshot state property; asserts clean when passing the state-holder instance. Verify **RED**.
- [ ] Task 4.8: **GREEN** — Add `ISSUE_SNAPSHOT_STATE_IN_REMEMBER_KEY` (`id = "SnapshotStateInRememberKey"`, `Severity.ERROR`) to `ComposeRuntimePerformanceDetector`. Verify **GREEN**.
- [ ] Task 4.9: **REFACTOR** — Extract `@Composable` enclosing-function helper in `ComposeRuntimePerformanceDetector` so all four rules share one AST predicate; re-run tests.

### Verification
```bash
./gradlew :lint-rules:test --tests "us.nineworlds.serenity.lint.ComposeRuntimePerformanceDetectorTest.*"
```
Expected: All positive and negative tests for the first four runtime performance issues pass.

### [WAIT FOR APPROVAL]

---

## Phase 5: Prohibited Compose APIs and Activity Entry Rules

### Context
Completes `ComposeRuntimePerformanceDetector` (ADR §2, Audit Finding 5.1) by blocking prohibited Compose APIs and repeated `setContent` calls outside `Activity.onCreate`.

### Tasks
- [ ] Task 5.1: **RED** — Add `TestLintTask` tests in `ComposeRuntimePerformanceDetectorTest.kt` for `ProhibitedComposeApis` (`Severity.ERROR`): flags `Modifier.composed`, `Modifier.onGloballyPositioned`, `Handler.postDelayed`, `TimerTask`, `SimpleDateFormat(...)`, and `PackageManager.getPackageInfo(...)` inside `@Composable` functions; asserts clean on compliant alternatives (`Modifier.Node`, `onSizeChanged`, `LaunchedEffect` + `delay`, hoisted `DateTimeFormatter`). Verify **RED**.
- [ ] Task 5.2: **GREEN** — Add `ISSUE_PROHIBITED_COMPOSE_APIS` (`id = "ProhibitedComposeApis"`, `Severity.ERROR`) to `ComposeRuntimePerformanceDetector`. Verify **GREEN**.
- [ ] Task 5.3: **RED** — Add `TestLintTask` tests for `MultipleSetContentCalls` (`Severity.ERROR`): flags `setContent { ... }` inside `Activity` methods other than `onCreate` (such as `onResume` or helper methods); asserts clean inside `onCreate`. Verify **RED**.
- [ ] Task 5.4: **GREEN** — Add `ISSUE_MULTIPLE_SET_CONTENT_CALLS` (`id = "MultipleSetContentCalls"`, `Severity.ERROR`) to `ComposeRuntimePerformanceDetector` checking enclosing `Activity` method names for `setContent` calls. Verify **GREEN**.
- [ ] Task 5.5: **REFACTOR** — Review `ComposeRuntimePerformanceDetector` visitor methods for clarity and cohesive helpers; confirm zero overlap with `com.slack.lint.compose:compose-lint-checks:1.6.1`. Re-run tests.

### Verification
```bash
./gradlew :lint-rules:test --tests "us.nineworlds.serenity.lint.ComposeRuntimePerformanceDetectorTest.*"
```
Expected: All positive and negative tests for all six `ComposeRuntimePerformanceDetector` issues pass.

### [WAIT FOR APPROVAL]

---

## Phase 6: Compose Draw Performance Rules

### Context
Implements `ComposeDrawPerformanceDetector` (ADR §3, Audit Findings 2.11, 2.12, 3.8, 3.11, Skill Category 6) to enforce draw-phase deferral and stop 60 Hz draw-scope and composable-body allocations. Note that Static AST lint complements (and cannot replace) runtime benchmarks for state-granularity decisions, `===` object-identity reuse, or P50/P90/P99 frame times.

### Tasks
- [ ] Task 6.1: **RED** — Create `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeDrawPerformanceDetectorTest.kt` with `TestLintTask` tests for `AllocationInDrawScope` (`Severity.ERROR`): flags `Stroke(...)`, `Paint(...)`, `Path()`, and `Brush.verticalGradient(...)` directly inside `Canvas { ... }`, `drawBehind { ... }`, or `drawWithContent { ... }`; asserts clean inside `drawWithCache` or when top-level hoisted. Verify **RED**.
- [ ] Task 6.2: **GREEN** — Create `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeDrawPerformanceDetector.kt` with `ISSUE_ALLOCATION_IN_DRAW_SCOPE` (`id = "AllocationInDrawScope"`, `Severity.ERROR`) and minimal `UastHandler` logic excluding `drawWithCache`. Verify **GREEN**.
- [ ] Task 6.3: **RED** — Add `TestLintTask` tests for `AllocationInComposableBody` (`Severity.WARNING`): flags unhoisted `Brush.verticalGradient(...)` and `.chunked(...)` directly inside a `@Composable` body; asserts clean when wrapped in `remember` or top-level hoisted. Verify **RED**.
- [ ] Task 6.4: **GREEN** — Add `ISSUE_ALLOCATION_IN_COMPOSABLE_BODY` (`id = "AllocationInComposableBody"`, `Severity.WARNING`) to `ComposeDrawPerformanceDetector`. Verify **GREEN**.
- [ ] Task 6.5: **RED** — Add `TestLintTask` tests for `NestedCrossfadeWithAsyncImage` (`Severity.WARNING`): flags `Crossfade` wrapping `AsyncImage`; asserts clean when `AsyncImage` is used directly without an outer `Crossfade`. Verify **RED**.
- [ ] Task 6.6: **GREEN** — Add `ISSUE_NESTED_CROSSFADE_WITH_ASYNC_IMAGE` (`id = "NestedCrossfadeWithAsyncImage"`, `Severity.WARNING`) to `ComposeDrawPerformanceDetector`. Verify **GREEN**.
- [ ] Task 6.7: **RED** — Add `TestLintTask` tests for `EagerProviderLambdaRead` (`Severity.WARNING`): flags invoking a `() -> Float` or `() -> T` parameter directly in a `@Composable` body that also contains a `Canvas` or `drawBehind` call (matching `TvLinearProgressBar`); asserts clean when invoked inside the draw lambda. Verify **RED**.
- [ ] Task 6.8: **GREEN** — Add `ISSUE_EAGER_PROVIDER_LAMBDA_READ` (`id = "EagerProviderLambdaRead"`, `Severity.WARNING`) to `ComposeDrawPerformanceDetector`. Verify **GREEN**.
- [ ] Task 6.9: **REFACTOR** — Extract draw-scope classification helper (`isInsideDrawScope`, `isInsideDrawWithCache`) in `ComposeDrawPerformanceDetector`; re-run tests.

### Verification
```bash
./gradlew :lint-rules:test --tests "us.nineworlds.serenity.lint.ComposeDrawPerformanceDetectorTest.*"
```
Expected: All positive and negative tests for all four `ComposeDrawPerformanceDetector` issues pass.

### [WAIT FOR APPROVAL]

---

## Phase 7: Concurrency and Main-Thread Blocking Rules (Blocking Errors)

### Context
Implements the five deterministic `Severity.ERROR` rules in `ConcurrencyAndAppPerformanceDetector` (ADR §4, Audit Finding 1.7, and ADR-20270101-12 non-Compose findings).

### Tasks
- [ ] Task 7.1: **RED** — Create `lint-rules/src/test/java/us/nineworlds/serenity/lint/ConcurrencyAndAppPerformanceDetectorTest.kt` with `TestLintTask` tests for `RunBlockingInProduction` (`Severity.ERROR`): flags `kotlinx.coroutines.runBlocking` in `src/main` production sources; asserts clean in test sources (`src/test`, `src/androidTest`). Verify **RED**.
- [ ] Task 7.2: **GREEN** — Create `lint-rules/src/main/java/us/nineworlds/serenity/lint/ConcurrencyAndAppPerformanceDetector.kt` implementing `Detector()`, `SourceCodeScanner`, and `GradleScanner`, with `ISSUE_RUN_BLOCKING_IN_PRODUCTION` (`id = "RunBlockingInProduction"`, `Severity.ERROR`). Verify **GREEN**.
- [ ] Task 7.3: **RED** — Add `TestLintTask` tests for `ToothpickInjectInModelClass` (`Severity.ERROR`): flags `Toothpick.inject(...)` inside `core/model/**` and `domain/model/**` classes; asserts clean in Activity and DI classes. Verify **RED**.
- [ ] Task 7.4: **GREEN** — Add `ISSUE_TOOTHPICK_INJECT_IN_MODEL_CLASS` (`id = "ToothpickInjectInModelClass"`, `Severity.ERROR`) to `ConcurrencyAndAppPerformanceDetector`. Verify **GREEN**.
- [ ] Task 7.5: **RED** — Add `TestLintTask` tests for `MediaContainerMappingInViewModel` (`Severity.ERROR`): flags instantiating `*MediaContainer` (`MovieMediaContainer`, `EpisodeMediaContainer`, `SeriesMediaContainer`, `SeasonsMediaContainer`, `MenuMediaContainer`) inside `*ViewModel` classes; asserts clean inside repository classes. Verify **RED**.
- [ ] Task 7.6: **GREEN** — Add `ISSUE_MEDIA_CONTAINER_MAPPING_IN_VIEWMODEL` (`id = "MediaContainerMappingInViewModel"`, `Severity.ERROR`) to `ConcurrencyAndAppPerformanceDetector`. Verify **GREEN**.
- [ ] Task 7.7: **RED** — Add `TestLintTask` tests for `SimpleCacheRootCacheDir` (`Severity.ERROR`): flags `SimpleCache(cacheDir, ...)` when passed `cacheDir` directly; asserts clean when passed `cacheDir.resolve("media_cache")` (`cacheDir.resolve(...)`) or `File(cacheDir, ...)`. Verify **RED**.
- [ ] Task 7.8: **GREEN** — Add `ISSUE_SIMPLE_CACHE_ROOT_CACHE_DIR` (`id = "SimpleCacheRootCacheDir"`, `Severity.ERROR`) to `ConcurrencyAndAppPerformanceDetector`. Verify **GREEN**.
- [ ] Task 7.9: **RED** — Add `TestLintTask` tests for `UnconditionalDebugLogging` (`Severity.ERROR`): flags `Timber.plant(Timber.DebugTree())` and `HttpLoggingInterceptor.Level.BASIC` / `BODY` / `HEADERS` when not guarded by `BuildConfig.DEBUG`; asserts clean when guarded by `if (BuildConfig.DEBUG)`. Verify **RED**.
- [ ] Task 7.10: **GREEN** — Add `ISSUE_UNCONDITIONAL_DEBUG_LOGGING` (`id = "UnconditionalDebugLogging"`, `Severity.ERROR`) to `ConcurrencyAndAppPerformanceDetector`. Verify **GREEN**.
- [ ] Task 7.11: **REFACTOR** — Extract package/path classification helpers (`isTestSource`, `isModelPackage`, `isViewModelClass`) in `ConcurrencyAndAppPerformanceDetector`; re-run tests.

### Verification
```bash
./gradlew :lint-rules:test --tests "us.nineworlds.serenity.lint.ConcurrencyAndAppPerformanceDetectorTest.*"
```
Expected: All positive and negative tests for the five `Severity.ERROR` rules pass.

### [WAIT FOR APPROVAL]

---

## Phase 8: Concurrency Heuristics and Gradle Minify Rules (Advisory Warnings)

### Context
Completes `ConcurrencyAndAppPerformanceDetector` (ADR §4) with the four advisory `Severity.WARNING` rules (`SequentialSuspendInLoop`, `DirectOkHttpClientConstruction`, `UncachedPlatformCodecLookup`, and `ReleaseMinifyDisabled` via `GradleScanner`), ensuring heuristic rules stay at `Severity.WARNING` with full negative `TestLintTask` fixtures.

### Tasks
- [ ] Task 8.1: **RED** — Add `TestLintTask` tests in `ConcurrencyAndAppPerformanceDetectorTest.kt` for `SequentialSuspendInLoop` (`Severity.WARNING`): flags calling a `suspend` repository method inside a `for` or `forEach` loop inside a `*ViewModel` class; asserts clean when parallelized with `coroutineScope`/`async`/`awaitAll` or outside a loop. Verify **RED**.
- [ ] Task 8.2: **GREEN** — Add `ISSUE_SEQUENTIAL_SUSPEND_IN_LOOP` (`id = "SequentialSuspendInLoop"`, `Severity.WARNING`) to `ConcurrencyAndAppPerformanceDetector`. Verify **GREEN**.
- [ ] Task 8.3: **RED** — Add `TestLintTask` tests for `DirectOkHttpClientConstruction` (`Severity.WARNING`): flags `OkHttpClient.Builder().build()` outside `di/` and `injection/modules/`; asserts clean inside `di/` and `injection/modules/`. Verify **RED**.
- [ ] Task 8.4: **GREEN** — Add `ISSUE_DIRECT_OKHTTP_CLIENT_CONSTRUCTION` (`id = "DirectOkHttpClientConstruction"`, `Severity.WARNING`) to `ConcurrencyAndAppPerformanceDetector`. Verify **GREEN**.
- [ ] Task 8.5: **RED** — Add `TestLintTask` tests for `UncachedPlatformCodecLookup` (`Severity.WARNING`): flags `AudioCapabilities.getCapabilities(...)` and `MediaCodecList(...)` outside `Media3PlatformCodecCapabilities`; asserts clean inside `Media3PlatformCodecCapabilities`. Verify **RED**.
- [ ] Task 8.6: **GREEN** — Add `ISSUE_UNCACHED_PLATFORM_CODEC_LOOKUP` (`id = "UncachedPlatformCodecLookup"`, `Severity.WARNING`) to `ConcurrencyAndAppPerformanceDetector`. Verify **GREEN**.
- [ ] Task 8.7: **RED** — Add `TestLintTask` Gradle DSL tests (`kts(...)`) for `ReleaseMinifyDisabled` (`Severity.WARNING`): flags `isMinifyEnabled = false` inside a `release` build type in `build.gradle.kts`; asserts clean when `isMinifyEnabled = true` or inside a `debug` build type. Verify **RED**.
- [ ] Task 8.8: **GREEN** — Add `ISSUE_RELEASE_MINIFY_DISABLED` (`id = "ReleaseMinifyDisabled"`, `Severity.WARNING`, `Scope.GRADLE_FILE_SCOPE`) and `checkDslPropertyAssignment` implementation to `ConcurrencyAndAppPerformanceDetector`. Verify **GREEN**.
- [ ] Task 8.9: **REFACTOR** — Verify `ConcurrencyAndAppPerformanceDetector` uses only stable `UastHandler`, `GradleScanner`, and `LintClient` APIs and keeps all heuristic rules at `Severity.WARNING` while deterministic rules remain `Severity.ERROR`; re-run tests.

### Verification
```bash
./gradlew :lint-rules:test --tests "us.nineworlds.serenity.lint.ConcurrencyAndAppPerformanceDetectorTest.*"
```
Expected: All positive and negative tests for all nine `ConcurrencyAndAppPerformanceDetector` issues pass.

### [WAIT FOR APPROVAL]

---

## Phase 9: Wiring & Integration — Issue Registry Registration and Deduplication

### Context
Wires all 22 new `Issue` definitions into `PreferenceMigrationIssueRegistry` (ADR §5), preserves existing `Vendor` and `CURRENT_API` metadata, audits deduplication against `com.slack.lint.compose:compose-lint-checks:1.6.1` (`libs.compose.lints`) and AndroidX Compose built-in lint checks, and verifies `:serenity-app:lintDebug` (wired via `lintChecks(project(":lint-rules"))` and enforced on staged hunks by `.git/hooks/pre-commit.d/020-lint-violations.py`). This phase is GREEN-only; no new test methods are added.

### Tasks
- [ ] Task 9.1: **Baseline GREEN** — Run `./gradlew :lint-rules:test` before modifying `PreferenceMigrationIssueRegistry.kt` and record the passing count in `memory/phase_manifest.yml`.
- [ ] Task 9.2: **GREEN** — Audit all 22 new `Issue` IDs against `com.slack.lint.compose:compose-lint-checks:1.6.1` and AndroidX Compose built-in lint checks to confirm zero duplicate rules, documenting the audit result in `memory/phase_manifest.yml`.
- [ ] Task 9.3: **GREEN** — Register all 22 new `Issue` definitions from `ComposeLazyPerformanceDetector`, `ComposeRuntimePerformanceDetector`, `ComposeDrawPerformanceDetector`, and `ConcurrencyAndAppPerformanceDetector` in `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt`, preserving existing `Vendor` and `CURRENT_API` metadata. Run `./gradlew :lint-rules:test` and `./gradlew :lint-rules:assemble` — GREEN.
- [ ] Task 9.4: **VERIFY** — Run `./gradlew :serenity-app:lintDebug` and verify the new `:lint-rules` detectors execute via `lintChecks(project(":lint-rules"))` and accurately flag existing `SPEC-001` through `SPEC-004` / `compose-performance-audit.md` findings without duplicate warnings from `com.slack.lint.compose:compose-lint-checks:1.6.1` or false positives on untouched legacy code under `020-lint-violations.py`.

### Verification
```bash
./gradlew :lint-rules:test :lint-rules:assemble :serenity-app:lintDebug
```
Expected: `:lint-rules:test` and `:lint-rules:assemble` pass; `:serenity-app:lintDebug` completes and reports expected findings from the new detectors with zero duplicate warnings.

### [WAIT FOR APPROVAL]

---

## Phase 10: Documentation & Diagram Updates

### Context
Synchronizes project documentation with the newly registered performance lint rules without adding speculative prose.

### Tasks
- [ ] Task 10.1: Update `prompts/plans/adr/ADR-20270101-11-compose-performance-lint-rules.md` Status from `Proposed` to `Accepted` (once implementation is verified).
- [ ] Task 10.2: Add a concise automated-enforcement reference note in `prompts/agents/ui-standards.md` listing the four new `:lint-rules` detectors (`ComposeLazyPerformanceDetector`, `ComposeRuntimePerformanceDetector`, `ComposeDrawPerformanceDetector`, `ConcurrencyAndAppPerformanceDetector`) alongside `.agents/skills/jetpack-compose-performance/SKILL.md`.
- [ ] Task 10.3: Run `./gradlew spotlessApply` on modified `:lint-rules` files and verify formatting is clean.

### Verification
```bash
./gradlew spotlessCheck
```
Expected: Formatting check passes cleanly; ADR status and `prompts/agents/ui-standards.md` accurately reflect the registered detectors.

### [WAIT FOR APPROVAL]

---

## Phase 11: Final Verification & Coverage

### Tasks
- [ ] Task 11.1: Run full `:lint-rules:test` and `:lint-rules:assemble` suites via `studio_gradle_build`; confirm zero failures and record final test count in `memory/phase_manifest.yml`.
- [ ] Task 11.2: Run `./gradlew :serenity-app:lintDebug` and confirm the lint report reflects the 22 new rules accurately with zero duplicate warnings against `com.slack.lint.compose:compose-lint-checks:1.6.1`.
- [ ] Task 11.3: Confirm all 22 issue IDs have both failing audit fixtures and clean compliant negative fixtures in `lint-rules/src/test/java/us/nineworlds/serenity/lint/` (`TestLintTask` suites), that no heuristic rule was elevated to `Severity.ERROR`, and document in `memory/phase_manifest.yml` that Static AST lint complements (and does not replace) runtime benchmarks for state-granularity decisions, `===` object-identity reuse, or P50/P90/P99 frame times.
- [ ] Task 11.4: Validate this spec and ADR coverage:
  `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py prompts/plans/adr-11-compose-performance-lint-rules/adr-11-spec-1-compose-performance-lint-rules.md`
  `python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py prompts/plans/adr-11-compose-performance-lint-rules/memory/adr_requirements.yml prompts/plans/adr-11-compose-performance-lint-rules/adr-11-spec-1-compose-performance-lint-rules.md`
- [ ] Task 11.5: Update `prompts/plans/adr-11-compose-performance-lint-rules/memory/phase_manifest.yml` — set all phases to `COMPLETED` and list all created/modified artifacts.

### Verification
```bash
./gradlew :lint-rules:test :lint-rules:assemble :serenity-app:lintDebug
python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py \
  prompts/plans/adr-11-compose-performance-lint-rules/adr-11-spec-1-compose-performance-lint-rules.md
python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \
  prompts/plans/adr-11-compose-performance-lint-rules/memory/adr_requirements.yml \
  prompts/plans/adr-11-compose-performance-lint-rules/adr-11-spec-1-compose-performance-lint-rules.md
```
Expected: All Gradle tasks pass; both validation scripts exit with code `0`.

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeLazyPerformanceDetector.kt` (NEW)
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeLazyPerformanceDetectorTest.kt` (NEW)
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeRuntimePerformanceDetector.kt` (NEW)
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeRuntimePerformanceDetectorTest.kt` (NEW)
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeDrawPerformanceDetector.kt` (NEW)
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeDrawPerformanceDetectorTest.kt` (NEW)
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/ConcurrencyAndAppPerformanceDetector.kt` (NEW)
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/ConcurrencyAndAppPerformanceDetectorTest.kt` (NEW)
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt` (MODIFIED)
- `prompts/plans/adr/ADR-20270101-11-compose-performance-lint-rules.md` (MODIFIED — status update)
- `prompts/agents/ui-standards.md` (MODIFIED — lint rule reference)
- `prompts/plans/adr-11-compose-performance-lint-rules/memory/phase_manifest.yml` (NEW — phase tracking)

---

## TDD Behavior Inventory (Execution Order)

All 23 behaviors driven in strict vertical-slice order. Do NOT write behavior N+1 until N is GREEN.

| # | Behavior | Phase |
|---|----------|-------|
| 1 | `LazyListMissingKeyOrContentType` (`Severity.ERROR`): flags `items`/`itemsIndexed` in lazy scopes missing `key` or `contentType` | 2 |
| 2 | `LazyListMissingKeyOrContentType`: clean when both `key` and `contentType` are provided; excludes non-lazy `Column`/`Row` | 2 |
| 3 | `LazyListIndexKey` (`Severity.ERROR`): flags `itemsIndexed` key lambdas referencing `index` (bare, Elvis, `$index`); clean on stable ID | 3 |
| 4 | `CompositionLocalInLazyItem` (`Severity.WARNING`): flags `LocalContext.current`, `LocalInspectionMode.current`, `colorResource` inside lazy item lambdas; clean when hoisted | 3 |
| 5 | `InlineColorSchemeInComposable` (`Severity.ERROR`): flags `tvDarkColorScheme()`, `darkColorScheme()`, `lightColorScheme()` inside `@Composable`; clean when hoisted or remembered | 4 |
| 6 | `InlineImageRequestInComposable` (`Severity.ERROR`): flags `ImageRequest.Builder(LocalContext.current)` inside `@Composable`; clean on `model = url` | 4 |
| 7 | `NonSuspendingLaunchedEffect` (`Severity.ERROR`): flags `LaunchedEffect` with zero `suspend` calls; clean with `suspend` call or keyed `SideEffect` | 4 |
| 8 | `SnapshotStateInRememberKey` (`Severity.ERROR`): flags `remember(key1, ...) { computedStateOf { ... } }` and `derivedStateOf` reading `.value` in `remember` key; clean on state-holder key | 4 |
| 9 | `ProhibitedComposeApis` (`Severity.ERROR`): flags `Modifier.composed`, `Modifier.onGloballyPositioned`, `Handler.postDelayed`, `TimerTask`, `SimpleDateFormat`, `PackageManager.getPackageInfo` in `@Composable`; clean on alternatives | 5 |
| 10 | `MultipleSetContentCalls` (`Severity.ERROR`): flags `setContent` in `Activity` methods other than `onCreate`; clean inside `onCreate` | 5 |
| 11 | `AllocationInDrawScope` (`Severity.ERROR`): flags `Stroke`, `Paint`, `Path`, `Brush.verticalGradient` in `Canvas`/`drawBehind`/`drawWithContent`; clean in `drawWithCache` or hoisted | 6 |
| 12 | `AllocationInComposableBody` (`Severity.WARNING`): flags unhoisted `Brush.verticalGradient` and `.chunked` in `@Composable` body; clean when remembered or hoisted | 6 |
| 13 | `NestedCrossfadeWithAsyncImage` (`Severity.WARNING`): flags `Crossfade` wrapping `AsyncImage`; clean without outer `Crossfade` | 6 |
| 14 | `EagerProviderLambdaRead` (`Severity.WARNING`): flags invoking `() -> Float` / `() -> T` in `@Composable` body containing `Canvas`/`drawBehind`; clean when read inside draw lambda | 6 |
| 15 | `RunBlockingInProduction` (`Severity.ERROR`): flags `kotlinx.coroutines.runBlocking` in `src/main`; excludes `src/test` and `src/androidTest` | 7 |
| 16 | `ToothpickInjectInModelClass` (`Severity.ERROR`): flags `Toothpick.inject(...)` in `core/model/**` or `domain/model/**`; clean in Activity/DI | 7 |
| 17 | `MediaContainerMappingInViewModel` (`Severity.ERROR`): flags instantiating `MovieMediaContainer`, `EpisodeMediaContainer`, `SeriesMediaContainer`, `SeasonsMediaContainer`, `MenuMediaContainer` in `*ViewModel`; clean in repositories | 7 |
| 18 | `SimpleCacheRootCacheDir` (`Severity.ERROR`): flags `SimpleCache(cacheDir, ...)` passed `cacheDir` directly; clean on `cacheDir.resolve(...)` or `File(cacheDir, ...)` | 7 |
| 19 | `UnconditionalDebugLogging` (`Severity.ERROR`): flags `Timber.plant(Timber.DebugTree())` and `HttpLoggingInterceptor.Level.BASIC`/`BODY`/`HEADERS` unguarded by `BuildConfig.DEBUG`; clean when guarded | 7 |
| 20 | `SequentialSuspendInLoop` (`Severity.WARNING`): flags `suspend` repository call in `for`/`forEach` inside `*ViewModel`; clean when parallelized | 8 |
| 21 | `DirectOkHttpClientConstruction` (`Severity.WARNING`): flags `OkHttpClient.Builder().build()` outside `di/` and `injection/modules/`; clean inside DI modules | 8 |
| 22 | `UncachedPlatformCodecLookup` (`Severity.WARNING`): flags `AudioCapabilities.getCapabilities(...)` and `MediaCodecList(...)` outside `Media3PlatformCodecCapabilities`; clean inside it | 8 |
| 23 | `ReleaseMinifyDisabled` (`Severity.WARNING`): flags `isMinifyEnabled = false` in `release` build type in `build.gradle.kts`; clean when `true` or in `debug` | 8 |

---

## Discovery & Learning Log
- [ ] Discovery 1.1: `:lint-rules` uses `src/main/java` and `src/test/java` source roots (not `src/main/kotlin`), and registers detectors in `PreferenceMigrationIssueRegistry` via `Lint-Registry-v2` manifest attribute.
- [ ] Discovery 1.2: `CleanArchitectureDetectorTest` and `PackageArchitectureDetectorTest` use `TestLintTask.lint().files(...).testModes(TestMode.DEFAULT).allowMissingSdk().allowCompilationErrors().issues(...).run()` — follow this exact pattern for all four new test suites.
- [ ] Additional discoveries during execution will be recorded here with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Confirm `.git/hooks/pre-commit.d/020-lint-violations.py` blocks a test staged hunk containing a `Severity.ERROR` violation (such as `runBlocking` in `src/main`) and passes with advisory output on a `Severity.WARNING` violation.
- [ ] Review `:serenity-app:lintDebug` output to verify flagged audit findings align with ADR-08, ADR-09, ADR-10, and ADR-12 remediation plans.
