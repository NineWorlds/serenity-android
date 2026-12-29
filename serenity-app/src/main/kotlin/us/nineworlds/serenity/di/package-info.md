# `us.nineworlds.serenity.di`

Toothpick binding modules for the target tree. Each module binds the
`domain/repository/` contracts to their `data/` implementations and provides
activity-scoped dependencies for the feature packages in `activity/`.

## Scope of this package

Configuration only. No business logic, no models, no screens. A module that
starts needing logic is a signal that the logic belongs in `data/` (adapter
concern) or `domain/` (pure business rule), not here.

## Declared subpackages

None yet. The first slice that needs a binding creates its module package.
No subpackage is declared before it has code.

## Placement (R-004)

New Toothpick modules for the target tree live here. Legacy mechanism code
(`ui/activity/`, `ui/leanback/`, `ui/video/`, `fragments/`, `widgets/`) is
frozen in place and is deleted in Phase 5, never relocated. See
`LegacyPackageFreezeTest` and ADR-20261228-01. Existing module wiring under
`injection/` stays as is until its feature migrates; that is a legacy
package, not part of this root.
