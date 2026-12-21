# [SPEC] <Title>

<!-- ============================================================
  TDD TASK SPEC TEMPLATE
  ============================================================
  This template enforces strict RED→GREEN→REFACTOR TDD.

  SKILL ACTIVATION (OPPORTUNISTIC):
  Attempt to activate the TDD skill before filling this template:
    > "Activate Skill: tdd"
    > Read `.agents/skills/tdd/SKILL.md` if present

  If the TDD skill is absent, this template is fully self-sufficient.
  All rules needed to produce a correct TDD spec are embedded below
  and in the parent SKILL.md. Do NOT block on the TDD skill being present.
  ============================================================ -->

> **⚠️ TDD Spec — Activate TDD Skill If Present**
> Attempt skill activation before executing any phase:
> `Activate Skill: tdd` → read `.agents/skills/tdd/SKILL.md` if available
> All phases in this spec follow strict RED→GREEN→REFACTOR.
> Horizontal slicing (all tests then all code) is **prohibited**.
>
> **📋 Pre-Spec Behavior Planning Gate (complete BEFORE filling this template)**
> Present the following to the user and wait for approval:
> ```
> ## Proposed Interface
> [signatures of interfaces/classes being introduced or modified]
>
> ## Behaviors to Test (vertical-slice execution order)
> 1. [tracer bullet behavior]
> 2. [next behavior]
> ... [every TDD anchor from the spec-to-plan guide]
>
> ## System Boundaries to Mock
> - [external SDK / cross-ring interface] — [why it is a boundary]
> ```
> Phase count is derived from behavior count — do not invert this.
> If the TDD skill is available, its Phase 1 planning workflow supersedes this gate.
>
> **⚙️ Spec Validation (run before submitting each phase for approval)**
> ```bash
> python3 scripts/verify_tdd_spec.py prompts/plans/<spec-slug>/<spec-slug>.md
> ```
> Expected: `✅ ALL CHECKS PASSED`. A failing verification blocks phase approval.
> The script enforces R01–R14 from the RED→GREEN→REFACTOR gold standard.
> Fix all violations before requesting `[WAIT FOR APPROVAL]`.

---

## Goal
- [High-level objective — one sentence per bullet, max 4 bullets]
- [What observable capability will exist when this spec closes?]
- [Which existing tests must remain green throughout?]

## Context
- **Current State:** [Brief description of what exists today and what is missing]
- **ADR:** [Path to the ADR that motivated this spec, if applicable]
- **Constraints:**

---

> ### 📖 ADR Reference Policy — MANDATORY
>
> The ADR listed above is the **authoritative source of truth** for this spec.
> This spec was machine-generated from that ADR. The spec covers all
> requirements the extractor could deterministically verify — but it cannot
> anticipate every implementation-time question.
>
> **When in doubt, READ THE ADR FIRST.**
>
> Specifically, consult the ADR when:
> - A type name, package, method signature, or field name is ambiguous
>   (e.g. exact dep identifier to remove, exact enum variant name)
> - A behavior is described in the spec but the implementation target is unclear
>   (e.g. which SDK event type to emit, which interface method maps to which protocol operation)
> - A deferred or `@UnstableApi` feature is encountered — the ADR names the
>   SDK type to wire when the feature stabilises
> - A security constraint, invariant, or architectural rule feels underspecified
>
> **Do NOT infer or guess** when the ADR provides an explicit answer.
> Open the ADR, find the relevant section, and use the exact names, signatures,
> and decisions stated there.
>
> The spec intentionally omits inferrable details (examples, illustrative names,
> historical renames). The ADR contains all of them. If a task says *"per ADR §X.Y"*,
> that section is the implementation contract — not a suggestion.

---
  - MockK without annotations — `mockk<T>()` only; `NO @MockK`; `NEVER relaxed = true`
  - AssertK for all assertions — `assertThat(x).isEqualTo(y)`
  - Turbine for `StateFlow` / `SharedFlow` / `Flow` — `.test { awaitItem() }`
  - `runTest(UnconfinedTestDispatcher())` for all coroutine tests
  - **Strict vertical TDD**: one RED → minimal GREEN → REFACTOR, repeat
  - **NO horizontal slicing** — never write test N+1 before test N is GREEN
  - All new code in the correct module — zero cross-ring imports
  - No mocking of internal collaborators — only mock at system boundaries
    (external SDKs, I/O adapters, cross-ring interfaces; never domain data classes or classes you own with no I/O)
- **Files:**
  - `[module]/src/main/kotlin/[package]/[ExistingClass].kt` (to be modified)
  - `[module]/src/main/kotlin/[package]/[NewInterface].kt` (NEW)
  - `[module]/src/main/kotlin/[package]/[NewImpl].kt` (NEW)
  - `[module]/src/test/kotlin/[package]/[NewImplTest].kt` (NEW)

## Standards Compliance
- [ ] **Architecture**: Clean Architecture (cli → infrastructure → domain), Metro for DI
- [ ] **Testing**: MockK (no annotations), `clearAllMocks()` in `@AfterEach`, `runTest`, Turbine
- [ ] **TDD Skill**: Activated before execution; Hard Rules enforced throughout
- [ ] **Vertical TDD**: Each behavior driven RED→GREEN before the next test is written
- [ ] **No Relaxed Mocks**: Every mock has explicit stubs — `NEVER relaxed = true`
- [ ] **Memory**: `memory/phase_manifest.yml` initialized; discovery log maintained

## Impact Surface
- **Dependencies:** [What existing classes depend on what is changing?]
- **Consumers:** [Who calls / imports the affected types?]
- **Test Suites at Risk:** [Which existing test classes could break?]

## Risk & Rollback
- **Potential Risks:** [e.g. breaking interface change touches N call sites; FSM guard could discard events]
- **Rollback Strategy:** `git revert` the wiring phase; all prior phases add new files only

---

<!-- ============================================================
  PHASE STRUCTURE RULES (read before filling phases below)
  ============================================================
  Phase 1   — Discovery & Setup            (ALWAYS — never skip)
  Phase 2   — Tracer Bullet                (ALWAYS — proves infra wires)
  Phase 3…N-3 — Incremental Behavior       (one concern per phase)
  Phase N-2 — Guard / Edge Cases           (if guards or FSM transitions exist)
  Phase N-1 — Wiring / Integration         (GREEN-only; no new tests)
  Phase N   — Final Verification & Coverage (ALWAYS — never skip)

  Every phase ends with:
    ### Verification  ← exact shell commands, expected output stated
    ### [WAIT FOR APPROVAL]
  ============================================================ -->

---

## Phase 1: Discovery & Setup

<!-- VERIFICATION REMINDER:
     Before closing this phase, run:
       python3 scripts/verify_tdd_spec.py <path/to/this/spec.md>
     Phase 1 must show: OTHER×5 [discovery] — no RED/GREEN/REFACTOR labels.
-->

### Tasks
- [ ] Task 1.1: Initialize `memory/phase_manifest.yml` from `prompts/templates/phase_manifest.yml`
- [ ] Task 1.2: Verify test dependencies present in `[module]/build.gradle.kts`:
  `mockk`, `assertk`, `turbine`, `kotlinx-coroutines-test`
- [ ] Task 1.3: Confirm test package directory exists:
  `[module]/src/test/kotlin/[package]/`
- [ ] Task 1.4: Confirm target test file does NOT exist (clean slate):
  `[module]/src/test/kotlin/[package]/[NewImplTest].kt`
- [ ] Task 1.5: Run baseline test suite; record passing count in `memory/phase_manifest.yml`

### Verification
```bash
grep -r "mockk\|assertk\|turbine\|coroutines-test" [module]/build.gradle.kts
ls [module]/src/test/kotlin/[package]/[NewImplTest].kt 2>&1   # expected: NOT FOUND
./gradlew :[module]:test                                        # record count
```
Expected: dependencies confirmed; test file absent; baseline count recorded.

### [WAIT FOR APPROVAL]

---

## Phase 2: Tracer Bullet — Skeleton + Initial State Test

<!-- PURPOSE: Prove the test infrastructure wires correctly before any behaviour is implemented.
     One compile failure → minimal skeleton → green. Do NOT add more than ONE test here. -->

### Context
Prove the test infrastructure compiles and the class structure wires correctly.
One failing compile → minimal skeleton → GREEN. Do NOT add more than one test in this phase.

### Tasks
- [ ] Task 2.1: **RED** — Create `[NewImplTest].kt` with exactly one test:
  `[describe the very first observable fact about the initial state]`
  Construct `[NewImpl]()`. Assert `[specific field/property == expected value]`.
  **Confirm the test fails to compile** — the class does not exist yet. ✗ RED
- [ ] Task 2.2: **GREEN** — Create `[NewInterface].kt` with the minimum interface surface needed.
  Create `[NewImpl].kt` with only enough code to make the test compile and pass. ✓ GREEN
- [ ] Task 2.3: **RED** → **GREEN (free)** — Add test:
  `[second trivially-derivable fact, e.g. "emits initial state to subscribers"]`
  Verify GREEN with **no additional production code**.
- [ ] Task 2.4: **REFACTOR** — Confirm package names, file names, and class names match the spec.
  No duplication. No speculative code.

### Verification
```bash
./gradlew :[module]:test --tests "[package].[NewImplTest]*"
```
Expected: 2 tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 3: [Behavior Group Name] — [Short description of the concern driven here]

<!-- INSTRUCTIONS FOR FILLING THIS PHASE:
     - Name the phase after the BEHAVIOR, not the method or class.
     - Each RED task states the EXACT assertion, not just "write a test".
     - Each GREEN task gives the MINIMAL body — no speculative logic.
     - "Verify GREEN with no additional code" means the test falls out for free
       from code already written; do not add production code for it.
     - REFACTOR task must name the specific thing to clean up, or state "No structural changes needed."
     - Copy this phase block for each additional behavior group. -->

### Context
[1–2 sentences: which production code site this phase drives; why these behaviors belong together]

### Tasks
- [ ] Task 3.1: **RED** — Add test: `[behavior description in backticks]`
  Call `[method(args)]`. Assert `[state.value.field == expected]` / `[returnValue == x]`.
  Verify **RED** — method does not exist yet. ✗
- [ ] Task 3.2: **GREEN** — Add `[method signature]` to interface and impl.
  Body: `[minimal implementation — one line if possible]`. Verify **GREEN**. ✓
- [ ] Task 3.3: **RED** — Add test: `[next behavior, same method]`
  Assert `[different aspect of same operation]`. Verify **GREEN with no additional code**. ✓ (free)
- [ ] Task 3.4: **RED** — Add test: `[third behavior — StateFlow emission if applicable]`
  Use Turbine: `state.test { skipItems(1); [trigger]; assertThat(awaitItem().[field]).isEqualTo([val]) }`.
  Verify **GREEN with no additional code**. ✓ (free)
- [ ] Task 3.5: **REFACTOR** — [Specific refactor: e.g. "Extract private helper `X`"; or "No structural changes needed"]

### Verification
```bash
./gradlew :[module]:test --tests "[package].[NewImplTest]*"
```

### [WAIT FOR APPROVAL]

---

## Phase 4: [Next Behavior Group Name]

<!-- Repeat Phase 3 structure for each independent behavior group.
     Each phase = one cohesive behavior concern.
     Do not bundle unrelated behaviors into the same phase. -->

### Context
[Why these behaviors belong together]

### Tasks
- [ ] Task 4.1: **RED** — Add test: `[behavior]`. Assert `[...]`. Verify **RED**. ✗
- [ ] Task 4.2: **GREEN** — Add `[method]`. Body: `[...]`. Verify **GREEN**. ✓
- [ ] Task 4.3: **RED** — Add test: `[behavior]`. Verify **GREEN with no additional code**. ✓
- [ ] Task 4.4: **REFACTOR** — [What to clean up, or "No structural changes needed"]

### Verification
```bash
./gradlew :[module]:test --tests "[package].[NewImplTest]*"
```

### [WAIT FOR APPROVAL]

---

<!-- ============================================================
  INSERT ADDITIONAL BEHAVIOR PHASES HERE (Phase 5, 6, 7, …)
  One phase per cohesive behavior group.
  Never skip directly from Tracer Bullet to Guard Phase.
  ============================================================ -->

---

## Phase N-2: Guard Conditions & Illegal Operations

<!-- Include this phase ONLY IF the spec involves:
     - FSM transition guards (illegal state transitions)
     - Input validation / precondition checks
     - Circuit-breaker or repeat-call detection logic
     Remove this phase entirely if none of the above apply. -->

### Context
With all primary behaviors implemented, drive the guard/rejection behaviors that protect invariants.
Tests must prove that illegal operations are **silently discarded** (or throw predictably) before
those guards are relied upon in the wiring phase.

### Tasks
- [ ] Task N-2.1: **RED** — Add test: `[illegal operation is silently discarded]`
  Set up state via `[prior calls]`. Call `[illegalOperation()]`.
  Assert `state.value.[field] == [unchanged value]`. Verify **RED** — guard not yet implemented. ✗
- [ ] Task N-2.2: **GREEN** — Add guard: `if ([illegal condition]) { [log/return] }`.
  Verify **GREEN**. ✓
- [ ] Task N-2.3: **RED** — Add test: `[second illegal scenario]`. Verify **GREEN with no additional code** if guard covers it. ✓
- [ ] Task N-2.4: **RED** — Add test: `[third illegal scenario — different entry state]`.
  Verify **RED**, then **GREEN** with minimal guard extension. ✓
- [ ] Task N-2.5: **REFACTOR** — Extract `private fun isTerminal(): Boolean` or equivalent helper if guard logic
  is duplicated across 2+ methods; otherwise keep inline.

### Verification
```bash
./gradlew :[module]:test --tests "[package].[NewImplTest]*"
```

### [WAIT FOR APPROVAL]

---

## Phase N-1: Wiring & Integration — Migrate Production Code

<!-- THIS PHASE IS GREEN-ONLY.
     No new tests are written here.
     The existing test suites (both the new [NewImplTest] AND the legacy [ExistingClassTest])
     are the regression harness. Every task step must leave ALL tests passing.
     Each task = one migration site or one wiring change. -->

### Context
With `[NewImpl]` fully tested and all behaviors green, update `[ExistingClass]` to delegate to it.
This phase migrates all N call sites. The existing `[ExistingClassTest]` / `[OtherTest]` suites
are the regression harness — they must stay green after every step.

### Tasks
- [ ] Task N-1.1: **Baseline GREEN** — Run full suite before touching any production code.
  Confirm all tests pass; record count in `memory/phase_manifest.yml`. ✓
- [ ] Task N-1.2: **GREEN** — Add `[NewImpl]` as a constructor parameter to `[ExistingClass]`
  with a default of `[NewImpl]()`. Delegate `[ExistingClass].[property]` to `[newImpl].[property]`.
  Remove `private val [oldField]` from `[ExistingClass]`. Run full suite — GREEN. ✓
- [ ] Task N-1.3: **GREEN** — Migrate call site 1: replace `[old pattern]` with `[newImpl.method()]`.
  Run full suite — GREEN. ✓
- [ ] Task N-1.4: **GREEN** — Migrate call site 2. Run full suite — GREEN. ✓
  <!-- Repeat N-1.N for every remaining call site -->
- [ ] Task N-1.X: **VERIFY** — Confirm zero references to the old pattern remain:
  ```bash
  grep -rn "[OldPattern]" [module]/src/main/kotlin/[package]/[ExistingClass].kt
  ```
  Expected: empty output. ✓
- [ ] Task N-1.Y: **GREEN** — Update Metro binding in `AppGraph.kt` (or equivalent DI root) to
  provide `[NewImpl]` as `[NewInterface]`. Run full suite — GREEN. ✓

### Verification
```bash
./gradlew :[module]:compileKotlin
./gradlew :[module]:test --tests "[package].[ExistingClassTest]*"
./gradlew :[module]:test --tests "[package].[NewImplTest]*"
./gradlew :[otherAffectedModule]:test
grep -n "[OldPattern]" [module]/src/main/kotlin/[package]/[ExistingClass].kt
```
Expected: all tests pass; grep returns empty.

### [WAIT FOR APPROVAL]

---

## Phase N: Final Verification & Coverage

### Tasks
- [ ] Task N.1: Run full test suite for all affected modules — zero failures
- [ ] Task N.2: Run full test suite for dependent modules — zero failures
- [ ] Task N.3: Generate JaCoCo coverage report:
  `./gradlew :[module]:jacocoTestReport`
- [ ] Task N.4: Check instruction coverage for `[NewImpl].kt` — must reach **≥ 80%**
- [ ] Task N.5: Check instruction coverage for `[ExistingClass].kt` — must **not regress** below current baseline
- [ ] Task N.6: Run TDD spec verification — must report zero violations:
  `python3 scripts/verify_tdd_spec.py prompts/plans/[spec-slug]/[spec-slug].md`
  Expected output: `✅ ALL CHECKS PASSED`
- [ ] Task N.7: Update `memory/phase_manifest.yml` — all phases set to `COMPLETED`; artifacts listed

### Verification
```bash
./gradlew :[module]:test :[otherModule]:test
./gradlew :[module]:jacocoTestReport
python3 scripts/check_coverage.py \
  [module]/build/reports/jacoco/test/jacocoTestReport.xml \
  "[package]/[NewImpl].kt"
python3 scripts/check_coverage.py \
  [module]/build/reports/jacoco/test/jacocoTestReport.xml \
  "[package]/[ExistingClass].kt"
```

### [WAIT FOR APPROVAL]

---

## Final Deliverables
- `[module]/src/main/kotlin/[package]/[NewInterface].kt` — new interface
- `[module]/src/main/kotlin/[package]/[NewImpl].kt` — new implementation
- `[module]/src/test/kotlin/[package]/[NewImplTest].kt` — new tests (~N behaviors)
- `[module]/src/main/kotlin/[package]/[ExistingClass].kt` — zero `[OldPattern]` sites; delegates to impl
- `[AppGraph or DI root].kt` — Metro binding updated
- `prompts/plans/[spec-slug]/memory/phase_manifest.yml` — all phases recorded

---

## TDD Behavior Inventory (Execution Order)

<!-- MANDATORY for all TDD specs.
     Count behaviors BEFORE generating phases — phase count follows from behavior count.
     Every TDD anchor from the spec-to-plan guide becomes one or more rows here.
     Do NOT add rows after phases are written — the table drives the phases, not the reverse.
     "Do NOT write behavior N+1 until N is GREEN" is the single most important rule. -->

All N behaviors driven in strict vertical-slice order. Do NOT write behavior N+1 until N is GREEN.

| # | Behavior | Phase |
|---|----------|-------|
| 1 | [Initial state / first observable fact — tracer bullet] | 2 |
| 2 | [Second trivially-derivable fact — free green from tracer bullet] | 2 |
| 3 | [First behavior of Phase 3 concern] | 3 |
| 4 | [Second behavior of Phase 3 concern] | 3 |
| 5 | [Third behavior of Phase 3 concern — StateFlow emission] | 3 |
| 6 | [First behavior of Phase 4 concern] | 4 |
| … | … | … |
| N-2 | [First guard — illegal operation silently discarded] | N-2 |
| N-1 | [Second guard] | N-2 |
| N   | [Third guard] | N-2 |

---

## Discovery & Learning Log
<!-- Pre-populate with known impact items identified during spec-to-plan decomposition.
     Add entries during execution with phase number and impact description. -->
- [ ] Discovery 1.1: [Known dependency or constraint from ADR analysis]
- [ ] Additional discoveries during execution will be recorded here with phase number and impact.

## Cleanup & Manual Actions (Human Required)
- [ ] Verify `[DataClass] @Serializable` round-trip still works if new fields were added with defaults
- [ ] Confirm existing test helpers that construct `[ExistingClass]` still compile (default param preserves API)
- [ ] [Any other non-agent manual verification step]

---

<!-- ============================================================
  TDD SKILL HARD RULES — embedded for executor reference
  Authoritative source: .agents/skills/tdd/SKILL.md + its /references/
  ============================================================
  FROM SKILL.MD (Hard Rules):
  1. NEVER write all tests upfront — horizontal slicing produces crap tests
  2. NEVER mock internal collaborators — only mock at system boundaries
     (external APIs, databases, time/randomness, file system)
  3. NEVER test private methods — only test through public interfaces
  4. NEVER refactor while RED — get to GREEN first, then refactor
  5. NEVER skip compilation checks — compile after each test passes
  6. NEVER use nested/inner test classes for different behaviors
  7. NEVER verify implementation details — test observable behavior only
  8. NEVER use @MockK annotations — mockk<T>() only
  9. NEVER use relaxed = true — explicit stubs only
  10. NEVER skip the Wiring phase baseline GREEN check

  FROM REFERENCES/MOCKING.MD:
  - Mock at system boundaries only — external APIs, databases, time
  - Do NOT mock your own classes, internal collaborators, or POJOs
  - Use real data classes and value objects directly in tests

  FROM REFERENCES/TESTS.MD:
  - Good test: behaviour users/callers care about, public API only,
    survives internal refactor, describes WHAT not HOW
  - Bad test: mocks internal collaborators, tests private methods,
    verifies implementation details, breaks on refactor without
    behaviour change

  FROM REFERENCES/REFACTORING.MD (apply after GREEN):
  - Duplication → extract function/class
  - Long methods → break into private helpers (keep tests on public interface)
  - Feature envy → move logic to where data lives
  - Existing code the new code reveals as problematic

  FROM REFERENCES/DEEP-MODULES.MD:
  - Small interface + deep implementation
  - Reduce method count, simplify parameters, hide complexity inside
  ============================================================ -->
