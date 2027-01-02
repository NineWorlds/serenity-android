# ADR-20270101-12-async-data-loading-and-non-compose-performance

> Companion ADRs: ADR-20270101-08 (release optimization and Baseline Profiles), ADR-20270101-09 (image loading and graphics pipeline), ADR-20270101-10 (Compose state, recomposition, and lazy layouts), ADR-20270101-11 (lint rules enforcing these constraints).
> Scope boundary: covers only blocking, non-async, startup, cache, and networking defects **not** already remediated in ADR-08, ADR-09, or ADR-10.

## Status
Proposed

## Context
A full scan of all seven Compose Activities (`MainActivity`, `VideoDetailsComposeActivity`, `SearchComposeActivity`, `PlaybackComposeActivity`, `ServerSelectionComposeActivity`, `AuthenticationComposeActivity`, and `TvSettingsComposeActivity`) and their backing ViewModels, repositories, and application startup code revealed blocking main-thread work and sequential network waterfalls outside the Compose UI layer. Most visibly, `VideoDetailsComposeActivity` shows a blank screen with a loading spinner because `VideoDetailsViewModel` awaits every sequential network call (including all seasons and episodes with no page limit) before emitting its first content state, while mapping containers and running codec IPC on the main thread. Across the rest of the app, `SettingsRepository` and `DataStorePreferencesRepository` block the main thread with `runBlocking` over DataStore, `AbstractVideoContentInfo` runs `Toothpick.inject` per video item, `Media3PlatformCodecCapabilities` repeats uncached `AudioCapabilities` IPC, `SerenityApplication` runs synchronous startup work and shares root `cacheDir` with Media3 `SimpleCache`, `ExoPlayerPlaybackController` risks OOM on 2 GB RAM devices, and multiple `OkHttpClient` pools plus Glide and Coil coexist.

## Analysis findings
| Metric | Value |
|--------|-------|
| File(s) | `VideoDetailsViewModel.kt`, `VideoRepository.kt`, `MovieMediaContainer.kt`, `EpisodeMediaContainer.kt`, `MenuMediaContainer.kt`, `AbstractVideoContentInfo.kt`, `PlatformCodecCapabilities.kt`, `SettingsRepository.kt`, `DataStorePreferencesRepository.kt`, `DataStorePlaybackPreferencesRepository.kt`, `TvSettingsViewModel.kt`, `PlaybackViewModel.kt`, `PlaybackRepositoryImpl.kt`, `ExoPlayerPlaybackController.kt`, `DataSourceFactoryProvider.kt`, `BrowseViewModel.kt`, `CategoryRepository.kt`, `SearchRepository.kt`, `LoginRepository.kt`, `SerenityApplication.kt`, `AndroidModule.java`, `SerenityModule.java`, `EmbyAPIClient.kt`, `TimberLogger.kt`, `MediaCodecInfoUtil.kt`, `ImageInfographicUtils.kt` |
| Target hardware | Low-end Android TV (2 GB RAM or less, Cortex-A53-class CPU) |
| Testability | Pure JVM unit tests for ViewModels, repositories, and mappers; on-device cold-start, `meminfo`, and StrictMode verification |

**Key issues:**
- `VideoDetailsViewModel` holds `VideoDetailsState.Loading` (blank spinner screen) through a sequential waterfall (`fetchItemById`, `fetchSeasons`, `seasons.forEach { fetchEpisodes(seasonKey) }` with `limit = null`, or `fetchItemById` + unbounded `fetchSimilarItemsList`), runs `MediaContainer` mapping on `Dispatchers.Main.immediate`, and does not cancel prior `loadJob` on `Retry`.
- `MovieMediaContainer` and `EpisodeMediaContainer` call `runBlocking`, instantiate `AbstractVideoContentInfo` subclasses that run `Toothpick.inject(this, scope)` in `init` per item, and invoke uncached `Media3PlatformCodecCapabilities` (`AudioCapabilities.getCapabilities` + `MediaCodecUtil.getDecoderInfos`) on every media item and on every `FocusEpisode` and `preparePlayback` call.
- `SettingsRepository` runs `runBlocking` on every read and write, blocking the main thread from `TvSettingsViewModel` (6 reads on open, writes on every toggle), `PlaybackViewModel` (`hudAutoHideTimeout` in init, `skipBackwardMs`/`skipForwardMs` on every Rewind/Fast-Forward press), and `DataStorePreferencesRepository.init` (`runBlocking { seedFromDisk() }` on cold launch).
- `SerenityApplication` runs `PreferenceManager.setDefaultValues`, eager `SharedPreferences` in `AndroidModule`, unconditional `MediaCodecInfoUtil.logAvailableCodecs()`, and unconditional `Timber.DebugTree()` in release, and creates `SimpleCache` on root `cacheDir` (colliding with Coil/Glide caches) via an async `lateinit var` race.
- `ExoPlayerPlaybackController` sets `setPrioritizeTimeOverSizeThresholds(true)` with `MAX_BUFFER_MS = 60_000` and `TARGET_BUFFER_BYTES = 64 MB`, allowing high-bitrate streams to exceed 64 MB on 2 GB RAM devices.
- Three independent `OkHttpClient` pools (`SerenityModule`, `EmbyAPIClient` with unconditional `HttpLoggingInterceptor.Level.BASIC`, and Coil) and dual Glide/Coil image loaders waste RAM and threads.

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why this order |
|---|-------|---------------|----------|----------------|
| 1 | Progressive, concurrent, and paged loading in `VideoDetailsViewModel` and `VideoRepository` | State / Async | P1 | Directly eliminates the blank spinner screen on movies and multi-season TV shows |
| 2 | Remove `runBlocking` and per-item `Toothpick.inject` from `MediaContainer`/`AbstractVideoContentInfo`, and cache `Media3PlatformCodecCapabilities` | Data / IPC | P1 | Removes main-thread blocking and per-item DI/IPC storms across Browse, Details, Search, and Playback |
| 3 | Replace `runBlocking` DataStore access in `SettingsRepository`, `DataStorePreferencesRepository`, `TvSettingsViewModel`, and `PlaybackPreferencesRepository` | Storage / Async | P1 | Eliminates main-thread disk I/O on cold launch, Settings, and playback Rewind/Fast-Forward |
| 4 | Isolate `SimpleCache` subdirectory, cap `ExoPlayer` buffer on low-RAM TVs, and clean up `SerenityApplication` cold start | Startup / Playback | P1 | Prevents cache collisions, `lateinit var` races, OOM kills on 2 GB devices, and release debug logging |
| 5 | Share a single `OkHttpClient` pool, guard `HttpLoggingInterceptor` with `BuildConfig.DEBUG`, and retire remaining Glide usage | Networking / Deps | P2 | Cuts memory, thread pools, and APK/DEX footprint |

## Extraction details

### 1. Progressive, concurrent, and paged loading in `VideoDetailsViewModel` and `VideoRepository` (P1)
Restore the progressive rendering and concurrent loading that legacy `DetailsMVPPresenter` provided before the Compose rewrite:
- **Movies:** Launch `fetchItemById` and `fetchSimilarItemsList` (with a bounded `limit`, such as 20) concurrently via `async`. Emit `VideoDetailsState.Content` immediately when `fetchItemById` returns so the hero, synopsis, badges, and Play button render right away, then update `similarItems` when the second call completes.
- **TV series:** Launch `fetchItemById` and `fetchSeasons` concurrently via `async`. Emit `VideoDetailsState.Content` with the series hero and season list immediately. Fetch season episodes concurrently (bounded by `Semaphore(3)` or lazily per selected/visible season with a page `limit`, such as 30) and publish each season's episodes incrementally as they arrive.
- **Cancellation and deduplication:** Track `private var loadJob: Job? = null` and cancel any prior load at the start of `loadDetails` (`Retry` or new intent). Deduplicate `focusEpisode` when `current.focusedEpisode?.id() == intent.episode.id()`.
- **Move all container mapping off the main thread:** Move `SeriesMediaContainer`, `SeasonsMediaContainer`, `MovieMediaContainer`, and `MenuMediaContainer` (also called on the main thread in `BrowseViewModel.loadMainMenu`) into `VideoRepository` and `CategoryRepository` inside `withContext(Dispatchers.IO)` or `Dispatchers.Default`.

### 2. Pure `MediaContainer` mapping and cached `Media3PlatformCodecCapabilities` (P1)
- Remove `Toothpick.inject(this, scope)` from `AbstractVideoContentInfo.init` and `AbstractMediaContainer`; pass dependencies (such as the capability resolver and base URL) explicitly from the repository into a pure mapper.
- Remove `runBlocking { videos.chunked(25)... }` from `MovieMediaContainer.createVideos()` and `EpisodeMediaContainer.createVideos()`. Run mapping directly inside the repository's `withContext(Dispatchers.Default)` or `Dispatchers.IO` block.
- Cache `AudioCapabilities` and `MediaCodecUtil.getDecoderInfos` lookup results inside `Media3PlatformCodecCapabilities` (scoped to the singleton and invalidated only on audio-route/HDMI changes if needed), so `isDirectPlaySupported`, `buildMediaBadges`, and `resolveStreamUrl` do not repeat platform IPC per video item or per D-pad focus tick. Move `resolveStreamUrl` off the main thread or rely on the cached O(1) map lookup. Retire or cache `MediaCodecInfoUtil`'s `MediaCodecList(ALL_CODECS)` allocations.

### 3. Non-blocking DataStore repositories (`SettingsRepository` and `DataStorePreferencesRepository`) (P1)
- Convert `SettingsRepository` methods (`getString`, `setString`, `getBoolean`, `setBoolean`, `getInt`, `setInt`, `contains`, `remove`) to `suspend` functions and expose a `Flow<Preferences>` snapshot so `TvSettingsViewModel.load()` reads all six preferences in a single `dataStore.data.first()` suspension off the main thread and `Toggle`/`SelectListOption` write asynchronously.
- Update `DataStorePlaybackPreferencesRepository` to observe a cached in-memory `StateFlow` backed by `SettingsRepository` (or `suspend` loads on `PlaybackViewModel` startup) so `hudAutoHideTimeout`, `skipBackwardMs`, `skipForwardMs`, and subtitle preferences never block the main thread on `PlaybackViewModel` creation or on remote Rewind/Fast-Forward key presses.
- Remove `runBlocking { seedFromDisk() }` from `DataStorePreferencesRepository.init`; collect `dataStore.data` asynchronously on an application-scoped `Dispatchers.IO` coroutine into `StateFlow` (with an explicit `Loading` state before first emission so `ServerSelectionComposeActivity` awaits the first real state without blocking the main thread on launch).

### 4. `SimpleCache` isolation, low-RAM `ExoPlayer` buffering, and `SerenityApplication` cold start (P1)
- Move `SimpleCache` into a dedicated subdirectory `cacheDir.resolve("media_cache")` behind a thread-safe lazy singleton provider (replacing `lateinit var simpleCache` on root `cacheDir`) so Media3 never scans or evicts Coil's `image_cache` and cannot throw `UninitializedPropertyAccessException` on fast playback launch.
- In `ExoPlayerPlaybackController`, set `setPrioritizeTimeOverSizeThresholds(false)` so `TARGET_BUFFER_BYTES` is respected as a hard memory ceiling, and scale `TARGET_BUFFER_BYTES` and `MAX_BUFFER_MS` down on low-RAM devices (`ActivityManager.isLowRamDevice`, e.g., 32 MB / 30 s) to prevent OOM kills on 2 GB TV boxes.
- In `SerenityApplication` and `AndroidModule`, move `PreferenceManager.setDefaultValues` off the main thread (or remove it once DataStore replaces `R.xml.preferences`), provide legacy `SharedPreferences` lazily via a `Provider`, and gate `MediaCodecInfoUtil.logAvailableCodecs()` and `Timber.DebugTree()` behind `BuildConfig.DEBUG`.

### 5. Shared `OkHttpClient`, debug-only HTTP logging, and Glide retirement (P2)
- Provide a single base `OkHttpClient` singleton from `SerenityModule` (or `di/NetworkModule`) and derive client-specific instances via `.newBuilder()` across `EmbyAPIClient`, Media3 `OkHttpDataSource.Factory`, and Coil `ImageLoaderFactory` (ADR-09), sharing one connection pool and dispatcher.
- Attach `HttpLoggingInterceptor` in `EmbyAPIClient` only when `BuildConfig.DEBUG` is true (using `Level.NONE` or omitting the interceptor in release builds).
- Migrate the remaining `Glide.with(context)` callsite in `ImageInfographicUtils.kt` to Coil and remove `glide`, `glide-okhttp`, `glide-compiler`, and `SerenityGlideModule` so only one image bitmap pool and disk cache runs on 2 GB TV devices.

## Mandatory skills and skill consideration
- **Mandatory, `tdd` (all extractions).** Enforces red-green-refactor unit tests for progressive `VideoDetailsViewModel` emissions, concurrent season fetching, `loadJob` cancellation, cached `Media3PlatformCodecCapabilities`, non-blocking `SettingsRepository`, and `DataStorePreferencesRepository`.
- **Mandatory, `architecture-core` (all extractions).** Governs Coroutines dispatcher discipline (`Dispatchers.IO`/`Dispatchers.Default`), structured concurrency (`async`, `Semaphore(3)`, cancellation), and repository/mapper boundaries.
- **Mandatory, `testing-mockk` (Extractions 1 through 4).** Governs pure-JVM unit tests using explicit `mockk()` (no annotations, no `relaxed = true`) and `runTest`/`TestScope`.
- **Mandatory, `framework-toothpick` (Extractions 2, 4, and 5).** Governs removing `Toothpick.inject` from model classes, lazy `Provider` bindings in `AndroidModule`, and shared `OkHttpClient`/`SimpleCache` singleton wiring.
- **Mandatory, `network-retrofit` (Extraction 5).** Governs `EmbyAPIClient` `OkHttpClient` sharing and debug-only `HttpLoggingInterceptor` configuration.
- **Mandatory, `code-reviewer` (pre-commit and final review).** Validates zero `runBlocking` in production, clean ADR-11 lint pass, and memory/startup verification before merging.

## Consequences
**Enables:**
- Immediate hero and season rendering on `VideoDetailsScreen` instead of staring at a blank loading spinner across multi-season shows.
- Zero main-thread disk I/O (`runBlocking`) on cold launch, Settings navigation, and playback Rewind/Fast-Forward.
- Safe coexistence of Media3 `SimpleCache` and Coil `image_cache` (ADR-09), lower RAM pressure on 2 GB Android TV devices, and zero debug logging overhead in release builds.

**Risks:**
- Removing `runBlocking` from `DataStorePreferencesRepository.init` introduces a brief `Loading` state before the saved server connection emits. Mitigation: model `ServerConnectionState.Loading` (or await the first non-loading state in `ServerSelectionComposeActivity`'s `lifecycleScope.launch`) so auto-routing still happens without flicker.
- Caching `AudioCapabilities` in `Media3PlatformCodecCapabilities` could miss an HDMI AVR hot-plug mid-session. Mitigation: refresh the cached capability snapshot on `AudioCapabilitiesReceiver` events or on `PlaybackComposeActivity.onStart()`.

## Alternatives considered
- **Keep `runBlocking` in `SettingsRepository` and wrap every caller in `withContext(Dispatchers.IO)`.** Rejected: pins IO threads, remains fragile whenever a new ViewModel or helper calls `SettingsRepository` from `Dispatchers.Main.immediate`, and violates ADR-11's `RunBlockingInProduction` lint rule.
- **Keep eager sequential season fetching in `VideoDetailsViewModel` and rely on `initialVideo` intent extras to hide the spinner.** Rejected: `VideoContentInfo` is not safely parcelable across all navigation paths (and search/deep links only have `itemId`), and eager unbounded fetching of all seasons still wastes bandwidth and stalls episode/similar display.
- **Keep `SimpleCache` on root `cacheDir` and move only Coil's cache to `filesDir`.** Rejected: `SimpleCache` still scans and evicts other libraries' temporary files in `cacheDir`; isolating `SimpleCache` into `cacheDir.resolve("media_cache")` is standard Media3 practice.

## Testing strategy
Write JVM unit tests verifying progressive `VideoDetailsViewModel` state emissions (hero emitted before similar items or episodes finish, concurrent season fetches, `loadJob` cancellation on `Retry`, `focusEpisode` deduplication), zero `Toothpick.inject` in `MovieMediaContainer`/`EpisodeMediaContainer`, cached single-invocation `PlatformCodecCapabilities` lookups, non-blocking `SettingsRepository` and `DataStorePreferencesRepository`, and `SimpleCache` subdirectory pathing. Verify on-device with StrictMode `detectDiskReads()`/`detectDiskWrites()` on the main thread during cold launch, Details load, Settings, and Playback, plus `adb shell dumpsys meminfo` on a 2 GB TV profile.
