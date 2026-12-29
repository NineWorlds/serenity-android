# SPEC-2 Phase 2 — Migration Plan (Task 2.2) & Gate Deviation Log

## Gate RED evidence (Task 2.1)
Extended `verify_module_rules.sh` with section (d): R-007 / R-008 / R-011.
Result against pre-fold tree: **GATE FAIL (exit 1)** with exactly the expected flags:
- `R-007` FAIL x2 — folded sources not yet in kernel; old module dir still exists
- `R-008` FAIL — 3 dangling `implementation(project(":serenity-android-common"))` edges
- `R-011` FAIL — marker not yet added
Pre-fold sections (a)(b)(c) still PASS. RED is therefore caused solely by the
new fold assertions. ✅ RED proven.

## Migration plan (per consumer)

**Source-code consumers: ZERO edits needed.** The fold is a `git mv` that
preserves package paths (`us.nineworlds.serenity.common.android.*`). All 10
import sites (8 main, 2 test — see S2_1_4 list) continue to resolve unchanged.

| Consumer | File | Line | Action |
|---|---|---|---|
| `:serenity-app` | `serenity-app/build.gradle.kts` | 124 | **delete** line (app already declares `implementation(project(":serenity-common"))` at 125) |
| `:emby-lib` | `emby-lib/build.gradle.kts` | 74 | **delete** line (unused edge — SPEC-1 audit verdict) |
| `:jellyfin-lib` | `jellyfin-lib/build.gradle.kts` | 74→60 | **delete** line (unused edge — SPEC-1 audit verdict) |
| settings | `settings.gradle` (Groovy, NOT .kts — corrected) | line 3 | remove `':serenity-android-common'` from include list |
| repo | `serenity-android-common/` dir | — | delete after `git mv` of 2 main files + 1 test; delete template test |

**Template test:** `serenity-android-common/src/test/.../ExampleUnitTest.java`
(0 assertions, not counted in any baseline suite) — delete, do not migrate.

## Gate deviation (R-002 scope) — recorded BEFORE fold (R-014 charter)
The fold moves Android-dependent sources (`MediaCodecInfoUtil` imports
`android.media.MediaCodec`; `ApplicationContext` imports `javax.inject` +
retention) **into** `:serenity-common` under the existing
`us.nineworlds.serenity.common.android` package. This is the ADR's intended
outcome (fold strengthens the kernel with the one shared Android utility pair),
but it means the SPEC-1-era blanket "0 android imports in serenity-common"
purity assertion would go RED by design.

**Deviation decision (accepted):** R-002 purity rule scope narrows from
"serenity-common anywhere" to "serenity-common contract packages" — i.e. all
kernel packages EXCEPT `us.nineworlds.serenity.common.android.*`. The
`android/` subpackage is explicitly the kernel's Android-surface package and is
allowed to import Android SDK + `javax.inject`. Gate (b) updated accordingly in
the same change set as the fold. This is logged as deviation DEV-1 (the only
planned deviation; no others anticipated).

**Sequel constraint carried to Phase 3:** fold commit must (1) move files
verbatim (`git mv`, license header intact), (2) delete 3 build edges + settings
entry + module dir in the same commit, (3) then run gate → expect PASS, then
build + suites → expect 358/12/0 minus 0 (mediacodec tests re-homed under
`:serenity-common`).
