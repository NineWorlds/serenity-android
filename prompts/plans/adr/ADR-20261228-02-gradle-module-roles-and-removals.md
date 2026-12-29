# ADR-20261228-02-gradle-module-roles-and-removals

> PRD counterpart: `todo/migrate-to-compose-prd.md` §D6 (PRD §10 maps this to "ADR-6").
> Execution order: 2 of 3 — gates Phase 1 module actions. Companion ADRs:
> ADR-20261228-01 (package architecture), ADR-20261228-03 (strangler-fig slices).

## Status
Proposed

## Context
Seven Gradle modules exist with uneven purpose: `:serenity-android-common` contains
two files; `:subtitle-converter` supports legacy subtitle formats that Media3 now
handles natively; `:emby-lib` exposes its dependencies via `api()`; `:jellyfin-lib`
is WIP and unconsumed. The question: whether to split the new domain/data/UI layers
into their own Gradle modules or keep them as packages.

## Analysis Findings
| Metric | Value |
|--------|-------|
| File(s) | `settings.gradle.kts`, seven module build scripts |
| Signals | Pass-through module (`:serenity-android-common`, deletion test fails); obsolete capability (`:subtitle-converter`); dependency leak (`api()` in `:emby-lib`) |
| Modularization thresholds | Unmet: features < 10 files, single nav graph, no cross-app sharing |

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why This Order |
|---|-------|---------------|----------|----------------|
| 1 | No new modules — packages inside `:serenity-app` | In-process | P1 | Package boundaries deliver the same seams without module ceremony |
| 2 | `:serenity-common` as shared contract kernel | Local-substitutable | P1 | The kernel every slice depends on |
| 3 | `:emby-lib` demoted to `implementation` | Local-substitutable | P1 | Stops transitive protocol-lib leakage |
| 4 | Fold `:serenity-android-common` into `:serenity-common` | In-process | P2 | Two-file pass-through fails the deletion test |
| 5 | Remove `:subtitle-converter` at the player slice | In-process | P3 | Media3 handles the formats natively |

## Extraction Details
### 1. No new modules (P1)
All `domain/`, `data/`, `activity/`, `ui/`, `di/` structure is packages inside
`:serenity-app`. Revisit module splits only when the thresholds above are met.

### 2. Kernel role (P1)
`:serenity-common` is confirmed as the pure-Kotlin contract kernel: the `mvi/`
kernel, `repository/Result`, media contract models, and the `rest/SerenityClient`
port. Phase 5 deletes `channels/ServerChannel` (EventBus artifact) and
`annotations/`. Whether it grows into the cross-app domain module (G6) is open and
out of scope here.

### 3. Emby-lib demotion (P1)
`api(project(...))` becomes `implementation(...)` unless types appear in public
signatures; the lib sits behind `ServerRepository` (deferred ADR, pending G1).

### 4. Fold `:serenity-android-common` (P2)
`mediacodec/` (2 files) moves into `:serenity-common`; the module is deleted in
Phase 5 after the emby-lib cleanup so consumers do not churn.

### 5. Remove `:subtitle-converter` (P3)
Kept building until the player slice lands Media3 native subtitles; the module is
deleted in Phase 5. `:jellyfin-lib` is kept as WIP (second adapter validating the
seam); `:manager`, `:lint-rules`, `:baseline-profile` are untouched.

## Mandatory Skills & Skill Consideration
- **Mandatory — `codebase-design`** (all work): module roles are decided by the
  deletion test and seam vocabulary. `:serenity-android-common` fails the deletion
  test (pass-through container); `:serenity-common` earns its keep as the seam
  where protocol adapters plug in — Emby and Jellyfin are its second adapter, which
  makes the seam real.
- **Mandatory — `tdd`** (Extractions 4 and 5, fold and removal): each fold/removal
  step runs red-green-refactor. RED is a failing module-graph assertion (module
  visibility or API-surface check); GREEN makes it pass; REFACTOR deletes the old
  module. No removal without a green suite first.
- **Optional — `code-reviewer`** at fold/removal PRs: pre-merge Golden Standards
  check that the fold introduced no new coupling.

## Consequences
**Enables:**
- `settings.gradle` dropping to six modules after Phase 5.
- A clean dependency direction (`:serenity-app` to `:emby-lib`/`:jellyfin-lib` to
  `:serenity-common`) with UI never touching protocol libs.

**Risks:**
- Subtitle removal is coupled to the player-slice schedule — mitigated by keeping
  the module building until then.
- The emby-lib demotion may force mapper placement decisions early — mitigated by
  `data/mapper/` being the one home for them, per ADR-01's tree.

## Alternatives Considered
- *Split `:core:model` / `:core:data` / `:feature:*` modules now* — rejected:
  package boundaries deliver the same seams without module ceremony at current
  size. Challenger verdict: reject; revisit at threshold.
- *Fold `:serenity-android-common` contents into `:serenity-app` instead* —
  rejected: mediacodec is a shared capability, not app UI/domain;
  `:serenity-common` keeps it consumable by protocol libs.

## Testing Strategy
Module folding is behavior-preserving; existing suites run per-module and must stay
green, with the fold verified by compile gates on all affected modules.
