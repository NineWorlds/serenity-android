# `us.nineworlds.serenity.activity`

The presentation ring, organized by feature: one package per Activity shell,
each holding the feature's Contract, ViewModel, and Screen. This is the
activity-first rule from ADR-20261228-01: the feature package starts at its
Activity, not at a mechanism category.

## Declared subpackages

None yet. Each feature slice creates its own package on arrival
(`serverselection/`, `login/`, `player/`, `manualserver/` per the ADR). No
subpackage is declared before it has code.

## Platform variants live inside the owning feature (R-010)

TV and mobile variants of a screen live side by side inside the feature
package, for example `activity/main/mobile/` appears with the first mobile
slice. There are no pre-built platform packages at this level. A platform
split is created by the slice that needs it, not speculatively; one platform
variant is a hypothetical seam, two are a real one.

## Placement (R-004)

New presentation code for Activity-backed features lives here. Legacy
mechanism code (`ui/activity/`, `ui/leanback/`, `ui/video/`, `fragments/`,
`widgets/`) is frozen in place and is deleted in Phase 5, never relocated. See
`LegacyPackageFreezeTest` and ADR-20261228-01. Promotion rules for shared UI
are documented in `PromotionBucketTest` (R-008/R-009): shared by two or more
Activities on one platform goes to `ui/androidtv/`, shared across platforms is
first evaluated as a domain model, and business logic never promotes into
`ui/`.
