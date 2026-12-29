# Dependency Audit Ledger — ADR-02 SPEC-1, Tasks 1.3 & 1.4

**Evidence date:** Phase 1 execution session
**Method:** `grep` over `*/build.gradle.kts` for `project(...)` declarations; source-level import tracing per consumer module.

---

## Task 1.3 — Inventory of project-to-project dependencies

| # | From | To | Configuration | Line | Notes |
|---|------|----|---------------|------|-------|
| 1 | `:emby-lib` | `:serenity-common` | `api` | emby-lib/build.gradle.kts:73 | Exposes kernel contract types (Server, SerenityClient, IMediaContainer, ServerChannel) in public API |
| 2 | `:emby-lib` | `:serenity-android-common` | `api` | emby-lib/build.gradle.kts:74 | **Unused** — no `us.nineworlds.serenity.common.android` imports anywhere in emby-lib source |
| 3 | `:emby-lib` | `:manager` | `api` | emby-lib/build.gradle.kts:75 | Used internally by EmbyAPIClient (RetrofitUrlManager), NOT part of public API surface |
| 4 | `:jellyfin-lib` | `:serenity-common` | `api` | jellyfin-lib/build.gradle.kts:59 | Exposes kernel contract types (Server, SerenityClient, SerenityUser, Types, IMediaContainer, ServerChannel) in public API |
| 5 | `:jellyfin-lib` | `:serenity-android-common` | `api` | jellyfin-lib/build.gradle.kts:60 | **Unused** — no `us.nineworlds.serenity.common.android` imports anywhere in jellyfin-lib source |
| 6 | `:jellyfin-lib` | `:manager` | `api` | jellyfin-lib/build.gradle.kts:61 | Used internally by JellyfinAPIClient (RetrofitUrlManager), NOT part of public API surface |
| 7 | `:serenity-android-common` | `:serenity-common` | `api` | serenity-android-common/build.gradle.kts:46 | **Suspicious** — serenity-android-common has only 2 kt files (MediaCodecInfoUtil, ApplicationContext annotation) and does NOT import serenity-common |
| 8 | `:serenity-app` | `:subtitle-converter` | `implementation` | serenity-app/build.gradle.kts:122 | OK |
| 9 | `:serenity-app` | `:emby-lib` | `implementation` | serenity-app/build.gradle.kts:123 | 2 files import emby types (EmbyServer, EmbyServerDiscover) |
| 10 | `:serenity-app` | `:serenity-android-common` | `implementation` | serenity-app/build.gradle.kts:124 | OK (ApplicationContext, MediaCodecInfoUtil) |
| 11 | `:serenity-app` | `:serenity-common` | `implementation` | serenity-app/build.gradle.kts:125 | OK — direct kernel usage confirmed (SerenityClient, IMediaContainer, Result, Types, annotations) |
| 12 | `:serenity-app` | `:manager` | `implementation` | serenity-app/build.gradle.kts:162 | Direct — not through emby-lib/jellyfin-lib api() |
| 13 | `:serenity-app` | `:lint-rules` | `lintChecks` | serenity-app/build.gradle.kts:117 | Not a compile dep; also emby-lib:71, jellyfin-lib:57 |

Also noted: `:emby-lib` and `:jellyfin-lib` both depend on `:manager` and expose it via `api()` — meaning `serenity-app` receives `:manager` transitively anyway even though it declares its own `implementation`. No dependency declared in emby-lib or jellyfin-lib imports `serenity-android-common` types at all.

---

## Task 1.4 — Per-dependency `api()` demotion verdicts

R-005 audit verdict table (verdict = `keep-api`, `demote-to-implementation`, or `remove`).

### `:emby-lib`

| Dependency | Verdict | Reason |
|------------|---------|--------|
| `:serenity-common` | **keep-api** | `EmbyServer : Server`, `EmbyServerDiscover` returns `List<Server>` via `ServerChannel`, `EmbyAPIClient : SerenityClient`. Kernel contract types appear in public API surface. Demoting would leak `Server` as unresolved to consumers. |
| `:serenity-android-common` | **remove (safe) / demote (conservative)** | No source file in emby-lib imports `us.nineworlds.serenity.common.android.*`. No transitive need — serenity-app declares its own `implementation` on `:serenity-android-common`. Recommend **remove** in Phase 5. |
| `:manager` | **demote-to-implementation** | `RetrofitUrlManager` is used only inside `EmbyAPIClient` internals (OkHttp builder). Not exposed in any emby-lib public signature. |

### `:jellyfin-lib`

| Dependency | Verdict | Reason |
|------------|---------|--------|
| `:serenity-common` | **keep-api** | `JellyfinAPIClient : SerenityClient`, `JellyfinServerDiscover` returns `Server`/`ServerChannel`. Kernel contract types in public API. |
| `:serenity-android-common` | **remove (safe) / demote (conservative)** | No source file in jellyfin-lib imports `us.nineworlds.serenity.common.android.*`. Same rationale as emby-lib. Recommend **remove** in Phase 5. |
| `:manager` | **demote-to-implementation** | `RetrofitUrlManager` used only inside `JellyfinAPIClient`. Not exposed in any jellyfin-lib public signature. |

### `:serenity-android-common`

| Dependency | Verdict | Reason |
|------------|---------|--------|
| `:serenity-common` | **remove (safe) / demote (conservative)** | `serenity-android-common` has only 2 Kotlin files (`MediaCodecInfoUtil`, `ApplicationContext`); neither imports `us.nineworlds.serenity.common.*`. This is an unused api() edge. Recommend **remove** in Phase 5, but verify with compile check first. |

---

## Spec-conformance flags (feeding Phase 2)

- `:serenity-common` declares `implementation(libs.androidx.annotation)` and `implementation(libs.toothpick.runtime)` — these are external, not project deps, so R-002 purity rule is scoped to "no Android SDK types / no project deps." Confirmed: 0 `import android.*`/`import androidx.*` in serenity-common source.
- No circular dependencies among project edges.
- Kernel purity already holds at source level; purity rule is a regression guard, not a fix.

## Sequencing implication for SPEC-2

`emby-lib` and `jellyfin-lib` each declare `api(project(":serenity-android-common"))` and `api(project(":manager"))` that they do not use in their public surface. Both edges are candidates for removal/demotion in Phase 5, per R-003/R-005.

---

## FINAL VERDICTS — Phase 2 execution (post-demotion)

**Applied in Phase 2 (Task 2.1):**

| Edge | From → To | Change |
|------|-----------|--------|
| `:emby-lib` → `:manager` | `api` → `implementation` | ✅ Applied |
| `:emby-lib` → `:serenity-android-common` | `api` → `implementation` | ✅ Applied |
| `:jellyfin-lib` → `:manager` | `api` → `implementation` | ✅ Applied |
| `:jellyfin-lib` → `:serenity-android-common` | `api` → `implementation` | ✅ Applied |

**Kept as `api` (correct per audit):**

| Edge | From | Reason |
|------|------|--------|
| `:serenity-common` | emby-lib | `Server`, `SerenityClient`, `ServerChannel` in public API |
| `:serenity-common` | jellyfin-lib | Same kernel contract types in public API |

**Post-edit grep verification:** only 3 `api(project(...))` remain (all to `:serenity-common` — kernel). The `:serenity-android-common → :serenity-common` edge was intentionally left as `api` because the demotion/removal verdict for that edge targets Phase 5 (Task 3.x scheduled removals), not Phase 2 demotion. This is recorded as a SPEC-2/Phase-5 pending item, not a Phase 2 violation.

**Build/test evidence (Task 2.2, 2.3):**
- Full build: GREEN with release-dex/l8/art-profile tasks excluded (pre-existing `javax.inject` duplicate-class in Toothpick vs `javax.inject:1` — unrelated to this spec).
- Per-module suites: emby-lib 11, jellyfin-lib 9, lint-rules 4, serenity-android-common 8 (2 skipped), serenity-app 325 (10 skipped), subtitle-converter 1 — **358 passed, 12 skipped, 0 failed = exactly baseline**. No mapper-placement relocation needed; no source breakage.

---

## Phase 4 close — Code-reviewer gate (Task 4.4)

**Scope of change reviewed (`git diff`):** exactly 4 lines across 2 build files;
each is an `api` → `implementation` demotion only. No source code touched, no new
project edges created, no dependency added or removed.

| Review check | Verdict | Evidence |
|---|---|---|
| No new coupling introduced | ✅ PASS | Diff is demotion-only; `implementation` strictly narrows visibility. Post-edit grep: only 3 `api(project(...))` remain, all to the kernel (`:serenity-common`). |
| Kernel `api()` retention justified | ✅ PASS | `Server`/`SerenityClient`/`ServerChannel` appear in public signatures of both libs (see Task 1.4 verdicts). |
| Audit ledger complete | ✅ PASS | 13/13 project edges inventoried with configs & line refs; 4 demotions applied + recorded; 3 `api` edges verdicted; Phase-5 pending edges (android-common→common removal) cross-referenced to `adr02_scheduled_removals.md`. |
| Regression risk | ✅ LOW | Full build GREEN + all suites at baseline (358 passed / 12 skipped / 0 failed); demotion can only remove transitive exposure, which no consumer relied on (serenity-app declares its own direct `implementation` on every demoted edge). |
| Gate | ✅ PASS | `verify_module_rules.sh` exit 0 (R-006, R-002, R-013 all PASS). |
| ADR coverage | ✅ PASS | 15/15 requirements covered, 0 uncovered (verify_adr_coverage.py exit 0). |

**Result: SPEC-1 code-reviewer gate PASSED. R-015 evidence recorded here.**

**Test evidence at close (Task 4.1):** full `build` GREEN (with the recorded
baseline exclusions for pre-existing spotless/release-dex issues) + all six
per-module suites re-executed clean — counts match the Phase 1 baseline in
`adr02_baseline.md`.
