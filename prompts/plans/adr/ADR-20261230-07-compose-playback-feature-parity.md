# ADR-20261230-07-compose-playback-feature-parity

> Companion ADRs: ADR-20261228-03 (strangler-fig vertical slices), ADR-20261228-04
> (ViewModel-as-Presenter), ADR-20261228-05 (repositories + Result), ADR-20261228-06
> (Navigation3 across activities — player remains its own Activity shell).
> Reference baseline: legacy `ExoplayerVideoActivity.kt`, `ExoplayerPresenter.kt`,
> `VideoKeyCodeHandlerDelegate.kt`, `exo_player_control_view.xml`, `exo_player_view.xml`,
> and `layout-large/activity_exoplayer_video.xml` as of commit `b2bff262^`, plus `holo_color`
> (`#FF0099CC`) in `legacy_colors.xml`.

## Status
Proposed (Revised 2026-12-31 — Deep-Dive Complete)

## Context
During `SPEC-004` Phase 3 (commit `b2bff262`), the playback MVI layer (`PlaybackContract`,
`PlaybackViewModel`, `PlaybackScreen`) was introduced and the legacy player
(`ExoplayerVideoActivity`, `ExoplayerPresenter`, `SerenityPlayerListener`,
`VideoKeyCodeHandlerDelegate`, and custom `exo_player_control_view.xml` / `exo_player_view.xml`)
was purged. However, `PlaybackComposeActivity` was never created and
`VideoPlayerIntentUtils.launchInternalPlayer` was left as a no-op.

A follow-up wiring pass (2026-12-30) created `PlaybackComposeActivity`, registered it in
`AndroidManifest.xml`, exposed `playbackRepository` and `videoQueue` in `ServiceLocator`,
and restored the launch intent in `VideoPlayerIntentUtils`. A full audit against `b2bff262^`,
Serenity's Clean Architecture / Activity-First standards, and the AndroidX Media3 `1.11.1`
documentation reveals both **functional parity regressions** and **architectural/UX/codec
regressions**:

1. **Non-UI Media3 plumbing leaks into the Activity:** `PlaybackComposeActivity` currently
   constructs a bare `ExoPlayer.Builder(this)` directly. Injecting non-UI Media3 components
   (`DataSource.Factory`, `TrackSelector`, `DefaultRenderersFactory`, `DefaultLoadControl`,
   `AudioAttributes`, `MediaSource`) into the Activity violates Clean Architecture — those
   belong behind a pure-Kotlin domain boundary in `data/playback/`.
2. **Activity placement, legacy repository location & escape hatches:**
   - `PlaybackComposeActivity` lives in `ui/activity/` instead of `activity/playback/`, pulls
     `ServiceLocator.videoQueue` directly, and reads `PreferenceManager.getDefaultSharedPreferences`
     directly instead of using the DataStore-backed preferences layer (`SettingsRepository` /
     typed `PlaybackPreferencesRepository`).
   - `PlaybackRepository` still lives in legacy `ui/video/player/` (violating
     `PackageArchitectureDetector`'s `RepositoryOutsideDomainOrDataPackage` rule), and
     `ExoplayerVideoModule` / `EXOPLAYER_SCOPE` are unused orphans.
3. **Inconsistent codec detection, missing Direct Play vs. Transcode fallback & static audio ranking:**
   - `PlaybackComposeActivity` blindly plays `video.directPlayUrl` instead of checking device
     codec support and falling back to `serenityClient.createTranscodeUrl(...)` when needed.
   - Legacy `MediaCodecInfoUtil` missed modern Emby/Jellyfin MIME mappings (`hevc`/`h265`,
     `av1`, `vp9`, `vp8`, `vc1`, `dolby-vision`, `ac3`, `eac3`/`ec-3`, `dts`/`dca`, `dtshd`,
     `truehd`, `flac`, `opus`, `vorbis`, `pcm`), used case-sensitive lookup over raw
     `MediaCodecList` (ignoring hardware vs. software decoders and Media3's `MediaCodecUtil`
     quirk database), and only inspected one primary `video.audioCodec` string instead of
     available tracks.
   - `AndroidHelper.isAudioPassthroughSupported` used deprecated `AudioCapabilities.getCapabilities(context)`
     and missed DD+ Atmos (`ENCODING_E_AC3_JOC`), `ENCODING_DTS_HD`, and `ENCODING_DTS_UHD_P2`.
   - Legacy `ExoplayerVideoActivity` hardcoded a static, device-blind `preferredAudioMimeTypes`
     list (`AC3, E_AC3, TRUEHD, DTS, AAC`) instead of ranking by what the connected device/AVR
     actually supports with **AAC (`audio/mp4a-latm`) as the guaranteed default fallback** when
     an AAC track is present.
   - `AbstractVideoContentInfo.isDirectPlaySupported(media)` also carries a duplicate copy of
     the legacy `MediaCodecInfoUtil` + `isAudioPassthroughSupported` check.
4. **VideoDetailsScreen missing hero media format & content rating badges:**
   - Legacy details screens displayed media infographic icons (content rating `mpaa_*`/`tv*`,
     video resolution, video codec, audio codec, audio channels, aspect ratio) mapped in
     `ImageInfographicUtils.kt`. `VideoDetailsScreen` currently omits these badges in its hero
     section, even though all legacy `@DrawableRes` assets remain in `res/drawable/` and
     `DeviceCodecCapabilityResolver` can now tell the hero section the **effective audio/video
     format that will actually play on this device**.
5. **HUD layout, progress bar color, track-switching UX, subtitles & missing Debug overlay:**
   - `PlaybackScreen` uses `AndroidView(PlayerView)` instead of Media3 Compose `ContentFrame`
     (`media3-ui-compose:1.11.1`, which provides `PlayerSurface` + `ContentScale.Fit` aspect
     ratio + shutter). Per the AndroidX Media3 `1.11.1` docs, `media3-ui-compose` has no
     built-in Compose subtitle renderer yet, so migrating off `PlayerView` requires stacking a
     thin `AndroidView(SubtitleView)` over `ContentFrame` to preserve SRT/ASS/PGS/VobSub and
     `CaptioningManager` parity.
   - `PlaybackScreen` is not wrapped in `TvTheme` in `PlaybackComposeActivity` and does not
     enforce a pure `Color.Black` background on the root container or Activity window, causing
     **white letterbox/pillarbox bars** around widescreen (2.39:1) and 4:3 video content.
   - Progress bar uses `Color.Red` instead of **Holo Blue (`#FF0099CC`)** and is not D-pad
     focusable for scrubbing.
   - Layout uses bottom pill buttons + a heavy centered modal instead of the legacy 3-zone
     `exo_player_control_view.xml` layout (top info bar with overscan padding and TV episode
     `"${seriesName}\n${title}"` formatting, center 5-icon transport row, bottom inline time
     row, bottom-right Debug / CC / Audio icon buttons opening compact anchored track pickers).
   - `isDebugViewVisible` / `ToggleDebugView` exist in `PlaybackContract`, but nothing
     collects diagnostics or renders the top-left `#80000000` debug overlay.
6. **Core playback & lifecycle parity gaps:** missing `onStop()` TV hardware decoder release
   (`OnBackgrounded` / `OnForegrounded`), `FLAG_KEEP_SCREEN_ON`, TV remote key mapping,
   Back-press stop reporting with `resumeOffset` persistence, 10s periodic server progress sync
   with 90% watched threshold, queue history (`Previous` / `Next`) & advancement on
   `STATE_ENDED`, a `PlaybackViewModel.preparePlayback` bug where **Play** (`autoResume = false`,
   `initialPosition == 0L`) silently resumes from `video.resumeOffset` instead of starting at
   `0L`, `VideoDetailsScreen` **Resume** button / focused-episode hero not showing the
   formatted resume timestamp, and preferred subtitle language auto-selection + human-readable
   track naming.

## Analysis Findings
| Metric | Value |
|--------|-------|
| File(s) | `ui/activity/PlaybackComposeActivity.kt`, `activity/playback/PlaybackScreen.kt`, `activity/playback/PlaybackViewModel.kt`, `activity/playback/PlaybackContract.kt`, `activity/videodetails/VideoDetailsScreen.kt`, `activity/videodetails/VideoDetailsViewModel.kt`, `ui/video/player/PlaybackRepository.kt`, `core/model/impl/AbstractVideoContentInfo.kt`, `android/mediacodec/MediaCodecInfoUtil.kt`, `core/util/AndroidHelper.java`, `ui/util/ImageInfographicUtils.kt`, `core/repository/SettingsRepository.kt`, `ui/util/VideoPlayerIntentUtils.java`, `injection/modules/ExoplayerVideoModule.java` |
| Signals | Non-UI Media3 construction in Activity; `PlaybackComposeActivity` outside `activity/playback/`; `PlaybackRepository` outside `domain/`/`data/`; direct `ServiceLocator.videoQueue` and `PreferenceManager` access; missing OkHttp `DataSource.Factory`, `AudioAttributes`, offload/tunneling, and `onPlayerError` fallback; missing Direct Play vs. Transcode URL resolution; incomplete/case-sensitive codec & passthrough detection (duplicated in `AbstractVideoContentInfo`) and static device-blind audio ranking without AAC default fallback; `VideoDetailsScreen` hero omits legacy audio/video format & MPAA/TV content rating badges and resume timestamp indicator; no `onStop()` hardware decoder release; missing pure-black player/window background causing white letterbox bars on widescreen movies; `Color.Red` non-focusable progress bar instead of focusable Holo Blue (`#FF0099CC`) scrubber; bottom pill buttons + heavy centered modal instead of 3-zone HUD + compact bottom-right/side pickers; unrendered/unpopulated `PlaybackDebugInfo` overlay; `Play` (`autoResume = false`) offset override bug in `PlaybackViewModel`; no `FLAG_KEEP_SCREEN_ON`; no TV media remote key mapping or Back-press stop sync; no 10s periodic progress sync / 90% watched; forward-only queue without `Previous` history; `AndroidView(PlayerView)` instead of `ContentFrame` + `SubtitleView` |

**Key issues:** streams requiring OkHttp auth/headers, server transcoding, or device-aware
audio selection fail or transcode unnecessarily; TV hardware decoders are not released on
`onStop()`; the Activity violates Clean Architecture by owning Media3 and `SharedPreferences`
directly; the HUD regressed visually and ergonomically from the legacy layout; pressing Back
drops watch progress; Resume/Restart is broken; queued videos stop after the first item.

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why This Order |
|---|-------|---------------|----------|----------------|
| 1 | Clean Architecture `PlaybackController` (`domain/` + `data/playback/`), `PlaybackSurfaceHandle`, `DeviceCodecCapabilityResolver` & Direct Play / Transcode Resolution | Boundary / Data | P1 | Establishes the pure-Kotlin Media3 seam, device-aware codec & AAC fallback logic, and `onStop()`/`onStart()` lifecycle before ViewModel/UI work |
| 2 | Activity Relocation, `PlaybackRepository` & `di/PlaybackModule` Migration, DataStore Preferences, `VideoQueueRepository` History & `Play` vs. `Resume` Offset Fix | Architecture / State | P1 | Removes `ServiceLocator`, `PreferenceManager`, and `ExoplayerVideoModule`; brings packages into lint compliance; fixes `Play` (`0L`) vs. `Resume` (`resumeOffset`) |
| 3 | Periodic Server Progress Sync, Back-Press Stop Reporting, Wake Lock, TV Remote Keys & Queue Advancement | State / UX | P1 | Restores 10-foot remote usability, watch-history accuracy (10s sync + 90% watched + Back stop), screensaver suppression, and multi-item queue playback |
| 4 | Media3 Compose `ContentFrame` + `SubtitleView` & Legacy 3-Zone HUD Parity (Focusable Holo Blue Scrubber, Compact Direct Pickers & Persistent Debug Overlay) | UI / Compose | P1 | Restores aspect-ratio/shutter + full subtitle parity, the preferred 3-zone layout, focusable Holo Blue (`#FF0099CC`) scrubber, compact CC/Audio pickers, and top-left `PlaybackDebugInfo` overlay |
| 5 | Preferred Subtitle Language Auto-Selection & Human-Readable Track Naming | Preferences / Polish | P2 | Completes the PRD §4.3 subtitle contract via `PlaybackPreferencesRepository` and `SubtitleTrackNameProvider`-equivalent formatting |
| 6 | `VideoDetailsScreen` Hero Media Format & Content Rating Badges + Codec Check Consolidation | UI / Details | P2 | Reuses `DeviceCodecCapabilityResolver` and legacy `@DrawableRes` assets to restore MPAA/TV content rating and effective audio/video format icons in the details hero, and removes the duplicate codec check in `AbstractVideoContentInfo` |

## Extraction Details

### 1. Clean Architecture `PlaybackController`, `PlaybackSurfaceHandle` & `DeviceCodecCapabilityResolver` (P1)
- **Domain contract (`domain/repository/PlaybackController.kt`, pure Kotlin, zero `androidx.media3` imports):**
  - Exposes `val surfaceHandle: PlaybackSurfaceHandle` (pure-Kotlin marker interface in
    `domain/repository/` with zero Android/Media3 imports).
  - Exposes commands: `prepare(streamUrl: String, initialPositionMs: Long)`, `play()`,
    `pause()`, `seekTo(positionMs: Long)`, `selectAudioTrack(track: TrackOption)`,
    `selectSubtitleTrack(track: TrackOption?)`, `stop()`, `release()`.
  - Exposes reactive streams (`Flow` / `StateFlow`): playback position & duration, available
    audio/subtitle `TrackOption`s, playback state / completion (`STATE_ENDED`), recoverable vs.
    fatal playback errors, and `PlaybackDebugInfo` snapshots.
- **Lifecycle & Toothpick scope:**
  - Bound as a **non-singleton** (one instance per `PlaybackViewModel`, created by Toothpick
    with `PlaybackViewModel`, final cleanup in `ViewModel.onCleared()`).
  - On `PlaybackComposeActivity.onStop()`, dispatch `PlaybackIntent.OnBackgrounded`:
    `PlaybackViewModel` saves current position, reports stop/progress to the server, and calls
    `playbackController.release()` so Android TV hardware video/audio decoders are freed for
    other apps.
  - On `PlaybackComposeActivity.onStart()`, dispatch `PlaybackIntent.OnForegrounded` to
    re-prepare `playbackController` at the saved position.
- **Surface bridge (zero Media3 in `domain/` or `PlaybackViewModel`, zero Toothpick subscopes):**
  - `ExoPlayerPlaybackController` supplies a `PlaybackSurfaceHandle` implementing
    `Media3PlayerProvider` (`val player: StateFlow<Player?>` + cue observation hook).
  - `PlaybackViewModel` forwards `playbackController.surfaceHandle`.
  - `PlaybackScreen` (the only UI file importing `androidx.media3.common.Player`,
    `ContentFrame`, and `SubtitleView`) collects `(surfaceHandle as? Media3PlayerProvider)?.player?.collectAsState()`.
  - `PlaybackViewModel` drives `PlaybackController` directly, eliminating imperative round-trip
    effects (`SeekPlayerTo`, `SetPlayerPlayWhenReady`, `ApplyTrackSelection`).
- **Data implementation (`data/playback/ExoPlayerPlaybackController.kt`, bound in `di/PlaybackModule`):**
  - Owns all non-UI Media3 components: Toothpick-injected OkHttp `DataSource.Factory`,
    `DefaultTrackSelector`, custom `DefaultRenderersFactory` (decoder fallback enabled + legacy
    `TextRenderer` decoding parity), `DefaultLoadControl` (30s/50s/2.5s/5s buffer durations),
    `AudioAttributes` (`USAGE_MEDIA`, `CONTENT_TYPE_MOVIE`, `handleAudioFocus = true`),
    tunneling + `AudioOffloadPreferences`, and `ProgressiveMediaSource.Factory` with
    `DefaultExtractorsFactory`.
  - `Player.Listener.onPlayerError`: on `ERROR_CODE_DECODER_INIT_FAILED` or
    `ERROR_CODE_AUDIO_TRACK_INIT_FAILED` when tunneling is enabled, disables tunneling on
    `DefaultTrackSelector`, restores media item/position, and re-prepares. Unrecoverable errors
    emit to `PlaybackViewModel` so `PlaybackState.Error` and Retry trigger reliably.
  - Emits `PlaybackDebugInfo` snapshots (playback state, active video/audio codec, resolution,
    decoder name, dropped frames, bitrate) to merge with Serenity's Direct Play / Transcoding
    and original codec metadata.
- **Device-Aware Codec Detection & Best-Track Selection (`data/playback/DeviceCodecCapabilityResolver.kt`):**
  - Normalizes Emby/Jellyfin codec identifiers case-insensitively to canonical Media3
    `MimeTypes` across video (`h264`/`avc`, `hevc`/`h265`, `av1`/`av01`, `vp9`, `vp8`,
    `mpeg2`, `mpeg4`, `vc1`/`wvc1`, `dolby-vision`/`dvhe`/`dvh1`) and audio (`truehd`/`mlp`,
    `dts-hd`/`dtshd`, `eac3`/`ec-3`/`e-ac-3`/`dd+`, `dts`/`dca`, `ac3`, `flac`, `opus`,
    `aac`, `mp3`, `vorbis`, `pcm`/`lpcm`).
  - Queries **Media3 `MediaCodecUtil.getDecoderInfos(mimeType, false, false)`** (distinguishing
    hardware vs. software decoders and leveraging Media3's device-quirk filtering) and
    **`AudioCapabilities.getCapabilities(context, audioAttributes, null)`** (supporting
    `ENCODING_DOLBY_TRUEHD`, `ENCODING_DTS_HD`, `ENCODING_DTS_UHD_P2`, `ENCODING_E_AC3_JOC`,
    `ENCODING_E_AC3`, `ENCODING_DTS`, `ENCODING_AC3`, and PCM).
  - Builds a **dynamic, device-supported `preferredAudioMimeTypes` list** for
    `DefaultTrackSelector` containing only codecs the device actually supports (via passthrough
    or native decode), ordered from highest-fidelity supported passthrough (`TrueHD` → `DTS-HD`
    → `E-AC3-JOC` → `E-AC3` → `DTS` → `AC3`) to supported native decode (`FLAC` → `Opus` →
    `AAC` → `MP3`), with **`AAC` (`audio/mp4a-latm`) as the guaranteed default fallback** when
    an AAC audio channel is present on the stream.
  - **Direct Play vs. Transcode URL resolution (`PlaybackRepository.resolveStreamUrl(video, resumeOffset)`):**
    Returns `StreamSource(url, isTranscoding)` — prefers Direct Play whenever the video codec
    is supported by the device and **any** available audio codec on the item (including an AAC
    fallback track or supported passthrough codec) is supported; otherwise falls back to
    `serenityClient.createTranscodeUrl(video.id(), resumeOffset)` with `isTranscoding = true`.
    Records the capability decision in `PlaybackDebugInfo`.

### 2. Activity Relocation, Repository & DI Cleanup, DataStore Preferences, Queue History & `Play` vs. `Resume` Offset Fix (P1)
- **Package & DI alignment:**
  - Move `PlaybackComposeActivity` from `us.nineworlds.serenity.ui.activity` to
    `us.nineworlds.serenity.activity.playback.PlaybackComposeActivity` (updating
    `AndroidManifest.xml` and `VideoPlayerIntentUtils.java`), injecting
    `@Inject lateinit var viewModelFactory: ViewModelProvider.Factory` via Toothpick. Remove
    all `ServiceLocator` and `PreferenceManager` references from the Activity.
  - Relocate `PlaybackRepository` from legacy `ui/video/player/` to
    `domain/repository/PlaybackRepository.kt` + `data/playback/PlaybackRepositoryImpl.kt`
    (satisfying `PackageArchitectureDetector`'s `RepositoryOutsideDomainOrDataPackage`).
  - Create `di/PlaybackModule.kt` (installed in `APPLICATION_SCOPE`) binding
    `HttpDataSource.Factory`, `DataSource.Factory`, `TrackSelector`, `PlaybackController`,
    `PlaybackRepository`, `VideoQueueRepository`, `PlaybackPreferencesRepository`, and
    `DeviceCodecCapabilityResolver`; retire unused `ExoplayerVideoModule` and `EXOPLAYER_SCOPE`.
- **DataStore-backed preferences:** Leverage DataStore-backed `SettingsRepository` via a typed
  pure-Kotlin `PlaybackPreferencesRepository` in `domain/repository/` + `data/playback/` for
  `osd_display_time` (default 5s), configurable seek deltas (`skip_backward_time` default 10s,
  `skip_forward_time` default 30s), automatic subtitle selection, and preferred subtitle language.
- **Queue repository with `Previous` history (`domain/repository/VideoQueueRepository.kt` + `data/playback/`):**
  - Wraps the Toothpick-bound `videoQueue` and maintains a session `playedHistory` stack.
  - `Previous`: if `currentPosition > 5_000ms`, restart current video at `0L`; if `<= 5_000ms`
    and `playedHistory` is non-empty, pop the previous video and push the current video back
    to the front of the queue.
  - `Next`: advances to the next queued item (`hasNext` controls Next button enablement).
- **Honor `Play` vs. `Resume` intent explicitly (no blocking player dialog):**
  - Keep `VideoDetailsScreen`'s direct **Play** (`autoResume = false`) and **Resume**
    (`autoResume = true`) buttons instead of a clumsy blocking Resume/Restart dialog in
    `PlaybackComposeActivity`.
  - Fix `PlaybackViewModel.preparePlayback` so `autoResume = false` (`initialPosition = 0L`)
    always starts at `0L` rather than silently falling back to `video.resumeOffset`, while
    `autoResume = true` starts at `video.resumeOffset`.

### 3. Periodic Server Progress Sync, Back-Press Stop, Wake Lock, TV Remote & Queue Advancement (P1)
- **Wake lock:** Apply `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` on
  `PlaybackComposeActivity` while `PlaybackState.Playing.isPlaying == true`, clearing it when
  paused, stopped, or errored.
- **Back-press stop reporting:** Intercept Back (`OnBackPressedDispatcher`):
  1. If a track picker is open → close picker and return focus to the triggering icon button.
  2. Else if the HUD is visible → hide HUD.
  3. Else dispatch `PlaybackIntent.StopPlayback` → update `video.resumeOffset` from
     `current.currentPosition`, call `playbackRepository.stopPlaying(...)` and
     `playbackRepository.updatePlaybackPosition(...)` (guarded with `NonCancellable` + short
     timeout so a slow/unreachable server never traps the user), release playback, and emit
     `PlaybackEffect.PlaybackEnded` (finishing with `RESULT_OK` + `"position"` extra).
- **TV remote, gamepad & keyboard key handling:** Map hardware remote/keyboard/gamepad keys in
  `PlaybackComposeActivity` to `PlaybackIntent`:
  - `KEYCODE_MEDIA_PLAY_PAUSE`, `KEYCODE_MEDIA_PLAY`, `KEYCODE_MEDIA_PAUSE`, `KEYCODE_SPACE`,
    `KEYCODE_P`, `KEYCODE_BUTTON_A` → play/pause.
  - `KEYCODE_MEDIA_REWIND` → `SeekBy(-skipBackwardMs)` (default `-10_000L`);
    `KEYCODE_MEDIA_FAST_FORWARD` → `SeekBy(+skipForwardMs)` (default `+30_000L`).
  - `KEYCODE_MEDIA_NEXT` / `KEYCODE_MEDIA_PREVIOUS` → queue Next / Previous navigation.
  - `KEYCODE_MEDIA_STOP` → `StopPlayback`.
  - `KEYCODE_0`–`KEYCODE_9` → jump to `0%`–`90%` of video duration (`SeekTo`).
  - `KEYCODE_INFO`, `KEYCODE_I`, `KEYCODE_MENU`, `KEYCODE_BUTTON_Y`, `KEYCODE_DPAD_CENTER`
    (when HUD hidden) → reveal HUD and reset auto-hide timer.
- **Periodic server progress sync (10s interval / 90% watched):** While playing, every 10s
  update `video.resumeOffset` and call `playbackRepository.updatePlaybackPosition(...)` when
  progress is ≤ 90%, or call `playbackRepository.watched(videoId)` once playback passes 90%
  (matching legacy `ProgressRunnable`).
- **Queue advancement:** On `STATE_ENDED` (or Next), report completion/watched status and poll
  `VideoQueueRepository` for the next item; if present, resolve stream URL and play it;
  otherwise emit `PlaybackEffect.PlaybackEnded` and finish.

### 4. Media3 Compose `ContentFrame` + `SubtitleView` & Legacy 3-Zone HUD Parity (P1)
- **Video surface (`ContentFrame`) + Subtitle layer (`SubtitleView`):**
  - Add `androidx.media3:media3-ui-compose` (`version.ref = "media3Version"`, `1.11.1` in
    `gradle/libs.versions.toml`).
  - **Pure black player & window background:** Wrap `PlaybackScreen` in `TvTheme`, enforce a
    solid `Color.Black` background on `PlaybackScreen`'s root container (across `Loading`,
    `Playing`, and `Error` states), and set a black window background on
    `PlaybackComposeActivity` so letterbox/pillarbox bars on widescreen (2.39:1) and 4:3
    content are always pure black — never white.
  - Replace `AndroidView { PlayerView(context) }` with Media3's **`ContentFrame`** (which
    wraps `PlayerSurface` + `rememberPresentationState(player)` + `ContentScale.Fit` aspect
    ratio + black shutter until first frame).
  - Stack a thin **`AndroidView { SubtitleView(context) }`** fed by `Player.Listener.onCues`
    above `ContentFrame` and below the HUD, guaranteeing 100% parity for SRT, styled ASS/SSA,
    Blu-ray PGS & DVD VobSub bitmap cues, and Android TV `CaptioningManager` settings.
  - **Mid-playback buffering indicator:** Track `isBuffering: Boolean` in `PlaybackState.Playing`
    (driven by `Player.STATE_BUFFERING`) and render a centered `TvLoadingIndicator` over the
    video whenever buffering occurs mid-stream (matching legacy `show_buffering="when_playing"`).
- **Legacy 3-zone HUD layout (`b2bff262^:exo_player_control_view.xml` parity):**
  - Scrim `#CC000000` when HUD is visible.
  - **Top info bar** (`#80000000` with TV overscan padding): episode/movie title formatted as
    `"${seriesName}\n${title}"` when `seriesName != null` (`24sp` bold, white) and
    `video_summary` (`16sp`, `maxLines = 3`, ellipsis).
  - **Center transport row**: 5 focusable icon buttons — **Previous**, **Rewind (-10s)**,
    **Play/Pause** (initial focus when HUD opens), **Fast Forward (+30s)**, **Next**.
  - **Bottom bar** (with TV overscan padding):
    - Inline time row: `[position]` — **focusable D-pad scrubber bar in Holo Blue (`#FF0099CC`,
      matching `@color/holo_color`)** with visible focus thumb/ring (`DPAD_LEFT` `-10s`,
      `DPAD_RIGHT` `+30s`, resetting HUD auto-hide on each press) — `[duration]`.
    - Bottom-right icon row below the time bar: **Debug Info** (`ToggleDebugView`),
      **CC / Subtitles** (`ShowSubtitleTrackDialog`), and **Audio** (`ShowAudioTrackDialog`).
    - Vertical focus order: `Center Row ↔ Holo Blue Scrubber ↔ [Debug | CC | Audio]`.
- **Direct compact track pickers & focus return:**
  - **CC** and **Audio** each open a compact bottom-right / side anchored selection list
    directly (no 2-level Settings menu).
  - **CC picker:** explicit `"Off"` item (`SelectSubtitleTrack(null)`) + track list with
    checkmark on active track.
  - **Audio picker:** track list with language + codec/channel info and checkmark on active track.
  - Selecting a track (or `"Off"`) applies it immediately, closes the picker, returns D-pad
    focus to the triggering icon button (`CC` or `Audio`), and resets the HUD auto-hide timer.
    Pressing `Back` dismisses the picker without changes and returns focus to the triggering button.
- **Persistent Debug Info Overlay (`b2bff262^:activity_exoplayer_video.xml` parity):**
  - Render `PlaybackDebugInfo` in a top-left `#80000000` Compose box (`16dp` margin, `8dp`
    padding, `12sp` white text) whenever `state.isDebugViewVisible == true`.
  - Persists **independently of HUD auto-hide** until toggled off.
  - Displays both player diagnostics (playback state, active video/audio codec, resolution,
    decoder name, dropped frames) and Serenity stream info (`Direct Play` vs. `Transcoding`,
    `Original: <videoCodec>/<audioCodec>`, `Bitrate: <kbps>`, and codec capability rationale).

### 5. Preferred Subtitle Language Auto-Selection & Track Naming (P2)
- Format subtitle track labels using human-readable language display names (e.g., `en` →
  `English`, `es` → `Spanish`, matching legacy `SubtitleTrackNameProvider`) when `format.label`
  is absent.
- Read subtitle auto-selection and preferred subtitle language from `PlaybackPreferencesRepository`
  in `PlaybackViewModel` and apply the matching subtitle track (or disable text tracks when
  disabled/unmatched) when `PlaybackController` emits discovered tracks.

### 6. `VideoDetailsScreen` Hero Media Format & Content Rating Badges + Codec Check Consolidation (P2)
- **Domain badge model (`MediaBadgeInfo`):**
  - `VideoDetailsViewModel` queries `DeviceCodecCapabilityResolver` (via repository) for the
    active movie or `focusedEpisode` to compute a pure-Kotlin `MediaBadgeInfo` containing:
    - `contentRating` (MPAA `G`/`PG`/`PG-13`/`R`/`NC-17`/`NR` or TV `TV-G`/`TV-PG`/`TV-14`/
      `TV-MA`/`TV-Y`/`TV-Y7`/`TV-NR`),
    - **effective video format** (`videoCodec`, `videoResolution`, `aspectRatio`) that will
      play on this device,
    - **effective audio format** (`audioCodec`, `audioChannels`) reflecting what the device
      supports (best supported passthrough/decode codec, AAC fallback, or transcoded format),
    - `isDirectPlay` / `isTranscoding` flag.
- **Compose hero badge row (`MediaInfographicBadgeRow` in `activity/videodetails/`):**
  - Render a horizontal row of media & content rating icons inside `VideoDetailsScreen`'s hero
    section (below the title/summary or focused episode header), using a Compose-native
    `@DrawableRes` mapper replacing `ImageInfographicUtils`'s View-based `ImageView` factory
    and reusing the existing `res/drawable/` assets (`mpaa_*`, `tv*`, `res480`–`res1080`/`hd`,
    `aspect_*`, `h264`/`mpeg2video`/`vc_1`/`divx`/`xvid`, `aac`/`ac3`/`eac3`/`dts`/`dca`/
    `flac`/`mp3`/`ogg`/`wma`, `audio_0`/`1`/`2`/`6`/`8`).
  - For modern codecs/resolutions without a legacy drawable (`HEVC`, `AV1`, `VP9`, `TrueHD`,
    `Opus`, `4K`/`2160p`), render a compact, matching styled text pill badge so format info is
    never silently dropped.
- **Single source of truth for codec checks:**
  - Consolidate `AbstractVideoContentInfo.isDirectPlaySupported(media)` onto the same
    `DeviceCodecCapabilityResolver` rules so there are no divergent copies of codec/passthrough
    detection in the codebase.
- **Resume timestamp indicator in `VideoDetailsScreen` hero:**
  - Update the **Resume** button label to show the formatted resume timestamp (e.g.,
    `Resume (42:15)` or `Resume (1:12:30)`) whenever `content.resumePosition > 0`.
  - When a partially watched `focusedEpisode` (`resumeOffset > 0`) is highlighted in a series
    details view, display a concise resume indicator in the hero metadata (e.g.,
    `Resume at 14:22`) so users see at a glance where playback will pick up.

## Mandatory Skills & Skill Consideration
- **Mandatory — `tdd`**: All `PlaybackViewModel`, `DeviceCodecCapabilityResolver`,
  `VideoQueueRepository`, and `PlaybackPreferencesRepository` logic is driven RED→GREEN in
  pure-JVM tests first.
- **Mandatory — `testing-mockk`**: Pure-JVM unit/contract tests with MockK (no annotations, no
  `relaxed = true`), `TestScope`, AssertK, and Turbine.
- **Mandatory — `leanback-to-compose-tv-migration`**: Governs `ContentFrame`, 10-foot TV
  focus management, overscan padding, focusable scrubber, and Compose TV HUD ergonomics.
- **Mandatory — `architecture-core`**: Governs the pure-Kotlin `domain/repository/` seam,
  `data/playback/` implementations, and coroutine scoping.
- **Mandatory — `code-reviewer`**: Pre-merge gate verifying `onStop()` decoder release,
  coroutine cancellation, lint-rule compliance (`PackageArchitectureDetector` &
  `CleanArchitectureDetector`), and zero Android/Media3 imports in `domain/` and `PlaybackViewModel`.
- **Situational — `framework-toothpick`**: Consolidating bindings into `di/PlaybackModule` and
  retiring `ExoplayerVideoModule` / `EXOPLAYER_SCOPE`.

## Consequences
**Enables:**
- Strict Clean Architecture separation: `PlaybackComposeActivity` is a thin Compose shell with
  zero non-UI Media3 injection, zero `ServiceLocator`, and zero `PreferenceManager`.
- Accurate, device-aware codec detection and automatic best-audio-track selection with **AAC
  as the guaranteed default fallback**, reducing false transcodes while preserving Direct Play
  vs. Transcode fallback.
- Full visual and ergonomic parity with Serenity's preferred 3-zone ExoPlayer layout, focusable
  Holo Blue (`#FF0099CC`) scrubber, compact direct CC/Audio pickers, persistent top-left debug
  overlay, and full subtitle rendering (SRT/ASS/PGS/VobSub) over `ContentFrame`.
- Clean Android TV hardware decoder lifecycle (`onStop()` release + `onStart()` resume),
  TV remote controls, accurate watch-history sync, clear `Play` vs. `Resume (<time>)` 10-foot
  entry from `VideoDetailsScreen`, and multi-item queue playback with `Previous` history.

**Risks:**
- `onStop()` release + `onStart()` re-prepare must guard against duplicate `startPlaying`
  session calls on the server when returning from brief overlays/backgrounding — preserve the
  existing `playSessionId` when resuming the same video.
- Intercepting Back to call `StopPlayback` introduces an async network call before `finish()` —
  mitigate with `NonCancellable` + a short timeout (e.g., 2s) so a slow or unreachable server
  never traps the user on the playback screen.
- `DeviceCodecCapabilityResolver` relies on `MediaCodecUtil` and `AudioCapabilities` — isolate
  Android platform calls behind a small provider interface so capability ranking and AAC
  fallback rules remain 100% pure-JVM unit-testable.

## Alternatives Considered
- *Inject `DataSource.Factory` and `TrackSelector` directly into `PlaybackComposeActivity` via
  `ServiceLocator` or Toothpick* — **rejected**: leaks non-UI Media3 infrastructure into the UI
  layer, violates Clean Architecture / `CleanArchitectureDetector`, and hurts testability.
- *Use bare `PlayerSurface` without `ContentFrame` or `SubtitleView`* — **rejected**: bare
  `PlayerSurface` lacks aspect-ratio scaling and shutter handling, and `media3-ui-compose:1.11.1`
  has no Compose subtitle renderer yet (breaking SRT/ASS/PGS/VobSub subtitles).
- *Keep `AndroidView(PlayerView)` with `useController = true` and restore `exo_player_control_view.xml`*
  — **rejected**: reintroduces legacy View-based controller chrome, `DebugTextViewHelper`
  `TextView` coupling, and violates `leanback-to-compose-tv-migration`.
- *Keep static `preferredAudioMimeTypes` and legacy `MediaCodecInfoUtil`* — **rejected**: misses
  modern codecs (`hevc`, `av1`, `vp9`, `eac3`, `dts`, `truehd`), ignores connected device/AVR
  capabilities, forces unnecessary transcodes when an AAC fallback track exists, and puts lossy
  `AC3` ahead of lossless formats on capable hardware.
- *Restore the legacy blocking `Resume / Restart` dialog inside `PlaybackComposeActivity`* —
  **rejected**: clumsy for a 10-foot TV flow when `VideoDetailsScreen` already provides direct
  **Play** and **Resume (`<time>`)** actions in the hero.
- *Open a manual Toothpick `PLAYBACK_SCOPE` subscope in `PlaybackComposeActivity`* — **rejected**:
  reintroduces Activity subscope lifecycle boilerplate when `PlaybackSurfaceHandle` gives exact
  1:1 instance identity cleanly.

## Testing Strategy
- **Pure JVM (`PlaybackContractTest`):** Test `PlaybackController` command delegation,
  `OnBackgrounded` (`onStop()` release + position save) / `OnForegrounded` (`onStart()` resume),
  `PlaybackError` → `PlaybackState.Error` + retry, explicit `Play` (`0L`) vs. `Resume`
  (`resumeOffset`) start positions, 10s periodic progress sync + 90% watched threshold,
  `resumeOffset` persistence on Back/stop, `VideoQueueRepository` `Previous` (`> 5s` restart
  vs. `<= 5s` history pop) and `Next` / `STATE_ENDED` advancement, `ToggleDebugView` +
  `PlaybackDebugInfo`, preferred subtitle language auto-selection, and `SelectSubtitleTrack(null)`.
- **Codec & Data Layer Tests (`DeviceCodecCapabilityResolverTest`, `PlaybackRepositoryImplTest`,
  `PlaybackPreferencesRepositoryTest`, `VideoQueueRepositoryTest`):** Verify normalized MIME
  mapping (`h265` → `video/hevc`, `ec-3` → `audio/eac3`, `dca` → `audio/vnd.dts`, etc.),
  device-capability filtering & ranking, **AAC default fallback** when higher codecs are
  unsupported, Direct Play vs. Transcode URL selection (`StreamSource`), tunneling error
  fallback, and DataStore preferences round-trips with MockK (no annotations, no `relaxed = true`).
- **Compose UI (`PlaybackScreenTest`, `VideoDetailsScreenTest` & `@Preview`):** Verify 3-zone
  HUD rendering, episode `"${seriesName}\n${title}"` formatting, focusable Holo Blue
  (`#FF0099CC`) scrubber, compact CC picker with `"Off"` + human-readable labels, compact
  Audio picker + focus return on select/Back, persistent top-left `PlaybackDebugInfo` overlay
  when HUD is hidden, `Error` + `Retry` state, and `VideoDetailsScreen` hero
  `MediaInfographicBadgeRow` + `Resume (<time>)` button / focused-episode resume indicator
  rendering; verify all `Devices.TV_1080p` previews.
- **Manual / Device Smoke:** Verify on an Android TV emulator/device: authenticated Emby/Jellyfin
  playback, Direct Play with multi-track AAC fallback vs. Transcode fallback, SRT/ASS/PGS
  subtitle rendering over `ContentFrame`, D-pad scrubber & media remote keys, `onStop()`/`onStart()`
  home-button decoder release & resume, Back-button progress persistence, debug overlay toggle
  while HUD auto-hides, and multi-item queue `Previous`/`Next` playback.
