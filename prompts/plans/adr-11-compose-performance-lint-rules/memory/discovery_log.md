# ADR-11 Spec 1 — Discovery & Learning Log

## Phase 1 — Discovery & Setup (2027-01-01)

### Baseline
- `:lint-rules:test` GREEN via `studio_gradle_build`: **71 tests, 0 failures**
  (CleanArchitecture 26, LegacyPreference 4, PackageArchitecture 23,
  SemanticsPurity 9, TestingMatrix 9). Counts read from
  `lint-rules/build/test-results/test/TEST-*.xml`.

### Dependencies (Task 1.2)
- `lint-rules/build.gradle.kts` already declares everything the spec requires:
  - `compileOnly`: `com.android.tools.lint:lint-api:32.4.1`, `lint-checks:32.4.1`
  - `testImplementation`: `com.android.tools.lint:lint:32.4.1`, `lint-tests:32.4.1`, `junit:junit:4.13.2`
  - `Lint-Registry-v2` manifest attribute → `us.nineworlds.serenity.lint.PreferenceMigrationIssueRegistry`
  - Java 17 / Kotlin JVM target 17; `java-library` + `kotlin("jvm")` plugins.

### Source Roots (confirms Spec Discovery 1.1)
- Sources live under `lint-rules/src/main/java/...` and tests under
  `lint-rules/src/test/java/...` (NOT `src/main/kotlin`). New detector and test
  files for Phases 2–8 must follow these roots.

### Target File Absence (Task 1.4)
- Verified via IDE file search: none of `ComposeLazyPerformanceDetector*`,
  `ComposeRuntimePerformanceDetector*`, `ComposeDrawPerformanceDetector*`,
  `ConcurrencyAndAppPerformanceDetector*` exist in main or test trees. No
  conflicts for Phase 2 tracer bullet.

### Next Phase Pointers (Phase 2 — Tracer Bullet)
- Follow the existing `TestLintTask.lint().files(...).testModes(TestMode.DEFAULT)
  .allowMissingSdk().allowCompilationErrors().issues(...).run()` pattern
  (confirmed by Spec Discovery 1.2; verify exact import list from
  `CleanArchitectureDetectorTest` before writing the first RED test).
- Detector must extend `Detector()` + implement `SourceCodeScanner` with
  `UastHandler`, mirroring `CleanArchitectureDetector`/`PackageArchitectureDetector`.

## Phase 2 — Tracer Bullet: LazyListMissingKeyOrContentType (2027-01-01)

### RED (Task 2.1)
- First failing test compiled against a nonexistent
  `ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE` —
  RED confirmed as `compileTestKotlin` unresolved reference.

### GREEN (Task 2.2)
- Minimal `ComposeLazyPerformanceDetector` (UAST call visitor, name-based scope
  detection) landed. Both positive tests pass.

### Negative fixtures (Task 2.3)
- 4 negative/exempt tests:
  - compliant `LazyRow` with `key` + `contentType` → clean
  - `items` inside non-lazy `Column` → exempt
  - standalone `items` with no lazy ancestor → clean
  - `items` inside an anonymous object nested in the lazy lambda → exempt

### Registration (Task 2.4)
- Issue added to `PreferenceMigrationIssueRegistry.issues`.

### REFACTOR (Task 2.5)
- Scope-walk rewritten as `generateSequence` + `classifyAncestor`
  (`AncestorScope` enum). Full suite: **77 passed, 0 failed**.

### Technical learnings (critical for Phases 3–8)
1. **Unresolved calls have `methodName == null`** — use `callNameOrSourceName()`.
2. **Named arguments are NOT `UNamedExpression`** — use PSI
   `KtValueArgument.getArgumentName()?.asName?.identifier`.
3. **Scope traversal must stop at `UClass`** boundaries.
4. **Test harness pattern that works**: `lint().files(kotlin(path, src))
   .testModes(TestMode.DEFAULT).allowMissingSdk().allowCompilationErrors()
   .issues(...).run().expectErrorCount(n)` — assert counts, not text.
5. **Fixture paths** use `src/main/kotlin/...` (lint test virtual FS).
6. Temporary `System.out.println` diagnostics work; always remove.

## Phase 3 — Lazy List Index Keys & CompositionLocal Hoisting (2027-01-01)

### RED (Tasks 3.1, 3.3)
- `LazyListIndexKey`: 3 positive tests (bare index, elvis fallback
  `item.id ?: index`, string template `"$index"`) + 1 clean test (`{ _, item ->
  item.id }`) — RED via unresolved `ISSUE_LAZY_LIST_INDEX_KEY`.
- `CompositionLocalInLazyItem`: 1 positive (`LocalDensity.current` inside item
  lambda → 1 warning), 2 clean (read hoisted before container; read outside any
  lazy scope) — RED via unresolved `ISSUE_COMPOSITION_LOCAL_IN_LAZY_ITEM`.

### GREEN (Tasks 3.2, 3.4)
- `reportIndexKeyUsage`: lexical scan of the `key` lambda body for the first
  (index) parameter name via `Regex("\\b<param>\\b")` — catches bare use, elvis
  fallback, and string-template interpolation (`KtStringTemplateExpression.text`
  retains `${'$'}index` source text).
- `reportCompositionLocalReadInItem`: regex scan of the trailing item lambda body
  for `\bLocal[A-Za-z0-9_]+\s*\.\s*current\b`. Warning severity.

### API discovery (extends Phase 2 learnings)
7. **Named `key = { ... }` lambda is a plain `KtLambdaExpression`** — cast
   `getArgumentExpression()` directly to `KtLambdaExpression`. `KtLambdaArgument`
   is ONLY for trailing lambdas (outside the parens); casting to it fails for
   named args. Use `.valueParameters` (not `.parameters`) and
   `.bodyExpression?.text` on the lambda.
8. **Trailing item lambda** = last `valueArguments` entry of the `items`/
   `itemsIndexed` PSI call, same cast.

### REFACTOR (Task 3.5)
- Both report paths split into finding-extractor helpers
  (`findIndexKeyFinding`, `hasCompositionLocalReadInItem` + `keyLambdaOf` /
  `itemLambdaOf`) to satisfy detekt `ReturnCount` ≤ 2.
- Shared `COMPOSITION_LOCAL_READ` regex extracted to companion.
- Registry now carries 3 ADR-11 issues. Full suite: **84 passed, 0 failed**.
- Detector file lint-clean at warning level. Test-file weak warnings are
  fixture composable names inside raw strings (intentional, not real code).

### Files touched in Phase 3
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeLazyPerformanceDetector.kt` (+2 issues, +2 helpers)
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeLazyPerformanceDetectorTest.kt` (+7 tests, 13 total)
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt` (+2 registrations)

## Phase 4 — Compose Runtime Recomposition Rules (2027-01-01)

### RED→GREEN cycles (Tasks 4.1–4.8)
- **InlineColorSchemeInComposable** (ERROR, Task 4.1/4.2): 6 tests. Flagged
  `darkColorScheme` / `lightColorScheme` / `tvDarkColorScheme` inside
  `@Composable` bodies unless hoisted to top-level `val` or wrapped in
  `remember { }`.
- **InlineImageRequestInComposable** (ERROR, Task 4.3/4.4): 4 tests. Flagged
  `ImageRequest.Builder` inside composables. **Key semantic:** `remember` is
  NOT an accepted fix here (unlike color schemes) — the remembered request
  still binds a context read into composition and defeats Coil's request-level
  caching; the remember guard is deliberately omitted for this rule.
- **UnstableLambdaParameter** (ERROR, Task 4.5/4.6): 3 tests. Trailing lambda
  into a composable call from inside a composable breaks skippability unless
  remembered. `LAMBDA_EXEMPT_CALLEES` whitelist covers DSL containers whose
  trailing lambda is composition structure (LazyColumn/Column/items/effects/
  MaterialTheme/Surface/Scaffold/buttons/Card), not a skippable-leaf parameter.
- **UnrememberedMutableState** (ERROR, Task 4.7/4.8): 3 tests.
  `mutableStateOf` inside composable without `remember` (category CORRECTNESS,
  priority 8 — it's a correctness bug, not just perf).

### New API/architecture learnings (for Phases 5–8)
9. **`@Composable` detection on unresolved code**: walk `uastParent` to the
   first `UElement` whose `sourcePsi is KtFunction`, then check
   `annotationEntries` short name (`Composable` / `get:Composable`) via
   `entry.text.removePrefix("@")`. UAST `UAnnotation` resolution is unreliable
   unresolved.
10. **`remember` guard**: the wrapper is the FIRST call ancestor —
    `generateSequence(uastParent) { it.uastParent }.firstOrNull { it is
    UCallExpression }` == `remember`. Works through block expressions and the
    lambda wrapper without special-casing `ULambdaExpression`.
11. **Trailing lambda detection**: `psiCall.lambdaArguments` (KtLambdaArgument
    list) is non-empty ONLY for trailing lambdas — perfectly matches the
    UnstableLambdaParameter rule scope; named `key = {}` lambdas don't appear
    there (consistent with Phase 3 learning #7).
12. **Rule taxonomy**: same guard structure (`callName in X &&
    isInsideComposableFunction() && !isGuardedByRemember()`) covers three of
    the four rules; image request is the deliberate exception.
13. **Edit-tool gotcha**: appending test sections via `edit_file` with a
    `@Test\n    fun colorSchemeOutsideComposable_isIgnored` anchor repeatedly
    reported "diff missing @Test" — always verify with `grep` before assuming
    the annotation was dropped (it wasn't; diff rendering was misleading).

### REFACTOR (Task 4.9)
- `reportInlineColorScheme` collapsed to single boolean condition (detekt
  ReturnCount); KDoc `[call]` link fixed to prose. Detector file lint-clean.
- Registry now carries **7 ADR-11 issues** (3 lazy + 4 runtime).
- Full suite: **100 passed, 0 failed** (71 baseline + 13 lazy + 16 runtime).

### Files touched in Phase 4
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeRuntimePerformanceDetector.kt` (new, 4 issues)
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeRuntimePerformanceDetectorTest.kt` (new, 16 tests)
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt` (+4 registrations)

## Phase 5 — Prohibited Compose APIs & Activity Entry Rules (2027-01-02)

### RED→GREEN cycles (Tasks 5.1–5.4)
- **ProhibitedComposeApis** (ERROR, priority 7, Tasks 5.1/5.2): 7 tests. Three
  detection buckets, all requiring `isInsideComposableFunction() &&
  !isGuardedByRemember()`:
  1. Stateful modifier factories — `composed`, `onGloballyPositioned` matched
     by call name directly (receiver-text heuristics failed on trailing-lambda
     calls; the names are distinctive enough to match alone).
  2. Scheduler methods — `postDelayed`, `post`, `schedule`, `getPackageInfo`.
  3. Constructor allocations — `SimpleDateFormat`, `TimerTask` via
     `(sourcePsi as KtCallExpression).calleeExpression.text` (a named-arg-free
     lexical check; UAST constructor resolution is unavailable unresolved).
  Compliant-alternatives fixture (onSizeChanged, LaunchedEffect + delay,
  hoisted DateTimeFormatter) verifies zero false positives.
- **MultipleSetContentCalls** (ERROR, CORRECTNESS, priority 8, Tasks 5.3/5.4):
  4 tests. `setContent` inside an Activity subclass outside `onCreate` is
  flagged; inside `onCreate` and outside any Activity are clean. Class
  detection: walk to first `KtClass` ancestor, check
  `superTypeListEntries[].text.substringBefore("(").substringBefore("<")
  .endsWith("Activity")` — handles `: Activity()`, `: AppCompatActivity()`,
  generics. Function check: first `KtFunction` ancestor name == `onCreate`.

### New learnings (for Phases 6–8)
14. **Modifier factory receiver heuristics are unreliable** on unresolved
    trailing-lambda calls (source text of `Modifier.composed { }` includes the
    lambda body before `(`). Match distinctive call names directly instead.
15. **Constructor detection**: `calleeExpression.text` on `KtCallExpression`
    gives the constructor name lexically; do not rely on UAST method
    resolution for `new` calls.
16. **Activity-subclass detection** works via `KtClass.superTypeListEntries`
    text suffix matching — no resolution needed.
17. **YAML manifest gotcha**: inserting a new phase block by anchoring on a
    phase's final `tasks:` entry can duplicate the `tasks` key across phases;
    verify with a structured read after bulk edits.

### REFACTOR (Task 5.5)
- `findProhibitedApiFinding` collapsed to single boolean (detekt ReturnCount).
- Registry now carries **9 ADR-11 issues** (3 lazy + 6 runtime).
- Full suite: **111 passed, 0 failed** (71 baseline + 13 lazy + 27 runtime).
- Detector lint-clean; remaining test weak warnings are fixture composable
  names in raw strings (intentional).

### Files touched in Phase 5
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/ComposeRuntimePerformanceDetector.kt` (+2 issues, +4 helpers)
- `lint-rules/src/test/java/us/nineworlds/serenity/lint/ComposeRuntimePerformanceDetectorTest.kt` (+11 tests, 27 total)
- `lint-rules/src/main/java/us/nineworlds/serenity/lint/PreferenceMigrationIssueRegistry.kt` (+2 registrations)
