# Module Structure Decision — No New Gradle Modules (ADR-20261228-02, Extraction 1)

**Status:** Adopted (ADR-20261228-02, P1) — recorded here per SPEC-1 Phase 3, Task 3.3.
**Scope:** module structure of the Serenity Android build.

## Decision

No new Gradle modules will be created for `domain/`, `data/`, `activity/`, `ui/`,
or `di/` structure. All such structure is **packages inside `:serenity-app`**.
Existing module roles are:

| Module | Role |
|---|---|
| `:serenity-common` | Pure-Kotlin contract kernel (MVI kernel, `Result`, media models, `SerenityClient` port) — no Android SDK |
| `:emby-lib` / `:jellyfin-lib` | Protocol adapters implementing the kernel's `SerenityClient` port |
| `:serenity-app` | The only UI shell; all feature structure lives here as packages |
| `:manager` | Vendored `RetrofitUrlManager` (untouched, `implementation`-only consumers) |
| `:lint-rules`, `:baseline-profile` | Build/tooling modules (untouched) |
| ~~`:subtitle-converter`~~ | **Removed (SPEC-004 Phase 3 / ADR-02 R-4)** — Media3 native formats replace legacy subtitle parsers; module removed from `settings.gradle` |
| ~~`:serenity-android-common`~~ | **Removed (SPEC-2, Path B / DEV-2)** — shared Android-surface utilities folded into `:serenity-app` (`us.nineworlds.serenity.android.*`); kernel stayed pure JVM |

## Rationale

ADR-20261228-02, Extraction 1: package boundaries deliver the same seams without
module ceremony. Modularization thresholds (features < 10 files, single nav graph,
no cross-app sharing) are **unmet**, so module splits are unjustified today.

## When to revisit

Reconsider a module split only when **all** of the following hold:

1. A feature grows beyond 10 files and has its own release cadence.
2. The navigation graph is no longer single.
3. A second app (or Wear TV variant) needs to share the feature cross-app.

Til then, adding any `settings.gradle.kts` include is a violation of this decision.

## Enforcement

- Gate script: `prompts/plans/adr-02-gradle-module-roles/memory/verify_module_rules.sh`
  (dependency direction + kernel purity + kernel-doc checks; PASS required at every
  SPEC-1/SPEC-2 phase close).
- Kernel deletion test & two-adapter rationale: `serenity-common/README.md`.
- Related, do-not-confuse: ADR-20261228-01 (activity-first **package** architecture
  inside `:serenity-app`) — that ADR also creates no modules; its structure tests
  live under `prompts/plans/adr-01-activity-first-packages/`.
