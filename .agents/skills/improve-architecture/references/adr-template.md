# ADR Template Reference

## Output Locations
```
.github/prompts/plans/adr/ADR-<YYYYMMDD>-<kebab-case>.md          ← always
.github/prompts/plans/adr/ADR-<YYYYMMDD>-<kebab-case>_ANALYSIS.md ← only on "dump full analysis"
```

## ADR Rules (max 150 lines, zero code blocks)

```markdown
# ADR-<YYYYMMDD>-<kebab-case>

## Status
Proposed | Accepted | Deprecated | Superseded by ADR-XXXXXX

## Context
<2-4 sentences: friction, why it matters, what triggered analysis>

## Analysis Findings
| Metric | Value |
|--------|-------|
| File(s) | `<path>` |
| Lines / @Inject fields / Responsibilities | N / N / N |
| Testability | <requires Robolectric / JVM-testable> |

**Key issues:** <bullet list of friction signals>

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why This Order |
|---|-------|---------------|----------|----------------|
| 1 | ... | In-process | P1 | <1 sentence> |

## Extraction Details
### 1. <Title> (P1)
**Responsibility:** <1 sentence>
**Interface:** <prose — class name, key methods, error contract>
**Absorbs:** <classes/methods that disappear>

## Consequences
**Enables:** <2-4 bullets>
**Risks:** <2-4 bullets with mitigations>

## Alternatives Considered (MANDATORY)
<At least one rejected alternative. Each: what it was, why rejected, and the Phase 2 challenger verdict. Without this section the ADR fails the gate.>

## Testing Strategy
<2-3 sentences: before vs after>
```

## Full Analysis (max 300 lines, interface signatures only — no method bodies)

Produced only on explicit request. Contains per-candidate: Problem, Proposed Interface, Dependency Category, What Gets Absorbed, Affected Callers, Testing Shift, Dagger Changes.

## ADR Behaviour Rules

1. One ADR per analysis — sections per extraction (≤15 lines each)
2. ADR stands alone without the Analysis file
3. No code in ADR — prose descriptions only
4. Priority IS the trade-off — all genuine issues stay; ordering captures importance
5. Partial sessions: mark unevaluated candidates as `Not evaluated` in Analysis
7. **Alternatives considered section is mandatory** — at least one rejected alternative with the reason it was rejected (from Phase 2 challenger verdicts). If missing, the ADR fails the gate.
6. Print file paths after writing
