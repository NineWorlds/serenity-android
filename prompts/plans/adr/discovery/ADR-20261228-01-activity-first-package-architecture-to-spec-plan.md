# ADR-20261228-01-activity-first-package-architecture → Spec Plan

**Source ADR:** `prompts/plans/adr/ADR-20261228-01-activity-first-package-architecture.md`
**Constraint:** Zero behavioral change — every spec must leave the full build and
existing test suites green; legacy code is deleted in Phase 5, never relocated.
**Pattern:** Behavior-preserving structural refactoring (source-root consolidation +
target-tree scaffolding with executable purity rules).

## Core Principle
Every spec closes with the app fully compiling, every existing test passing, and a
verifiable structural invariant (grep/AST-level) that would fail if the decision were
silently undone. Nothing is "moved twice": legacy mechanism packages relocate exactly
once (during the `java/` → `kotlin/` consolidation in Spec 1) and are then frozen
until Phase 5 deletes them; all new MVI code lands in the target tree created in
Spec 2. The dependency rule ("domain imports nothing") is enforced by an executable
test, not by review convention.

## Spec Breakdown

## Spec 1 — Source-Root Consolidation (`java/` → `kotlin/`)

**ADR Sections:** Extraction 1 (Source-root consolidation, P1); Testing Strategy.
**Exit Criterion:** `serenity-app/src/main/java/` no longer exists (or is empty and
removed from the source-set config); every source file — legacy included — lives
under `serenity-app/src/main/kotlin/`; full compile + test suite green with the same
passing count as the recorded baseline.

### Rule
Every move is verbatim — zero semantic edits ride along with relocation.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Move all `java/` sources (incl. `AndroidTV.java` and legacy UI code) to `kotlin/` | Single mechanical relocation; later moves must never cross two roots |
| Update any source-set references in `serenity-app/build.gradle.kts` if they name `src/main/java` explicitly | The build must keep compiling after the move |
| Move test sources in `src/test/java/` to `src/test/kotlin/` the same way | Test relocation mirrors main; suites stay green as the regression harness |
| Regenerate `feature_package_structure.puml` root-level entries | Same-PR doc rule from the ADR |

### Why It Is Safe
Moves are IDE-executed refactorings (or scripted `git mv`) with no content edits, so
compilation and tests are the complete verification surface. Rollback is a single
`git revert` of the move commit. The only risk — build-script source-set assumptions —
is explicitly checked in the phase verification.

### TDD Anchors
- Baseline GREEN: full test count recorded before any move (Phase 1 of the spec).
- Post-move GREEN: identical test count and compile success after the move.
- Structural assertion: zero files remain under `src/main/java` (grep/find gate).
- Structural assertion: zero source-set blocks still reference `src/main/java`
  for `serenity-app`.

## Spec 2 — Target Tree & Executable Purity Rules

**ADR Sections:** Extraction 2 (Activity-first packages, P1); Extraction 3
(Promotion-only shared buckets, P2); Consequences (Risks); Testing Strategy.
**Exit Criterion:** The package tree `us.nineworlds.serenity.{domain,data,activity,di}`
exists with placeholder-free conventions documented in package-info files; a
structure-enforcing test suite proves: (a) every class under `domain/` has zero
`android.*` and zero `androidx.*` imports, (b) the promotion-only buckets
(`ui/androidtv/`, `ui/common/`, `ui/navigation/`) do not exist yet, and (c) legacy
mechanism packages remain untouched (frozen until Phase 5). Full suite green.

### Rule
The dependency rule is executable: a failing import in `domain/` fails the test
suite, not a code review.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Create `domain/model/`, `domain/repository/`, `domain/mvi/`, `data/`, `activity/`, `di/` package roots (package-info.md documenting each) | The tree all Phase 1+ code lands in; conventions live next to the code |
| Structure test: `domain/` purity (scan sources for `android.`/`androidx.` imports) | Turns ADR Extraction 2's rule into a failing test |
| Structure test: promotion buckets absent (`ui/androidtv/`, `ui/common/`, `ui/navigation/` must not exist) | Turns Extraction 3's two-consumer rule into a failing test — creating a bucket without a second consumer fails CI |
| Structure test: legacy mechanism packages frozen (inventory of legacy roots unchanged) | Guard against accidental relocation of Phase-5-deletion code |
| Regenerate `feature_package_structure.puml` with the new tree | Same-PR doc rule |

### Why It Is Safe
Spec 2 adds only new files (package-info docs, one test class) — no production code
moves or edits, so the rollback boundary is "delete the new files." The structure
tests run against the consolidated single root from Spec 1, which is why Spec 2
depends on Spec 1.

### TDD Anchors
- Tracer bullet: purity test asserts `domain/` (empty or with existing pure classes)
  has zero `android.`/`androidx.` imports — passes on the empty tree.
- Behavior: a fixture violating the purity rule fails the test (drive the test
  engine against an intentionally violating fixture in test resources).
- Behavior: creating `ui/androidtv/` fails the promotion-bucket test (proven by the
  same fixture mechanism).
- Behavior: legacy package inventory test detects any file added/removed under the
  frozen legacy roots.

## Dependency Chain

```
Spec 1 (Source-Root Consolidation)
   │
   └──► Spec 2 (Target Tree & Purity Rules)
          │
          └──► (downstream, out of scope here: Phase 1 gates of ADR-03/04/05
                land code into the tree this spec creates)
```

Specs are strictly sequential; Spec 2's structure tests operate on the consolidated
root and would produce false results against the split root.

## Non-Negotiable Rules Across All Specs

1. **Baseline GREEN first** — every spec's Phase 1 records the passing test count
   before any change; the same count must pass at close.
2. **Zero semantic edits in moves** — relocation and refactoring never mix in the
   same task.
3. **Legacy code is frozen, not relocated, after Spec 1** — deleted in Phase 5.
4. **The dependency rule is executable** — `domain/` purity is a test, not a comment.
5. **Promotion buckets stay absent** — `ui/androidtv/`, `ui/common/`,
   `ui/navigation/` may only be created when a second real consumer exists, and the
   structure test enforces their absence until then.
6. **Same-PR documentation** — `feature_package_structure.puml` regenerates in every
   spec that changes the tree.
7. **Working binary at every close** — `assembleDebug` (or equivalent) plus the full
   test suite pass at every phase gate.
