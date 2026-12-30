# Scheduled Removals & Open Decisions Ledger — ADR-20261228-02

**Status: recorded, NOT executed** (R-003, R-004). No removal in this ledger has
been performed. Each entry is gated on the named Phase-5 slice and requires the
standard GREEN baseline before and after.

## G6 — Open decision (do NOT act)

- **G6:** "Does `:serenity-common` grow into the cross-app domain module?"
- **Status: OPEN.** No decision is recorded; no design work is scheduled. Any
  proposal must pass the kernel deletion test (`serenity-common/README.md`) and
  must not break kernel purity (R-002 gate).
- **Owner of the decision:** future ADR; out of scope for SPEC-1 and SPEC-2.

## Phase 5 removals (scheduled)

| # | Target | Action | Blocked on | Notes |
|---|--------|--------|-----------|-------|
| R-1 | ~~`serenity-common/channels/ServerChannel`~~ | **✅ DONE (SPEC-004 Phase 3 / ADR-02 R-1)** — source file deleted and EventBus call-sites removed in player slice | — | Closed in SPEC-004 Phase 3 |
| R-2 | `serenity-common/annotations/` (`OpenForTesting`, `InjectionConstants`) | delete package | player slice | Verify no Toothpick binding still references `InjectionConstants` |
| R-3 | ~~`:serenity-android-common`~~ | **✅ DONE (SPEC-2, Path B / DEV-2)** — folded into `:serenity-app` (`us.nineworlds.serenity.android.*`), module deleted from settings; kernel left pure JVM | — | Closed in SPEC-2; see `s2_closeout.md` DEV-2 for destination change rationale |
| R-4 | ~~`:subtitle-converter`~~ | **✅ DONE (SPEC-004 Phase 3 / ADR-02 R-4)** — Media3 native subtitle formats replace legacy parsers, module deleted and settings.gradle include removed | — | Closed in SPEC-004 Phase 3 |

## Preconditions for executing any entry

1. Baseline GREEN per `adr02_baseline.md` (358 passed, 12 skipped, 0 failed, or
   the then-current count).
2. `verify_module_rules.sh` GATE: PASS before the change and after.
3. Each removal lands with its consumer update in the same commit (no dangling
   settings.gradle.kts includes, no dangling imports).

## Explicitly NOT scheduled

- `:manager` — vendored, stays.
- `:lint-rules` — stays.
- `:baseline-profile` — stays.
- `:jellyfin-lib` — WIP second adapter; stays as the seam validator.
