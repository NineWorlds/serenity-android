# ADR-20270101-09-compose-image-loading-and-graphics-pipeline

> Source audit: `todo/compose-performance-audit.md` (Findings 1.5, 1.6, 2.6, 2.10, 2.11, 2.12, 2.13, 3.8, 3.11 graphics, Section 5.2 scrubber rule, and Section 8 memory and transfer gates).
> Companion ADRs: ADR-20270101-08 (release optimization and Baseline Profiles), ADR-20270101-10 (state, recomposition, and lazy layout architecture).

## Status
Proposed

## Context
Every poster and backdrop in Serenity currently downloads at full server resolution (100 to 400 KB per image, decoding to roughly 6 MB of `ARGB_8888` heap for a 1000x1500 poster) because `SerenityClient.createImageURL(url, width, height)` is a no-op in both `JellyfinAPIClient` and `EmbyAPIClient` and no caller invokes it. Coil runs with untuned defaults because `SerenityApplication` does not implement `ImageLoaderFactory`, and six `AsyncImage` callsites build `ImageRequest` objects inline with `LocalContext.current` during composition. On the rendering side, `HeroBackground` decodes full-screen raster WebP drawables synchronously on the main thread and composites a double crossfade plus a full-screen scrim `Box`, while `TvLinearProgressBar`, `PlaybackScrubberBar`, and `TvLoadingIndicator` trigger composition, layout, or per-frame `Stroke` allocations during playback and loading ticks.

## Analysis findings
| Metric | Value |
|--------|-------|
| File(s) | `SerenityClient.kt`, `JellyfinAPIClient.kt`, `EmbyAPIClient.kt`, `SerenityApplication.kt`, `ImmersiveBrowseScreen.kt`, `SearchScreen.kt`, `VideoDetailsScreen.kt`, `AuthenticationScreen.kt`, `PosterIndicatorScreen.kt`, `StatusOverlayScreen.kt`, `PlaybackScreen.kt`, `TvProgressIndicators.kt` |
| Audit findings covered | 1.5, 1.6 (Critical); 2.6, 2.10, 2.11, 2.12, 2.13 (High); 3.8, 3.11 graphics (Medium); 5.2 scrubber rule |
| Memory target | Under 80 MB Private Dirty on browse screen (`dumpsys meminfo`) |
| Transfer target | 10 to 40 KB per poster (down from 100 to 400 KB) |

**Key issues:**
- Full-resolution image transfers and `ARGB_8888` decodes exhaust RAM and cause scroll jank on 2 GB Android TV devices (1.5, 1.6).
- `HeroBackground` stalls cold start and menu switches with main-thread `painterResource` WebP decoding (2.10) and doubles 1080p GPU overdraw with nested crossfades and a separate scrim `Box` (2.11).
- `TvLinearProgressBar` reads `progress()` in Composition despite accepting a lambda provider (2.12), and `PlaybackScrubberBar` resizes via `Modifier.fillMaxWidth(fraction = ...)` on every playback tick (2.13).
- `TvLoadingIndicator` runs a 60 Hz animation whenever present in composition (2.6) and allocates a new `Stroke` object every frame inside `Canvas` (3.8).
- `BrowseItemCard` and `VideoDetailsContentScreen` allocate `Brush.verticalGradient` lists on every recomposition (3.11).

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why this order |
|---|-------|---------------|----------|----------------|
| 1 | Server-side image resizing, Coil URL `Interceptor`, and `model = url` callsites | Networking / UI | P1 | Largest single impact on scroll jank, bandwidth, and bitmap heap |
| 2 | Tuned Coil `ImageLoaderFactory` on `SerenityApplication` | App / Caching | P1 | Caps memory and disk usage and enables `RGB_565` globally |
| 3 | `HeroBackground` async WebP fallback, single crossfade, and `drawWithContent` scrim | UI / Graphics | P1 | Removes cold-start main-thread decode stalls and 1080p GPU overdraw |
| 4 | Draw-phase deferral for `TvLinearProgressBar` and `PlaybackScrubberBar` | UI / Draw | P1 | Eliminates Composition and Layout passes on every playback progress tick |
| 5 | `TvLoadingIndicator` visibility gating, `drawWithCache` `Stroke`, and hoisted gradient brushes | UI / Draw | P2 | Removes 60 Hz draw-loop allocations and per-recomposition `Brush` allocations |

## Extraction details

### 1. Server-side image resizing, Coil URL `Interceptor`, and `model = url` callsites (P1)
**Covers:** Audit Finding 1.5.
Implement `SerenityClient.createImageURL(url, width, height)` in `EmbyAPIClient` and `JellyfinAPIClient` (Plex is deprecated) to append `?Width={w}&Height={h}&quality=85` and use `Art` or `Thumb` types for backgrounds. No auth token plumbing is needed because Emby and Jellyfin image endpoints are unauthenticated, as already established by `createUserImageUrl`. Wire a single Coil `Interceptor` on the shared `ImageLoader` that rewrites media server image URLs using the target layout bounds so each target size gets a distinct disk-cache entry. Replace inline `ImageRequest.Builder(LocalContext.current).data(url)...build()` calls with direct `model = url` across all six callsites (`ImmersiveBrowseScreen`, `SearchScreen`, `VideoDetailsScreen`, `AuthenticationScreen`, `PosterIndicatorScreen`, and `StatusOverlayScreen`) so Coil downsamples to layout bounds automatically and stops reading `LocalContext.current` inside lazy items. Keep media container URL construction in `MovieMediaContainer`, `EpisodeMediaContainer`, `SeasonsMediaContainer`, and `SeriesMediaContainer` compatible with the interceptor.

### 2. Tuned Coil `ImageLoaderFactory` on `SerenityApplication` (P1)
**Covers:** Audit Finding 1.6.
Implement `ImageLoaderFactory` on `SerenityApplication` to match the project's existing `SimpleCache` and `LeastRecentlyUsedCacheEvictor` video-cache convention. Configure the shared `ImageLoader` with a `MemoryCache` capped at 15% of app memory (`maxSizePercent(0.15)`), a `DiskCache` in `cacheDir.resolve("image_cache")` capped at 64 MB (`64L * 1024 * 1024`), `allowRgb565(true)` to halve bitmap RAM for opaque posters, `crossfade(false)` to avoid per-card texture blending, and `respectCacheHeaders(false)` to avoid redundant server cache-header validation on local media servers.

### 3. `HeroBackground` async WebP fallback, single crossfade, and `drawWithContent` scrim (P1)
**Covers:** Audit Findings 2.10 and 2.11.
In `ImmersiveBrowseScreen.kt`, replace `Image(painter = painterResource(fallbackRes), ...)` for `R.drawable.movies.webp`, `tvshows.webp`, `music`, and `search` with `AsyncImage(model = fallbackRes, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())` so raster decoding runs off the main thread and downsamples to the viewport. Keep small icon and vector `painterResource` calls in `MediaInfographicBadgeRow` unchanged. Remove the outer Compose `Crossfade(targetState = ... to ..., animationSpec = tween(500))` wrapper around `AsyncImage` to eliminate double 1080p texture compositing and `Pair` allocation, and replace the separate 50% black scrim `Box` with `Modifier.drawWithContent`.

### 4. Draw-phase deferral for `TvLinearProgressBar` and `PlaybackScrubberBar` (P1)
**Covers:** Audit Findings 2.12, 2.13, and Section 5.2 scrubber rule.
In `TvProgressIndicators.kt`, move the `progress().coerceIn(0f, 1f)` read out of the composition body of `TvLinearProgressBar` and into both the `Canvas` draw lambda and the `semantics` lambda so progress ticks skip Composition and Layout. In `PlaybackScreen.kt`, update `PlaybackScrubberBar` to accept `progressProvider: () -> Float` and draw its track and fill in the Draw phase using `Modifier.drawBehind` or the fixed `TvLinearProgressBar` instead of `Modifier.fillMaxWidth(fraction = ...)`. Do not wrap scrubber progress in `computedStateOf` because draw-phase reading skips Composition and Layout completely.

### 5. `TvLoadingIndicator` visibility gating, `drawWithCache` `Stroke`, and hoisted gradient brushes (P2)
**Covers:** Audit Findings 2.6, 3.8, and 3.11 (graphics portion).
In `TvProgressIndicators.kt`, cache `Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)` inside `Modifier.drawWithCache` and draw inside `onDrawBehind` on a `Spacer` instead of allocating a new `Stroke` inside `Canvas` at 60 Hz. Audit all callers of `TvLoadingIndicator` to confirm it is removed from composition via `when`, `if`, or `AnimatedVisibility` when loading completes rather than obscured by opaque content. Hoist `Brush.verticalGradient(listOf(...))` scrims in `ImmersiveBrowseScreen.kt` (`BrowseItemCard`) and `VideoDetailsScreen.kt` (`VideoDetailsContentScreen`) to top-level `private val` constants.

## Mandatory skills and skill consideration
- **Mandatory, `jetpack-compose-performance` (all extractions).** Governs Coil `model = url` layout-bounds downsampling, `ImageLoaderFactory` sizing, draw-phase deferral (`drawBehind`, `drawWithCache`, `drawWithContent`), overdraw removal, and the rule against wrapping scrubber progress in `computedStateOf`.
- **Mandatory, `tdd` (all extractions).** Enforces the red-green-refactor loop for `createImageURL`, the Coil URL-rewriting `Interceptor`, and progress indicator refactors.
- **Mandatory, `testing-mockk` (Extractions 1 and 2).** Governs JVM unit tests for `EmbyAPIClient.createImageURL`, `JellyfinAPIClient.createImageURL`, and the Coil `Interceptor` using explicit `mockk()` without annotations or `relaxed = true`.
- **Mandatory, `network-retrofit` (Extraction 1).** Governs `SerenityClient`, `EmbyAPIClient`, and `JellyfinAPIClient` URL contract changes.
- **Mandatory, `architecture-core` (Extractions 1 and 2).** Governs cross-module boundaries between `:serenity-common`, `:emby-lib`, `:jellyfin-lib`, and `:serenity-app`.
- **Mandatory, `code-reviewer` (pre-commit and final review).** Validates image pipeline changes, graphics draw-phase deferral, memory and transfer verification, and test quality before merging.

## Consequences
**Enables:**
- Up to 10x smaller image transfers (10 to 40 KB posters) and halved opaque poster bitmap RAM via `RGB_565`.
- Predictable memory (15% cap) and disk (64 MB cap) budgets suitable for 2 GB TV devices.
- Zero Composition or Layout work during playback scrubber updates and zero main-thread raster WebP stalls on cold start.

**Risks:**
- `allowRgb565(true)` drops alpha on images that require transparency. Mitigation: Coil automatically falls back to `ARGB_8888` when an image actually has an alpha channel, and poster artwork is opaque.
- URL rewriting in a Coil `Interceptor` could collide cache keys if width and height are omitted from the rewritten URL. Mitigation: include `?Width={w}&Height={h}&quality=85` in the rewritten URL so Coil keys memory and disk entries per target size.

## Alternatives considered
- **Pass hardcoded poster dimensions from each composable into `createImageURL` instead of using a Coil `Interceptor`.** Rejected: duplicates pixel-density math across every screen, misses dynamic layout sizes, and forces `LocalDensity` reads inside lazy items.
- **Keep `ImageRequest.Builder(LocalContext.current)` in each composable to set `.crossfade(false)` per callsite.** Rejected: triggers per-item `LocalContext.current` lookups during scroll (Finding 2.16) and bypasses Coil's direct `model = url` layout-bounds path. Configuring `crossfade(false)` once on `ImageLoaderFactory` solves it globally.
- **Wrap `PlaybackScrubberBar` progress in `computedStateOf`.** Rejected (Audit Section 5.2): `computedStateOf` still triggers Composition and Layout whenever the value changes; reading `progressProvider()` in the Draw phase skips both phases.

## Testing strategy
Add JVM unit tests for `EmbyAPIClient.createImageURL`, `JellyfinAPIClient.createImageURL`, and the Coil URL-rewriting `Interceptor` (verifying query parameters, `Art`/`Thumb` handling, non-matching URLs, and distinct URLs per target size). Verify on-device with `adb shell dumpsys meminfo us.nineworlds.serenity` (target under 80 MB Private Dirty on browse) and a debug `Interceptor` or `adb shell dumpsys netstats` confirming 10 to 40 KB poster transfers and distinct disk-cache entries per target size.
