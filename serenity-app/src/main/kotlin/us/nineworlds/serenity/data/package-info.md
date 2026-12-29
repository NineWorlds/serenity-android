# `us.nineworlds.serenity.data`

The data ring: repository implementations, network and database adapters, and
the mappers that translate between wire/storage types and the pure models in
`domain/model/`. Framework coupling (Retrofit, Toothpick, android imports) is
allowed here and only here among the new rings.

## Dependency direction (R-004)

Code in this package may depend on `domain/`. Nothing in `domain/` may depend
on this package. `domain/repository/` declares the contracts, this ring
implements them, and presentation consumes the contracts, never the
implementations.

## Declared subpackages

None yet. The first repository slice creates them (implementation classes next
to the mappers they use, one package per feature or per storage mechanism as
the first two slices dictate). No subpackage is declared before it has code.

## Placement (R-004)

New data code lives here. Legacy mechanism code
(`ui/activity/`, `ui/leanback/`, `ui/video/`, `fragments/`, `widgets/`) is
frozen in place and is deleted in Phase 5, never relocated. See
`LegacyPackageFreezeTest` and ADR-20261228-01.
