# ADR-20270101-11-compose-performance-lint-rules

> Source audit: `todo/compose-performance-audit.md`, `.agents/skills/jetpack-compose-performance/SKILL.md`, and `.git/hooks/pre-commit.d/020-lint-violations.py`.
> Companion ADRs: ADR-20270101-08 (release optimization and Baseline Profiles), ADR-20270101-09 (image loading and graphics pipeline), ADR-20270101-10 (state, recomposition, and lazy layout architecture), ADR-20270101-12 (async data loading and non-Compose performance).

## Status
Accepted

## Context
During the Compose + MVI migration (`SPEC-001` through `SPEC-004`), 36 Compose performance defects and several non-Compose main-thread blocking defects landed in `:serenity-app` even though `.agents/skills/jetpack-compose-performance/SKILL.md` existed in the repository. Agent skills function as advisory prompts that an LLM can overlook or under-prioritize when focused on making JVM unit tests pass. By contrast, custom Android Lint detectors in `:lint-rules` are wired into `:serenity-app` via `lintChecks(project(":lint-rules"))` and enforced automatically on staged hunks at commit time by `.git/hooks/pre-commit.d/020-lint-violations.py` (blocking any `Severity.ERROR` finding) and in CI (`lintDebug`). Codifying the statically detectable rules from `jetpack-compose-performance` and the non-Compose concurrency audit into `:lint-rules` replaces advisory guidance with a mechanical gate.

## Analysis findings
| Metric | Value |
|--------|-------|
| File(s) | `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt`, new detectors in `lint-rules/src/main/java/us/nineworlds/serenity/lint/`, tests in `lint-rules/src/test/` |
| Existing lint coverage | `com.slack.lint.compose:compose-lint-checks:1.6.1` (`libs.compose.lints`) and AndroidX Compose built-in lint checks |
| Enforcement gate | `.git/hooks/pre-commit.d/020-lint-violations.py` blocks `Severity.ERROR` on staged hunks; `Severity.WARNING` is advisory |
| Testability | Pure JVM via Android Lint `TestLintTask` (`lint().files(...).issues(...).run()`) |

**Key issues:**
- Skills alone did not prevent missing lazy `key`/`contentType`, index-based keys, unhoisted `tvDarkColorScheme()`, inline `ImageRequest.Builder(LocalContext.current)`, non-suspending `LaunchedEffect`, per-frame `Stroke` allocations, repeated `setContent`, or `runBlocking` in production code.
- `com.slack.lint.compose:compose-lint-checks:1.6.1` covers general Compose API hygiene (`ModifierParameter`, `RememberReturnType`, `UnrememberedMutableState`) but does not enforce Serenity's TV performance guardrails (lazy keys/contentTypes, Compose 1.13 `computedStateOf` and keyed `SideEffect`, Coil `model = url`, draw-scope allocations, or `runBlocking`).
- Static AST lint cannot replace runtime benchmarks for state-granularity decisions, `===` object-identity reuse, or P50/P90/P99 frame times.

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why this order |
|---|-------|---------------|----------|----------------|
| 1 | `ComposeLazyPerformanceDetector` (lazy keys, index keys, contentType, lazy `CompositionLocal`s) | Lint / UAST | P1 | Stops the highest-frequency scroll-jank regressions across all TV lists and grids |
| 2 | `ComposeRuntimePerformanceDetector` (`TvTheme` color scheme, `ImageRequest.Builder`, non-suspending `LaunchedEffect`, `computedStateOf` keys, prohibited APIs, multiple `setContent`) | Lint / UAST | P1 | Blocks whole-tree recomposition, main-thread IPC, and coroutine/slot misuse at commit time |
| 3 | `ComposeDrawPerformanceDetector` (draw-scope allocations, composable-body allocations, nested crossfades, eager provider lambdas) | Lint / UAST | P1 | Enforces draw-phase deferral and prevents 60 Hz allocation loops |
| 4 | `ConcurrencyAndAppPerformanceDetector` (`runBlocking`, per-item DI in models, `MediaContainer` in ViewModels, root `cacheDir` `SimpleCache`, unguarded debug logging, sequential `suspend` loops, `OkHttpClient`, uncached codec IPC, `isMinifyEnabled = false`) | Lint / UAST + Gradle | P2 | Prevents non-Compose main-thread stalls, network waterfalls, cache collisions, and release logging |
| 5 | Register all issues in `PreferenceMigrationIssueRegistry` and deduplicate against `libs.compose.lints` | Lint / Registry | P2 | Activates the full suite in pre-commit (`020-lint-violations.py`) and CI without duplicate warnings |

## Extraction details

### 1. `ComposeLazyPerformanceDetector` (P1)
**Covers:** Audit Findings 1.3, 2.16, 3.3, and 3.4.
Implement a UAST `Detector` scanning `LazyColumn`, `LazyRow`, `LazyVerticalGrid`, and `LazyHorizontalGrid` scopes:
- `LazyListMissingKeyOrContentType` (`Severity.ERROR`): flags `items(...)` and `itemsIndexed(...)` calls that omit either the `key` or `contentType` named/positional parameter. Non-lazy `Column` and `Row` loops are excluded.
- `LazyListIndexKey` (`Severity.ERROR`): flags `itemsIndexed` `key = { index, ... -> ... }` lambdas where the index parameter is referenced anywhere in the key expression (covering bare `index`, `id ?: index`, and string templates containing `$index`).
- `CompositionLocalInLazyItem` (`Severity.WARNING`): flags reads of `LocalContext.current`, `LocalInspectionMode.current`, or `colorResource(...)` inside lazy item lambdas so callers hoist them to the parent container.

### 2. `ComposeRuntimePerformanceDetector` (P1)
**Covers:** Audit Findings 1.1, 1.5, 2.15, 3.9, 3.10, 5.1, and Skill Categories 1, 2, 5, and 7.
Implement a UAST `Detector` scanning `@Composable` functions and `ComponentActivity` subclasses:
- `InlineColorSchemeInComposable` (`Severity.ERROR`): flags calls to `tvDarkColorScheme()`, `darkColorScheme()`, or `lightColorScheme()` inside a `@Composable` function body unless hoisted to a top-level `val` (or explicitly remembered).
- `InlineImageRequestInComposable` (`Severity.ERROR`): flags `ImageRequest.Builder(LocalContext.current)` inside `@Composable` functions, directing callers to pass `model = url` and rely on `SerenityApplication`'s `ImageLoaderFactory` and URL `Interceptor`.
- `NonSuspendingLaunchedEffect` (`Severity.ERROR`): flags `LaunchedEffect(...) { ... }` blocks whose resolved lambda body contains zero `suspend` calls, directing callers to Compose 1.13 keyed `SideEffect(keys)`.
- `SnapshotStateInRememberKey` (`Severity.ERROR`): flags `remember(key1, ...) { computedStateOf { ... } }` and `remember(key1, ...) { derivedStateOf { ... } }` when a `remember` key reads `.value` or a snapshot state property instead of passing the state-holder instance.
- `ProhibitedComposeApis` (`Severity.ERROR`): flags `Modifier.composed`, `Modifier.onGloballyPositioned`, `Handler.postDelayed`, `TimerTask`, `SimpleDateFormat(...)`, and `PackageManager.getPackageInfo(...)` inside `@Composable` functions.
- `MultipleSetContentCalls` (`Severity.ERROR`): flags `setContent { ... }` calls inside `Activity` methods other than `onCreate`.

### 3. `ComposeDrawPerformanceDetector` (P1)
**Covers:** Audit Findings 2.11, 2.12, 3.8, 3.11, and Skill Category 6.
Implement a UAST `Detector` scanning draw scopes and `@Composable` bodies:
- `AllocationInDrawScope` (`Severity.ERROR`): flags constructing `Stroke(...)`, `Paint(...)`, `Path()`, or `Brush.verticalGradient(...)` directly inside `Canvas { ... }`, `drawBehind { ... }`, or `drawWithContent { ... }` (outside `drawWithCache`).
- `AllocationInComposableBody` (`Severity.WARNING`): flags unhoisted `Brush.verticalGradient(...)` or `.chunked(...)` calls directly inside a `@Composable` body without `remember` or top-level hoisting.
- `NestedCrossfadeWithAsyncImage` (`Severity.WARNING`): flags `Crossfade` wrapping `AsyncImage` to prevent double full-screen texture compositing.
- `EagerProviderLambdaRead` (`Severity.WARNING`): flags invoking a `() -> Float` or `() -> T` parameter in a `@Composable` body that also contains a `Canvas` or `drawBehind` call, catching broken draw-phase deferral like `TvLinearProgressBar`.

### 4. `ConcurrencyAndAppPerformanceDetector` (P2)
**Covers:** Audit Finding 1.7 and ADR-20270101-12 non-Compose findings (`VideoDetailsViewModel`, `BrowseViewModel`, `TvSettingsViewModel`, `PlaybackViewModel`, `SettingsRepository`, `DataStorePreferencesRepository`, `MovieMediaContainer`, `EpisodeMediaContainer`, `MenuMediaContainer`, `AbstractVideoContentInfo`, `PlatformCodecCapabilities`, `SerenityApplication`, `TimberLogger`, `EmbyAPIClient`, `MediaCodecInfoUtil`).
Implement a UAST + Gradle `Detector` that catches both existing violations and new regressions:
- `RunBlockingInProduction` (`Severity.ERROR`): flags `kotlinx.coroutines.runBlocking` in `src/main` production sources (test sources excluded), catching `SettingsRepository`, `DataStorePreferencesRepository`, `MovieMediaContainer`, and `EpisodeMediaContainer`.
- `ToothpickInjectInModelClass` (`Severity.ERROR`): flags `Toothpick.inject(...)` inside `core/model/**` or `domain/model/**` classes, catching per-item DI in `AbstractVideoContentInfo` and `AbstractMediaContainer`.
- `MediaContainerMappingInViewModel` (`Severity.ERROR`): flags instantiating `*MediaContainer` (`MovieMediaContainer`, `EpisodeMediaContainer`, `SeriesMediaContainer`, `SeasonsMediaContainer`, `MenuMediaContainer`) inside `*ViewModel` classes so mapping always runs inside repositories off the main thread.
- `SimpleCacheRootCacheDir` (`Severity.ERROR`): flags `SimpleCache(cacheDir, ...)` when passed `cacheDir` directly instead of a dedicated subdirectory (`cacheDir.resolve(...)` or `File(cacheDir, ...)`).
- `UnconditionalDebugLogging` (`Severity.ERROR`): flags `Timber.plant(Timber.DebugTree())` or `HttpLoggingInterceptor.Level.BASIC`/`BODY`/`HEADERS` when not guarded by `BuildConfig.DEBUG`.
- `SequentialSuspendInLoop` (`Severity.WARNING`): flags calling a `suspend` repository method inside a `for` or `forEach` loop inside a `*ViewModel` class, catching `VideoDetailsViewModel`'s season loop and `BrowseViewModel`'s category loop.
- `DirectOkHttpClientConstruction` (`Severity.WARNING`): flags `OkHttpClient.Builder().build()` outside DI modules (`di/` or `injection/modules/`), preventing duplicate connection and thread pools.
- `UncachedPlatformCodecLookup` (`Severity.WARNING`): flags `AudioCapabilities.getCapabilities(...)` or `MediaCodecList(...)` calls outside `Media3PlatformCodecCapabilities`, preventing repeated platform IPC.
- `ReleaseMinifyDisabled` (`Severity.WARNING`, `GradleDetector`): flags `isMinifyEnabled = false` inside a `release` build type in `build.gradle.kts`.

### 5. Issue registry integration and deduplication (P2)
Register all new `Issue` definitions in `PreferenceMigrationIssueRegistry` (keeping the existing `Vendor` and `CURRENT_API` metadata). Audit each new issue against `com.slack.lint.compose:compose-lint-checks:1.6.1` and AndroidX Compose built-in lint checks before enabling so no check duplicates an existing rule. Because `020-lint-violations.py` only blocks staged hunks intersecting `Severity.ERROR` lines, enabling these rules will not break untouched legacy files while immediately blocking regressions in new or modified code.

## Mandatory skills and skill consideration
- **Mandatory, `tdd` (all extractions).** Enforces red-green-refactor `TestLintTask` unit tests (positive violations, negative compliant cases, and edge cases) for every detector before implementation.
- **Mandatory, `jetpack-compose-performance` (all extractions).** Authoritative reference for the exact compliant patterns, scope guards, and false-positive exclusions encoded into each detector.
- **Mandatory, `codebase-design` (Extractions 1 through 4).** Keeps each detector cohesive around one AST concern with low false-positive rates and clear remediation messages.
- **Mandatory, `code-reviewer` (pre-commit and final review).** Verifies detector accuracy, zero overlap with `libs.compose.lints`, and clean `./gradlew :lint-rules:test` and `:serenity-app:lintDebug` execution.

## Consequences
**Enables:**
- Mechanical enforcement of high-impact `jetpack-compose-performance` rules at commit time (`020-lint-violations.py`) and in CI (`lintDebug`), independent of whether an LLM remembers or follows the skill.
- Incremental adoption without a flag-day rewrite, because the pre-commit gate only blocks staged hunks on `Severity.ERROR`.
- Fast JVM feedback (`:lint-rules:test`) validating every rule with positive and negative Kotlin fixtures.

**Risks:**
- False positives on `Severity.ERROR` rules could block valid commits and tempt workarounds. Mitigation: keep heuristic rules at `Severity.WARNING`, require negative test fixtures for every legitimate exception in `TestLintTask`, and restrict `Severity.ERROR` to deterministic AST patterns.
- UAST/Kotlin analysis changes across AGP or Kotlin upgrades can break custom detectors. Mitigation: keep detector logic on stable `UastHandler` and `LintClient` APIs already used by `CleanArchitectureDetector` and `PackageArchitectureDetector`, and run `:lint-rules:test` in CI.

## Alternatives considered
- **Rely on the `jetpack-compose-performance` skill and code-review checklists alone.** Rejected: proven insufficient during `SPEC-001` through `SPEC-004`, where 36 Compose performance issues and `VideoDetailsViewModel`'s sequential network waterfall slipped through unit-test-only gates.
- **Adopt Detekt with custom AST rules instead of Android Lint.** Rejected: `AGENTS.md` explicitly retires Detekt in favor of Android Lint (`:lint-rules` plus `com.android.lint`), and the pre-commit gate (`020-lint-violations.py`) is already wired directly to Android Lint XML reports.
- **Enforce all rules (including heuristics like `CompositionLocalInLazyItem` and `SequentialSuspendInLoop`) as `Severity.ERROR`.** Rejected: legitimate exceptions exist (such as small bounded loops or intentional sequential dependencies); making heuristics blocking would create noisy `@Suppress` churn instead of signal.

## Testing strategy
Write pure-JVM Android Lint `TestLintTask` suites in `lint-rules/src/test/` covering every new issue ID with both failing fixtures (matching the real patterns from `compose-performance-audit.md` and ADR-20270101-12) and clean compliant fixtures (verifying zero false positives on non-lazy `Column`/`Row`, `drawWithCache`, keyed `SideEffect`, `model = url`, `BuildConfig.DEBUG`-guarded logging, `cacheDir.resolve("media_cache")`, and test-only `runBlocking`). Run `./gradlew :lint-rules:test` and `./gradlew :serenity-app:lintDebug` to confirm the new detectors flag existing audit findings accurately before ADR-08, ADR-09, ADR-10, and ADR-12 remediations clear them.
