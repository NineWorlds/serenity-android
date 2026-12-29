# SPEC Manifest — ADR-02 Spec 2: Module Fold & Scheduled Removals

- **Spec ID:** SPEC-2 (adr-02-gradle-module-roles / SPEC-2-module-fold-and-scheduled-removals.md)
- **Source ADR:** prompts/plans/adr/ADR-20261228-02-gradle-module-roles-and-removals.md (§Extraction 4–5)
- **Prerequisite:** SPEC-1 closed (gate PASS, 15/15 coverage, code-reviewer PASS)

## Requirements in scope
- R-007 — Fold is verbatim; `MediaCodecInfoUtil.kt`, `ApplicationContext.kt` (license
  header preserved), `MediaCodecInfoUtilTest.kt` move unchanged.
- R-008 — `:serenity-android-common` removed from `settings.gradle.kts` + directory deleted.
- R-009 — Consumers re-pointed/removed in the same change as the fold.
- R-010 — Sequencing respected: fold only after SPEC-1's demotions (already closed).
- R-011 — `:subtitle-converter` scheduled only; marker comment added in settings; module untouched.
- R-012 — Baseline GREEN recorded (S2 baseline) and restored at every close.
- R-013 — Deletion test rationale is the justification (already documented in
  serenity-common/README.md; fold strengthens the kernel).
- R-014 — TDD charter for the fold: RED (module-graph assertion fails), GREEN (fold
  completes), REFACTOR (residue sweep). No removal without green suite.
- R-015 — Code-reviewer gate at fold close: no new coupling; `:serenity-common`
  gained no new dependencies.

## Gate-script extension plan (Phase 2 RED)
New assertion set in `memory/verify_module_rules.sh`:
- `R-008`: `settings.gradle.kts` must NOT contain `serenity-android-common`;
  `serenity-android-common/` directory must not exist.
- `R-007`: `mediacodec/MediaCodecInfoUtil.kt` and `injection/ApplicationContext.kt`
  exist ONLY under `serenity-common/src/main/kotlin/us/nineworlds/serenity/common/android/...`
  and NOT under `serenity-android-common/`.
- `R-011`: `:subtitle-converter` IS present in settings (anti-overreach check) with
  scheduled-removal marker above the include.

## Toolchain (commands unchanged from SPEC-1 baseline)
- Build: `./gradlew build -x lint -x spotlessKotlinCheck -x spotlessJavaCheck
  -x spotlessKotlinGradleCheck -x checkReleaseDuplicateClasses -x mergeExtDexRelease
  -x mergeDexRelease -x dexBuilderRelease -x l8DexDesugarLibRelease
  -x compileReleaseArtProfile -x lintVitalRelease`
- Suites: `:emby-lib:testDebugUnitTest :jellyfin-lib:testDebugUnitTest
  :serenity-app:testDebugUnitTest :subtitle-converter:test :lint-rules:test`
  (note: `:serenity-android-common:testDebugUnitTest` disappears; its 8 tests move
  under `:serenity-common:test`)

## Expected baseline deltas at fold close
- Module count in settings: 8 → 7 (lint-rules, baseline-profile, buildSrc remain as
  build-logic entries; source modules drop from 7 to 6).
- Test totals: 358 passed unchanged (8 mediacodec tests re-homed under
  `:serenity-common`); template `ExampleUnitTest.java` deleted (was 0 assertions —
  confirm count effect at S2_1_5).
