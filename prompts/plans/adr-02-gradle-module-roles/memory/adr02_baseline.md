# Baseline (R-012) — ADR-02 SPEC-1

**Command:** `./gradlew build -x lint` (via studio_gradle_build)
**Result:** Unit-test GREEN across all modules; **build overall RED due to pre-existing, unrelated-to-spec failures.**

## Per-module test evidence (GREEN)

| Task | Summary |
|------|---------|
| `:emby-lib:testDebugUnitTest` | 11 passed, 0 skipped, 0 failed |
| `:jellyfin-lib:testDebugUnitTest` | 9 passed, 0 skipped, 0 failed |
| `:lint-rules:test` | 4 passed, 0 skipped, 0 failed |
| `:serenity-android-common:testDebugUnitTest` | 8 passed, 2 skipped, 0 failed |
| `:serenity-app:testDebugUnitTest` | 325 passed, 10 skipped, 0 failed |
| `:subtitle-converter:test` | 1 passed, 0 skipped, 0 failed |
| **Total** | **358 passed, 12 skipped, 0 failed** |

## Pre-existing build failures (NOT caused by this spec — recorded, not fixed)

1. **Spotless format violations** in `:baseline-profile` (build.gradle.kts, BaselineProfileGenerator.kt), `:emby-lib` (EmbyAPIClient.kt, ItemsModel.kt, 3 test files), `:serenity-app` (build.gradle.kts, 3+ java files), `:subtitle-converter` (FormatASS/SCC/STL.java). Fix = `./gradlew spotlessApply` (requires user approval — surgical-changes rule).
2. **`:serenity-app:checkReleaseDuplicateClasses`**: `javax.inject:*` classes duplicated between `javax.inject:javax.inject:1` and Toothpick's `toothpick-javax-annotations:3.1.0` in the **release** variant only. Pre-existing classpath collision; debug variant compiles and tests fine.

## Baseline verdict for SPEC-1 gates

- **Baseline GREEN (test perspective): YES** — all unit suites pass. Future phase closures compare against these counts.
- **Baseline build cleanliness: NO** — spotless + release duplicate-class issues must either be fixed by user approval (`spotlessApply` is non-behavioral formatting only) or excluded from the GREEN definition via `-x spotlessKotlinCheck -x spotlessJavaCheck -x spotlessKotlinGradleCheck -x checkReleaseDuplicateClasses`.

**Recommended GREEN command for future phases:**
`./gradlew build -x lint -x spotlessKotlinCheck -x spotlessJavaCheck -x spotlessKotlinGradleCheck -x checkReleaseDuplicateClasses`
