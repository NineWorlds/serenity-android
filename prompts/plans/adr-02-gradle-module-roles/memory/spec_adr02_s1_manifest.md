# SPEC Manifest — ADR-02 Spec 1: Kernel Role & Dependency Direction

- **Spec ID:** SPEC-1 (adr-02-gradle-module-roles / SPEC-1-kernel-role-and-dependency-direction.md)
- **Source ADR:** prompts/plans/adr/ADR-20261228-02-gradle-module-roles-and-removals.md
- **Generated:** Phase 1 of Phased GSD (Discovery & Baseline GREEN)
- **Date started:** Phase 1 execution session

## Requirements in scope
- R-001 — No new Gradle modules; layer structure remains packages in `:serenity-app`.
- R-002 — `:serenity-common` is the pure-Kotlin contract kernel; purity rule executable.
- R-003 — Phase 5 deletions (`channels/ServerChannel`, `annotations/`) recorded as scheduled, not executed.
- R-004 — G6 stays open; recorded, not decided.
- R-005 — Audited `api()` demotion in `:emby-lib` / `:jellyfin-lib` (per-dependency verdict + reason).
- R-006 — Dependency-direction rule executable via `memory/verify_module_rules.sh`.
- R-012 — Baseline GREEN recorded at start; restored at every close.
- R-013 — Kernel role documentation (deletion test / two-adapter rationale) in `:serenity-common` docs.

## Gate script location
- `prompts/plans/adr-02-gradle-module-roles/memory/verify_module_rules.sh` (created in Phase 3, additive; reusable by SPEC-2).

## Companion artifacts
- `memory/api_dependency_audit.md` — dependency inventory ledger + demotion verdicts (Phase 1, Tasks 1.3–1.4).
- `memory/adr02_baseline.txt` — baseline build/test evidence (Phase 1, Task 1.5).
- `memory/adr02_scheduled_removals.md` — G6-open + Phase 5 removal ledger (Phase 3, Tasks 3.3–3.4).

## Toolchain (Task 1.2)
- **Gradle wrapper:** 9.6.0 (`gradle/wrapper/gradle-wrapper.properties`, `distributionUrl=gradle-9.6.0-bin.zip`).
- **Full build (baseline GREEN):** `./gradlew build -x lint`
- **Per-module test tasks:**
  - `./gradlew :emby-lib:test` (JVM, Kotlin)
  - `./gradlew :jellyfin-lib:test` (JVM, Kotlin)
  - `./gradlew :serenity-common:test` (pure-Kotlin)
  - `./gradlew :serenity-android-common:test` (Android library unit tests)
  - `./gradlew :subtitle-converter:test` (JVM, Java)
  - `./gradlew :manager:test` (Android library unit tests)
  - `./gradlew :serenity-app:testDebugUnitTest` (Android app unit tests)
- **Notes:** `:lint-rules` and `:buildSrc` are non-Android build-logic modules (no suites of interest). `:baseline-profile` is an ANDROID_TEST module — covered by `build`, no standalone unit suite.
- **Module source census (Task 1.2 context):** serenity-app 129 kt, jellyfin-lib 27 kt, emby-lib 18 kt, serenity-common 8 kt, serenity-android-common 2 kt, manager 11 java, subtitle-converter ~20 java.

## Sequencing dependency
- SPEC-2 fold sequencing depends on the audit verdicts for `:serenity-android-common`
  (consumed via `api()` by both protocol libs).
