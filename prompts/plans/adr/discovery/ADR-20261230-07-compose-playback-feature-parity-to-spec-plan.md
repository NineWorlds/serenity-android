# ADR-20261230-07-compose-playback-feature-parity → Spec Plan

**Source ADR:** `prompts/plans/adr/ADR-20261230-07-compose-playback-feature-parity.md`
**Constraint:** `domain/` and `PlaybackViewModel` must stay pure Kotlin with zero `androidx.media3` or Android framework imports; `PlaybackComposeActivity` must never inject non-UI Media3 components, `ServiceLocator`, or `PreferenceManager`; the working binary (`:serenity-app:assembleDebug` + `:serenity-app:testDebugUnitTest`) and commit-time lint gate (`PackageArchitectureDetector` & `CleanArchitectureDetector`) must be green at every spec close.
**Pattern:** Strangler-fig vertical slices — establish pure-Kotlin domain contracts and device-aware `data/playback/` implementations first, close every legacy seam (`ui/video/player/PlaybackRepository`, `ExoplayerVideoModule`, `ui/activity/PlaybackComposeActivity`, `AndroidView(PlayerView)`) inside the spec that replaces it, and drive every behavioral change with strict RED→GREEN→REFACTOR TDD.

---

## Core Principle

Each spec closes one coherent architectural or UX seam so the app compiles, passes all unit and lint checks, and launches playable video at every spec close — never leaving a half-migrated interface, an orphaned Toothpick scope, or a broken playback path behind.

The 6 extractions in `ADR-20261230-07` decompose cleanly into **5 sequenced TDD specs**:
1. **Spec 1** establishes `DeviceCodecCapabilityResolver` (with device-supported ranking and AAC default fallback) and relocates `PlaybackRepository` + `StreamSource` Direct Play vs. Transcode resolution into `domain/` + `data/playback/`, consolidating `AbstractVideoContentInfo`.
2. **Spec 2** introduces `PlaybackController`, `PlaybackSurfaceHandle`, `PlaybackPreferencesRepository` (DataStore-backed), `VideoQueueRepository` (with `Previous` history), `ExoPlayerPlaybackController`, and `di/PlaybackModule`, while relocating `PlaybackComposeActivity` into `activity/playback/` and retiring `ExoplayerVideoModule` / `ServiceLocator` / `PreferenceManager`.
3. **Spec 3** completes `PlaybackViewModel` & Activity runtime parity: `onStop()`/`onStart()` TV hardware decoder release/resume, `Play` (`0L`) vs. `Resume` (`resumeOffset`) fix, `FLAG_KEEP_SCREEN_ON`, 10s periodic progress sync / 90% watched, Back-press stop sync, full TV/gamepad/keyboard remote keys + `0`–`9` percentage jump, queue `Previous`/`Next`/`STATE_ENDED` advancement, and preferred subtitle auto-selection + human-readable naming.
4. **Spec 4** migrates `PlaybackScreen` to Media3 Compose `ContentFrame` + overlaid `AndroidView(SubtitleView)`, enforces pure `Color.Black` player/window backgrounds, and rebuilds the legacy 3-zone `exo_player_control_view.xml` HUD (focusable Holo Blue `#FF0099CC` scrubber, compact direct CC/Audio pickers with focus return, `isBuffering` spinner, and persistent top-left `PlaybackDebugInfo` overlay).
5. **Spec 5** brings `VideoDetailsScreen` hero parity: `MediaBadgeInfo` powered by `DeviceCodecCapabilityResolver`, `MediaInfographicBadgeRow` using legacy `@DrawableRes` icons + modern pill fallbacks, and formatted `Resume (<time>)` / focused-episode resume timestamps.

---

## Spec Breakdown

## Spec 1 — Device Codec Capability Resolver & PlaybackRepository Stream Resolution

**ADR Phases / Sections:** Extraction 1 (`DeviceCodecCapabilityResolver` + `PlaybackRepository.resolveStreamUrl`); Extraction 2 (`PlaybackRepository` relocation to `domain/repository/` + `data/playback/`); Extraction 6 (`AbstractVideoContentInfo.isDirectPlaySupported` consolidation).
**Exit Criterion:** `DeviceCodecCapabilityResolver` resolves normalized Emby/Jellyfin video/audio MIME types, queries Media3 `MediaCodecUtil` + `AudioCapabilities` passthrough, produces a device-ranked `preferredAudioMimeTypes` list with **AAC (`audio/mp4a-latm`) as guaranteed default fallback**, and drives `PlaybackRepository.resolveStreamUrl(video, resumeOffset) -> StreamSource(url, isTranscoding)`. Legacy `ui/video/player/PlaybackRepository.kt` is retired, `AbstractVideoContentInfo` delegates to the unified capability rules, and `:serenity-app:testDebugUnitTest` + `:serenity-app:assembleDebug` pass.

### Rule
All codec support, audio passthrough, AAC fallback, and Direct Play vs. Transcode decisions live in one testable `DeviceCodecCapabilityResolver` seam in `domain/` + `data/playback/` — zero duplicate `MediaCodecInfoUtil` checks remain.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Pure-Kotlin `DeviceCodecCapabilityResolver` & `StreamSource` in `domain/repository/` / `domain/model/` | Defines the capability and stream-selection contract with zero Android/Media3 imports |
| `Media3DeviceCodecCapabilityResolver` + narrow `PlatformCodecCapabilities` provider in `data/playback/` | Isolates `MediaCodecUtil.getDecoderInfos` and `AudioCapabilities.getCapabilities(context, audioAttributes, null)` so ranking & AAC fallback are 100% pure-JVM testable |
| Relocate `PlaybackRepository` to `domain/repository/PlaybackRepository.kt` + `data/playback/PlaybackRepositoryImpl.kt` (adding `resolveStreamUrl`) | Closes `PackageArchitectureDetector` (`RepositoryOutsideDomainOrDataPackage`) and removes legacy `ui/video/player/PlaybackRepository.kt` in the same spec |
| Update `AbstractVideoContentInfo.isDirectPlaySupported(media)` to use the unified codec capability rules | Eliminates the second divergent copy of `MediaCodecInfoUtil` + `isAudioPassthroughSupported` |

### Why It Is Safe
`PlaybackViewModel` and `PlaybackComposeActivity` continue compiling against the relocated `PlaybackRepository` interface, while all new codec detection and Direct Play vs. Transcode logic is verified in pure-JVM tests before `ExoPlayerPlaybackController` consumes it in Spec 2. Rollback boundary is a single clean commit.

### TDD Anchors
- Normalizes Emby/Jellyfin video codecs case-insensitively (`h265`/`hevc` → `video/hevc`, `h264` → `video/avc`, `av1`/`av01` → `video/av01`, `vp9`, `vp8`, `vc1`, `mpeg2`, `mpeg4`, `dolby-vision`)
- Normalizes audio codecs case-insensitively (`truehd`/`mlp`, `dts-hd`/`dtshd`, `eac3`/`ec-3`/`dd+`, `dts`/`dca`, `ac3`, `flac`, `opus`, `aac` → `audio/mp4a-latm`, `mp3`, `vorbis`, `pcm`)
- Builds `preferredAudioMimeTypes` containing **only** codecs supported by the device (passthrough or native decode), ordered highest-fidelity supported passthrough (`TrueHD` → `DTS-HD` → `E-AC3-JOC` → `E-AC3` → `DTS` → `AC3`) before native decode (`FLAC` → `Opus` → `AAC` → `MP3`)
- Guarantees **AAC (`audio/mp4a-latm`) as default fallback** when higher-tier codecs are unsupported on the device and an AAC track is available
- Prefers Direct Play (`StreamSource(directPlayUrl, isTranscoding = false)`) when video codec is supported and any available audio codec (including AAC fallback or passthrough) is supported
- Falls back to `serenityClient.createTranscodeUrl(id, resumeOffset)` (`isTranscoding = true`) when video or all audio codecs are unsupported on the device
- Surfaces capability rationale string for `PlaybackDebugInfo`

---

## Spec 2 — Clean Architecture PlaybackController, Activity Relocation & DI Wiring

**ADR Phases / Sections:** Extraction 1 (`PlaybackController`, `PlaybackSurfaceHandle`, `ExoPlayerPlaybackController`, `Media3PlayerProvider`); Extraction 2 (`PlaybackComposeActivity` relocation to `activity/playback/`, `di/PlaybackModule`, `PlaybackPreferencesRepository`, `VideoQueueRepository`, retiring `ExoplayerVideoModule` / `EXOPLAYER_SCOPE`).
**Exit Criterion:** `PlaybackComposeActivity` lives in `us.nineworlds.serenity.activity.playback/`, injects only `ViewModelProvider.Factory` via Toothpick (zero `ServiceLocator`, zero `PreferenceManager`, zero `ExoPlayer.Builder` / non-UI Media3 imports), `di/PlaybackModule` binds all playback contracts in `APPLICATION_SCOPE`, `ExoplayerVideoModule` and `EXOPLAYER_SCOPE` are removed, and `PlaybackScreen` receives `Player` via `PlaybackSurfaceHandle` / `Media3PlayerProvider`. Full build and lint gate pass.

### Rule
Every non-UI Media3 class (`ExoPlayer`, OkHttp `DataSource.Factory`, `DefaultTrackSelector`, `DefaultRenderersFactory`, `DefaultLoadControl`, `AudioAttributes`, `MediaSource`), DataStore preference read, and queue operation moves behind pure-Kotlin `domain/repository/` interfaces implemented in `data/playback/`.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| `PlaybackController`, `PlaybackSurfaceHandle`, `PlaybackDebugInfo` in `domain/repository/` / `domain/model/` | Pure-Kotlin contract consumed by `PlaybackViewModel` with zero Media3 imports |
| `PlaybackPreferencesRepository` + `DataStorePlaybackPreferencesRepository` (backed by `SettingsRepository`) | Replaces `PreferenceManager.getDefaultSharedPreferences` for `osd_display_time`, `skip_backward_time`, `skip_forward_time`, subtitle auto-select, and preferred subtitle language |
| `VideoQueueRepository` + `VideoQueueRepositoryImpl` (with `playedHistory` stack) | Replaces `ServiceLocator.videoQueue` in the Activity and enables `Previous` / `Next` history traversal |
| `ExoPlayerPlaybackController` (implementing `PlaybackController` + `Media3PlayerProvider` surface handle) in `data/playback/` | Owns OkHttp `DataSource.Factory`, `DefaultTrackSelector` with `DeviceCodecCapabilityResolver` ranked audio MIME types, `DefaultRenderersFactory` (decoder fallback + legacy `TextRenderer`), `DefaultLoadControl`, `AudioAttributes`, tunneling error fallback, `isBuffering`, and `PlaybackDebugInfo` snapshots |
| `di/PlaybackModule.kt` + delete `ExoplayerVideoModule.java` / `EXOPLAYER_SCOPE` | Consolidates DI bindings in `di/` per `PackageArchitectureDetector` (`DiModuleOutsideDiPackage`) |
| Relocate `PlaybackComposeActivity` to `activity/playback/PlaybackComposeActivity.kt` (update `AndroidManifest.xml` + `VideoPlayerIntentUtils.java`) | Satisfies Activity-First package architecture and removes `ServiceLocator`/`PreferenceManager`/Media3 construction from Activity |

### Why It Is Safe
`PlaybackController` is bound as a non-singleton (1:1 per `PlaybackViewModel`), and `PlaybackSurfaceHandle` guarantees identity between the `ViewModel`'s controller and `PlaybackScreen`'s `Player` without Toothpick subscope boilerplate. All existing playback tests stay green while the seam swaps cleanly in one spec.

### TDD Anchors
- `DataStorePlaybackPreferencesRepository` reads/defaults `osd_display_time` (5s), `skip_backward_time` (10s), `skip_forward_time` (30s), subtitle auto-select, and preferred subtitle language from `SettingsRepository`
- `VideoQueueRepository` tracks `playedHistory`: `pollNext()` advances queue and records history; `previous()` pops prior item and pushes current item back to queue front; `hasNext()` / `hasPrevious()` reflect exact queue state
- `ExoPlayerPlaybackController` disables tunneling and re-prepares at current position on `ERROR_CODE_DECODER_INIT_FAILED` / `ERROR_CODE_AUDIO_TRACK_INIT_FAILED` when tunneling is enabled
- `ExoPlayerPlaybackController` emits unrecoverable `PlaybackError` to `PlaybackViewModel` when tunneling is disabled or another fatal error occurs
- `ExoPlayerPlaybackController` emits `PlaybackDebugInfo` snapshots and `isBuffering` state transitions
- `PlaybackComposeActivity` has zero imports of `ServiceLocator`, `PreferenceManager`, `ExoPlayer`, `DataSource`, or `TrackSelector` (verified by grep & lint gate)

---

## Spec 3 — PlaybackViewModel & Runtime Parity (Lifecycle, Sync, Remote Keys, Queue & Subtitles)

**ADR Phases / Sections:** Extraction 2 (`Play` vs. `Resume` offset fix); Extraction 3 (`onStop()`/`onStart()` lifecycle, `FLAG_KEEP_SCREEN_ON`, Back-press stop sync, 10s periodic progress sync / 90% watched, TV/gamepad/keyboard remote keys + `0`–`9` jump, queue advancement); Extraction 5 (preferred subtitle language auto-selection + human-readable track naming).
**Exit Criterion:** `PlaybackViewModel` drives `PlaybackController` directly (zero `SeekPlayerTo`/`SetPlayerPlayWhenReady`/`ApplyTrackSelection` effects), `Play` (`autoResume = false`) starts at `0L` while `Resume` starts at `video.resumeOffset`, `onStop()` releases hardware decoders and `onStart()` resumes without duplicating `playSessionId`, 10s progress sync + 90% watched + Back stop sync work, all TV/gamepad/keyboard keys & `0`–`9` jumps dispatch intents, `Previous`/`Next`/`STATE_ENDED` queue flows work, and preferred subtitle auto-selection + human-readable names are verified in pure-JVM tests.

### Rule
Every runtime playback behavior (lifecycle release/resume, progress sync, remote shortcuts, queue navigation, and subtitle auto-selection) is driven through `PlaybackViewModel` intents and verified in pure-JVM `PlaybackContractTest` before wiring the thin Activity callbacks.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Refactor `PlaybackViewModel` to call `PlaybackController`, `PlaybackRepository.resolveStreamUrl`, `VideoQueueRepository`, and `PlaybackPreferencesRepository` | Eliminates imperative player effects and unifies all playback business logic in pure Kotlin |
| `OnBackgrounded` (`onStop()`) / `OnForegrounded` (`onStart()`) lifecycle intents | Frees Android TV hardware decoders on backgrounding and resumes cleanly at saved position without duplicate `startPlaying` calls |
| Fix `Play` (`autoResume = false` → `0L`) vs. `Resume` (`autoResume = true` → `video.resumeOffset`) | Resolves the offset override bug without introducing a clumsy blocking dialog |
| 10s periodic server progress sync (`<= 90%` progress vs. `> 90%` watched) + Back-press layered handling + `StopPlayback` with `NonCancellable` 2s timeout guard | Guarantees watch-history accuracy and prevents unreachable servers from trapping the user |
| `FLAG_KEEP_SCREEN_ON` driven by `PlaybackState.Playing.isPlaying` + full TV/gamepad/keyboard key map (`MEDIA_*`, `SPACE`, `P`, `BUTTON_A`, `I`, `BUTTON_Y`, `0`–`9`, configurable `skipBackwardMs`/`skipForwardMs`) | Restores 10-foot remote ergonomics and suppresses TV screensaver during active playback |
| Queue `Previous` (`> 5s` restarts at `0L`, `<= 5s` pops history), `Next`, and `STATE_ENDED` auto-advance + `RESULT_OK` with `"position"` extra | Restores multi-item queue playback and legacy exit result contract |
| Human-readable subtitle label formatting (`Locale(lang).displayLanguage`) + preferred subtitle language auto-selection on `UpdateTracks` | Completes PRD §4.3 subtitle parity |

### Why It Is Safe
All logic lives in pure-Kotlin `PlaybackViewModel` with mocked `domain/repository/` boundaries (`PlaybackController`, `PlaybackRepository`, `VideoQueueRepository`, `PlaybackPreferencesRepository`) — zero Android mocks needed, fast pure-JVM TDD feedback loop, and thin Activity dispatchers.

### TDD Anchors
- `PreparePlayback(video, autoResume = false)` starts at `0L` even when `video.resumeOffset > 0`; `autoResume = true` starts at `video.resumeOffset`
- `OnBackgrounded` saves current position, reports stop/progress, and calls `playbackController.release()`; `OnForegrounded` re-prepares at saved position while preserving `playSessionId`
- Periodic sync fires every 10s while playing: calls `updatePlaybackPosition` with updated `video.resumeOffset` at `<= 90%`, calls `watched(videoId)` once past `90%`
- `StopPlayback` (on Back) updates `video.resumeOffset`, reports `stopPlaying` + `updatePlaybackPosition` within timeout guard, releases controller, and emits `PlaybackEnded`
- `PlaybackError` transitions to `PlaybackState.Error`; `Retry` re-resolves and re-prepares stream
- `Previous` seeks to `0L` when `currentPosition > 5_000ms` and pops prior queued video when `<= 5_000ms`; `STATE_ENDED` / `Next` advances queue or emits `PlaybackEnded` when empty
- `UpdateTracks` formats missing labels via `Locale(lang).displayLanguage` (`"en"` → `"English"`) and auto-selects preferred subtitle language from `PlaybackPreferencesRepository` when enabled; `SelectSubtitleTrack(null)` disables text tracks
- Configurable seek deltas (`skipBackwardMs` / `skipForwardMs`) and `0`–`9` percentage jumps (`SeekTo`) compute exact clamped positions

---

## Spec 4 — Media3 Compose `ContentFrame` + `SubtitleView` & Legacy 3-Zone HUD Parity

**ADR Phases / Sections:** Extraction 4 (`media3-ui-compose:1.11.1` `ContentFrame`, `AndroidView(SubtitleView)`, pure `Color.Black` player/window background, 3-zone `exo_player_control_view.xml` HUD, focusable Holo Blue `#FF0099CC` scrubber, compact direct CC/Audio pickers with focus return, `isBuffering` spinner, persistent top-left `PlaybackDebugInfo` overlay).
**Exit Criterion:** `PlaybackScreen` uses `ContentFrame` + overlaid `AndroidView(SubtitleView)` (zero `PlayerView` imports), renders pure `Color.Black` backgrounds across all states and Activity window (zero white letterbox bars), implements the 3-zone HUD with focusable Holo Blue (`#FF0099CC`) scrubber, compact direct CC/Audio pickers with focus return, `isBuffering` spinner, and persistent top-left `PlaybackDebugInfo` overlay. All `PlaybackScreenTest` tests and `Devices.TV_1080p` Compose previews pass.

### Rule
`PlaybackScreen` stays a pure Compose TV UI (`androidx.tv.material3`) over Media3 `ContentFrame` + `SubtitleView` with pure black letterbox backgrounds and zero legacy `PlayerView` chrome.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Add `androidx.media3:media3-ui-compose` (`1.11.1`) in `libs.versions.toml` + `serenity-app/build.gradle.kts`; replace `AndroidView(PlayerView)` with `ContentFrame` + `AndroidView(SubtitleView)` | Provides aspect-ratio scaling (`ContentScale.Fit`), black shutter, and 100% SRT/ASS/PGS/VobSub subtitle parity per AndroidX Media3 `1.11.1` docs |
| Wrap `PlaybackScreen` in `TvTheme` + solid `Color.Black` root container + black window background in `PlaybackComposeActivity` | Eliminates white letterbox/pillarbox bars on widescreen (2.39:1) and 4:3 content |
| Rebuild 3-zone HUD: top info bar (`#80000000`, overscan padding, `"${seriesName}\n${title}"` for episodes), center 5-icon transport row (`Previous`, `Rewind`, `Play/Pause`, `FF`, `Next`), bottom inline time row + focusable **Holo Blue (`#FF0099CC`)** scrubber (`DPAD_LEFT`/`DPAD_RIGHT`), bottom-right `[Debug] [CC] [Audio]` icons | Restores visual and 10-foot D-pad ergonomics of legacy `exo_player_control_view.xml` |
| Replace centered modal with compact bottom-right/side direct **CC** (`Off` + tracks) and **Audio** pickers with focus return on select/`Back` | Delivers cleaner track-switching UX and preserves D-pad focus continuity |
| Render top-left `#80000000` `PlaybackDebugInfo` overlay independent of HUD auto-hide + centered `TvLoadingIndicator` when `isBuffering == true` | Restores debug diagnostics overlay and mid-stream buffering feedback |

### Why It Is Safe
All ViewModel state (`PlaybackState.Playing`, `isBuffering`, `debugInfo`, track lists) is already tested and stable from Spec 3. UI changes are verified via Robolectric Compose UI tests (`PlaybackScreenTest`) and `Devices.TV_1080p` previews before device smoke testing.

### TDD Anchors
- Root container uses `Color.Black` across `Loading`, `Playing`, and `Error` states
- Top info bar formats TV episodes as `"${seriesName}\n${title}"` and movies as `"${title}"`
- Center transport row renders 5 icon buttons (`Previous`, `Rewind`, `Play/Pause`, `Fast Forward`, `Next`) with `Previous`/`Next` disabled when unavailable
- Focusable Holo Blue (`#FF0099CC`) scrubber bar dispatches `SeekBy(-skipBackwardMs)` on `DPAD_LEFT` and `SeekBy(+skipForwardMs)` on `DPAD_RIGHT`
- CC picker includes `"Off"` (`SelectSubtitleTrack(null)`), closes on selection or `Back`, and returns focus to the CC button; Audio picker opens directly, closes on selection or `Back`, and returns focus to the Audio button
- Top-left `PlaybackDebugInfo` overlay remains visible when `isDebugViewVisible == true` even while `isHudVisible == false`
- Centered buffering indicator renders when `isBuffering == true`
- Zero references to `androidx.media3.ui.PlayerView` remain in `PlaybackScreen.kt`

---

## Spec 5 — `VideoDetailsScreen` Hero Media Format, Content Rating Badges & Resume Timestamp

**ADR Phases / Sections:** Extraction 6 (`MediaBadgeInfo` in `VideoDetailsViewModel`, `MediaInfographicBadgeRow` using legacy `@DrawableRes` assets + modern pill fallbacks, formatted `Resume (<time>)` button and `focusedEpisode` resume indicator).
**Exit Criterion:** `VideoDetailsViewModel` populates `MediaBadgeInfo` using `DeviceCodecCapabilityResolver` for both movies and `focusedEpisode`s, `VideoDetailsScreen` renders `MediaInfographicBadgeRow` (MPAA/TV content ratings + effective audio/video format icons + pill fallbacks) and formatted `Resume (<time>)` / `Resume at <time>` indicators in the hero section, and `VideoDetailsContractTest` + `VideoDetailsScreenTest` + previews pass.

### Rule
`VideoDetailsScreen` displays the **effective** audio/video format that will actually play on the current device (from `DeviceCodecCapabilityResolver`) alongside legacy content rating icons and explicit resume timestamps — zero legacy `ImageView` factories (`ImageInfographicUtils`) invoked from Compose.

### What Goes Together

| Change | Why it belongs here |
|--------|---------------------|
| Pure-Kotlin `MediaBadgeInfo` in `VideoDetailsContract` populated by `VideoDetailsViewModel` via `DeviceCodecCapabilityResolver` | Computes effective playable video/audio codec, channels, resolution, aspect ratio, content rating, and Direct Play/Transcode state for movies and `focusedEpisode`s |
| Compose-native `@DrawableRes` mapper + `MediaInfographicBadgeRow` in `activity/videodetails/` | Maps `MediaBadgeInfo` to existing `res/drawable/` assets (`mpaa_*`, `tv*`, `res*`, `aspect_*`, `h264`, `aac`/`ac3`/`eac3`/`dts`/`flac`, `audio_*`) with styled pill fallbacks for `HEVC`/`AV1`/`TrueHD`/`4K` |
| Formatted resume timestamp on **Resume** button (`Resume (42:15)` / `Resume (1:12:30)`) and `Resume at <time>` metadata for partially watched `focusedEpisode`s | Replaces the clumsy blocking Resume/Restart dialog with clear 10-foot hero context |

### Why It Is Safe
Strictly additive to `VideoDetailsContract` / `VideoDetailsViewModel` / `VideoDetailsScreen`, reusing `DeviceCodecCapabilityResolver` from Spec 1 and existing drawables already bundled in `res/drawable/`. Rollback boundary is a single isolated spec.

### TDD Anchors
- `VideoDetailsViewModel` computes `MediaBadgeInfo` with effective audio codec reflecting device support (e.g., AAC fallback when TrueHD is unsupported on the device)
- Focusing a different episode updates `MediaBadgeInfo` and hero `Resume at <time>` metadata for that episode
- `@DrawableRes` mapper maps MPAA (`G`, `PG`, `PG-13`, `R`, `NC-17`, `NR`), TV (`TV-G`, `TV-PG`, `TV-14`, `TV-MA`, `TV-Y`, `TV-Y7`, `TV-NR`), audio/video codecs, resolutions, channels, and aspect ratios accurately, returning `null` (triggering pill fallback) for modern formats without drawables (`HEVC`, `AV1`, `TrueHD`, `4K`)
- `VideoDetailsScreen` renders `"Resume (42:15)"` when `resumePosition > 0` and omits the Resume button when `resumePosition == 0`
- `VideoDetailsScreen` renders `MediaInfographicBadgeRow` and focused-episode resume timestamp cleanly in `Devices.TV_1080p` previews

---

## Dependency Chain

```
Spec 1: DeviceCodecCapabilityResolver + PlaybackRepository Relocation
   │
   ├──────────────────────────────────────────────────────────────┐
   ▼                                                              ▼
Spec 2: PlaybackController + Activity Relocation + DI       Spec 5: VideoDetailsScreen Hero
        + DataStore Prefs + VideoQueueRepository                    Badges & Resume Timestamp
   │                                                                (independent after Spec 1)
   ▼
Spec 3: PlaybackViewModel & Runtime Parity
        (Lifecycle, Sync, Remote Keys, Queue, Subtitles)
   │
   ▼
Spec 4: Media3 Compose ContentFrame + SubtitleView
        & Legacy 3-Zone HUD Parity (Holo Blue, Debug Overlay)
```

---

## Non-Negotiable Rules Across All Specs

1. **Baseline GREEN first:** Phase 1 of every spec runs `:serenity-app:testDebugUnitTest` before modifying any production code.
2. **Strict vertical TDD:** One RED test → minimal GREEN implementation → REFACTOR, repeat. Never write all tests first, then all code.
3. **MockK without annotations and without `relaxed = true`:** Always `mockk<T>()` with explicit stubs; `clearAllMocks()` and `Toothpick.reset()` in `@After`.
4. **Strangler seam closed in the same spec:** Never introduce a replacement without wiring it and deleting the legacy orphan in the same spec (`ui/video/player/PlaybackRepository.kt` in Spec 1, `ExoplayerVideoModule.java` + `ui/activity/PlaybackComposeActivity.kt` in Spec 2, `PlayerView` in Spec 4).
5. **Clean Architecture & Lint Gate compliance:** Zero `androidx.media3` or Android framework imports in `domain/` or `PlaybackViewModel`; zero `ServiceLocator`, `PreferenceManager`, or non-UI Media3 imports in `PlaybackComposeActivity`; `PackageArchitectureDetector` and `CleanArchitectureDetector` pass with zero errors.
6. **Working binary at every close:** `:serenity-app:testDebugUnitTest` and `:serenity-app:assembleDebug` must be GREEN at the end of every spec.
7. **Phase manifest & human gates:** Every spec initializes `memory/phase_manifest.yml` in Task 1.1 and stops at every `[WAIT FOR APPROVAL]` phase boundary.
