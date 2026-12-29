# serenity-common — Kernel Module

`serenity-common` is the **kernel** of Serenity: a pure-Kotlin module holding the
contracts every server adapter and the UI shell agree on. It contains **zero Android
SDK types and zero Android dependencies** — it compiles with the plain Kotlin plugin.

## Contents (the kernel role)

- **MVI kernel** (`mvi/`): the MVI intent/state/effect primitives shared by all
  feature contracts.
- **`Result`** (`repository/`): the typed result wrapper used at every repository
  boundary.
- **Media contract models** (`media/`): the server-agnostic media model types
  (`IMediaContainer` etc.).
- **`SerenityClient` port** (`rest/`): the server-client port that every protocol
  adapter (`:emby-lib`, `:jellyfin-lib`) implements.
- **`Server` contract** (`Server.java`, `ServerTypes.java`): the discovered-server
  abstraction consumed by server-discovery flows.
- **`ServerChannel`** (`channels/`): the post-discovery server channel contract
  (scheduled for Phase 5 review — see ADR-20261228-02).
- **Legacy annotations** (`annotations/`): `OpenForTesting`, `InjectionConstants`
  (scheduled for Phase 5 review — see ADR-20261228-02).

## Why a kernel? (deletion test / two-adapter rationale)

We maintain **two server adapters** (Emby and Jellyfin) that must expose one UI.
Rationale (the two-adapter argument): the kernel is the seam that makes that affordable: adapters implement the
`SerenityClient` port and emit the shared media contract models; the UI shell
depends only on the kernel, never on adapter internals.

**Deletion test:** if `serenity-common` disappeared tomorrow, every adapter would
have to invent its own `Server`/`SerenityClient`/media-model vocabulary, and the UI
would fork per protocol — the exact coupling ADR-20261228-02 exists to prevent. Any
candidate type proposed for the kernel must pass this test: *if this type vanished,
would both adapters and the UI be forced to change?* Types that only one adapter (or
only the UI) needs belong in that adapter or feature, not here.

**Dependency direction:** `serenity-common` is depended on by the adapters and the
app, but depends on nothing in this project (pure Kotlin, no Android, no AndroidX).
See ADR-20261228-02 (`prompts/plans/adr/ADR-20261228-02-gradle-module-roles-and-removals.md`)
for the full module-roles decision, and
`prompts/plans/adr-02-gradle-module-roles/memory/verify_module_rules.sh` for the
executable gate that enforces this purity rule.
