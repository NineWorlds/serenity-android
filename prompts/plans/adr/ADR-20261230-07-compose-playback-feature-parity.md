# ADR-20261230-07-compose-playback-feature-parity

> Companion ADRs: ADR-20261228-03 (strangler-fig vertical slices), ADR-20261228-04
> (ViewModel-as-Presenter), ADR-20261228-05 (repositories + Result), ADR-20261228-06
> (Navigation3 across activities — player remains its own Activity shell).
> Reference baseline: legacy `ExoplayerVideoActivity.kt` and `VideoKeyCodeHandlerDelegate.kt`
> as of commit `b2bff262^`.

## Status
Proposed

## Context
During `SPEC-004` Phase 3 (commit `b2bff262`), the playback MVI layer (`PlaybackContract`,
`PlaybackViewModel`, `PlaybackScreen`) was introduced and the legacy player
(`ExoplayerVideoActivity`, `ExoplayerPresenter`, `SerenityPlayerListener`,
`VideoKeyCodeHandlerDelegate`) was purged. However, `PlaybackComposeActivity` was never
created and `VideoPlayerIntentUtils.launchInternalPlayer` was left as a no-op.

A follow-up wiring pass (2026-12-30) created `PlaybackComposeActivity`, registered it in
`AndroidManifest.xml`, exposed `playbackRepository` and `videoQueue` in `ServiceLocator`,
and restored the launch intent in `VideoPlayerIntentUtils`. While core playback now compiles
and launches, a diff against `b2bff262^:ExoplayerVideoActivity.kt` shows significant
functional regressions that the original migration was supposed to preserve.

## Analysis Findings
| Metric | Value |
|--------|-------|
| File(s) | `PlaybackComposeActivity.kt`, `PlaybackScreen.kt`, `PlaybackViewModel.kt`, `PlaybackContract.kt`, `ServiceLocator.kt` |
| Signals | Default `ExoPlayer.Builder(this)` without injected OkHttp `DataSource.Factory`; no `AudioAttributes` / offload / tunneling / decoder fallback; no `onPlayerError` forwarding; no TV remote key handler or Back-press stop reporting; no periodic server progress sync; no `FLAG_KEEP_SCREEN_ON`; no queue advancement on `STATE_ENDED`; no "Off" option in subtitle modal; `AndroidView(PlayerView)` instead of Compose `PlayerSurface` |

**Key issues:** streams requiring OkHttp auth/headers or device-specific audio handling can
fail silently or crash playback; TV remotes cannot control playback or toggle the HUD
reliably; pressing Back drops watch progress; queued videos stop after the first item.

## Extractions (prioritized)
| # | Title | Dep. Category | Priority | Why This Order |
|---|-------|---------------|----------|----------------|
| 1 | Authenticated Media3 `DataSource.Factory`, Audio Config & Error Handling | Boundary / Player | P1 | Playback can fail outright on real servers/TV hardware without OkHttp, audio focus/offload, and `onPlayerError` |
| 2 | TV Remote Key Handling, Back-Press Stop Reporting & Wake Lock | Activity / UX | P1 | Restores 10-foot remote usability and prevents losing watch progress on Back |
| 3 | Periodic Server Progress Sync & Queue Advancement | State / Repository | P1 | Restores watch-history accuracy and multi-item queue playback |
| 4 | Subtitle "Off" Option & Preferred Language Application | UI / Preferences | P2 | Completes the PRD §4.3 subtitle contract already modeled in `PlaybackViewModel` |
| 5 | Replace `AndroidView(PlayerView)` with Media3 Compose `PlayerSurface` | UI / Compose | P2 | Aligns `PlaybackScreen` with `leanback-to-compose-tv-migration` and removes legacy View interop |

## Extraction Details

### 1. Authenticated `DataSource.Factory`, Audio Config & Error Handling (P1)
- Resolve the Toothpick-bound OkHttp `DataSource.Factory` via `ServiceLocator` and pass it
  to `ExoPlayer`'s `MediaSource.Factory` (`DefaultMediaSourceFactory(dataSourceFactory)` or
  `ProgressiveMediaSource.Factory`) so authenticated Emby/Jellyfin streams and custom TLS/header
  configuration work identically to legacy playback.
- Configure `AudioAttributes` (`USAGE_MEDIA`, `CONTENT_TYPE_MOVIE`, `handleAudioFocus = true`),
  audio offload / tunneling preferences, and preferred audio MIME types when building
  `ExoPlayer`.
- Implement `Player.Listener.onPlayerError` in `PlaybackComposeActivity`:
  - Attempt the legacy fallback path for `ERROR_CODE_AUDIO_TRACK_INIT_FAILED` / decoder init
    failures where applicable.
  - Forward unrecoverable errors to `PlaybackViewModel` via a new `PlaybackIntent.PlaybackError`
    so `PlaybackState.Error` and the Retry flow actually trigger for player failures (not just
    `startPlaying` repository failures).

### 2. TV Remote Key Handling, Back-Press Stop Reporting & Wake Lock (P1)
- Set `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` on `PlaybackComposeActivity` while
  playing (clearing it when paused/stopped) so Android TV screensavers do not interrupt playback.
- Intercept Back navigation (`OnBackPressedDispatcher`) to dispatch
  `PlaybackIntent.StopPlayback` so `stopPlaying` and final `updatePlaybackPosition` are sent
  before `PlaybackEffect.PlaybackEnded` finishes the Activity.
- Map hardware TV remote keys (`KEYCODE_MEDIA_PLAY_PAUSE`, `KEYCODE_MEDIA_PLAY`,
  `KEYCODE_MEDIA_PAUSE`, `KEYCODE_MEDIA_FAST_FORWARD`, `KEYCODE_MEDIA_REWIND`,
  `KEYCODE_MEDIA_STOP`, `KEYCODE_INFO` / `KEYCODE_DPAD_CENTER` when HUD is hidden) to
  existing `PlaybackIntent` actions (`TogglePlayPause`, `SeekBy`, `StopPlayback`, `ToggleHud`).
  Preserve the 10s rewind / 30s fast-forward deltas documented in `slice_playbook.md`.

### 3. Periodic Server Progress Sync & Queue Advancement (P1)
- Extend `PlaybackViewModel` so periodic position updates (throttled to a server-friendly
  interval, e.g. every 10–30s, or driven by a dedicated `ReportProgress` intent) update
  `video.resumeOffset` and call `playbackRepository.updatePlaybackPosition(...)`, matching
  legacy `ProgressRunnable`.
- Ensure `stopPlayback()` updates `video.resumeOffset` from `current.currentPosition` before
  calling `updatePlaybackPosition(...)` so the server records the true stop position.
- On `Player.STATE_ENDED`: report completion (`StopPlayback` / watched status) and check
  `videoQueue.poll()` for the next queued video. If another item exists, prepare and play it;
  otherwise emit `PlaybackEffect.PlaybackEnded` and finish.

### 4. Subtitle "Off" Option & Preferred Language Application (P2)
- Update `TrackSelectionModal` in `PlaybackScreen.kt` (when rendering subtitle tracks) to
  include an explicit `"Off"` item that dispatches `PlaybackIntent.SelectSubtitleTrack(null)`.
- Read the user's preferred subtitle language from `PreferencesRepository` and apply it via
  `PlaybackViewModel` / `TrackSelectionParameters` when tracks are reported in `UpdateTracks`.

### 5. Native Media3 Compose `PlayerSurface` Migration (P2)
- Add `androidx.media3:media3-ui-compose` (if not already in `libs.versions.toml`) and replace
  the `AndroidView { PlayerView(context) }` block in `PlaybackScreen.kt` with Media3's
  `PlayerSurface(player = player, surfaceType = SURFACE_TYPE_SURFACE_VIEW, ...)`.
- Remove the `androidx.media3.ui.PlayerView` and `androidx.compose.ui.viewinterop.AndroidView`
  imports from `PlaybackScreen.kt`.

## Mandatory Skills & Skill Consideration
- **Mandatory — `tdd`**: All `PlaybackViewModel` additions (`PlaybackError`, throttled progress
  sync, `resumeOffset` persistence, preferred subtitle selection) are driven RED→GREEN in
  pure-JVM `PlaybackContractTest` first.
- **Mandatory — `testing-mockk`**: Pure-JVM contract tests with MockK (no annotations, no
  `relaxed = true`), `TestScope` / `backgroundScope`, AssertK, and Turbine.
- **Mandatory — `leanback-to-compose-tv-migration`**: Governs Extraction 5 (`PlayerSurface`,
  TV focus management, 10-foot HUD behavior).
- **Mandatory — `code-reviewer`**: Pre-merge gate verifying player lifecycle, coroutine
  cancellation on `lifecycleScope`, and zero Android imports in pure logic.
- **Situational — `framework-toothpick`**: Resolving `DataSource.Factory` via `ServiceLocator`
  from the existing Toothpick `APPLICATION_SCOPE`.

## Consequences
**Enables:**
- Full parity with legacy `ExoplayerVideoActivity` on real Emby/Jellyfin servers and Android TV
  hardware.
- Accurate watch-history and resume-offset sync on both normal completion and Back-button exit.
- Multi-episode / queued playback without dropping back to the details screen.
- Pure Compose playback surface without legacy `PlayerView` interop.

**Risks:**
- `media3-ui-compose` API surface may vary by Media3 version — verify exact artifact version
  matching `libs.androidx.media3.exoplayer` before Extraction 5.
- Intercepting Back to call `StopPlayback` introduces an async network call before `finish()` —
  mitigate with a short timeout or `NonCancellable` / fire-and-finish guard so a slow or
  unreachable server never traps the user on the playback screen.

## Alternatives Considered
- *Leave `PlaybackComposeActivity` at minimal wiring and ship without parity* — rejected:
  breaks authenticated streams, drops watch progress on Back, and breaks TV remote controls on
  physical Android TV devices.
- *Restore legacy `ExoplayerVideoActivity.kt` from git history* — rejected: reintroduces Moxy
  (`ExoplayerPresenter`), XML player layouts, `ShadowSubtitleView`, and EventBus coupling that
  `SPEC-004` intentionally purged.
- *Keep `AndroidView(PlayerView)` permanently with `useController = true`* — rejected:
  reintroduces legacy View-based controller chrome and violates the Compose TV migration
  standard (`leanback-to-compose-tv-migration`).

## Testing Strategy
- **Pure JVM (`PlaybackContractTest`):** Test `PlaybackError` → `PlaybackState.Error` + retry,
  periodic progress reporting and `resumeOffset` updates on stop, preferred subtitle language
  auto-selection, and `SelectSubtitleTrack(null)`.
- **Compose UI (`PlaybackScreenTest`):** Verify the subtitle modal renders and dispatches
  `"Off"` (`SelectSubtitleTrack(null)`), and verify `PlaybackScreen` renders `Error` + `Retry`
  and `Playing` states cleanly.
- **Manual / Device Smoke:** Verify on an Android TV emulator/device: authenticated Emby/Jellyfin
  playback, D-pad/media remote keys, Back-button progress persistence, subtitle toggling, and
  multi-item queue playback.
