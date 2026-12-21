---
name: adr-to-specs
description: Converts an ADR (Architecture Decision Record) into one or more phased implementation specs. Phase 1 generates a spec-to-plan guide (the decomposition strategy). Phase 2 generates the executable spec files — either standard GSD specs or strict TDD specs. Use when a user provides an ADR path and wants to convert it into actionable implementation plans.
compatibility: "Kotlin, Android, JVM, Clean Architecture"
metadata:
  version: "1.7.0"
  category: "planning"
  tags: "adr, spec, planning, tdd, sdd, phased-development, architecture"
  activation_phrase: "activate skill adr-to-specs"
  applies_to: "prompts/plans/adr/*.md"
  prerequisites: "A resolved ADR file in prompts/plans/adr/"
---

# ADR → Specs

Converts an Architecture Decision Record (ADR) into one or more phased implementation specs
ready for execution. The skill operates in **two sequential phases**, each ending with a hard
`[WAIT FOR APPROVAL]` gate.

---

## Phase 0: Pre-Flight Loading (MANDATORY — do not skip)

Before starting either phase, load all required context:

1. Read `prompts/agents/SPEC_WRITER.md` — persona and mandate for spec generation
2. Read `prompts/templates/TASK_SPEC.md` — canonical standard GSD spec format
3. Read `prompts/templates/phase_manifest.yml` — manifest template
4. Read `prompts/plans/sdd_implementation_v1.md` — SDD protocol rules
5. Read the target ADR file in full (path provided by user or discovered via file list)
6. Read `prompts/plans/adr/adr-acp-mcp-to-spec-plan.md` — **gold-standard spec-to-plan guide example**
7. Read `.agents/skills/adr-to-specs/templates/TDD_TASK_SPEC.md` — **fill-in TDD spec template (used in Phase 2 for TDD specs)**
8. Read `.agents/skills/adr-to-specs/templates/ADR_REQUIREMENTS_TEMPLATE.yml` — **fill-in requirements manifest template (used in Phase 1.5)**
9. **If generating TDD specs:** attempt `Activate Skill: tdd` — read `.agents/skills/tdd/SKILL.md` if present.
   The TDD skill reinforces and extends the rules already embedded in this skill and its template.
   If the TDD skill is absent, this skill is fully self-sufficient — proceed without it.

**Do NOT proceed to Skill Phase 1 until items 1–8 are loaded.**

---

## Skill Phase 1: Spec-to-Plan Guide Generation

### Goal
Produce a **spec-to-plan guide** — a human-readable decomposition strategy that maps the ADR's
decisions into a sequenced list of named specs, each with a clear exit criterion, a dependency
chain, TDD anchors, and a "what goes together / why" rationale.

This guide becomes the **blueprint** that Phase 2 turns into executable spec files.

### Output Location

```
prompts/plans/adr/discovery/<adr-slug>-to-spec-plan.md
```

Where `<adr-slug>` is the ADR's filename without the `.md` extension.
Example: `ADR-20260725-acp-mcp-feature-modularization` → `ADR-20260725-acp-mcp-feature-modularization-to-spec-plan.md`

### Content Requirements

The guide MUST follow the structure of `prompts/plans/adr/adr-acp-mcp-to-spec-plan.md` exactly,
adapted for the target ADR's content. Required sections:

#### 1. Header Block
```markdown
# <ADR Title> → Spec Plan
**Source ADR:** `<adr-filename>.md`
**Constraint:** [Key non-negotiable runtime/binary constraint from the ADR — e.g. "both modes must work at all times"]
**Pattern:** [Dominant refactoring/implementation pattern — e.g. strangler-fig, extract-interface, vertical slice]
```

#### 2. Core Principle
State the governing execution principle in 2–4 sentences. Answer: "What must always be true
at the end of each spec?" (working binary, no broken tests, strangler seam closed, etc.)

#### 3. Spec Breakdown
For **each spec** in the decomposition, write a section structured as:

```markdown
## Spec N — <Title>

**ADR Phases / Sections:** [Reference the ADR section(s) this spec implements]
**Exit Criterion:** [Observable, verifiable statement — what must be true when this spec closes]

### Rule
[One sentence: the single non-negotiable rule for this spec]

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| [Change 1] | [Rationale] |
| [Change 2] | [Rationale] |

### Why It Is Safe
[2–3 sentences: why existing behaviour is preserved / what the rollback boundary is]

### TDD Anchors
- [Behaviour 1 to drive with a test — specific and concrete]
- [Behaviour 2]
- ...
```

#### 4. Dependency Chain
A visual ASCII dependency diagram showing which specs must complete before others can start.

#### 5. Non-Negotiable Rules Across All Specs
A numbered list of project-wide rules that apply to every spec (baseline GREEN, strangler
seam order, AppGraph compileability, final GREEN verification, etc.).

### Decomposition Rules (Enforced)

When deciding spec boundaries, apply these rules in priority order:

1. **Working binary at every close**: Every spec must leave `./gradlew :cli:shadowJar` (or equivalent)
   passing and both primary modes (if multiple modes exist) producing expected output.
2. **Strangler seam before deletion**: New interface introduced AND wired AND old callsite removed —
   all in the same spec. Never introduce without wiring; never delete without replacing.
3. **One breaking change per spec**: Isolate each breaking interface change to its own spec with a
   focused TDD cycle and a clean rollback boundary.
4. **Ring enforcement last**: `build.gradle.kts` dependency removals are always the *last task* in
   the spec that cleans the ring — they are the gate, not an intermediate step.
5. **Baseline GREEN first**: Phase 1 of every generated spec runs the full test suite before any
   production code changes.
6. **Vertical slices over horizontal**: Each spec delivers observable capability, not just additive
   internal types that don't improve the running binary.

### Size Guidance

| ADR scope | Expected spec count |
|-----------|-------------------|
| Single class extraction | 1–2 specs |
| Module creation + wiring | 2–4 specs |
| Multi-module restructure | 4–7 specs |
| Full protocol/architecture migration | 5–9 specs |

### [WAIT FOR APPROVAL]
**Do not proceed to Skill Phase 1.5 until the user approves the spec-to-plan guide.**

---

## Skill Phase 1.5: ADR Requirements Extraction (MANDATORY — runs after plan approval, before spec generation)

### Why This Phase Exists

This phase exists because requirements that stay only in the LLM's context window
will be omitted. Context windows drift, compress, and forget under the cognitive
load of generating multiple long spec files. A requirement written to disk cannot
be forgotten. A requirement that was never written down was never a constraint.

**Determinism rule:** requirement extraction MUST be done by `.agents/skills/adr-to-specs/scripts/extract_adr_requirements.py`,
not by the LLM. The script is deterministic; the LLM is not. Any gap found after running
the script MUST be resolved before Phase 2 begins — see the Gap Resolution Loop below.

### Protocol

**Every step below uses a tool call. No step is mentally simulated.**

#### Step 1 — Run the extractor script
Use the `bash` tool to execute:
```bash
python3 .agents/skills/adr-to-specs/scripts/extract_adr_requirements.py \
  <path/to/ADR.md> \
  --plan <plan-name> \
  --out  prompts/plans/<plan-name>/memory/adr_requirements.yml
```
This overwrites any existing manifest. It is the single source of truth.
Do NOT manually edit or supplement the manifest before completing Steps 2–5.

Expected output on stderr:
- `Parsed N sections from <adr>.md`
- `Extracted N candidate requirements`
- `✅ Wrote N requirements to <path>`
- Requirements-by-section summary

If the script exits non-zero, fix the error before proceeding.

#### Step 1a — Manual refinement of extractor output (PERMITTED, with limits)
After Step 5 approval, the manifest MAY be hand-refined — the extractor is
recall-oriented and deliberately over-captures; human refinement tightens keywords
(e.g. replacing generic sentence-initial words with concrete contract names). When
refining, PRESERVE the extractor's structural guarantees:

- **`context: "behavior"`** on BEHAVIORAL_INVARIANT requirements — these must match
  inside a spec task block or behavior-inventory row, NOT merely anywhere in the spec
  text. Stripping this field reintroduces mention-only coverage, where a keyword like
  the name of an enclosing class silently satisfies a requirement whose substance
  (a specific test or classification behavior) was never specified.
- **`require_all: true`** on retention/enumeration requirements ("retains ... for
  `A`, `B`, and `C`") — every listed name must appear in qualifying spec segments.
  Single-keyword matching lets any one name (often just the enclosing class) satisfy
  the whole list, hiding omitted items.
- Numeric-composition requirements (Tier 7: "duplicated three times across ...") —
  these encode a completeness contract: the spec must account for ALL N sites. Do not
  delete them after refinement even if they look awkward; they are what forces
  "all call sites migrated" checks into wiring phases.

If refinement drops any structural field, re-run the extractor and merge carefully.

#### Step 2 — Parse-check the manifest
Use the `bash` tool to confirm the emitted YAML is valid:
```bash
python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \
  prompts/plans/<plan-name>/memory/adr_requirements.yml
```
(No spec files yet — confirms the YAML parses cleanly.)
Expected: `Spec files checked: 0` and no parse errors.
If exit code 2 (parse error), re-run the extractor — do not hand-edit.

#### Step 3 — Validate against existing specs (if any exist)
If spec files have already been generated for this plan, run the full coverage check now:
```bash
python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \
  prompts/plans/<plan-name>/memory/adr_requirements.yml \
  prompts/plans/<plan-name>/SPEC-*.md
```
Capture the full output. Proceed to the Gap Resolution Loop (Step 4) if any
requirements are uncovered (`exit code 1`). If all covered (`exit code 0`), skip to Step 5.

#### Step 4 — Gap Resolution Loop (MANDATORY if any gaps exist)

This loop MUST run to completion before Phase 2 begins. It cannot be skipped,
deferred, or replaced with a verbal acknowledgement.

```
WHILE verify_adr_coverage.py exits with code 1:

  a. Read the full uncovered requirement list from the verifier output.

  b. For EACH uncovered requirement R-NNN:
       i.  Identify which spec file the requirement belongs in, by ADR section.
           (Use the spec-to-plan guide: which spec covers that ADR phase/section?)
      ii.  Add the requirement to that spec — in the most appropriate phase:
             - Data type / interface shape  → Context section AND a RED task testing
               the specific property
             - Enum variant count           → RED task with `values().size == N`
             - Module placement constraint  → Standards Compliance AND a REFACTOR
               task confirming no cross-ring imports
             - Behavioral invariant         → new RED→GREEN→REFACTOR task group
               in the appropriate behavior phase
             - No suitable existing phase   → add a new phase in correct position
     iii.  Confirm the spec now contains at least one keyword from the requirement
           verbatim. If the keyword is too narrow, update the spec text to state
           the requirement explicitly, then update the keyword to match.
      iv.  If the spec is a TDD spec, re-run the structural validator:
             python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py <modified-spec.md>
           Fix any R01–R14 violations before continuing.

  c. Re-run the full coverage check:
       python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \
         prompts/plans/<plan-name>/memory/adr_requirements.yml \
         prompts/plans/<plan-name>/SPEC-*.md

  d. IF exit code == 0 → exit loop.
     IF exit code == 1 → return to step (a).
     Maximum iterations: 5. If gaps persist after 5 iterations, STOP and
     surface the uncovered list to the user with a full explanation of what
     manual intervention is needed.
```

**Coverage Correction Principles (same as Phase 2 loop):**
- Fix the specs to cover the requirement; do NOT weaken keywords to create false coverage
- A requirement is genuinely covered only when the spec text makes it clear to a human
  reader that the requirement will be implemented — not just that a keyword appeared
- If a keyword is genuinely too narrow, update both the spec text AND the keyword

#### Step 5 — Present the manifest summary for approval
Present the completed and validated manifest to the user. Show:
- Total requirement count
- Counts by section
- Coverage result (`N/N covered` or the remaining gap count with explanations)
- Any ADR sections that produced zero requirements (explain why)

### Output Location
```
prompts/plans/<plan-name>/memory/adr_requirements.yml
```

### Script Location
```
.agents/skills/adr-to-specs/scripts/extract_adr_requirements.py
```

### [WAIT FOR APPROVAL]
**Do not proceed to Skill Phase 2 until the user approves the requirements manifest.**

---

## Skill Phase 2: Spec File Generation

### Goal
For each spec in the approved plan guide, generate a complete, executable spec file
following the SDD protocol. Before generating, ask the user:

> "Should I generate **standard GSD specs** (phased task lists) or **TDD specs** (strict
> red-green-refactor with behaviour inventory)? Or a mix — TDD for complex logic, standard
> for structural wiring?"

**Then wait for the user's answer before writing any spec files.**

### Spec Type Decision Tree

```
User chooses TDD?
├── YES → Apply TDD Spec Format (see below) for ALL specs
├── NO  → Apply Standard Spec Format (see below) for ALL specs
└── MIX → Ask per-spec: "Spec N has [X] TDD anchors — apply TDD format?" for each spec
```

---

### Standard GSD Spec Format

Follow `prompts/templates/TASK_SPEC.md` exactly. Each spec file MUST include:

**Header**
- Title using `# [SPEC] <Title>`
- Goal section (high-level objective in 2–4 bullets)
- Context section (current state, constraints, file paths)
- Standards Compliance checklist
- Impact Surface (what might break, who uses affected files)
- Risk & Rollback section

**Phases** (minimum 3 phases per spec)
- Phase 1: Discovery & Baseline GREEN — ALWAYS first; run full test suite, record count
- Phase N (middle): Implementation phases — one concern per phase
- Final Phase: Final Verification & Coverage

**Each Phase includes:**
- Task list with `- [ ] Task N.N:` checkboxes
- Verification block with exact shell commands
- `### [WAIT FOR APPROVAL]` gate at end

**Final Deliverables section**: explicit file list with paths

**Discovery & Learning Log section**: pre-populated with known impact items from the ADR

**Cleanup & Manual Actions section**: non-agent tasks

---

### TDD Spec Format (Strict)

**Activate the TDD skill if present (opportunistic, not blocking):**
> `Activate Skill: tdd` → Read `.agents/skills/tdd/SKILL.md` if available.
> The TDD skill reinforces the rules already embedded in this skill.
> If it is absent, all TDD rules needed to generate a correct spec are
> contained in this skill and the `TDD_TASK_SPEC.md` template — proceed without it.

**Template to use:** `.agents/skills/adr-to-specs/templates/TDD_TASK_SPEC.md`
> Every TDD spec file is produced by filling in this template — not by writing free-form.
> The template is derived from the TDD skill's rules. If any detail in the template
> conflicts with the TDD skill or its references, **the TDD skill wins**.
> The template embeds the TDD skill's Hard Rules at the bottom as an executor reference.

#### Pre-Spec Behavior Planning Gate (MANDATORY — runs before filling the template)

Before writing a single phase or task, present this plan to the user and **wait for approval**:

```
## Proposed Interface
[Public interface/class signatures the spec will introduce or modify]

## Behaviors to Test (vertical-slice execution order)
1. [Most critical behavior — tracer bullet candidate]
2. [Next behavior]
...
[Every TDD anchor from the spec-to-plan guide must appear here]

## System Boundaries to Mock
- [External API / infrastructure adapter / cross-ring boundary 1]
- [Reason it is a boundary, not an internal collaborator]
```

**Rules for this gate:**
- Count behaviors here first — phase count is derived from this list, not the reverse
- Only list mocks for true system boundaries (see mocking rule below)
- Do NOT proceed to filling the template until the user approves this plan
- If the TDD skill is available, its Phase 1 planning workflow supersedes this gate

TDD specs MUST enforce the following (sourced from `.agents/skills/tdd/SKILL.md` and its references):

#### Mandatory TDD Spec Structure

**Header** (same as standard spec: Goal, Context, Standards Compliance, Impact Surface, Risk & Rollback)

**Phase 1: Discovery & Setup** (ALWAYS)
- Task 1.1: Initialize `memory/phase_manifest.yml` from template
- Task 1.2: Verify test dependencies in `build.gradle.kts`
- Task 1.3: Confirm test package directory exists
- Task 1.4: Confirm target test file does NOT exist (clean slate)
- Task 1.5: Run baseline test suite; record passing count in manifest

**Phase 2: Tracer Bullet** (ALWAYS — the first RED→GREEN cycle)
- Proves the test infrastructure wires correctly
- ONE test → ONE minimal skeleton → GREEN
- Must fail to compile before skeleton exists; must pass after

**Phase N (3..N-2): Incremental Behavior Phases**
Each phase MUST:
- Be named for the **behavior** it implements (not the class or method)
- Contain **strict vertical TDD tasks** in this pattern:
  ```
  - [ ] Task N.1: RED   — Add test: `<behavior description>`  [Describe exact assertion]  Verify RED.
  - [ ] Task N.2: GREEN — Add `<method/class>` with body: `<minimal implementation>`. Verify GREEN.
  - [ ] Task N.3: RED   — Add test: `<next behavior>`. Verify GREEN with no additional code.  [if falls out for free]
  - [ ] Task N.X: REFACTOR — [specific refactor to apply; or "No structural changes needed"]
  ```
- End with a Verification block: `./gradlew :<module>:test --tests "<TestClass>.*"`
- End with `### [WAIT FOR APPROVAL]`

**Phase N-1: Illegal/Guard/Edge Cases** (if the spec has FSM transitions, guards, or validation)
- Dedicated phase for all error/guard behaviors
- Must test that illegal operations are silently discarded or produce correct errors

**Phase N (Wiring/Integration)**: Migrate production code to use the new tested component
- This phase is GREEN-only: no new tests, existing test suites are the regression harness
- Every task step must leave all tests passing before proceeding to the next
- Ends with zero references to the old implementation pattern

**Final Phase: Documentation & Diagrams** (if applicable)
- Update relevant `.md` docs and `.puml` diagrams
- Surgical edits only — no prose outside changed sections

**Final Phase: Final Verification & Coverage**
- Run full test suite for all affected modules
- Run JaCoCo coverage check for new files (≥80% instruction coverage)
- Run JaCoCo coverage check for modified files (must not regress)
- Update `memory/phase_manifest.yml` — all phases COMPLETED

#### TDD Hard Rules (Non-Negotiable in Generated Specs)
Sourced from `.agents/skills/tdd/SKILL.md` Hard Rules section and reference documents.
These MUST appear as explicit constraints in the spec's Context section:

```
- MockK without annotations — `mockk<T>()` only; NO `@MockK`; NEVER `relaxed = true`
- AssertK for all assertions (`assertThat(x).isEqualTo(y)`)
- Turbine for StateFlow / SharedFlow / Flow testing
- `runTest(UnconfinedTestDispatcher())` for all coroutine tests
- Strict vertical TDD: one RED → minimal GREEN → REFACTOR, repeat
- NO horizontal slicing — never write test N+1 before test N is GREEN
- Mock at system boundaries only — never mock internal collaborators or your own classes
- Test observable behaviour through public interfaces only — never test private methods
- Never refactor while RED — reach GREEN first
- All new code in the correct module — zero cross-ring imports
```

> **Mocking boundary rule** (from `tdd/references/mocking.md`): mock external APIs,
> system boundaries, and infrastructure adapters only. Never mock domain classes,
> internal collaborators, or anything you control. POJOs and data classes are
> used directly — never mocked.
>
> **System boundary classification for this project's Clean Architecture rings:**
> - ✅ MOCK: external SDK clients (`ClientSessionOperations`, MCP SDK types, `AgentClient`)
> - ✅ MOCK: infrastructure I/O adapters at the `:domain` interface boundary
>   (`FileSystem`, `ProcessRunner`, `SessionManager`) when testing `:features:*` or `:cli`
> - ✅ MOCK: cross-ring interfaces when the class under test is in an outer ring
>   and the dependency is in an inner ring and cannot be constructed cheaply
> - ❌ DO NOT MOCK: domain data classes, value objects, sealed classes (`AgentState`, `RunEnvironment`, `ToolSource`)
> - ❌ DO NOT MOCK: domain classes you own that have no I/O (`DefaultToolRegistry`, `AgentSessionConfig`)
> - ❌ DO NOT MOCK: internal collaborators within the same module
> - **Rule of thumb**: if constructing the real thing requires no I/O and no network, use the real thing

#### TDD Behavior Inventory Table (MANDATORY for TDD specs)
At the end of the spec, include a numbered table of ALL behaviors to be driven, in strict
vertical-slice execution order:

```markdown
## TDD Behavior Inventory (Execution Order)

All N behaviors driven in strict vertical-slice order. Do NOT write behavior N+1 until N is GREEN.

| # | Behavior | Phase |
|---|---------|-------|
| 1 | [First behavior from tracer bullet] | 2 |
| 2 | [Second behavior] | 3 |
...
```

**Rule**: Every TDD anchor from the spec-to-plan guide becomes one or more rows in this table.
Count behaviors before generating phases — phase count follows from behavior count, not the
reverse.

---

### Templates Directory

The skill maintains a `templates/` directory alongside `references/`:

```
.agents/skills/adr-to-specs/
├── SKILL.md
├── templates/
│   └── TDD_TASK_SPEC.md   ← fill-in template for all TDD specs
└── references/            ← (reserved for future reference docs)
```

**Standard GSD specs** use `prompts/templates/TASK_SPEC.md` (project-level template).
**TDD specs** use `.agents/skills/adr-to-specs/templates/TDD_TASK_SPEC.md` (this skill's template).
Never mix the two template formats within the same spec file.

---

### Output Location for Spec Files

Each spec file is saved at:
```
prompts/plans/<spec-slug>/<spec-slug>.md
```

Where `<spec-slug>` is a lowercase kebab-case name derived from the spec title.
Example: "Spec 1 — Strangler-Fig Foundation: Domain Interfaces + Tool Registry"
→ `prompts/plans/acp-mcp-spec-1-domain-foundation/acp-mcp-spec-1-domain-foundation.md`

**Naming Convention Rules:**
- Use the ADR's short identifier as a prefix (e.g. `acp-mcp-`, `agentloop-sm-`)
- Append `spec-N-` followed by a 2–4 word slug of the spec title
- All lowercase, hyphens only, no underscores

**Memory directory**: Create `prompts/plans/<spec-slug>/memory/` for each spec.
Task 1.1 of every generated spec MUST initialize `memory/phase_manifest.yml`.

---

### Spec Ordering & Execution Order

When generating multiple specs:
1. Name each spec file with a numeric prefix that reflects execution order
2. Add a **Spec Execution Order** section at the top of the first spec file listing
   all generated specs in dependency order with their paths
3. Specs with no dependencies on each other MAY be noted as "parallelizable" but
   should still be given sequential numbers for clarity

---

### Spec Validation Checklist (Run Before Saving Each File)

Before writing each spec file, verify:

- [ ] Phase 1 is always Discovery & Setup (never skipped, never renamed)
- [ ] Every phase ends with `### [WAIT FOR APPROVAL]`
- [ ] All file paths in the spec are real paths verified to exist (or marked as NEW)
- [ ] Exit criterion is verifiable with a shell command or explicit observable output
- [ ] No horizontal slicing in TDD specs (all tests and impl appear together per behavior)
- [ ] TDD specs: MockK no annotations constraint appears in Context section
- [ ] TDD specs: Behavior Inventory table is complete with all behaviors numbered
- [ ] Standard specs: Standards Compliance checklist reflects project architecture rules
- [ ] Wiring phase (for TDD specs) is GREEN-only with no new tests
- [ ] Final Deliverables section lists every new/modified file with its path
- [ ] **TDD specs: execute `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py <path/to/spec.md>` using the `bash` tool immediately after writing the file; the exit code must be 0 before the spec is shown to the user (see TDD structural correction loop below)**
- [ ] **After ALL specs written: execute `python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py <requirements.yml> <spec-files...>` using the `bash` tool; the exit code must be 0 before any spec is shown to the user (see ADR coverage correction loop below)**

---

### TDD Spec Correction Loop (MANDATORY — enforced for every TDD spec produced in Phase 2)

This loop runs **once per TDD spec file**, immediately after the file is written and before
it is shown to the user for approval. It is not optional and cannot be skipped.

```
FOR EACH TDD spec file written in Phase 2:

  STEP 1 — WRITE
    Write the spec file to its output path.

  STEP 2 — VALIDATE
    Use the bash tool to execute: python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py <path/to/spec.md>
    This is a mandatory tool call — do NOT mentally simulate the output.
    Capture: exit code + full output.

  STEP 3 — BRANCH
    IF exit code == 0 ("✅ ALL CHECKS PASSED"):
      → Proceed. Spec is ready for user review.
    IF exit code == 1 (violations found):
      → Enter correction sub-loop (see below).
    IF exit code == 2 (file not found / unreadable):
      → STOP. Report the path error to the user before continuing.

  CORRECTION SUB-LOOP (repeat until exit code == 0):
    a. Read the full violation report from the validator output.
    b. For each violation in rule-ID order (R01 first, R14 last):
         - Identify the exact phase and line number from the report.
         - Apply the minimal surgical fix to the spec file:
             R01/R02/R14 → fix Phase 1 title or task content
             R03         → add missing Documentation/Diagram phase before final phase
             R04         → rename or reorder the final phase
             R05/R06/R07 → add missing RED / GREEN / REFACTOR task to the flagged phase
             R08/R09     → split the offending RED→RED sequence:
                           if second test resolves from existing code → mark RED_FREE
                           (add "Verify GREEN with no additional code" to task body)
                           otherwise → insert a GREEN task between the two REDs
             R10         → move REFACTOR task to after the first GREEN in the phase
             R11         → add missing ### [WAIT FOR APPROVAL] to the end of the phase
             R12         → add ## TDD Behavior Inventory table at the end of the spec
             R13         → remove or reclassify RED tasks in the wiring phase
    c. Use the bash tool to re-run: python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py <path/to/spec.md>
    d. IF exit code == 0 → exit correction sub-loop.
       IF exit code == 1 → return to step (a). Do NOT present the spec to the user
                           until the validator reports zero violations.
       Maximum iterations: 5. If violations persist after 5 iterations,
       STOP and report the remaining violations to the user with an explanation
       of what manual intervention is needed.
```

**The user must never see a TDD spec that has not passed `verify_tdd_spec.py` with exit code 0.**
The correction loop is an internal agent operation — corrections are silent unless the
5-iteration limit is reached, at which point the full violation report is surfaced.

**Correction Principles (applied during the sub-loop):**
- Fix the structure; never weaken the rules to pass them
- A RED→RED fix is always either RED_FREE (free) or RED→GREEN→RED (new task inserted), never RED deletion
- A missing REFACTOR is always added as `**REFACTOR** — No structural changes needed` rather than omitted
- A missing documentation phase is always inserted as a new `## Phase N: Documentation & Diagram Updates` before the final verification phase, containing the relevant doc/diagram update tasks from the spec's context
- Never change the Behavior Inventory table row count to hide behaviors — add phases instead

---

### ADR Coverage Correction Loop (MANDATORY — runs once after ALL specs in Phase 2 are written)

This loop runs **once**, after every TDD spec file for the plan has been written and
passed the structural correction loop. It verifies that no ADR requirement was omitted.

```
AFTER all TDD spec files in Phase 2 are written and structurally valid:

  STEP 1 — COLLECT
    Gather all spec file paths written in this Phase 2 session.
    Confirm <plan>/memory/adr_requirements.yml exists (produced in Phase 1.5).
    If the manifest is missing, STOP and run Phase 1.5 before proceeding.

  STEP 2 — VERIFY
    Use the bash tool to execute:
      python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \
        <plan>/memory/adr_requirements.yml \
        <spec-file-1> <spec-file-2> ...
    This is a mandatory tool call — do NOT mentally simulate the output.
    Capture: exit code + full output.

  STEP 3 — BRANCH
    IF exit code == 0 ("✅ ALL REQUIREMENTS COVERED"):
      → All specs are ready for user review. Proceed.
    IF exit code == 1 (uncovered requirements found):
      → Enter coverage correction sub-loop (see below).
    IF exit code == 2 (file not found / malformed YAML):
      → STOP. Report the error to the user. Do not present specs.

  COVERAGE CORRECTION SUB-LOOP (repeat until exit code == 0):
    a. Read the full uncovered requirements list from the output.
    b. For each uncovered requirement R-NNN:
         i.  Identify which spec the requirement belongs in, by ADR section.
             (Use the spec-to-plan guide: which spec covers that ADR phase/section?)
         ii. Add the requirement to the correct spec — in the most appropriate phase:
               - If it is a data type / interface shape → add to the Context section
                 AND add a RED task testing the specific property
               - If it is an enum variant count → add a RED task with `values().size == N`
               - If it is a module placement constraint → add to Standards Compliance
                 AND add a REFACTOR task confirming no cross-ring imports
               - If it is a behavioral invariant → add as a new RED→GREEN→REFACTOR
                 task group in the appropriate behavior phase
               - If the spec needs a new phase → add it in the correct position
                 and re-run the structural validator on that spec
         iii. Ensure the spec contains at least one of the requirement's keywords
              verbatim — a keyword that was broad or ambiguous should be updated in
              the manifest to match what the spec actually says.
         iv.  Re-run the structural validator on any spec you modified:
                python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py <modified-spec.md>
              Fix any R01–R14 violations before proceeding.
    c. Use the bash tool to re-run the coverage check:
         python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py <requirements.yml> <all-spec-files...>
    d. IF exit code == 0 → exit correction sub-loop.
       IF exit code == 1 → return to step (a).
       Maximum iterations: 5. If uncovered requirements persist after 5 iterations,
       STOP and surface the uncovered list to the user with a full explanation.
```

**The user must never see a spec set where `verify_adr_coverage.py` exits non-zero.**

**Coverage Correction Principles:**
- Fix the specs to cover the requirement; do NOT weaken the keyword to create false coverage
- Adding a behavior to a spec is always preferable to broadening a keyword
- A requirement is genuinely covered only when the spec text makes it clear to a human
  reader that the requirement will be implemented — not just that a keyword happened to appear
- If a keyword is genuinely too narrow and the spec does cover the requirement by implication,
  update both the spec text (make the coverage explicit) AND the keyword (make it match)

---

## Hard Constraints (DO NOT Violate)

1. **NEVER generate specs without an approved spec-to-plan guide** — Phase 1 approval is mandatory
2. **NEVER generate all test files first, then all implementation** — this is horizontal slicing
3. **NEVER use `@MockK` annotations** — MockK without annotations only
4. **NEVER use `relaxed = true`** — every mock must have explicit stubs for what it needs
5. **NEVER skip the baseline GREEN task** — every spec's Phase 1 must run the test suite first
6. **NEVER leave a strangler seam open** — new type + wired + old removed, all in same spec
7. **NEVER make AppGraph fail to compile** — the wiring layer must be correct at every step
8. **NEVER write a spec that ends with a partially-migrated codebase** — exit criterion must be binary
9. **NEVER skip the `[WAIT FOR APPROVAL]` gate** between Phase 1 and Phase 2 of this skill
10. **NEVER skip the phase manifest initialization** — Task 1.1 of every spec initializes the manifest
11. **NEVER deliver a TDD spec that has not passed `verify_tdd_spec.py` with exit code 0** — the structural correction loop is mandatory and runs before the user sees any TDD spec file
12. **NEVER weaken a rule to pass the validator** — fix the spec structure, not the enforcement
13. **NEVER skip Phase 1.5 (ADR Requirements Extraction)** — the `adr_requirements.yml` manifest MUST be produced by running `.agents/skills/adr-to-specs/scripts/extract_adr_requirements.py` and written to disk before any spec file is written; do NOT hand-write the manifest or invent a different format; requirements that exist only in the LLM context window will be omitted
14. **NEVER deliver a spec set that has not passed `verify_adr_coverage.py` with exit code 0** — the coverage correction loop is mandatory after all specs are written
15. **NEVER broaden a keyword to achieve coverage** — if a keyword does not match, fix the spec text to explicitly address the requirement, then update the keyword to match what the spec now says
16. **NEVER hand-write `adr_requirements.yml`** — always run `.agents/skills/adr-to-specs/scripts/extract_adr_requirements.py` as Step 1 of Phase 1.5; the LLM must not be the extraction mechanism; if gaps remain after extraction, the Gap Resolution Loop in Phase 1.5 Step 4 MUST close them before Phase 2 begins

---

## Quick Reference

| Task | Action |
|------|--------|
| Find all ADRs | `find prompts/plans/adr -name "ADR-*.md"` |
| **Extract ADR requirements (Phase 1.5 Step 1)** | Use `bash` tool: `python3 .agents/skills/adr-to-specs/scripts/extract_adr_requirements.py <adr.md> --plan <name> --out <path>/adr_requirements.yml` — ALWAYS the first step; never hand-write |
| Validate TDD spec (structural) | Use `bash` tool: `python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py <spec.md>` — mandatory after every TDD spec write |
| Validate ADR coverage (semantic) | Use `bash` tool: `python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py <requirements.yml> <spec-files...>` — mandatory after all specs written; also run in Phase 1.5 Step 3 if specs already exist |
| Confirm test deps | Check `build.gradle.kts` for mockk, assertk, turbine, coroutines-test |
| Confirm test dir | `ls <module>/src/test/kotlin/` |
| Baseline GREEN | `./gradlew test` or `./gradlew testDebugUnitTest` |
| Run specific test class | `./gradlew :<module>:test --tests "<Package>.<Class>.*"` |
| Coverage check | `python3 scripts/check_coverage.py <xml> "<path/ClassName.kt>"` |
| Verify no old refs | `grep -rn "<OldPattern>" <module>/src/main/` |

---

## References

### Spec Planning & SDD Protocol
- `prompts/agents/SPEC_WRITER.md` — Senior Architect persona and mandate
- `prompts/templates/TASK_SPEC.md` — canonical standard GSD spec template
- `prompts/templates/phase_manifest.yml` — manifest template
- `prompts/plans/sdd_implementation_v1.md` — SDD protocol master document
- `prompts/plans/adr/adr-acp-mcp-to-spec-plan.md` — gold-standard spec-to-plan guide example

### TDD — Opportunistic Activation
- `.agents/skills/tdd/SKILL.md` — activate if present; reinforces rules already embedded here

### Templates (self-sufficient — all rules embedded)
- `.agents/skills/adr-to-specs/templates/TDD_TASK_SPEC.md` — fill-in template for TDD spec files (Phase 2)
- `.agents/skills/adr-to-specs/templates/ADR_REQUIREMENTS_TEMPLATE.yml` — fill-in template for requirements manifest (Phase 1.5); contains EXTRACTION CHECKLIST, KEYWORD SELF-TEST, and CATEGORY LIST

### Validation
- `.agents/skills/adr-to-specs/scripts/verify_tdd_spec.py` — **R01–R14 structural enforcer; must be executed via the `bash` tool immediately after each TDD spec is written; exit code must be 0; do NOT mentally simulate the result**
- `.agents/skills/adr-to-specs/scripts/verify_adr_coverage.py` — **ADR semantic coverage enforcer; must be executed via the `bash` tool after ALL specs are written; takes `<requirements.yml> <spec-files...>`; exit code must be 0; do NOT mentally simulate the result**
