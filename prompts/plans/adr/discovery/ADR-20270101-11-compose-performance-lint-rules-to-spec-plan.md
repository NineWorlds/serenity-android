# ADR-20270101-11-compose-performance-lint-rules -> Spec Plan

**Source ADR:** `prompts/plans/adr/ADR-20270101-11-compose-performance-lint-rules.md`
**Constraint:** Every new lint detector must run as pure JVM Android Lint `TestLintTask` unit tests with zero false positives on compliant patterns, must not duplicate `com.slack.lint.compose:compose-lint-checks:1.6.1` (`libs.compose.lints`) or AndroidX Compose built-in lint checks, and must leave `./gradlew :lint-rules:test`, `./gradlew :lint-rules:assemble`, and `./gradlew :serenity-app:lintDebug` green without breaking untouched legacy files under `.git/hooks/pre-commit.d/020-lint-violations.py`.
**Pattern:** Single-spec vertical-slice TDD inside `:lint-rules` (four cohesive UAST/Gradle detectors followed by registry wiring and deduplication verification).

## Core Principle

This ADR is implemented as one self-contained TDD spec in `:lint-rules` because all four detectors share the same `TestLintTask` test harness, the same `UastHandler` / `GradleDetector` APIs, and a single registration point in `PreferenceMigrationIssueRegistry`. At the close of the spec, all 22 issue IDs are implemented, tested with positive violation fixtures and negative compliant fixtures, registered in `PreferenceMigrationIssueRegistry`, deduplicated against `libs.compose.lints`, and verified end-to-end with `:lint-rules:test` and `:serenity-app:lintDebug`. Only deterministic AST patterns use `Severity.ERROR` (commit-blocking on staged hunks), while heuristic rules use `Severity.WARNING` (advisory) to prevent false-positive `@Suppress` churn.

## Spec Breakdown

## Spec 1: Compose and App Performance Lint Rules

**ADR Phases / Sections:** Extraction 1 (`ComposeLazyPerformanceDetector`, P1), Extraction 2 (`ComposeRuntimePerformanceDetector`, P1), Extraction 3 (`ComposeDrawPerformanceDetector`, P1), Extraction 4 (`ConcurrencyAndAppPerformanceDetector`, P2), Extraction 5 (`PreferenceMigrationIssueRegistry` integration and deduplication, P2), Consequences, and Testing Strategy.
**Exit Criterion:** All four new detector classes (`ComposeLazyPerformanceDetector`, `ComposeRuntimePerformanceDetector`, `ComposeDrawPerformanceDetector`, `ConcurrencyAndAppPerformanceDetector`) and their corresponding `TestLintTask` unit test suites exist under `lint-rules/src/main/java/us/nineworlds/serenity/lint/` and `lint-rules/src/test/java/us/nineworlds/serenity/lint/`; all 22 issues are registered in `PreferenceMigrationIssueRegistry` with zero overlap against `com.slack.lint.compose:compose-lint-checks:1.6.1` or AndroidX Compose built-in lint checks; `./gradlew :lint-rules:test`, `./gradlew :lint-rules:assemble`, and `./gradlew :serenity-app:lintDebug` succeed with the new detectors accurately flagging existing audit findings.

### Rule

Every issue ID is driven through strict vertical RED -> GREEN -> REFACTOR `TestLintTask` cycles covering both failing audit fixtures and clean compliant fixtures before wiring into `PreferenceMigrationIssueRegistry`.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| `ComposeLazyPerformanceDetector` + `ComposeLazyPerformanceDetectorTest` (`LazyListMissingKeyOrContentType`, `LazyListIndexKey`, `CompositionLocalInLazyItem`) | Enforces lazy list/grid key, contentType, and `CompositionLocal` hoisting rules (P1, Audit Findings 1.3, 2.16, 3.3, 3.4) |
| `ComposeRuntimePerformanceDetector` + `ComposeRuntimePerformanceDetectorTest` (`InlineColorSchemeInComposable`, `InlineImageRequestInComposable`, `NonSuspendingLaunchedEffect`, `SnapshotStateInRememberKey`, `ProhibitedComposeApis`, `MultipleSetContentCalls`) | Blocks whole-tree recomposition, inline Coil requests, non-suspending `LaunchedEffect`, snapshot state in `remember` keys, prohibited Compose APIs, and repeated `setContent` (P1, Audit Findings 1.1, 1.5, 2.15, 3.9, 3.10, 5.1, Skill Categories 1, 2, 5, 7) |
| `ComposeDrawPerformanceDetector` + `ComposeDrawPerformanceDetectorTest` (`AllocationInDrawScope`, `AllocationInComposableBody`, `NestedCrossfadeWithAsyncImage`, `EagerProviderLambdaRead`) | Enforces draw-phase deferral and stops 60 Hz draw-scope and composable-body allocations (P1, Audit Findings 2.11, 2.12, 3.8, 3.11, Skill Category 6) |
| `ConcurrencyAndAppPerformanceDetector` + `ConcurrencyAndAppPerformanceDetectorTest` (`RunBlockingInProduction`, `ToothpickInjectInModelClass`, `MediaContainerMappingInViewModel`, `SimpleCacheRootCacheDir`, `UnconditionalDebugLogging`, `SequentialSuspendInLoop`, `DirectOkHttpClientConstruction`, `UncachedPlatformCodecLookup`, `ReleaseMinifyDisabled`) | Catches non-Compose main-thread blocking, per-item DI in models, ViewModel mapping, root `cacheDir` collisions, unguarded debug logging, sequential `suspend` loops, direct `OkHttpClient` construction, uncached codec IPC, and disabled release minification (P2, Audit Finding 1.7 and ADR-20270101-12) |
| `PreferenceMigrationIssueRegistry` registration and deduplication audit against `libs.compose.lints` and AndroidX Compose built-in lint checks | Activates all 22 issues in pre-commit (`020-lint-violations.py`) and CI (`lintDebug`) in one atomic wiring phase with zero duplicate warnings |

### Why It Is Safe

All four detectors are additive classes in `:lint-rules` and do not alter any existing detector or `:serenity-app` production code. Because `.git/hooks/pre-commit.d/020-lint-violations.py` only blocks staged hunks that intersect `Severity.ERROR` findings, registering the new issues will not break untouched legacy files while immediately blocking regressions in new or modified code. Rollback is reverting the single spec's commits in `:lint-rules`.

### TDD Anchors

- **Baseline GREEN:** `./gradlew :lint-rules:test` passes and records the baseline test count before adding any new detector or test file.
- **Lazy list missing key/contentType (`LazyListMissingKeyOrContentType`, `Severity.ERROR`):** Flags `items(...)` and `itemsIndexed(...)` inside `LazyColumn`, `LazyRow`, `LazyVerticalGrid`, and `LazyHorizontalGrid` when either `key` or `contentType` is omitted; passes when both are provided and excludes non-lazy `Column` and `Row` loops.
- **Lazy list index key (`LazyListIndexKey`, `Severity.ERROR`):** Flags `itemsIndexed` `key = { index, ... -> ... }` when the index parameter appears anywhere in the key expression (bare `index`, `id ?: index`, string templates with `$index`); passes when the key depends only on a stable item ID.
- **CompositionLocal in lazy item (`CompositionLocalInLazyItem`, `Severity.WARNING`):** Flags `LocalContext.current`, `LocalInspectionMode.current`, and `colorResource(...)` reads inside lazy item lambdas; passes when hoisted outside the lazy scope.
- **Inline color scheme (`InlineColorSchemeInComposable`, `Severity.ERROR`):** Flags `tvDarkColorScheme()`, `darkColorScheme()`, and `lightColorScheme()` inside `@Composable` bodies; passes when hoisted to a top-level `val` or wrapped in `remember`.
- **Inline Coil ImageRequest (`InlineImageRequestInComposable`, `Severity.ERROR`):** Flags `ImageRequest.Builder(LocalContext.current)` inside `@Composable` functions; passes when using `model = url`.
- **Non-suspending LaunchedEffect (`NonSuspendingLaunchedEffect`, `Severity.ERROR`):** Flags `LaunchedEffect(...) { ... }` with zero `suspend` calls in the lambda body; passes when a `suspend` call is present or when using keyed `SideEffect(keys)`.
- **Snapshot state in remember key (`SnapshotStateInRememberKey`, `Severity.ERROR`):** Flags `remember(key1, ...) { computedStateOf { ... } }` and `remember(key1, ...) { derivedStateOf { ... } }` when a `remember` key reads `.value` or a snapshot state property; passes when passing the state-holder instance directly.
- **Prohibited Compose APIs (`ProhibitedComposeApis`, `Severity.ERROR`):** Flags `Modifier.composed`, `Modifier.onGloballyPositioned`, `Handler.postDelayed`, `TimerTask`, `SimpleDateFormat(...)`, and `PackageManager.getPackageInfo(...)` inside `@Composable` functions; passes on compliant alternatives.
- **Multiple setContent calls (`MultipleSetContentCalls`, `Severity.ERROR`):** Flags `setContent { ... }` inside `Activity` methods other than `onCreate`; passes inside `onCreate`.
- **Allocation in draw scope (`AllocationInDrawScope`, `Severity.ERROR`):** Flags `Stroke(...)`, `Paint(...)`, `Path()`, and `Brush.verticalGradient(...)` directly inside `Canvas { ... }`, `drawBehind { ... }`, or `drawWithContent { ... }`; passes when cached inside `drawWithCache` or hoisted.
- **Allocation in composable body (`AllocationInComposableBody`, `Severity.WARNING`):** Flags unhoisted `Brush.verticalGradient(...)` and `.chunked(...)` directly inside `@Composable` bodies; passes when wrapped in `remember` or top-level hoisted.
- **Nested Crossfade with AsyncImage (`NestedCrossfadeWithAsyncImage`, `Severity.WARNING`):** Flags `Crossfade` wrapping `AsyncImage`; passes when `AsyncImage` uses Coil crossfade directly without an outer `Crossfade`.
- **Eager provider lambda read (`EagerProviderLambdaRead`, `Severity.WARNING`):** Flags invoking a `() -> Float` or `() -> T` parameter directly in a `@Composable` body that also contains a `Canvas` or `drawBehind` call; passes when invoked inside the draw lambda.
- **runBlocking in production (`RunBlockingInProduction`, `Severity.ERROR`):** Flags `kotlinx.coroutines.runBlocking` in `src/main` sources; excludes test sources (`src/test`, `src/androidTest`).
- **Toothpick inject in model (`ToothpickInjectInModelClass`, `Severity.ERROR`):** Flags `Toothpick.inject(...)` inside `core/model/**` or `domain/model/**` classes; passes in Activity/DI layers.
- **MediaContainer mapping in ViewModel (`MediaContainerMappingInViewModel`, `Severity.ERROR`):** Flags instantiating `MovieMediaContainer`, `EpisodeMediaContainer`, `SeriesMediaContainer`, `SeasonsMediaContainer`, and `MenuMediaContainer` inside `*ViewModel` classes; passes inside repository classes.
- **SimpleCache root cacheDir (`SimpleCacheRootCacheDir`, `Severity.ERROR`):** Flags `SimpleCache(cacheDir, ...)` when passed `cacheDir` directly; passes when passed `cacheDir.resolve("media_cache")` or `File(cacheDir, ...)`.
- **Unconditional debug logging (`UnconditionalDebugLogging`, `Severity.ERROR`):** Flags `Timber.plant(Timber.DebugTree())` and `HttpLoggingInterceptor.Level.BASIC` / `BODY` / `HEADERS` when not guarded by `BuildConfig.DEBUG`; passes when guarded by `if (BuildConfig.DEBUG)`.
- **Sequential suspend in loop (`SequentialSuspendInLoop`, `Severity.WARNING`):** Flags calling a `suspend` repository method inside a `for` or `forEach` loop inside a `*ViewModel` class; passes when parallelized with `coroutineScope` / `async` / `awaitAll`.
- **Direct OkHttpClient construction (`DirectOkHttpClientConstruction`, `Severity.WARNING`):** Flags `OkHttpClient.Builder().build()` outside `di/` and `injection/modules/`; passes inside DI modules.
- **Uncached platform codec lookup (`UncachedPlatformCodecLookup`, `Severity.WARNING`):** Flags `AudioCapabilities.getCapabilities(...)` and `MediaCodecList(...)` outside `Media3PlatformCodecCapabilities`; passes inside `Media3PlatformCodecCapabilities`.
- **Release minify disabled (`ReleaseMinifyDisabled`, `Severity.WARNING`, `GradleDetector`):** Flags `isMinifyEnabled = false` inside a `release` build type in `build.gradle.kts`; passes when `isMinifyEnabled = true` or in `debug` build type.
- **Registry wiring and deduplication:** All 22 issues registered in `PreferenceMigrationIssueRegistry` (preserving `Vendor` and `CURRENT_API`), verified to have zero duplication with `com.slack.lint.compose:compose-lint-checks:1.6.1` and AndroidX Compose built-in lint checks, and verified via `./gradlew :lint-rules:test` and `./gradlew :serenity-app:lintDebug`.

## Dependency Chain

```
Spec 1: Compose and App Performance Lint Rules (:lint-rules)
  ├── Phase 2-3: ComposeLazyPerformanceDetector (3 issues)
  ├── Phase 4-5: ComposeRuntimePerformanceDetector (6 issues)
  ├── Phase 6:   ComposeDrawPerformanceDetector (4 issues)
  ├── Phase 7-8: ConcurrencyAndAppPerformanceDetector (9 issues)
  └── Phase 9:   PreferenceMigrationIssueRegistry Wiring + Deduplication
         │
         └──► Downstream (out of scope here): ADR-08, ADR-09, ADR-10, ADR-12
              remediations clear the flagged audit findings in :serenity-app
```

## Non-Negotiable Rules Across All Specs

1. **Baseline GREEN first:** Phase 1 runs `./gradlew :lint-rules:test` and records the baseline test count before any code changes.
2. **Strict vertical TDD:** Every issue ID is driven one RED -> GREEN -> REFACTOR cycle at a time using pure-JVM `TestLintTask` (`lint().files(...).issues(...).run()`). Horizontal slicing is prohibited.
3. **Deterministic errors vs. heuristic warnings:** Keep `Severity.ERROR` strictly on deterministic AST patterns and `Severity.WARNING` on heuristic checks so `020-lint-violations.py` does not cause false-positive commit blocks.
4. **Negative fixtures mandatory:** Every issue ID must have at least one compliant negative fixture proving zero false positives on legitimate patterns.
5. **No duplicate checks:** Audit every new issue against `com.slack.lint.compose:compose-lint-checks:1.6.1` (`libs.compose.lints`) and AndroidX Compose built-in lint checks before enabling in `PreferenceMigrationIssueRegistry`.
6. **Stable Lint APIs:** Build all detectors on stable `UastHandler`, `GradleDetector`, and `LintClient` APIs already used in `CleanArchitectureDetector` and `PackageArchitectureDetector`.
7. **Working build at close:** `./gradlew :lint-rules:test`, `./gradlew :lint-rules:assemble`, and `./gradlew :serenity-app:lintDebug` pass at spec completion.
