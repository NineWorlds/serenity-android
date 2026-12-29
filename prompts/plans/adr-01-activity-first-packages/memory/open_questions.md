# Open question — Task 5.4 (SPEC-002 Phase 5)

**Question:** Does the platform-variant placement rule (R-010 — variants live
inside the owning feature package, e.g. `activity/main/mobile/` appears with
the first mobile slice) graduate into an executable structure test when the
first mobile slice lands?

**Current state:** R-010 is documentation only (`activity/package-info.md`,
diagram note N1). No structure test enforces it.

**Trigger for revisiting:** the first mobile variant package under
`activity/<feature>/`. At that point decide:

1. Enforce automatically — extend the structure suite with a test that fails
   when a `mobile/` (or `androidtv/`) variant package exists outside an
   `activity/<feature>/` package.
2. Keep it as documentation — if real slices show variant placement needs more
   nuance than the rule captures (e.g. cross-feature shared mobile UI), amend
   the ADR instead of encoding a rule that is about to change.

**Decision owner:** the spec that lands the first mobile slice.

## Related content decision (recorded for review, not a question)

Task 5.3 says "regenerate" `feature_package_structure.puml`. The existing
diagram (`docs/diagrams/feature_package_structure.puml`) documented the
Compose-era vision (`ui.features`, `ui.components`, `ui.theme`) from the later
migration ADRs, not the ADR-01 target tree. Regeneration replaced that content
with the ADR-01 roots (`domain/`, `data/`, `activity/`, `di/`, absent
promotion buckets, frozen legacy packages) and kept only the `serenity-common`
MVI interfaces section, which remains accurate. If the Compose-era diagram
content should be preserved, it lives in the later ADRs' specs and can be
restored from git history.
