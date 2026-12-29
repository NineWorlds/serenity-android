# `us.nineworlds.serenity.domain`

The domain ring: pure Kotlin business models, repository contracts, and MVI
state/intent types. Nothing here knows about Android.

## Purity rule (R-005 / R-006)

Zero `android.*` and zero `androidx.*` imports are allowed anywhere under this
package root — enforced by `PackagePurityTest`, which fails the suite on any
violation. The rule is executable, not a review convention.

If a domain type seems to need Android, the type belongs somewhere else:
the Android coupling is an adapter concern (`data/`, `activity/`, or `di/`),
not a domain one.

## Declared subpackages

- `model/` — pure business models
- `repository/` — repository contracts implemented by the `data/` ring
- `mvi/` — MVI state and intent types for presentation

## Placement (R-004)

New domain code lives here. Legacy mechanism code
(`ui/activity/`, `ui/leanback/`, `ui/video/`, `fragments/`, `widgets/`) is
frozen in place — see `LegacyPackageFreezeTest` and ADR-20261228-01.
