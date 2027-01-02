# Compose performance audit for the `compose` branch

This audit applies the `jetpack-compose-performance` skill and its six reference documents to the `compose` branch of `serenity-android`. The project uses Compose BOM `2026.12.00` (Compose 1.13.x, which includes `computedStateOf` and keyed `SideEffect`), `androidx.tv:tv-material:1.1.0`, and Coil `2.7.0` (`io.coil-kt:coil-compose`).

The scope covers all 17 Compose screens and shared components, all 10 Compose hosts (7 Activities and 3 `ComposeView` wrappers), their ViewModels, and the release and baseline-profile build configuration. The target hardware is low-end Android TV devices with 2 GB RAM or less and Cortex-A53-class CPUs.

Summary counts: 8 critical, 16 high, 12 active medium (plus 1 withdrawn), and 7 practices already in good shape.

## Coverage

### Compose screens and shared components (17)

| # | File | Role | Risk |
|---|---|---|---|
| 1 | [ImmersiveBrowseScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt) | Home browse screen with `LazyColumn`, `LazyRow`, and hero backdrop | Critical |
| 2 | [BrowseViewModel.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseViewModel.kt) | State pipeline for `ImmersiveBrowseScreen` | Critical |
| 3 | [TvTheme.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/theme/TvTheme.kt) | App-wide TV `MaterialTheme` wrapper | Critical |
| 4 | [VideoDetailsScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreen.kt) | Details screen with cast, season, episode, and similar rows | High |
| 5 | [SearchScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/search/SearchScreen.kt) | On-screen TV keyboard and search results grid | High |
| 6 | [PlaybackScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackScreen.kt) | Player HUD, scrubber, track pickers, and `SubtitleView` | High |
| 7 | [PosterIndicatorScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/posterindicator/PosterIndicatorScreen.kt) | Poster card content used in every browse card | High |
| 8 | [TvProgressIndicators.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/androidtv/TvProgressIndicators.kt) | `TvLoadingIndicator` and `TvLinearProgressBar` | High |
| 9 | [ServerSelectionScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionScreen.kt) | Server discovery and selection list | Medium |
| 10 | [AuthenticationScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/login/AuthenticationScreen.kt) | User profile grid | Medium |
| 11 | [AboutDialog.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/dialogs/AboutDialog.kt) | About modal dialog | Medium |
| 12 | [TvSettingsScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/tvsettings/TvSettingsScreen.kt) | Dual-pane TV settings | Low |
| 13 | [TvManualServerSettingsScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/tvsettings/TvManualServerSettingsScreen.kt) | Manual server entry form | Low |
| 14 | [TvClockScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/tvclock/TvClockScreen.kt) | Overlay clock | Low |
| 15 | [StatusOverlayScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/statusoverlay/StatusOverlayScreen.kt) | Poster status overlay | Low |
| 16 | [OverscanSetupScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/overscan/OverscanSetupScreen.kt) | Overscan alignment screen | Low |
| 17 | [PasswordInputDialog.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/passworddialog/PasswordInputDialog.kt) | TV password prompt dialog | Low |

### Compose hosts and build infrastructure

- **Activity hosts (7).** [MainActivity.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/MainActivity.kt), [PlaybackComposeActivity.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackComposeActivity.kt), [ServerSelectionComposeActivity.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionComposeActivity.kt), [AuthenticationComposeActivity.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/activity/AuthenticationComposeActivity.kt), [SearchComposeActivity.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/activity/SearchComposeActivity.kt), [VideoDetailsComposeActivity.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/activity/VideoDetailsComposeActivity.kt), and [TvSettingsComposeActivity.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/preferences/TvSettingsComposeActivity.kt).
- **ComposeView interop wrappers (3).** [PosterIndicatorFrameLayout.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/views/posterindicator/PosterIndicatorFrameLayout.kt), [StatusOverlayFrameLayout.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/views/statusoverlayview/StatusOverlayFrameLayout.kt), and [TvClockFrameLayout.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/views/tvclock/TvClockFrameLayout.kt).
- **App and build files (3).** [SerenityApplication.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/SerenityApplication.kt), [serenity-app/build.gradle.kts](/home/kingargyle/OpenSource/serenity-android/serenity-app/build.gradle.kts), and [BaselineProfileGenerator.kt](/home/kingargyle/OpenSource/serenity-android/baseline-profile/src/main/kotlin/us/nineworlds/serenity/baselineprofile/BaselineProfileGenerator.kt).

## 1. Critical findings

### 1.1 `TvTheme` allocates a new `ColorScheme` on every recomposition
File: [TvTheme.kt:7-15](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/theme/TvTheme.kt#L7-L15)

```kotlin
@Composable
fun TvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = tvDarkColorScheme(),
        content = content,
    )
}
```

`tvDarkColorScheme()` returns a new object on every call. `MaterialTheme` checks equality on `colorScheme`, so each new instance marks the entire subtree dirty on every focus change, playback tick, and clock tick.

Fix: hoist the color scheme to a top-level `val`. This avoids both reallocation and a `remember` slot-table entry.

```kotlin
private val SerenityDarkColorScheme = tvDarkColorScheme()

@Composable
fun TvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SerenityDarkColorScheme, content = content)
}
```

### 1.2 Row item lambdas capture row state and recompose all visible posters on focus change
File: [ImmersiveBrowseScreen.kt:465-478](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L465-L478)

Inside `CategoryRow`, the `onFocus` lambda closes over `row` (`row.hasMore`, `row.isLoadingMore`, `row.items.size`), `categoryId`, `index`, and `item`. Because `row` contains a `List<VideoContentInfo>` and `BrowseState.Content` changes on every D-pad focus move (see 2.7), the compiler cannot memoize these lambdas. Every D-pad step recomposes all visible posters in the focused row, around 6 or more cards per tick against a 16 ms frame budget.

Fix: pass stable `(VideoContentInfo) -> Unit` callbacks into `BrowseItemCard`, move pagination into the `CategoryRow` scroll observer using `computedStateOf` (see 5.1), and reuse `VideoContentInfo` instances across emissions so Strong Skipping skips unchanged cards via `===` (see 2.8). Do not add `@Immutable` or `@Stable` annotations to `VideoContentInfo` or collection models.

### 1.3 Missing `key` and `contentType`, and prohibited index keys, across lazy containers
Affected locations:

- [ImmersiveBrowseScreen.kt:249](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L249): outer `LazyColumn` `items(state.rows)` has no `key` and no `contentType`.
- [ImmersiveBrowseScreen.kt:465-480](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L465-L480): `CategoryRow` `itemsIndexed(row.items)` has no `key` and no `contentType`, and `item(key = "loading_more_$categoryId")` has no `contentType`.
- [ImmersiveBrowseScreen.kt:348-358](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L348-L358): `TopMenuBar` uses a `LazyRow` for 3 to 6 menu items, embeds `$index` in its key (`"${item.type}_${item.title}_$index"`), and omits `contentType`. A plain `Row` avoids lazy virtualization overhead for small bounded lists.
- [VideoDetailsScreen.kt:321-421](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreen.kt#L321-L421): outer `LazyColumn` `item` for Cast, `itemsIndexed(content.seasons)`, `item` for Similar Movies, inner `items(content.cast)`, and inner `items(content.similarItems)` all omit `key` and `contentType`. The episode `itemsIndexed` uses an index fallback (`ep.id() ?: index`) and omits `contentType`.
- [SearchScreen.kt:338](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/search/SearchScreen.kt#L338): `LazyVerticalGrid` `itemsIndexed(state.items)` has no `key` and no `contentType`.
- [PlaybackScreen.kt:514-535](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackScreen.kt#L514-L535): `TrackPickerItemList` `items(tracks)` has no `key` and no `contentType`, and `item(key = "track_item_off")` omits `contentType`.
- [ServerSelectionScreen.kt:152-195](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionScreen.kt#L152-L195): server items embed `:$index` in the key (`"${server.ipAddress}:${server.port}:$index"`), and all 4 item blocks omit `contentType`.
- [AuthenticationScreen.kt:138-141](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/login/AuthenticationScreen.kt#L138-L141): profile items use an index fallback (`profile.userId ?: profile.userName ?: index`) and omit `contentType`.
- [TvSettingsScreen.kt:86](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/tvsettings/TvSettingsScreen.kt#L86): `items(state.items, key = { it.key })` omits `contentType`.

Without Bundle-saveable `Int`, `Long`, or `String` keys, incremental row publishes and pagination rebind all visible items and break scroll anchors. Without `contentType`, Compose cannot reuse composition slots when recycling items during scroll. List indexes and index fallbacks violate `references/lazy-layouts.md` because keys change when items are inserted, reordered, or filtered.

Fix: add Bundle-saveable `key` and `contentType` parameters to every lazy item block. Replace index fallbacks with derived stable string keys such as `"${seriesId}_S${season}_E${episode}"`. Replace `TopMenuBar`'s `LazyRow` with a standard `Row`.

### 1.4 Clock state is read at the browse root and emits three updates per minute
Files: [MainActivity.kt:50-64,98-115](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/MainActivity.kt#L50-L64), [TvClockViewModel.kt:44-80](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/tvclock/TvClockViewModel.kt#L44-L80), [TvClockScreen.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/tvclock/TvClockScreen.kt)

`MainActivity.setContent` collects `clockViewModel.state` at the composition root and passes `clockState.value` into `ImmersiveBrowseScreen`. In addition, the minute loop in `MainActivity` dispatches `SetFormat`, `SetTimeZone`, and `Tick(now)` on every iteration. `TvClockViewModel` has no change guard on `setFormat` or `setTimeZone`, so it instantiates `Calendar.getInstance()`, formats the time, and emits a new `TvClockState.Visible` three times per minute even when the format and timezone are unchanged.

Fix: pass `clockViewModel.state` into a small leaf composable around `TvClockScreen` so only the clock text recomposes. Guard `setFormat` and `setTimeZone` in `TvClockViewModel` to return early when the value matches current state.

### 1.5 Full-resolution images are downloaded and decoded without server-side resizing
Files: `MovieMediaContainer`, `EpisodeMediaContainer`, `SeasonsMediaContainer`, `SeriesMediaContainer`, and `AsyncImage` callsites in [ImmersiveBrowseScreen.kt:288](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L288), [SearchScreen.kt:420](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/search/SearchScreen.kt#L420), [VideoDetailsScreen.kt:163,207](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreen.kt#L163), [AuthenticationScreen.kt:154](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/login/AuthenticationScreen.kt#L154), [PosterIndicatorScreen.kt:63](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/posterindicator/PosterIndicatorScreen.kt#L63), and [StatusOverlayScreen.kt:48](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/statusoverlay/StatusOverlayScreen.kt#L48).

`SerenityClient.createImageURL(url, width, height)` ([SerenityClient.kt:89](/home/kingargyle/OpenSource/serenity-android/serenity-common/src/main/kotlin/us/nineworlds/serenity/common/rest/SerenityClient.kt)) is a no-op in both [JellyfinAPIClient.kt:503](/home/kingargyle/OpenSource/serenity-android/jellyfin-lib/src/main/kotlin/us/nineworlds/serenity/jellyfin/server/api/JellyfinAPIClient.kt) and [EmbyAPIClient.kt:507](/home/kingargyle/OpenSource/serenity-android/emby-lib/src/main/kotlin/us/nineworlds/serenity/emby/server/api/EmbyAPIClient.kt), returning `url` unchanged, and no caller invokes it. Every poster and backdrop transfers at source resolution (100 to 400 KB, decoding to about 6 MB of `ARGB_8888` heap for a 1000x1500 poster) instead of slot-sized transcodes (10 to 40 KB). `createUserImageUrl` already proves that `?Width=&Height=` works unauthenticated on Emby and Jellyfin.

Six callsites also construct `ImageRequest.Builder(LocalContext.current).data(url)...build()` inline during composition, which adds per-item `LocalContext.current` reads (see 2.16) and bypasses Coil's direct `model = url` layout-bounds path.

Fix:
1. Implement `createImageURL` for Emby and Jellyfin (Plex is deprecated): append `?Width={w}&Height={h}&quality=85`, and use `Art` or `Thumb` types for backgrounds. Wire it through a single Coil `Interceptor` that rewrites image URLs from the target layout bounds. No auth token plumbing is needed because Emby and Jellyfin image endpoints are unauthenticated.
2. Replace `ImageRequest.Builder(LocalContext.current)...build()` with `model = url` so Coil downsamples to layout bounds automatically.
3. Enable `allowRgb565(true)` on the shared `ImageLoader` to halve bitmap RAM for opaque posters.

### 1.6 Coil `ImageLoader` uses untuned defaults
File: [SerenityApplication.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/SerenityApplication.kt)

`SerenityApplication` does not implement `ImageLoaderFactory`. Coil falls back to its default singleton with a small memory-cache share, an implicit disk LRU cache sized at 2% of free storage, and server cache-header validation enabled.

Fix: implement `ImageLoaderFactory` on `SerenityApplication` to match the existing `SimpleCache` and `LeastRecentlyUsedCacheEvictor` video-cache convention:

```kotlin
override fun newImageLoader() = ImageLoader.Builder(this)
    .memoryCache {
        MemoryCache.Builder(this)
            .maxSizePercent(0.15)
            .build()
    }
    .diskCache {
        DiskCache.Builder()
            .directory(cacheDir.resolve("image_cache"))
            .maxSizeBytes(64L * 1024 * 1024)
            .build()
    }
    .allowRgb565(true)
    .crossfade(false)
    .respectCacheHeaders(false)
    .build()
```

### 1.7 R8 minification is disabled in the `release` build
File: [serenity-app/build.gradle.kts:84-89](/home/kingargyle/OpenSource/serenity-android/serenity-app/build.gradle.kts#L84-L89)

```kotlin
getByName("release") {
    ...
    isMinifyEnabled = false
}
```

Shipping Compose and Kotlin Coroutines without R8 leaves un-inlined lambdas, Compose compiler helper wrappers, unoptimized coroutine state machines, and dead classes in the APK. This increases DEX size, cold-start class loading, and per-frame CPU overhead on Cortex-A53 devices.

Fix: set `isMinifyEnabled = true` and `isShrinkResources = true` in `release`, and add ProGuard/R8 keep rules for Toothpick, Moshi, Retrofit, and any remaining Moxy classes.

### 1.8 Baseline Profiles are disabled and the generator is a stub
Files: [serenity-app/build.gradle.kts:130](/home/kingargyle/OpenSource/serenity-android/serenity-app/build.gradle.kts#L130), [BaselineProfileGenerator.kt:38-44](/home/kingargyle/OpenSource/serenity-android/baseline-profile/src/main/kotlin/us/nineworlds/serenity/baselineprofile/BaselineProfileGenerator.kt#L38-L44)

`implementation(libs.androidx.profileinstaller)` is commented out in `serenity-app/build.gradle.kts`. `BaselineProfileGenerator.kt` launches the app, calls `Thread.sleep(2000)`, and leaves a commented-out legacy XML resource ID (`main_menu_list`). None of the Compose browse, lazy-scroll, details, search, or Coil decode paths are AOT-compiled on low-end devices.

Fix: uncomment `androidx.profileinstaller`, wire the Baseline Profile Gradle plugin or commit the generated `baseline-prof.txt`, and update `BaselineProfileGenerator` to exercise cold start, D-pad browsing across rows, video details, and search.

## 2. High findings

### 2.1 Category rows fetch sequentially
File: [BrowseViewModel.kt:123-146](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseViewModel.kt#L123-L146)

`loadCategoriesForMenuItem` fetches each category's first page in a sequential `for` loop. With 5 or more categories taking 300 to 800 ms each, rows appear over 2 to 5 seconds.

Fix: fetch categories concurrently with `async` bounded by `Semaphore(3)`, while keeping incremental per-row publishing.

### 2.2 `focusItem` updates state on every D-pad tick without deduplication
File: [BrowseViewModel.kt:235-241](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseViewModel.kt#L235-L241)

`focusItem` runs on every D-pad key repeat and emits a new state even when the focused item has not changed.

Fix: return early if `current.focusedItem?.id() == item.id()`, and split focus state out of the root `BrowseState.Content` (see 2.7).

### 2.3 Episode focus changes recompose the full details content screen
File: [VideoDetailsScreen.kt:241-271,372-400](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreen.kt#L241-L271)

`focusedEpisode` lives inside `VideoDetailsState.Content`, so every episode focus change recomposes `VideoDetailsContentScreen`, re-enters the episode rows, and re-runs `formatFocusedEpisodeHeader(focusedEp)` and `formatResumeTime(...)`.

Fix: move `focusedEpisode` into its own `StateFlow` collected at the header leaf, wrap formatted header strings in `remember(focusedEp)`, and reuse identical `VideoContentInfo` instances across emissions so Strong Skipping skips unchanged `EpisodeCardItem` composables via `===` (see 2.8). Do not add `@Immutable` or `@Stable`.

### 2.4 Search results capture positional indexes in click callbacks
File: [SearchScreen.kt:338-344](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/search/SearchScreen.kt#L338-L344)

`itemsIndexed(state.items)` closes over `index` in `onSelect(index)`. If results update mid-frame, the captured index becomes stale and forces rebinds on new searches.

Fix: add stable item ID keys and `contentType` (see 1.3), and pass the item or item ID instead of the index to `onSelect`.

### 2.5 Playback HUD recomposes `PlayingContent` on every position tick
File: [PlaybackScreen.kt:133-379](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackScreen.kt#L133-L379)

`state.currentPosition` updates multiple times per second inside `PlaybackState.Playing`. Each tick recomposes the title (`formatPlaybackTitle`), transport buttons, `AndroidView`, and track pickers.

Fix: split `currentPosition` and `duration` into a separate `StateFlow` collected only at the time readout and scrubber leaf. Use `computedStateOf` to dampen the time readout to 1 Hz (see 5.1), and defer the scrubber bar to the Draw phase (see 2.13).

### 2.6 `TvLoadingIndicator` runs a 60 Hz animation whenever composed
File: [TvProgressIndicators.kt:31-62](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/androidtv/TvProgressIndicators.kt#L31-L62)

`rememberInfiniteTransition` and `Canvas` redraw at 60 Hz while `TvLoadingIndicator` stays in composition.

Fix: ensure all callers remove `TvLoadingIndicator` from composition via `when`, `if`, or `AnimatedVisibility` when loading finishes, rather than covering it with opaque content.

### 2.7 `BrowseState.Content` bundles unrelated state at the composition root
Files: [BrowseViewModel.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseViewModel.kt), [MainActivity.kt:98-115](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/MainActivity.kt#L98-L115)

`BrowseState.Content` holds `menuItems`, `categories`, `rows`, `focusedItem`, and `isLoadingRows` in one data class collected at `MainActivity.setContent`. Any focus change or single-row `isLoadingMore` toggle invalidates the root of the browse tree.

Fix: split `focusedItem` and per-row loading flags into separate `StateFlow`s collected inside the hero and row leaves. Keep `menuItems` and `rows` in the main state.

### 2.8 Repository fetches re-allocate `VideoContentInfo` instances and defeat `===` skipping
Files: [BrowseViewModel.kt](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseViewModel.kt) and all screens consuming `VideoContentInfo`

Under Strong Skipping Mode, Compose compares unstable parameters using O(1) instance equality (`===`). Do not add `@Stable`, `@Immutable`, or `ImmutableList` to collection or domain models, because that switches comparison to O(N) structural `.equals()`, which can cost more than recomposing.

Instance skipping only works when unchanged items keep the same object reference across emissions. Fresh fetches from `categoryRepository.fetchItemsByCategory` currently allocate new `VideoContentInfo` objects for every item.

Fix: cache and reuse identical `VideoContentInfo` instances by ID across fetches when fields are unchanged. Benchmark before and after without adding stability annotations.

### 2.9 Unmemoized lambdas at the composition root across all 6 Compose Activities
Files: [MainActivity.kt:103-113](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/MainActivity.kt#L103-L113), [ServerSelectionComposeActivity.kt:110-138](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionComposeActivity.kt#L110-L138), [AuthenticationComposeActivity.kt:102-125](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/activity/AuthenticationComposeActivity.kt#L102-L125), [SearchComposeActivity.kt:63-65](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/activity/SearchComposeActivity.kt#L63-L65), [VideoDetailsComposeActivity.kt:67-81](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/activity/VideoDetailsComposeActivity.kt#L67-L81), and [TvSettingsComposeActivity.kt:82-103](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/preferences/TvSettingsComposeActivity.kt#L82-L103).

All 6 Activities pass inline lambdas capturing unstable `viewModel` delegates (for example, `{ item -> viewModel.processIntent(...) }`). The compiler cannot memoize lambdas that capture unstable receivers, so every root recomposition creates new lambda instances. `PlaybackComposeActivity.kt:59` already avoids this by passing `onIntent = viewModel::processIntent`.

Fix: pass `viewModel::processIntent` or wrap callbacks in `remember(viewModel)`.

### 2.10 `HeroBackground` decodes full-screen raster WebP drawables synchronously on the main thread
File: [ImmersiveBrowseScreen.kt:298-305](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L298-L305)

`HeroBackground` renders `R.drawable.movies.webp`, `tvshows.webp`, `music`, and `search` via `Image(painter = painterResource(fallbackRes), ...)`. Per `references/graphics-performance.md`, `painterResource` decodes raster bitmaps synchronously on the main thread at full resolution, stalling cold start and menu switches.

Fix: replace `Image(painterResource(fallbackRes), ...)` with `AsyncImage(model = fallbackRes, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())` so decoding runs off the main thread and downsamples to the viewport.

### 2.11 Double crossfade and full-screen GPU overdraw in `HeroBackground`
File: [ImmersiveBrowseScreen.kt:278-313](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L278-L313)

`HeroBackground` wraps `AsyncImage` (with `.crossfade(true)`) inside Compose's `Crossfade(targetState = ... to ..., animationSpec = tween(500))`, then layers a separate full-screen `Box` with `Color.Black.copy(alpha = 0.5f)`. Each focus change composites two 1080p textures plus an alpha scrim simultaneously and allocates a `Pair` on every recomposition.

Fix: remove the outer Compose `Crossfade` and draw the 50% black scrim in `Modifier.drawWithContent` instead of adding a decorative `Box` node.

### 2.12 `TvLinearProgressBar` defeats its own `progress: () -> Float` phase deferral
File: [TvProgressIndicators.kt:65-91](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/androidtv/TvProgressIndicators.kt#L65-L91)

```kotlin
fun TvLinearProgressBar(progress: () -> Float, ...) {
    val clamped = progress().coerceIn(0f, 1f) // Read in Composition, not Draw
    Canvas(modifier = modifier.semantics { ... }) { ... }
}
```

Calling `progress()` on line 71 reads the state during Composition, defeating the lambda-provider pattern. (An earlier draft of this audit listed this as a positive finding in error.)

Fix: call `progress().coerceIn(0f, 1f)` inside the `Canvas` draw lambda and inside the `semantics` lambda so progress updates skip Composition and Layout.

### 2.13 `PlaybackScrubberBar` triggers Composition and Layout on every playback tick
File: [PlaybackScreen.kt:567-619](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackScreen.kt#L567-L619)

`PlaybackScrubberBar` computes `progress` in Composition and sizes the filled bar with `Modifier.fillMaxWidth(fraction = progress.coerceAtLeast(0.01f))`. Every playback tick triggers Composition, Measure, and Layout passes.

Fix: accept `progressProvider: () -> Float` and draw the track and fill in the Draw phase using `Modifier.drawBehind` or the fixed `TvLinearProgressBar` from 2.12.

### 2.14 Observable `actionOverlayEpisodeId` state is read in the outer `itemsIndexed` scope
File: [VideoDetailsScreen.kt:143,381](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreen.kt#L381)

```kotlin
itemsIndexed(items = episodes, ...) { episodeIndex, episode ->
    val isActionsExpanded = episode.id() != null && actionOverlayEpisodeId == episode.id()
    EpisodeCardItem(..., isActionsExpanded = isActionsExpanded, ...)
}
```

Reading `actionOverlayEpisodeId` inside `itemsIndexed` subscribes the parent scope so toggling one episode's action overlay invalidates every visible episode card across all seasons.

Fix: pass `expandedEpisodeIdState: State<String?>` into `EpisodeCardItem` and derive `isActionsExpanded` inside the leaf using `computedStateOf` (see 5.1).

### 2.15 `TvSettingsComposeActivity` calls `setContent` again on every screen switch
File: [TvSettingsComposeActivity.kt:46,55-56,66-67,76-107](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/preferences/TvSettingsComposeActivity.kt#L46-L107)

`TvSettingsComposeActivity` stores `private var showManualServer = false` as a plain field and calls `renderContent()` (which invokes `setContent` again) when switching between Settings and Manual Server. That tears down the entire composition and discards `rememberScrollState()` and `LazyListState` on each toggle.

Fix: make `showManualServer` a `mutableStateOf(false)` property (matching [ServerSelectionComposeActivity.kt:62](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionComposeActivity.kt#L62)) and call `setContent` once in `onCreate`.

### 2.16 Per-item `CompositionLocal` reads inside lazy layouts
Files: [PosterIndicatorScreen.kt:55,63,92](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/posterindicator/PosterIndicatorScreen.kt#L55-L92), [VideoDetailsScreen.kt:502,584](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreen.kt#L502-L584), [SearchScreen.kt:411,420](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/search/SearchScreen.kt#L411-L420), and [AuthenticationScreen.kt:154](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/login/AuthenticationScreen.kt#L154).

These lazy items read `LocalInspectionMode.current`, `LocalContext.current`, and `colorResource(...)` per item. Per `references/lazy-layouts.md`, reading `CompositionLocal`s inside every item repeats map lookups during scroll and subscribes each item to updates.

Fix: read `LocalInspectionMode.current` and theme or progress colors once in the parent list container and pass them down as parameters. Remove `LocalContext.current` by switching to `model = url` (see 1.5).

## 3. Medium findings

### 3.1 `publishLoadedRows` copies the full `rows` list on every row publish
File: [BrowseViewModel.kt:143,215-233](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseViewModel.kt#L215-L233)

Copying `rows.toList()` per row is cheap once stable keys, `contentType` (see 1.3), and instance reuse (see 2.8) are in place. Keep incremental publishing after fixing 1.3.

### 3.2 `SubtitleView` `AndroidView` runs a redundant `update` lambda on every recomposition
File: [PlaybackScreen.kt:175-186](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackScreen.kt#L175-L186)

`AndroidView(update = { subtitleViewRef.value = view })` runs on every recomposition of `PlayingContent`. Drop `update` because `factory` already sets `subtitleViewRef.value`.

### 3.3 Hardcoded `colorResource(android.R.color.*)` bypasses `TvTheme`
Files: [ImmersiveBrowseScreen.kt:100](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L100), [VideoDetailsScreen.kt:91,257,584,653](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreen.kt#L91), [SearchScreen.kt:109](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/search/SearchScreen.kt#L109), and [ServerSelectionScreen.kt:59,124,155,179,192](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionScreen.kt#L59).

Route these colors through `MaterialTheme.colorScheme` or top-level `Color` constants to avoid resource lookups in composition and inside lazy items.

### 3.4 `AuthenticationScreen` grid uses an index-fallback key and omits `contentType`
File: [AuthenticationScreen.kt:138-141](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/login/AuthenticationScreen.kt#L138-L141)

Line 140 uses `key = { index, profile -> profile.userId ?: profile.userName ?: index }` and omits `contentType`. Replace the `?: index` fallback with a derived stable string key and add `contentType = { _, _ -> "profile" }`.

### 3.5 Dead `Modifier.let { mod -> mod }` no-op in `TvSettingsScreen`
File: [TvSettingsScreen.kt:151](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/tvsettings/TvSettingsScreen.kt#L151)

Remove the unused `.let { mod -> mod }` in `ListOptionsRow`.

### 3.6 Withdrawn: keep `collectAsState()` for in-memory ViewModel `StateFlow`s
Files: all Activity and `ComposeView` hosts.

Per `references/effects-and-threading.md`, `collectAsStateWithLifecycle()` is 3 to 4 times slower to subscribe and dispatch than `collectAsState()`. Reserve lifecycle-aware collection for cold flows, database streams, sensors, and polling. Keep `collectAsState()` for lightweight in-memory ViewModel `StateFlow`s.

One residual item remains in [PlaybackComposeActivity.kt:54-55](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackComposeActivity.kt#L54-L55): `playerProvider?.player?.collectAsState()` is called conditionally. Hoist it to an unconditional slot if `surfaceHandle` can ever change type.

### 3.7 Dead `HeroMetadataSelected` effect emission on every focus tick
Files: [BrowseViewModel.kt:238-240](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseViewModel.kt#L238-L240), [MainActivity.kt:93](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/MainActivity.kt#L93)

`focusItem` launches a coroutine and emits `BrowseEffect.HeroMetadataSelected` on every D-pad step, while `MainActivity` maps that effect to `Unit`. Delete the unused effect emission.

### 3.8 Per-frame `Stroke` allocation in 60 Hz `TvLoadingIndicator`
File: [TvProgressIndicators.kt:47-61](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/androidtv/TvProgressIndicators.kt#L47-L61)

`Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)` allocates a new `Stroke` object inside `Canvas` on every frame at 60 Hz. Cache `Stroke` in `Modifier.drawWithCache` and draw inside `onDrawBehind` on a `Spacer` instead of a `Canvas` node.

### 3.9 Five non-suspending `LaunchedEffect`s and one redundant effect
Files: [PlaybackScreen.kt:142-149,395-400](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackScreen.kt#L142-L149), [SearchScreen.kt:95-103](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/search/SearchScreen.kt#L95-L103), and [ServerSelectionScreen.kt:104-106,142-144](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionScreen.kt#L104-L144).

Each of these `LaunchedEffect` blocks executes synchronous `requestFocus()` calls with no `suspend` call inside, allocating coroutine machinery for synchronous work. In `SearchScreen`, `LaunchedEffect(Unit)` on line 95 is also redundant with `LaunchedEffect(isWindowFocused)` on line 98.

Fix: because the project uses Compose 1.13.x, replace synchronous focus requests with keyed `SideEffect(keys)` (or add `withFrameNanos { }` only where waiting a frame is required), and delete the redundant `LaunchedEffect(Unit)` in `SearchScreen`.

### 3.10 Blocking Binder IPC in `AboutDialog`
File: [AboutDialog.kt:27-29](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/dialogs/AboutDialog.kt#L27-L29)

```kotlin
val versionName = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull() ?: "unknown"
```

`getPackageInfo` executes a blocking Binder transaction on the main thread during composition on every recomposition. Replace it with `BuildConfig.VERSION_NAME`, or offload with `produceState` on `Dispatchers.IO`.

### 3.11 Per-recomposition `Brush.verticalGradient` and `KEYBOARD_KEYS.chunked()` allocations
Files: [ImmersiveBrowseScreen.kt:550-552](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L550-L552), [VideoDetailsScreen.kt:176-181](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreen.kt#L176-L181), and [SearchScreen.kt:225](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/search/SearchScreen.kt#L225).

`BrowseItemCard` and `VideoDetailsContentScreen` allocate `Brush.verticalGradient(listOf(...))` on every recomposition, and `TvOnScreenKeyboard` runs `KEYBOARD_KEYS.chunked(KEYBOARD_COLUMNS)` on every keystroke. Hoist all three to top-level `private val` constants.

### 3.12 `CategoryRow` `LaunchedEffect` key churn and duplicate prefetch trigger
File: [ImmersiveBrowseScreen.kt:435-443,470-474](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L435-L443)

`LaunchedEffect(listState, row.items.size, row.hasMore, row.isLoadingMore)` cancels and restarts its coroutine and `snapshotFlow` on every `isLoadingMore` toggle and page append. It also captures `onLoadMoreCategory` without `rememberUpdatedState` and duplicates the prefetch check inside `BrowseItemCard.onFocus`.

Fix: replace the `snapshotFlow` loop with a `computedStateOf` boolean trigger (see 5.1) and remove the duplicate prefetch check from `BrowseItemCard.onFocus`.

### 3.13 `SearchViewModel.executeSearch` does not cancel prior search jobs
File: [SearchViewModel.kt:72-93](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/search/SearchViewModel.kt#L72-L93)

Each `Submit` or debounced `Query` launches a new coroutine without cancelling the previous one, so an older slow response can overwrite newer results. Track `private var searchJob: Job? = null` and call `searchJob?.cancel()` before launching, or switch `queryFlow` to `flatMapLatest`.

## 4. Practices already in good shape

- `PosterIndicatorScreen` already sets `.crossfade(false)` on its image request.
- `PREFETCH_THRESHOLD = 3` in `ImmersiveBrowseScreen` is an appropriate lookahead distance.
- TV screens use `focusRestorer(...)` consistently, avoiding full focus-tree walks.
- `TvClockScreen` composes nothing when hidden via `when (state)`.
- No `onGloballyPositioned`, `BoxWithConstraints`, `SubcomposeLayout`, `IntrinsicSize`, `Modifier.composed`, `mutableStateListOf` selection tracking, in-composition `SimpleDateFormat`, or legacy `Handler`/`TimerTask` timers exist in any Compose screen.
- No backwards writes exist: focus writes occur inside `onFocusChanged` callbacks, and no state is written from `onSizeChanged` or `onPlaced`.
- `TopMenuBar` wraps `menuItems.indexOf(selectedMenuItem)` in `remember(menuItems, selectedMenuItem)` at parent scope on a bounded list. `TvManualServerSettingsScreen`, `OverscanSetupScreen`, and `PasswordInputDialog` are small and state-driven.

Corrections from earlier drafts: `TvLinearProgressBar` (see 2.12), `ServerSelectionScreen` lazy keys (see 1.3), and `EpisodeCardItem`'s index-fallback key (see 1.3) were removed from this list.

## 5. Compose 1.13+ `computedStateOf`, `derivedStateOf`, and `remember` plan

This repository uses Compose BOM `2026.12.00` (Compose 1.13.x), so `computedStateOf` and keyed `SideEffect(keys)` are available. Per `references/state-and-stability.md`, `computedStateOf` skips `derivedStateOf`'s cache-invalidation and snapshot apply-listener overhead for lightweight conditions driven by fast-changing snapshot state.

Rule for keys: never pass snapshot state values (such as `scrollState.firstVisibleItemIndex` or `positionMsState.value`) as `remember(...)` keys around `computedStateOf` or `derivedStateOf`. Pass only the state-holder instance (such as `listState` or `positionMsState`) if that reference can change.

### 5.1 Specific `computedStateOf` targets

1. **`CategoryRow` pagination trigger ([ImmersiveBrowseScreen.kt:433-443](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L433-L443)).**
   `listState.layoutInfo` changes on every scroll frame, while pagination only needs to fire when the last visible item crosses `PREFETCH_THRESHOLD`. Replacing `snapshotFlow` with `computedStateOf` removes per-row flow allocation and coroutine restarts on every page append:

   ```kotlin
   val latestRow by rememberUpdatedState(row)
   val latestOnLoadMore by rememberUpdatedState(onLoadMoreCategory)
   val shouldPrefetch by remember(listState) {
       computedStateOf {
           val current = latestRow
           if (!current.hasMore || current.isLoadingMore) return@computedStateOf false
           val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
               ?: return@computedStateOf false
           lastVisible >= (current.items.size - PREFETCH_THRESHOLD).coerceAtLeast(0)
       }
   }
   LaunchedEffect(shouldPrefetch, categoryId) {
       if (shouldPrefetch && categoryId.isNotEmpty()) {
           latestOnLoadMore(categoryId)
       }
   }
   ```

2. **Playback HUD 1-second time readout ([PlaybackScreen.kt:286-290](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackScreen.kt#L286-L290)).**
   Once `positionMsState: State<Long>` is split out of `PlaybackState.Playing` (see 2.5), `positionMsState` still updates multiple times per second while `formatTime` displays whole seconds. Use `computedStateOf` to dampen sub-second ticks down to 1 Hz recompositions:

   ```kotlin
   val currentSeconds by remember(positionMsState) {
       computedStateOf { (positionMsState.value / 1000L).coerceAtLeast(0L) }
   }
   Text(text = formatSeconds(currentSeconds), color = Color.White, fontSize = 14.sp)
   ```

3. **Per-episode `isActionsExpanded` leaf isolation ([VideoDetailsScreen.kt:143,381](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreen.kt#L381)).**
   Pass `expandedEpisodeIdState: State<String?>` into `EpisodeCardItem` and evaluate equality inside the leaf. When selection moves from one episode to another, all other visible cards evaluate `false == false` and skip recomposition:

   ```kotlin
   val episodeId = episode.id()
   val isActionsExpanded by remember(episodeId, expandedEpisodeIdState) {
       computedStateOf { episodeId != null && expandedEpisodeIdState.value == episodeId }
   }
   ```

4. **`TopMenuBar` selected chip state ([ImmersiveBrowseScreen.kt:355-366](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt#L355-L366), optional).**
   Passing `selectedMenuItemState: State<MenuItem?>` into each menu chip lets `computedStateOf { selectedMenuItemState.value == item }` limit recomposition on tab switches to the two affected chips. This is lower priority because the menu bar holds only 3 to 6 items.

### 5.2 Where not to use `computedStateOf`

- **`PlaybackScrubberBar` (see 2.13).** Do not wrap scrubber progress in `computedStateOf`. Read `positionMsState.value` inside the Draw phase (`Modifier.drawBehind` or the fixed `TvLinearProgressBar`) so scrubber updates skip Composition and Layout completely.
- **`QueryDisplayBar` ([SearchScreen.kt:303](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/search/SearchScreen.kt#L303)).** The composable already reads `query` text on every keystroke, so wrapping `query.isEmpty()` adds overhead with zero skipping gain.
- **Direct `.size` or `.isEmpty()` reads.** Collection size properties are O(1) reads and must not be wrapped in `computedStateOf` or `derivedStateOf`.
- **Heavy multi-read calculations.** Use `derivedStateOf` when caching a costly result across multiple reads in one composition pass outweighs invalidation cost.

### 5.3 `remember`, top-level hoisting, and state granularity

- **Top-level constants.** Hoist `SerenityDarkColorScheme` (see 1.1), `Brush.verticalGradient` scrims, and `KEYBOARD_ROWS` (see 3.11) out of composition.
- **Scoped `remember`.** Cache `formatFocusedEpisodeHeader(focusedEp)` and `formatResumeTime(...)` in [VideoDetailsScreen.kt:244,254](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreen.kt#L244) with `remember(focusedEp)`, cache `formatPlaybackTitle(state.video)` and `formatTime(state.duration)` in [PlaybackScreen.kt:215,298](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackScreen.kt#L215), hoist `updateQuery` in [SearchScreen.kt:90](/home/kingargyle/OpenSource/serenity-android/serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/search/SearchScreen.kt#L90), and cache `Stroke` in `Modifier.drawWithCache` (see 3.8).
- **State granularity.** Keep `collectAsState()` for in-memory ViewModel `StateFlow`s (see 3.6), and split high-frequency fields (`focusedItem`, `focusedEpisode`, `currentPosition`, per-row loading flags) into leaf-collected `StateFlow`s.

## 6. Priority-ordered remediation backlog

| # | Finding | Impact | Effort | Scope |
|---|---|---|---|---|
| 1 | 1.1 Hoist `TvTheme` `tvDarkColorScheme()` | Whole-tree recomposition on all TV screens | 1 line | `TvTheme.kt` |
| 2 | 1.7 Enable R8 minification (`isMinifyEnabled = true`) in `release` | Cold start, bytecode size, and coroutine dispatch | M | `serenity-app/build.gradle.kts` |
| 3 | 1.8 Enable `profileinstaller` and update `BaselineProfileGenerator` for Compose journeys | Cold start and first-scroll JIT jank | M | `serenity-app`, `:baseline-profile` |
| 4 | 1.5 Implement `SerenityClient.createImageURL` (Emby and Jellyfin), Coil `Interceptor`, and `model = url` | Scroll jank and download size (largest impact) | M | `emby-lib`, `jellyfin-lib`, all image screens |
| 5 | 1.6 Implement tuned Coil `ImageLoaderFactory` (15% memory, 64 MB disk LRU, `RGB_565`, `crossfade(false)`) | Scroll jank, memory, and disk usage | S | `SerenityApplication.kt` |
| 6 | 1.3 Add Bundle-safe `key` and `contentType` to all lazy lists; remove index keys; use `Row` in `TopMenuBar` | First-scroll jank, load-more rebinds, slot reuse | S | Browse, Details, Search, Playback, ServerSelection, Auth, Settings |
| 7 | 2.10 Replace `painterResource` WebP backdrops with `AsyncImage` | Cold-start and menu-switch main-thread stalls | S | `ImmersiveBrowseScreen.kt` |
| 8 | 2.11 Remove double crossfade and decorative scrim `Box` in `HeroBackground` | Full-screen 1080p GPU overdraw on focus | S | `ImmersiveBrowseScreen.kt` |
| 9 | 2.12 Defer `progress()` inside `Canvas` and `semantics` in `TvLinearProgressBar` | Composition reads on progress ticks | S | `TvProgressIndicators.kt` |
| 10 | 2.13 Defer `PlaybackScrubberBar` progress to the Draw phase | Composition and Layout passes on playback ticks | S | `PlaybackScreen.kt` |
| 11 | 2.1 Parallelize category loads with `Semaphore(3)` | Home screen load time | M | `BrowseViewModel.kt` |
| 12 | 1.4 Isolate clock state to a leaf and guard no-op `SetFormat` and `SetTimeZone` | Root clock recompositions and 3x formatting | S | `MainActivity.kt`, `TvClockViewModel.kt` |
| 13 | 2.7 Split `BrowseState.Content` granularity (`focusedItem` and row flags) | Whole-tree recomposition on focus and pagination | M | `BrowseViewModel.kt`, `ImmersiveBrowseScreen.kt` |
| 14 | 1.2 + 3.12 + 5.1 Stabilize `CategoryRow` lambdas and replace `snapshotFlow` prefetch with `computedStateOf` | Focus-step recomposition and coroutine restart churn | M | `ImmersiveBrowseScreen.kt` |
| 15 | 2.8 Reuse identical `VideoContentInfo` instances by ID (no annotations) | Enables `===` skipping across publishes | M | Repositories and ViewModels |
| 16 | 2.9 Stabilize root lambdas across all 6 Compose Activities | Root lambda allocation | S | All 6 Compose Activities |
| 17 | 2.16 Hoist `CompositionLocal` reads out of lazy items | Per-item lookup overhead during scroll | S | `PosterIndicatorScreen`, `VideoDetailsScreen`, `SearchScreen`, `AuthenticationScreen` |
| 18 | 2.5 + 5.1 Split playback `currentPosition`/`duration` out of `PlaybackState.Playing` and dampen time readout to 1 Hz with `computedStateOf` | Full HUD recomposition on every tick | M | `PlaybackViewModel.kt`, `PlaybackScreen.kt` |
| 19 | 2.14 + 5.1 Isolate `actionOverlayEpisodeId` inside `EpisodeCardItem` using `computedStateOf` | Recomposing all visible episodes on toggle | S | `VideoDetailsScreen.kt` |
| 20 | 2.15 Replace repeated `setContent` in `TvSettingsComposeActivity` with `mutableStateOf` | Full tree teardown on settings navigation | S | `TvSettingsComposeActivity.kt` |
| 21 | 2.4 Pass item or item ID instead of positional index in `SearchScreen` `onSelect` | Stale index and rebind on new search | S | `SearchScreen.kt`, `SearchViewModel.kt` |
| 22 | 2.2 + 3.7 Deduplicate `focusItem` and remove dead `HeroMetadataSelected` effect | CPU and coroutine work on every D-pad tick | S | `BrowseViewModel.kt`, `MainActivity.kt` |
| 23 | 3.8 Cache `Stroke` in `Modifier.drawWithCache` in `TvLoadingIndicator` and gate visibility (2.6) | 60 Hz draw-loop allocations and GPU cost | S | `TvProgressIndicators.kt` |
| 24 | 3.9 Replace 5 non-suspending `LaunchedEffect`s with keyed `SideEffect` and remove duplicate | Unnecessary coroutine allocations | S | `PlaybackScreen`, `SearchScreen`, `ServerSelectionScreen` |
| 25 | 3.10 Replace `PackageManager.getPackageInfo` in `AboutDialog` with `BuildConfig.VERSION_NAME` | Main-thread Binder IPC during composition | S | `AboutDialog.kt` |
| 26 | 3.11 + 5.3 Hoist `Brush.verticalGradient` and `KEYBOARD_ROWS`; `remember` formatted strings | Per-recomposition allocations | S | `ImmersiveBrowseScreen`, `VideoDetailsScreen`, `SearchScreen`, `PlaybackScreen` |
| 27 | 3.13 Cancel prior `searchJob` in `SearchViewModel.executeSearch` | Race condition and wasted network work | S | `SearchViewModel.kt` |
| 28 | 3.2 + 3.3 + 3.5 Drop no-op `AndroidView.update`, route framework colors through `TvTheme`, remove dead `.let` | Code hygiene and theme consistency | S | `PlaybackScreen`, `TvSettingsScreen`, 4 screens |

Effort key: S is 30 minutes or less, M is 2 hours or less.

## 7. Skill reference compliance

Every finding in this report was checked against the six reference documents (`state-and-stability`, `layouts`, `lazy-layouts`, `animation`, `effects-and-threading`, `graphics-performance`) and the custom-modifiers guide.

- No `@Stable`, `@Immutable`, or `ImmutableList` annotations are recommended for collection or domain models (see 2.8).
- No index or index-fallback lazy keys are recommended (see 1.3).
- `collectAsState()` is retained for in-memory ViewModel `StateFlow`s (see 3.6).
- No snapshot state values appear in `remember` keys around `computedStateOf` or `derivedStateOf` (see 5.1).
- Non-lazy `Column` and `Row` loops are not flagged for `key` or `contentType`.
- `TopMenuBar`'s bounded `indexOf` inside `remember` is not flagged as O(N^2).
- Small icon and vector `painterResource` calls in `MediaInfographicBadgeRow` are not flagged.

## 8. Verification plan for low-end devices

1. **Release build and Macrobenchmark.** Run `FrameTimingMetric` in `:baseline-profile` on a release, non-debuggable, R8-enabled build on a low-end TV profile. Record P50, P90, and P99 frame times for browse cold load, D-pad scroll across 3 rows, search-grid fling, and playback HUD ticks.
2. **Local frame deltas.** Capture `adb shell dumpsys gfxinfo us.nineworlds.serenity framestats` before and after each change.
3. **Memory budget.** Run `adb shell dumpsys meminfo us.nineworlds.serenity` and target under 80 MB Private Dirty on the browse screen after 1.5, 1.6, and 2.10.
4. **Image transfer size.** After 1.5, verify via a debug `Interceptor` or `adb shell dumpsys netstats` that poster downloads drop from 100 to 400 KB down to 10 to 40 KB, and confirm distinct disk-cache entries per target size.
5. **Baseline profile installation.** Confirm `BaselineProfileGenerator` exercises `ImmersiveBrowseScreen`, lazy rows, and Coil decode, and that `profileinstaller` installs the profile on cold start.
6. **Benchmarks over recomposition counts.** Use Layout Inspector recomposition counts as a diagnostic aid only. Validate changes with Macrobenchmark frame timings and verify no `.equals()` regressions.
