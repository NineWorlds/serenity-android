# ADR-20270101-08-release-optimization-and-baseline-profiles

> Source audit: `todo/compose-performance-audit.md` (Findings 1.7, 1.8, and Section 8).
> Companion ADRs: ADR-20270101-09 (image loading and graphics pipeline), ADR-20270101-10 (state, recomposition, and lazy layout architecture).

## Status
Proposed

## Context
Serenity targets low-end Android TV hardware with 2 GB RAM or less and Cortex-A53-class CPUs. The `release` build in `serenity-app/build.gradle.kts` currently disables R8 minification (`isMinifyEnabled = false`), shipping un-inlined Compose lambdas, compiler helper wrappers, unoptimized coroutine state machines, and dead classes. In addition, `androidx.profileinstaller` is commented out and `BaselineProfileGenerator` is a legacy XML stub that calls `Thread.sleep(2000)` and references a commented-out `main_menu_list` ID, leaving Compose browse, lazy scroll, details, search, and Coil decode paths uncompiled at cold start.

## Analysis findings
| Metric | Value |
|--------|-------|
| File(s) | `serenity-app/build.gradle.kts`, `serenity-app/proguard-rules.pro`, `baseline-profile/src/main/kotlin/us/nineworlds/serenity/baselineprofile/BaselineProfileGenerator.kt` |
| Audit findings covered | 1.7 (Critical), 1.8 (Critical), Section 8 (Verification) |
| Target hardware | Low-end Android TV (2 GB RAM or less, Cortex-A53-class CPU) |
| Testability | Release Macrobenchmark (`FrameTimingMetric`) on non-debuggable R8 build |

**Key issues:**
- `isMinifyEnabled = false` in `serenity-app/build.gradle.kts` (lines 84 to 89) inflates DEX size, cold-start class loading, and per-frame CPU overhead across Compose and Coroutines.
- `implementation(libs.androidx.profileinstaller)` is commented out at `serenity-app/build.gradle.kts` line 130, so no Baseline Profile is installed on cold start.
- `BaselineProfileGenerator.kt` (lines 38 to 44) exercises no Compose screens, leaving first-scroll and image decode paths on JIT compilation.

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why this order |
|---|-------|---------------|----------|----------------|
| 1 | Enable R8 minification and resource shrinking in `release` | Build / Packaging | P1 | Reduces bytecode size and coroutine/Compose dispatch cost before benchmarking |
| 2 | Enable `profileinstaller` and implement Compose `BaselineProfileGenerator` | Build / AOT | P1 | Eliminates cold-start and first-scroll JIT jank on low-end TV hardware |
| 3 | Establish release Macrobenchmark and `gfxinfo` verification gates | Verification | P2 | Provides objective P50, P90, and P99 frame-time baselines for ADR-09 and ADR-10 |

## Extraction details

### 1. Enable R8 minification and resource shrinking in `release` (P1)
**Covers:** Audit Finding 1.7.
Set `isMinifyEnabled = true` and `isShrinkResources = true` in the `release` build type of `serenity-app/build.gradle.kts`. Add explicit ProGuard and R8 keep rules for reflection and code-generation boundaries used by Toothpick (injected constructors, generated factories, and modules), Moshi (JSON adapters and DTO models), Retrofit (service interfaces and generic return types), and any remaining Moxy classes until legacy Moxy removal completes. Verify that release APK assembly and runtime DI/network deserialization pass without missing-class or reflection failures.

### 2. Enable `profileinstaller` and implement Compose `BaselineProfileGenerator` (P1)
**Covers:** Audit Finding 1.8.
Uncomment `implementation(libs.androidx.profileinstaller)` in `serenity-app/build.gradle.kts` and either wire the Baseline Profile Gradle plugin or commit the generated `baseline-prof.txt` into `serenity-app/src/main/`. Replace the `Thread.sleep(2000)` and `main_menu_list` stub in `BaselineProfileGenerator.kt` with a Compose UI Automator journey that exercises cold start, `ImmersiveBrowseScreen` load, D-pad scrolling across multiple lazy rows, Coil poster decoding, `VideoDetailsScreen`, and `SearchScreen`.

### 3. Release Macrobenchmark and `gfxinfo` verification gates (P2)
**Covers:** Audit Section 8 (items 1, 2, 5, and 6).
Run `FrameTimingMetric` in `:baseline-profile` against a release, non-debuggable, R8-enabled build on a low-end TV device or profile. Record P50, P90, and P99 frame times for four journeys: browse cold load, D-pad scroll across 3 rows, search-grid fling, and playback HUD ticks. Pair Macrobenchmark runs with local `adb shell dumpsys gfxinfo us.nineworlds.serenity framestats` deltas per change and verify `profileinstaller` installation on cold start. Use Layout Inspector recomposition counts as a diagnostic aid only; frame-time benchmarks govern acceptance.

## Mandatory skills and skill consideration
- **Mandatory, `jetpack-compose-performance` (all extractions).** Governs release R8 optimization, Baseline Profile generation, and release Macrobenchmark `FrameTimingMetric` verification rules.
- **Mandatory, `framework-toothpick` (Extraction 1).** Required to write accurate R8 and ProGuard keep rules for Toothpick injected constructors, generated factories, and binding modules without breaking runtime DI.
- **Mandatory, `network-retrofit` (Extraction 1).** Required to verify R8 and ProGuard keep rules for Retrofit service interfaces, generic return types, and Moshi JSON adapters and DTOs.
- **Mandatory, `tdd` (Extractions 2 and 3).** Governs red-green-refactor verification for Baseline Profile and Macrobenchmark journey code in `:baseline-profile`.
- **Mandatory, `code-reviewer` (pre-commit and final review).** Validates release build configuration, keep rules, and benchmark evidence before merging.

## Consequences
**Enables:**
- Smaller release DEX footprint, inlined Compose lambdas, and faster coroutine dispatch on Cortex-A53 CPUs.
- AOT-compiled hot paths for Compose layout, lazy scrolling, and Coil decoding on first launch.
- Reproducible release frame-time metrics to validate ADR-09 and ADR-10 without debug-build distortion.

**Risks:**
- Missing R8 keep rules can break Toothpick injection, Moshi DTO parsing, or Retrofit interfaces at runtime. Mitigation: add targeted keep rules per library and run a release smoke test across login, browse, details, search, and playback.
- Stale Baseline Profiles lose effectiveness as Compose screens evolve. Mitigation: keep `BaselineProfileGenerator` aligned with active Compose screen test tags and regenerate profiles after major UI migrations.

## Alternatives considered
- **Ship release without R8 to avoid keep-rule maintenance.** Rejected: Compose and Kotlin Coroutines rely on R8 inlining and dead-code elimination to meet 16 ms frame budgets on low-end TV hardware; skipping R8 leaves the largest single CPU and cold-start regression intact.
- **Rely on Play Store cloud profiles without bundled Baseline Profiles.** Rejected: Serenity is also sideloaded and distributed outside Play Store channels on Fire TV and Android TV boxes, where cloud profiles are unavailable. Bundling `baseline-prof.txt` with `profileinstaller` guarantees AOT compilation on all installs.
- **Benchmark on debuggable builds using Layout Inspector counts.** Rejected: debug builds disable R8 and add Compose tooling overhead that skews frame timings and hides real bottlenecks.

## Testing strategy
Assemble the release APK with R8 enabled and execute end-to-end smoke checks across server selection, login, browse, video details, search, and playback to confirm Toothpick, Moshi, and Retrofit keep rules hold. Run `:baseline-profile` Macrobenchmark `FrameTimingMetric` and `dumpsys gfxinfo` before and after enabling R8 and Baseline Profiles to record cold-start and P50/P90/P99 frame-time deltas.
