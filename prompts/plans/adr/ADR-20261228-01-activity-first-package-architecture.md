# ADR-20261228-01-activity-first-package-architecture

> PRD counterpart: `todo/migrate-to-compose-prd.md` §D5 (PRD §10 maps this to "ADR-5").
> Execution order: 1 of 3 — gates Phase 1 and every subsequent slice. Companion ADRs:
> ADR-20261228-02 (Gradle module roles), ADR-20261228-03 (strangler-fig slice strategy).

## Status
Proposed

## Context
The source tree is fragmented by legacy mechanism (`ui/activity/`, `ui/leanback/`,
`ui/video/`, `fragments/`, `widgets/`) spread across parallel `java/` and `kotlin/`
source roots. The Compose/MVI migration needs a structure where the
domain-imports-nothing dependency rule is visible at the first directory listing,
and where platform seams (TV vs. mobile) are glanceable rather than grep-able.
This decision gates Phase 1 and every subsequent slice.

## Analysis Findings
| Metric | Value |
|--------|-------|
| File(s) | `:serenity-app` source trees (`java/`, `kotlin/`) |
| Fragmentation | UI code organized by mechanism, not by feature; two parallel source roots |
| Testability | Unaffected — behavior-preserving relocations |

**Key issues:**
- Change locality is broken: one feature spans many mechanism packages.
- Every future move crosses two source roots, doubling relocation cost.
- No visible boundary between domain and presentation code.

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why This Order |
|---|-------|---------------|----------|----------------|
| 1 | Consolidate `java/` into `kotlin/` | In-process | P1 | Mechanical; unblocks all later moves |
| 2 | Activity-first, feature-sliced packages | In-process | P1 | The tree all new code lands in |
| 3 | Promotion-only shared buckets | In-process | P2 | Populated only when a second consumer exists |

## Extraction Details
### 1. Source-root consolidation (P1)
Move all sources from `java/` into `kotlin/`. Zero semantic change; performed early
so no subsequent relocation crosses two roots. Legacy XML-era code is deleted in
Phase 5, never relocated.

### 2. Activity-first packages (P1)
New code lives under `us.nineworlds.serenity` in `domain/` (pure Kotlin, zero
`android.*` imports: `model/`, `repository/`, `mvi/`), `data/` (repository
implementations, mappers), `activity/<feature>/` (one package per Activity shell:
Contract, ViewModel, Screen — e.g. `serverselection/`, `login/`, `player/`,
`manualserver/`), and `di/` (Toothpick modules).

### 3. Promotion-only shared buckets (P2)
`ui/androidtv/`, `ui/common/`, `ui/navigation/` start empty and are created only on
promotion: shared by 2+ Activities on one platform goes to `ui/androidtv/`; shared
by 2+ platforms means first asking whether it is a domain model (then `domain/`);
business logic never promotes into `ui/`. Platform variants live inside the owning
feature (`activity/main/mobile/` appears with the first mobile slice).

## Mandatory Skills & Skill Consideration
- **Mandatory — `codebase-design`** (all work, every extraction): all package, seam,
  and promotion decisions use the deep-module vocabulary (module, interface, seam,
  adapter, depth, locality). The promotion rule is a seam rule: one adapter is a
  hypothetical seam, two adapters are a real seam — shared buckets are created only
  when two real consumers exist. The `:serenity-android-common` fold (see ADR-02)
  is a deletion-test application.
- **Mandatory — `refactoring`** (Extraction 1): the `java/` to `kotlin/` consolidation
  is a surgical, behavior-preserving move set — exactly its charter. No component
  redesign; moves land verbatim.

## Consequences
**Enables:**
- Per-feature change locality; one feature, one package.
- A future `:feature:*` Gradle split mapping cleanly onto `activity/<feature>/`.
- Domain purity enforced by structure, not review comments.

**Risks:**
- Pre-built shared buckets become dumping grounds — mitigated by the
  two-consumer promotion rule.
- Navigation keys scattered across activity packages — mitigated by
  `ui/navigation/` promotion when a second Activity needs them.
- Documentation drift — mitigated by regenerating `feature_package_structure.puml`
  in the same PR per the same-PR doc rule.

## Alternatives Considered
- *Feature-first top-level axis* (`main/ui/...` as sibling feature roots) — rejected:
  hides the dependency rule and the platform seam; the user proposal is partially
  adopted inside `activity/<feature>/` instead. Challenger verdict: reject as the
  top-level axis.
- *Pre-built platform packages from day one* (`ui/androidTv/<feature>` plus
  `ui/common/<feature>`) — rejected: violates the two-adapter rule; predictions
  become dumping grounds. Challenger verdict: reject.
- *Single `ui/features/<feature>` tree* — superseded by this decision.
- *Branch-based `AdaptiveMediaCard`* selecting design systems inside one composable —
  rejected: leaks device type into call sites; the package is the seam.
- *Slot-based platform theming* — rejected: hides platform semantics behind slot
  contracts and contradicts the platform-isolation direction.

## Testing Strategy
No behavioral change; existing test suites move with their sources and must stay
green, verified by compile and test gates per move.
