# ADR-20261228-02-gradle-module-roles-and-removals → Spec Plan

**Source ADR:** `prompts/plans/adr/ADR-20261228-02-gradle-module-roles-and-removals.md`
**Spec format:** Standard GSD (per skill decision tree — no significant testable
logic; build-graph restructuring, dependency pruning, module removal).
**Constraint:** Behavior-preserving; every spec close leaves all modules building
and every per-module test suite green. Removals are scheduled, never surprise.

## Core Principle
Module roles are decided by testable rules, not convention: the deletion test for
`:serenity-android-common`, the pure-Kotlin kernel rule for `:serenity-common`, and
the dependency-direction rule (`:serenity-app` → protocol libs → `:serenity-common`,
UI never touching protocol libs). These become executable verification gates — a
`verify_module_rules.sh` script embedded in every spec's Final Verification — so the
ADR's dependency discipline survives review fatigue. Removal work is explicitly
scheduled against consumer migrations, not done opportunistically.

## Spec Breakdown

## Spec 1 — Kernel Role & Dependency Direction (Extractions 1–3)

**ADR Sections:** Extraction 1 (no new modules, P1); Extraction 2 (`:serenity-common`
kernel role, P1); Extraction 3 (`:emby-lib` demotion, P1); Consequences.
**Exit Criterion:** `:serenity-app` declares its layers as packages (no new Gradle
modules added); `:emby-lib`'s `api(project(...))` dependencies are demoted to
`implementation` unless types appear in public signatures; the dependency-direction
gate passes: `:serenity-app` → `:emby-lib`/`:jellyfin-lib` → `:serenity-common`, and
no module pulls protocol libs transitively. All modules build; suites green at
baseline.

### Rule
Dependency visibility is a seam decision: `api()` is only justified when a type
appears in the module's public signatures.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Record the "no new modules" decision in the package-architecture docs (ADR-01 tree is the structure) | Decision needs a home; the ADR-01 package-info tree is it |
| `:emby-lib` `api()` → `implementation` audit and demotion | Stops transitive protocol-lib leakage at the earliest point; consumer build impact surfaces now |
| Build `verify_module_rules.sh`: dependency-direction gate (gradle dependencies report assertions) + `:serenity-common` purity scan (no `android.*`/`androidx.*`) | The kernel rule and direction rule become executable here and are reused by Spec 2 |
| Regenerate module-graph docs if any exist | Same-PR doc rule |

### Why It Is Safe
The demotion is reversible in one line per dependency. The gate script is additive.
Consumer breakage from demotion is detected by compile gates across all modules —
the baseline run records the pre-change state, and any breakage is a mapper-placement
decision per the ADR (`data/mapper/` is the one home).

### TDD Anchors
- Baseline GREEN: all seven modules build; per-module suites green before changes.
- Structural: dependency report shows no transitive protocol-lib leakage into
  UI-facing modules.
- Structural: `:serenity-common` source scan has zero `android.`/`androidx.` imports.

## Spec 2 — Module Fold & Scheduled Removals (Extractions 4–5)

**ADR Sections:** Extraction 4 (fold `:serenity-android-common` into
`:serenity-common`, P2); Extraction 5 (`:subtitle-converter` removal at player
slice, P3); Consequences (Risks).
**Exit Criterion:** `mediacodec/` (2 files) lives in `:serenity-common`;
`:serenity-android-common` is removed from `settings.gradle.kts` with all its
consumers re-pointed; `:subtitle-converter` remains building but carries a scheduled
removal marker tied to the player slice; `settings.gradle.kts` audit confirms the
target end-state (6 modules after Phase 5); all suites green at baseline.

### Rule
Removals follow consumers: no module is deleted while any consumer still references
it; the deletion test (fails for `:serenity-android-common`) is the justification,
consumer migration is the mechanism.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Move `mediacodec/` sources into `:serenity-common` | The fold's only content; two files, behavior-preserving |
| Re-point `:serenity-android-common` consumers to `:serenity-common` | Consumers don't churn twice; fold and re-point are one concern |
| Remove `:serenity-android-common` from `settings.gradle.kts` and delete its build files | The fold completes only when the module is gone |
| Add `:subtitle-converter` scheduled-removal marker (memory log + settings comment) | Coupled to the player slice; documented so Phase 5 can't miss it |
| Extend `verify_module_rules.sh` with module-presence/absence assertions | The gate evolves with the graph |

### Why It Is Safe
The fold moves two files and re-points build references — compile gates across all
modules catch any missed consumer. Rollback is `git revert` of the fold commit. The
`:subtitle-converter` removal is deliberately NOT executed here: it is gated on the
player slice landing Media3 native subtitles (ADR-03's slice plan), and executing it
early would break the player.

### TDD Anchors
- Baseline GREEN: all modules (pre-fold set) build; suites green.
- Structural: `settings.gradle.kts` no longer contains `:serenity-android-common`.
- Structural: `mediacodec` sources exist only under `:serenity-common`.
- Structural: dependency-direction gate still passes post-fold.

## Dependency Chain

```
Spec 1 (Kernel Role & Dependency Direction)
   │
   └──► Spec 2 (Module Fold & Scheduled Removals)
          │
          └──► (Phase 5, out of scope: :subtitle-converter removal executes
                with the player slice; :serenity-android-common deletion
                completes here; final module count = 6)
```

Specs are strictly sequential: Spec 2's fold lands on the dependency direction
Spec 1 establishes (the fold's consumers must already be leakage-free to re-point
cleanly).

## Non-Negotiable Rules Across All Specs

1. **Baseline GREEN first** — all modules build, suites green, counts recorded
   before any change.
2. **`api()` only for public-signature types** — the demotion audit documents each
   decision (demoted vs. retained and why).
3. **The dependency direction is executable** — `verify_module_rules.sh` gates
   every spec close.
4. **`:serenity-common` stays pure Kotlin** — purity scan in the gate.
5. **Removals follow consumers** — nothing is deleted while referenced; the
   `:subtitle-converter` removal is scheduled, not opportunistic.
6. **G6 stays open** — whether `:serenity-common` grows into the cross-app domain
   module is out of scope for both specs (recorded in memory, not decided).
7. **Working binary at every close** — full `assembleDebug` + per-module suites.
