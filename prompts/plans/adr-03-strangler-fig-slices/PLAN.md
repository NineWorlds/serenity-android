# ADR-20261228-03-strangler-fig-vertical-slice-migration → Spec Plan

**Source ADR:** `prompts/plans/adr/ADR-20261228-03-strangler-fig-vertical-slice-migration.md`
**Constraint:** Zero-regression — legacy and migrated screens coexist safely at
every intermediate state; migrated slices must not regress legacy suites until
the fig is removed.
**Position in LRM:** Execution order 3 of 3. Governs every slice through Phase 5.
Depends on ADR-20261228-01 (target tree: `domain/ data/ activity/<feature>/ ui/`
under `us.nineworlds.serenity`) and ADR-20261228-02 (module roles: `:serenity-common`
is the pure-Kotlin kernel; `:serenity-android-common` already folded, `:subtitle-converter`
removal scheduled at the player slice).

## Decomposition Strategy

One spec per PRD §7 phase. The ADR states: "§7's roadmap is a sequencing plan,
not an SDD phase structure" — each phase is a natural merge/verify boundary, and
the ADR's own extraction table maps cleanly onto them:

| ADR Extraction | Maps to |
|---|---|
| 1. Phase 1 gates (P1) | SPEC-001 |
| 2. Per-slice vertical migration pattern (P1) | SPEC-002 through SPEC-004 (pattern applied per slice; playbook codified in SPEC-002) |
| 3. Fig removal as scheduled Phase 5 deliverable (P2) | SPEC-005 |

| Spec | Title | Slices inside | Blocked on |
|---|---|---|---|
| **SPEC-001** | Phase 1 Gates — MVI Kernel & Repositories | Kernel (`StateDelegateImpl`, `MviPresenter`, sealed contracts), `ServerRepository`, `PreferencesRepository`, G2 resolution, structure tests | ADR-02 SPEC-2 closeout (kernel root `us.nineworlds.serenity.common`); `feature_package_structure.puml` regeneration |
| **SPEC-002** | Phase 2 — Slice Playbook, Sub-Components & Standalone Screens | Codified per-slice playbook; StatusOverlay, PosterIndicator, TvClock (§4.3 via ComposeView); password/about dialogs; **ServerSelectionScreen** (seam-defining, exercises both repositories); TvSettings dual-pane (§4.1#3) | SPEC-001 |
| **SPEC-003** | Phase 3 — Discovery & Search | SearchScreen (§4.1#2), ImmersiveBrowseScreen (§4.1#4: `focusRestorer()`, `LocalBringIntoViewSpec`, hero background) | SPEC-002 |
| **SPEC-004** | Phase 4 — Details & Playback | VideoDetailsScreen (§4.1#1), PlaybackScreen (§4.2#5: Media3 `PlayerSurface`, D-pad seeking); Media3 built-in subtitles → `:subtitle-converter` drop (ADR-02 R-4) | SPEC-003 |
| **SPEC-005** | Phase 5 — Fig Removal | Delete Moxy, EventBus plumbing (`ServerChannel`), `StringPreference` triad, Leanback themes, `:subtitle-converter` module; skill deprecation→removal (§11.4); PRD §11.5 zero-agent-context-drift gate; source-tree consolidation | SPEC-004 + all 13 slices closed |

## Per-Slice Repeal Unit (applies to SPEC-002/003/004 tasks)

Every slice task-block delivers, in one PR:
1. **Contract** — `<Feature>Contract` with sealed `Intent`/`State`/`Effect`,
   `State` containing an explicit error representation (PRD D8).
2. **RED** — contract tests, pure-Kotlin JVM, `runTest`, MockK without
   annotations, constructor injection.
3. **GREEN** — `<Feature>ViewModel : ViewModel(), <Feature>Contract.Presenter`
   composing `StateDelegate` via `by stateDelegate`.
4. **Screen** — Compose TV screen per the mandatory migration skill for its §4
   category (D-pad focus, `androidx.tv.material3`).
5. **DI swap** — `@Provides`-into-`SerenityModule`-derived feature module binding
   repositories/trackers only (never presenter interfaces).
6. **Same-PR purge** — delete that screen's XML layouts, adapters, presenters,
   Moxy bindings; update `feature_package_structure.puml` and affected prompt
   assets (§11.3 same-PR rule).
7. **Gate** — full suite green at baseline; `code-reviewer` persona review.

## Verification Commands

```bash
python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \
  prompts/plans/adr-03-strangler-fig-slices/memory/adr_requirements.yml \
  prompts/plans/adr-03-strangler-fig-slices/SPEC-*.md

python3 .agents/skills/adr-to-specs/scripts/verify_tdd_spec.py \
  prompts/plans/adr-03-strangler-fig-slices/SPEC-00*.md
```

## Memory Log

Discovery findings are recorded in `memory/` per the organizational rule
(`adr_requirements.yml` is the machine-checkable manifest; per-spec closeout
notes will be appended as `s<N>_closeout.md` following the ADR-02 precedent).
