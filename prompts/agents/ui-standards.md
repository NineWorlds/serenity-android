# UI & Design Standards

## Mission
Deliver a consistent, high-performance "leanback" experience for Android TV and Fire TV users.

## Component Selection
- **Activities**: Must extend `InjectingActivity` or `InjectingMvpActivity`.
- **Fragments**: Use Leanback support fragments. Manually manage `MvpDelegate` if extending a non-Mvp base fragment.
- **Adapters**: Use `SerenityPagingDataAdapter` for list content.

## View Binding Mandate
- **New Code**: View Binding is mandatory. `findViewById` is strictly forbidden.
- **Legacy Migration**: Any modification to a legacy layout SHOULD trigger a migration to View Binding for that component.

## Naming Conventions (Hard Rules)
- **Layouts**:
    - `activity_*.xml`: Full-screen activities.
    - `fragment_*.xml`: Fragment layouts.
    - `include_*.xml`: Reusable layout components.
    - `item_*.xml`: List/grid items.
    - `dialog_*.xml`: Custom dialog layouts.
- **IDs**: Always use `snake_case`. (e.g., `server_container`, `video_title`).
- **Resources**: Use `app_dimens.xml` and `app_styles.xml` for project-specific overrides.

## Design & Accessibility
- **Colors**: Avoid hardcoded hex values. Reference `@color/` resources.
- **Animations**: **DO NOT use MotionLayout**. Use XML animations in `res/anim`.
- **Focus Effects**: Clear visual feedback on focus (scale/border) is non-negotiable for D-pad navigation.

## Compose TV `@Preview` Standards
- **Android TV Device & Sizing**:
  - Full-screen TV composables MUST use `device = Devices.TV_1080p` on every `@Preview`.
  - Shared/reusable TV components (such as `PosterIndicatorScreen` or `TvClockScreen`) MUST declare realistic TV component dimensions (`widthDp`, `heightDp`) and a dark TV preview background (`showBackground = true, backgroundColor = 0xFF121212`) when rendering light text.
- **Populated Multi-State Previews**:
  - Every screen MUST include populated data previews representing its key states (e.g., Content/Ready/Playing, Loading, Error, modal/dialog states), not only an empty or loading preview.
  - Use lightweight, DI-free preview fixtures (e.g., `PreviewVideoContentInfo` in `us.nineworlds.serenity.ui.androidtv`) rather than Toothpick-injected model subclasses so previews never crash in Android Studio.
- **Preview Placeholders for Shared Image Components**:
  - Components that load remote artwork via Coil (`AsyncImage`) — especially reusable items embedded by other screens such as `PosterIndicatorScreen` — MUST check `LocalInspectionMode.current` and render shared placeholder artwork (`TvPreviewPosterPlaceholder` / `TvPreviewBackdropPlaceholder` in `us.nineworlds.serenity.ui.androidtv`) so both standalone component previews and parent screen previews render visually representative layouts.

## Implementation Guide
See `ui-leanback` skill for View Binding implementation, Glide configuration, and Focus effect code.

## Automated Enforcement (Lint)
The guidance in `.agents/skills/jetpack-compose-performance/SKILL.md` is mechanically enforced by four custom detectors in `:lint-rules` (registered in `PreferenceMigrationIssueRegistry`, wired via `lintChecks(project(":lint-rules"))`; `Severity.ERROR` findings block staged hunks at commit time via `.git/hooks/pre-commit.d/020-lint-violations.py`):

- `ComposeLazyPerformanceDetector` — lazy `key`/`contentType`, index-based keys, `CompositionLocal` reads inside lazy item lambdas.
- `ComposeRuntimePerformanceDetector` — inline color schemes / `ImageRequest`s, unstable lambda parameters, un-`remember`ed `mutableStateOf`, prohibited Compose APIs, multiple `setContent` calls.
- `ComposeDrawPerformanceDetector` — allocations inside draw-scope or composable bodies, `AsyncImage` nested in `Crossfade`/`AnimatedContent`, eager `provider.read` in UI lambdas.
- `ConcurrencyAndAppPerformanceDetector` — `runBlocking` in production, `Toothpick.inject` in model classes, `*MediaContainer` mapping in ViewModels, root-`cacheDir` `SimpleCache`, unguarded debug logging, sequential suspend calls in ViewModel loops, non-DI `OkHttpClient` construction, uncached platform codec lookups, disabled release minification.

Static AST lint complements (and does not replace) runtime benchmarks for state-granularity decisions, `===` object-identity reuse, or P50/P90/P99 frame times.
