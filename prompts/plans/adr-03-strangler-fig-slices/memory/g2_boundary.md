# G2 Boundary — Pure-Core Rule (`:serenity-common`)

**Established:** SPEC-001 (ADR-20261228-03), Phase 6–9 execution, 2026-12-29.
**Status:** Enforced via build config + human/agent verification (see "Enforcement Note").

## The Rule

`:serenity-common` is the **pure-core ring** of the strangler-fig migration
(ADR-20261228-03, PRD §9 G2):

1. **Zero `androidx.*` imports** in `src/main/kotlin/us/nineworlds/serenity/common/**`
2. **Zero Toothpick annotations** in `domain/**` — DI belongs to the wiring layer
3. **No protocol-library imports** — `:emby-lib` / `:jellyfin-lib` types never appear
   here; seams (e.g. `ServerDiscovery`) isolate them behind domain-owned interfaces
4. **No Android framework types** — pure Kotlin/JVM only

## How the Boundary Is Drawn Today

| Ring | Contents | Allowed deps |
|------|----------|--------------|
| `common.mvi` | `MviViewState`, `MviIntent`, `MviEffect`, `MviPresenter`, `StateDelegate`, `StateDelegateImpl` | kotlinx-coroutines only |
| `common.domain.model` | `EmbyServer`, `ServerConnection`, `ClientType` | none |
| `common.domain.service` | `ServerDiscovery` (seam) | `domain.model`, `repository.Result` |
| `common.domain.repository` | `ServerRepository`, `PreferencesRepository` + in-memory impls, `Result` | `domain.model`, kotlinx-coroutines |

DataStore-backed preferences and the `EmbyServerDiscover`→`ServerDiscovery` adapter
live in `:serenity-app` (wiring layer), by design.

## Enforcement Note (Honest Accounting)

- **Build-level:** `serenity-common/build.gradle.kts` declares no androidx/datastore
  dependencies for main sources — an accidental `import androidx.*` that needs more
  than `androidx.annotation` fails to resolve at compile time.
- **The KernelStructureGuardTest retraction:** Phase 8 shipped a source-text-scanning
  JUnit guard; it was **deleted same-session** after review showed it was fragile
  (`System.getProperty("user.dir")` path coupling) and enforced what compile config +
  review already cover. Its retraction rationale is recorded in
  `spec001_manifest.md` Phase 8 log. Do not recreate it from the Phase 8 spec text.
- **Verification method used in SPEC-001:** `grep "^import androidx"` over
  `src/main/kotlin` (35 files, zero matches) at Phases 6/8, plus IDE inspection.
  Repeat this check when the ring grows, or replace with a Gradle-level check
  (detekt rule / custom lint) if the team wants build-time enforcement.

## Related

- `spec001_manifest.md` — Phase 6 (spec-defect correction: `EmbyServerDiscover`
  is not on `:serenity-common`'s classpath by design; domain seam introduced),
  Phase 9 (SerenityModule bindings; srcDir bridge for the unattributed `.java`
  files in `src/main/kotlin`).
- ADR-20261228-03 §Extraction Details 1; PRD §9 G1/G2.
