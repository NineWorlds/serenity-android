---
name: improve-architecture
description: "Turns shallow Android wrappers (Activity/Fragment/ViewModel/Repository) into deep modules with high leverage and testability. Covers layer structure, Dagger/Hilt DI, and modularization guidance. Each candidate carries a mandatory challenger critique (Beck/Fowler/Martin) presented alongside it so the user picks informed; the ADR gate requires an 'Alternatives considered' section with at least one rejected alternative."
compatibility: "GitHub Copilot, Android Studio Gemini, Claude Code"
allowed-tools: "file-search, code-search, file-read, file-write"
metadata:
  version: "1.0.0"
  triggers: "refactor-architecture, deepen-module, architecture-review, reduce-layers, simplify-module"
  tags: "architecture, refactoring, deepening, modules, testability, clean-architecture, adr, hilt, modularization"
  activation_phrase: "activate skill improve-architecture"
  applies_to: "**/*.java, **/*.kt, **/build.gradle.kts"
  prerequisites: "MVVM/MVI basics, Dagger/Hilt DI, Android module structure"
---

# Improve Codebase Architecture

**IMPORTANT**: Trust the first read, act on it, and reserve verification for the one mechanical gate at the end (the DoD check), not before every step.

## Standards Reference

This skill aligns with and enforces the project's architectural standards. Before execution, check for and respect:
- `AGENTS.md` (project root) — master agent conventions
- `architecture.md` or `ARCHITECTURE.md` — project-specific layer/module rules
- `.editorconfig` / `detekt.yml` — code style constraints

If these files exist, their rules **override** defaults in this skill.

**Conflict Resolution:** If `architecture.md` specifies patterns that conflict with this skill's defaults (e.g., MVI instead of MVVM, Redux over Repository pattern), adapt exploration accordingly:
- Always defer to project-specific architecture over this skill's examples.

---

## Quick Start

**Example invocation:** `activate skill improve-architecture on :feature:payments`

The skill will explore the target scope, identify shallow modules, present deepening candidates, and produce an ADR with the proposed architectural improvement.

---

## Path Resolution

All `references/` paths in this skill are **relative to this SKILL.md file's directory**:
- `references/modularization-guide.md` → `<this-directory>/references/modularization-guide.md`
- `references/testing-strategies.md` → `<this-directory>/references/testing-strategies.md`
- `references/adr-template.md` → `<this-directory>/references/adr-template.md`
- `references/deepening-patterns.md` → `<this-directory>/references/deepening-patterns.md`

Resolve paths from the directory containing this file before reading.

---

## Expertise

Finds **deepening opportunities** — turns shallow modules into deep ones. A shallow module has an interface nearly as complex as its implementation; a deep module delivers large behaviour behind a small interface. Also enforces correct layer structure, DI, and modularization.

**When to Activate:**
- Refactoring opportunities across modules or feature packages
- Reducing pass-through layers; improving testability
- Setting up or validating module/layer structure
- Improving AI-navigability (fewer files to bounce between)

---

## Setup Prerequisites

Before starting analysis, verify:

1. **Output directory exists**: Check AGENTS.md for a project-specific ADR path; if none specified, default to `.github/prompts/plans/adr/` (create if missing) and note the assumption in the ADR header
2. **Project structure is navigable**: Confirm `settings.gradle.kts` lists modules or `build.gradle.kts` files are discoverable
4. **Architecture pattern identified**: Clean Architecture, Clean Code, and Pragmatic Architecture are all valid; adapt exploration to match the project's style (e.g., MVI vs. MVVM)

If prerequisites are missing, report them to the user before proceeding.

---

## Hard Constraints (DO NOT)

- **DO NOT** generate code implementations in ADRs — prose descriptions only
- **DO NOT** cross team-ownership boundaries without explicit user confirmation
- **DO NOT** recommend modularization for modules with fewer than 5 files
- **DO NOT** merge classes that have different lifecycle scopes (e.g., Singleton repo into ViewModelScoped)
- **DO NOT** remove a UseCase that composes 2+ repositories (that's real orchestration)
- **DO NOT** propose deepening without first completing Phase 0 (reference loading)
- **DO NOT** skip the Definition of Done gate in the Verification section

---

## Architecture Foundations

Dependencies flow **inwards** — UI → Domain → Data. Never reverse.

> **For layer structure, DI rules, and modularization guidance, see:** `references/modularization-guide.md`

---

## Vocabulary

| Term | Definition |
|------|-----------|
| **Module** | Anything with an interface and implementation — class, package, or Gradle module |
| **Depth** | Leverage at the interface. Deep = large behaviour, small interface |
| **Seam** | Where behaviour can be altered without editing in place |
| **Adapter** | Concrete thing satisfying an interface at a seam |
| **Locality** | Change/bugs/knowledge concentrated in one place |

**Tests:** Deletion test — would deleting the module concentrate or scatter complexity? Seam rule — one adapter = indirection; two adapters = real seam.

---

## Phase 0: Load References

**Before beginning any analysis**, read the following reference files to ensure full context:

1. Read `references/modularization-guide.md` — module structure and DI rules
2. Read `references/testing-strategies.md` — dependency classification and testing patterns
3. Read `references/adr-template.md` — ADR format and behaviour rules
4. Read `references/deepening-patterns.md` — common refactoring patterns (consult during Phase 2)
5. Load the `refactoring` skill.

**Do NOT proceed to Phase 1 until all references are loaded.** These contain detailed guidance that the phases below summarize but do not repeat.

---

## Phase 1: Explore

### Scope Detection

| User asks about... | Strategy |
|-------------------|----------|
| A **module** (`:payments`) | Breadth-first — survey all packages, sample 1-2 files each |
| A **package** (`com.bank.sig.android.payments`) | All classes within + immediate collaborators |
| A **class** (`LoginActivity`) | Deep-dive — class + direct dependencies and callers |

### Exploration Approach

- Search for `*Repository.kt`, `*UseCase.kt`, `*Mapper.kt` across the scope
- Read public method signatures — do they add behaviour or just delegate?
- Trace call chains (Activity → ViewModel → Repository → DataSource) — count hops
- Count files per package — bloated (15+) often means multiple responsibilities
- **Module scope only:** Candidates must span ≥3 different packages/features

### Friction Signals

| Signal                     | What It Looks Like |
|----------------------------|-------------------|
| **Pass-through ViewModel** | Every method just calls `repository.sameMethod()` |
| **Anemic Repository**      | Wraps DataSource with no caching/mapping/orchestration |
| **Unnecessary UseCase**    | Single `invoke()` delegating to one repo method |
| **Mapper explosion**       | Dozens of tiny mapper files for single DTO fields |
| **Over-modularized**       | :feature:api/:impl/:data/:domain with one consumer |
| **God Class**              | 500+ lines, 10+ @Inject fields |
| **Scattered concern**      | Same concept touched in 5+ files across module |

---

## Phase 2: Present Candidates

List 3–7 numbered candidates:

```
### Candidate N: <Title>
**Files:** <paths>
**Problem:** <what makes it shallow — be specific>
**Solution:** <concrete merge/restructure — target module + new interface>
**Dep. Category:** In-process | Local-substitutable | Remote-owned | True-external
**Benefits:** <fewer files, better tests, domain benefit>
**Risk:** <what could go wrong>
```

### Challenger Critique (mandatory, per candidate)

**Before presenting the candidate list, run the challenger critique on EACH candidate** so the user's decision is informed — the critique is a decision input, not a veto that arrives after the pick.

For each candidate, answer the three voices (Beck/Fowler/Uncle Bob questions):
1. **Kent Beck** — "Can I simplify this and still get the job done?" Is there a smaller change that captures most of the depth gain?
2. **Martin Fowler** — "What's the invariants?" What state must stay consistent, and does the candidate's interface protect it?
3. **Robert C. Martin** — "What are the dependencies?" Which direction does knowledge flow, and does the candidate create a seam or just move the coupling?

Append a **Challenger** block to each candidate:

```
**Challenger:**
- Simplify: <smaller alternative or "none">
- Invariants: <state the candidate must protect, or "none">
- Coupling: <new dependency direction created, or "none">
- Verdict: **proceed** | **proceed with simplification** | **reject — <reason>**
```

Rules:
- The critique is **advisory**. The user decides. Do not loop on the critique; present it once, alongside the candidates.
- If the critique rejects a candidate, still list it — the user may overrule.
- If the critique suggests a simplification, offer it as a *variant* of the candidate (e.g. "Candidate 2a: same as 2 but with X") rather than replacing the candidate.

Wait for user to pick one.

### Edge Cases

| Situation | Action |
|-----------|--------|
| **No candidates found** (module is already deep) | Report "Module is already well-structured" with evidence. Suggest minor improvements if any exist, otherwise confirm no action needed. |
| **User rejects all candidates** | Ask clarifying questions: "What specific friction are you experiencing?" Re-explore with narrower scope based on feedback. |
| **Candidates span team-ownership boundaries** | Flag explicitly: "Candidate N crosses team boundary (owned by Team X). Proceed?" Do NOT continue without confirmation. |
| **Module has <5 files** | Report: "Module is too small for architectural deepening. Consider whether it should be absorbed into a parent module instead." |
| **Mixed Compose + XML Views** | Note which candidates affect UI layer; flag if solution assumes one UI toolkit over the other. |

---

## Phase 3: Design & Grilling Loop

### 3a. Classify Dependency

> **For full dependency classification table and testing strategies, see:** `references/testing-strategies.md`

Classify the chosen candidate's dependencies into: **In-process**, **Local-substitutable**, **Remote-owned**, or **True-external**. This determines the testing strategy.

### 3b. Design New Interface

1. New module name + package
2. Public interface (methods, params, returns, error contract)
3. What gets absorbed (classes that disappear)
4. Seam placement (where adapters live)

### 3c. "Design It Twice"

**Trigger condition:** Activate this step WHEN the candidate's interface has 3+ competing designs, OR the user expresses uncertainty about the proposed interface, OR the candidate has 4+ callers with different usage patterns.

Design 3 alternatives: (A) minimize interface, (B) maximize flexibility, (C) optimize for primary caller. Compare by depth, locality, seam placement. Select the design that maximizes depth while preserving locality.

### 3d. Testing Strategy

> **For detailed testing patterns, see:** `references/testing-strategies.md`

Summarize the before/after testing shift for the chosen candidate. Tests should move from mocking at every boundary to testing at the deepened interface only.

---

## Phase 4: Export to ADR

> **For full ADR template and behaviour rules, see:** `references/adr-template.md`

### Summary

- Output to `.github/prompts/plans/adr/ADR-<YYYYMMDD>-<kebab-case>.md`
- Max 150 lines, zero code blocks, prose only
- One ADR per analysis — sections per extraction (≤15 lines each)
- ADR must stand alone without the Analysis file
- **Mandatory "Alternatives considered" section:** the ADR must list at least one rejected alternative (use the rejected candidate(s) and challenger verdicts from Phase 2). An ADR without a rejected alternative is a decision record, not a decision — reject the ADR at the gate until it has one.
- Print file paths after writing

---

## When NOT to Deepen

| Condition                                        | Reason |
|--------------------------------------------------|--------|
| Metro `@Module` with only `@Provides`            | Configuration, not behaviour |
| Team ownership boundary                          | Organizational seam — respect it |
| Android entry point (Activity/BroadcastReceiver) | Framework-required; deepen delegates instead |
| Pass-through for planned second adapter          | Seam about to become real |
| UseCase composing 2+ repositories                | Real orchestration, not pass-through |

---

## Common Deepening Patterns

> **For full pattern catalogue with checklists and examples, see:** `references/deepening-patterns.md`

---

## Verification (Definition of Done)

**This is a mandatory gate.** Do NOT report completion until ALL checks pass.

After completing the analysis and ADR generation, verify:

| # | Check | Pass Criteria | Command (if applicable) |
|---|-------|---------------|------------------------|
| 1 | ADR line count | ≤ 150 lines | `wc -l <adr-file>` |
| 1b | Alternatives considered | ≥ 1 rejected alternative with reason | `grep -c "Alternatives Considered" <adr-file>` must be 1 and section non-empty | |
| 2 | No code blocks | 0 triple-backtick blocks in ADR | `grep -c '^\`\`\`' <adr-file>` → 0 |
| 3 | File references valid | All paths mentioned in ADR exist in project | Verify each path |
| 4 | Layer rules respected | No `android.*` imports proposed for Domain layer | Review proposed changes |
| 5 | Seam validity | Every proposed seam has ≥2 potential adapters (or justified) | Review seam design |
| 6 | DI consistency | Hilt/Dagger scope annotations compatible | Review DI changes |
| 7 | Hard constraints | Zero violations of Hard Constraints section | Review against list |
| 8 | Build verification (optional) | `./gradlew :affected-module:compileDebugKotlin` passes | Run if mechanical changes made |
| 9 | Hop count reduction | Trace primary call path; confirm hop count decreased by ≥1 | Trace: Caller → ... → DataSource |

**If any check fails:** fix the issue and re-verify before reporting completion.

**Smoke Test (mandatory before reporting):**
Trace ONE primary call-chain through the proposed deepened architecture end-to-end. Compare hop count before vs. after. The new design MUST reduce hops by at least 1. If it doesn't, the deepening adds indirection rather than removing it — revisit the design.

**Report format on completion:**
```
✅ Definition of Done — All checks passed
- ADR: <file path>
- Line count: N/150
- Code blocks: 0
- Seams validated: N
- Hard constraint violations: 0
```

---

## Implementation Checklist

- [ ] Phase 0 completed (all references loaded)
- [ ] Setup prerequisites verified (output dir, DI framework, architecture pattern)
- [ ] Candidate chosen + dependency category classified
- [ ] New interface designed
- [ ] Affected callers identified (mechanical changes only)
- [ ] Old shallow tests identified for deletion
- [ ] New test approach agreed (integration at new interface)
- [ ] No team-ownership boundaries violated
- [ ] Dagger/Hilt bindings updated in design
- [ ] Domain layer remains free of Android dependencies
- [ ] Repositories are main-safe (suspend + internal IO dispatch)
- [ ] ADR generated and Definition of Done gate passed
- [ ] Hard constraints checklist reviewed (no violations)
