# [SPEC] SPEC-004: Media3 Compose ContentFrame + SubtitleView & Legacy 3-Zone HUD Parity

> **TDD Spec — Activate TDD Skill**
> Activate `tdd`, `testing-mockk`, and `leanback-to-compose-tv-migration` before executing any phase.
> All behavior phases follow strict vertical RED→GREEN→REFACTOR. Horizontal slicing is prohibited.

## Goal
- Add `androidx.media3:media3-ui-compose` (`1.11.1`) and replace `AndroidView(PlayerView)` in `PlaybackScreen` with Media3's `ContentFrame` (`ContentScale.Fit` + black shutter) plus a thin overlaid `AndroidView(SubtitleView)` fed by `onCues` (preserving SRT/ASS/PGS/VobSub and `CaptioningManager` parity — never keeping `AndroidView(PlayerView)` with `useController = true` or restoring `exo_player_control_view.xml`).
- Wrap `PlaybackScreen` in `TvTheme` and enforce pure `Color.Black` on `PlaybackScreen`'s root container (across `Loading`, `Playing`, and `Error`) and `PlaybackComposeActivity`'s window background so letterbox/pillarbox bars are always black, never white.
- Rebuild the legacy 3-zone `exo_player_control_view.xml` HUD in Compose TV: top title/summary bar (with overscan padding and `"${seriesName}\n${title}"` for episodes), center 5-icon transport row (`Previous`, `Rewind`, `Play/Pause`, `Fast Forward`, `Next`), bottom inline time row with a **focusable Holo Blue (`#FF0099CC`) D-pad scrubber** replacing `Color.Red`, and bottom-right `[Debug] [CC] [Audio]` icon buttons opening compact direct bottom-right/side track pickers with focus return on select/`Back`.
- Render the mid-playback `isBuffering` spinner and persistent top-left `#80000000` `PlaybackDebugInfo` overlay independent of HUD auto-hide.

## Context
- **Current State:** `PlaybackScreen` uses `AndroidView(PlayerView)`, is not wrapped in `TvTheme` in `PlaybackComposeActivity` (causing white letterbox bars on widescreen movies), renders a `Color.Red` non-focusable progress bar, uses bottom pill buttons + a heavy centered modal instead of the 3-zone layout and compact pickers, and omits both `isBuffering` and `PlaybackDebugInfo` overlays.
- **ADR:** `prompts/plans/adr/ADR-20261230-07-compose-playback-feature-parity.md` (Extraction 4 — authoritative source of truth).
- **Prerequisite:** `SPEC-003` complete (`PlaybackViewModel` exposes `surfaceHandle`, `isBuffering`, `debugInfo`, `hasNext`/`hasPrevious`, and track state).
- **Constraints:**
  - Use `androidx.tv.material3` (never mix `androidx.compose.material3`).
  - All `@Preview` composables must use `device = Devices.TV_1080p` and DI-free `PreviewVideoContentInfo`.
  - MockK without annotations (`mockk<T>()`, never `relaxed = true`), AssertK, `TestScope`, Robolectric Compose UI testing (`createComposeRule()`).
  - Strict vertical TDD: one RED → minimal GREEN → REFACTOR, repeat.
- **Files:**
  - `gradle/libs.versions.toml` (MODIFIED — add `androidx-media3-ui-compose`)
  - `serenity-app/build.gradle.kts` (MODIFIED — add `libs.androidx.media3.ui.compose`)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackScreen.kt` (MODIFIED)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackComposeActivity.kt` (MODIFIED — `TvTheme` + black window background + pass `surfaceHandle`)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/activity/playback/PlaybackScreenTest.kt` (MODIFIED)

## Standards Compliance
- [ ] **Architecture**: `PlaybackScreen` consumes `PlaybackSurfaceHandle` / `Media3PlayerProvider` only for `ContentFrame` + `SubtitleView`; zero business logic in composables.
- [ ] **UI / TV**: `androidx.tv.material3`, overscan padding, `Color.Black` letterbox background, Holo Blue (`#FF0099CC`) scrubber, `Devices.TV_1080p` populated previews.
- [ ] **Testing**: Compose UI tests (`PlaybackScreenTest`), MockK (no annotations, no `relaxed = true`), `clearAllMocks()` in `@After`.
- [ ] **TDD Skill**: Activated before execution; strict vertical RED→GREEN→REFACTOR throughout.
- [ ] **Memory**: `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` updated.

## Impact Surface
- **Dependencies:** `androidx.media3:media3-ui-compose:1.11.1`, `androidx.media3.ui.SubtitleView`, `TvTheme`, `TvLoadingIndicator`, `PlaybackContract`.
- **Consumers:** `PlaybackComposeActivity`, `PlaybackScreenTest`.
- **Test Suites at Risk:** `PlaybackScreenTest`.

## Risk & Rollback
- **Potential Risks:** Focus traversal between the center transport row, focusable Holo Blue scrubber, and bottom-right icon row could lose focus on D-pad presses if focus requesters are not wired cleanly.
- **Rollback Strategy:** `git revert` the spec commit; `PlaybackViewModel` and `PlaybackController` from Specs 1–3 are unaffected.

## TDD Behavior Inventory

| # | Behavior | Phase | Test Class |
|---|----------|-------|------------|
| 1 | `PlaybackScreen` enforces pure `Color.Black` background across `Loading`, `Playing`, and `Error` states and formats TV episode titles as `"${seriesName}\n${title}"` | Phase 2 | `PlaybackScreenTest` |
| 2 | 3-zone HUD renders top info bar, center 5-icon transport row (`Previous`, `Rewind`, `Play/Pause`, `Fast Forward`, `Next` with enablement), and bottom-right `[Debug] [CC] [Audio]` icons (replacing `AndroidView(PlayerView)` with `useController = true` and `exo_player_control_view.xml`) | Phase 3 | `PlaybackScreenTest` |
| 3 | Focusable Holo Blue (`#FF0099CC`) D-pad scrubber replaces `Color.Red` and dispatches `SeekBackward` / `SeekForward` on `DPAD_LEFT` / `DPAD_RIGHT` | Phase 4 | `PlaybackScreenTest` |
| 4 | Compact direct CC picker (with `"Off"` dispatching `SelectSubtitleTrack(null)`) and Audio picker close immediately on Selecting a track and return focus; Pressing `Back` dismisses without changes and returns focus to the triggering button | Phase 5 | `PlaybackScreenTest` |
| 5 | Persistent top-left `#80000000` `PlaybackDebugInfo` overlay remains visible when `isDebugViewVisible == true` even while `isHudVisible == false`; centered buffering spinner renders when `isBuffering == true` | Phase 6 | `PlaybackScreenTest` |
| 6 | Wire `media3-ui-compose` `ContentFrame` + `AndroidView(SubtitleView)` + `TvTheme` + black window background in `PlaybackComposeActivity` and remove `PlayerView` | Phase 7 | Regression suite |

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Update `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` to register SPEC-004.
- [ ] Task 1.2: Verify `media3Version = "1.11.1"` in `gradle/libs.versions.toml` and confirm `androidx.media3:media3-ui-compose` resolves.
- [ ] Task 1.3: Review existing `PlaybackScreenTest.kt` test tags and assertions.
- [ ] Task 1.4: Confirm `holo_color` (`#FF0099CC`) in `res/values/legacy_colors.xml` and overscan dimens in `res/values/`.
- [ ] Task 1.5: Run baseline test suite (`:serenity-app:testDebugUnitTest`) and record passing count in `memory/phase_manifest.yml`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest
```
Expected: baseline suite passes.

### [WAIT FOR APPROVAL]

---

## Phase 2: Tracer Bullet — Pure Black Background & Episode Title Formatting

### Context
Eliminate white letterbox/pillarbox bars across all player states and restore `"${seriesName}\n${title}"` formatting for TV episodes in the top HUD bar.

### Tasks
- [ ] Task 2.1: **RED** — Add test in `PlaybackScreenTest`: `PlaybackScreen` renders a root container with `testTag("playback_root_black_bg")` in `Loading`, `Playing`, and `Error` states, and formats a TV episode (`seriesName = "The Expanse"`, `videoTitle = "Dulcinea"`) as `"The Expanse\nDulcinea"` in the top info bar. Verify failure.
- [ ] Task 2.2: **GREEN** — Set `Color.Black` background on `PlaybackScreen`'s root `Box`/`Surface` across all states and format the top info bar title as `if (seriesName != null) "$seriesName\n$title" else title`. Verify pass.
- [ ] Task 2.3: **REFACTOR** — Extract `formatPlaybackTitle(video: VideoContentInfo): String` helper.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.playback.PlaybackScreenTest*"
```
Expected: tracer bullet tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 3: Legacy 3-Zone HUD Structure (Top Info, Center 5-Icon Transport, Bottom-Right Controls)

### Context
Replace the bottom pill buttons with the 3-zone Compose TV layout matching legacy `exo_player_control_view.xml` — without keeping `AndroidView(PlayerView)` with `useController = true` or restoring `exo_player_control_view.xml`.

### Tasks
- [ ] Task 3.1: **RED** — Add test in `PlaybackScreenTest`: when `isHudVisible == true`, center transport row displays 5 icon buttons (`previous_button`, `seek_back_button`, `play_pause_button`, `seek_forward_button`, `next_button`) with `previous_button`/`next_button` enabled according to `hasPrevious`/`hasNext` and dispatching `Previous`/`SeekBackward`/`TogglePlayPause`/`SeekForward`/`Next`. Verify failure.
- [ ] Task 3.2: **GREEN** — Implement the top info bar (`#80000000` with overscan padding, 24sp bold title + 3-line summary) and centered 5-icon transport row in `PlaybackScreen.kt`. Verify pass.
- [ ] Task 3.3: **RED** — Add test in `PlaybackScreenTest`: bottom-right icon row renders `debug_toggle_button`, `subtitle_track_button` (CC), and `audio_track_button` (Audio), dispatching `ToggleDebugView`, `ShowSubtitleTrackDialog(true)`, and `ShowAudioTrackDialog(true)`. Verify failure.
- [ ] Task 3.4: **GREEN** — Implement the bottom-right `[Debug] [CC] [Audio]` icon row below the time bar in `PlaybackScreen.kt`. Verify pass.
- [ ] Task 3.5: **REFACTOR** — Extract reusable `PlaybackIconButton` composable with consistent TV focus scale/ring styling.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.playback.PlaybackScreenTest*"
```
Expected: all 3-zone HUD tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 4: Focusable Holo Blue (`#FF0099CC`) D-Pad Scrubber Bar

### Context
Replace the non-focusable `Color.Red` progress bar with a D-pad focusable Holo Blue (`#FF0099CC`) scrubber between the center transport row and `[Debug | CC | Audio]`.

### Tasks
- [ ] Task 4.1: **RED** — Add test in `PlaybackScreenTest`: the scrubber (`testTag("playback_scrubber")`) is focusable, uses Holo Blue (`#FF0099CC`) rather than `Color.Red`, and dispatches `PlaybackIntent.SeekBackward` on `KEYCODE_DPAD_LEFT` and `PlaybackIntent.SeekForward` on `KEYCODE_DPAD_RIGHT`. Verify failure.
- [ ] Task 4.2: **GREEN** — Implement `PlaybackScrubberBar` in `PlaybackScreen.kt` with Holo Blue (`Color(0xFF0099CC)` / `colorResource(R.color.holo_color)`), focusable thumb/ring, and `onPreviewKeyEvent` handling `DPAD_LEFT`/`DPAD_RIGHT`. Verify pass.
- [ ] Task 4.3: **REFACTOR** — Wire inline `[position] — [PlaybackScrubberBar] — [duration]` row cleanly inside the bottom bar with overscan padding.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.playback.PlaybackScreenTest*"
```
Expected: all scrubber tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 5: Compact Direct CC & Audio Track Pickers with Focus Return

### Context
Replace the heavy centered modal with compact bottom-right/side anchored CC and Audio pickers that close immediately on selection or `Back` and restore focus to the triggering button.

### Tasks
- [ ] Task 5.1: **RED** — Add test in `PlaybackScreenTest`: when `isSubtitleTrackDialogVisible == true`, compact CC picker displays `"Off"` (`testTag("track_item_off")`) plus subtitle tracks; Selecting `"Off"` dispatches `SelectSubtitleTrack(null)` and Selecting a track dispatches `SelectSubtitleTrack(track)`. Verify failure.
- [ ] Task 5.2: **GREEN** — Implement compact bottom-right/side `CompactTrackPicker` for CC subtitles (with `"Off"` and checkmark on active track) and Audio tracks. Verify pass.
- [ ] Task 5.3: **RED** — Add test in `PlaybackScreenTest`: when `isAudioTrackDialogVisible == true`, compact Audio picker displays available audio tracks with active checkmark; Selecting an audio track dispatches `SelectAudioTrack(track)`; Pressing `Back` dispatches `ShowAudioTrackDialog(false)` / `ShowSubtitleTrackDialog(false)` without changing selection and returns focus to the triggering button. Verify failure.
- [ ] Task 5.4: **GREEN** — Wire `Back` key dismissal and `FocusRequester` return to `subtitleButtonFocusRequester` / `audioButtonFocusRequester` when pickers close. Verify pass.
- [ ] Task 5.5: **REFACTOR** — Remove the old centered `TrackSelectionModal` once `CompactTrackPicker` replaces it.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.playback.PlaybackScreenTest*"
```
Expected: all CC and Audio picker tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 6: Persistent Top-Left `PlaybackDebugInfo` Overlay & Mid-Playback Buffering Spinner

### Context
Render `PlaybackDebugInfo` in a top-left `#80000000` overlay independent of HUD auto-hide, and show a centered `TvLoadingIndicator` when `isBuffering == true`.

### Tasks
- [ ] Task 6.1: **RED** — Add test in `PlaybackScreenTest`: when `isDebugViewVisible == true` and `isHudVisible == false`, the top-left `PlaybackDebugInfo` overlay (`testTag("playback_debug_overlay")`) remains visible showing Direct Play/Transcoding, original codecs, bitrate, active codec/resolution, and dropped frames. Verify failure.
- [ ] Task 6.2: **GREEN** — Implement `PlaybackDebugOverlay` outside `AnimatedVisibility(state.isHudVisible)` at `Alignment.TopStart` with `#80000000` background, `16dp` margin, `8dp` padding, and `12sp` white text. Verify pass.
- [ ] Task 6.3: **RED** — Add test in `PlaybackScreenTest`: when `isBuffering == true` in `PlaybackState.Playing`, `testTag("playback_buffering_indicator")` is displayed centered over the video. Verify failure.
- [ ] Task 6.4: **GREEN** — Render centered `TvLoadingIndicator` when `state.isBuffering` is `true`. Verify pass.
- [ ] Task 6.5: **REFACTOR** — Add populated `Devices.TV_1080p` `@Preview` functions for 3-zone Playing HUD, Audio/CC Compact Picker, Persistent Debug Overlay, Buffering, Error, and Loading states.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.playback.PlaybackScreenTest*"
```
Expected: all debug overlay and buffering tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 7: Wiring & Integration — `ContentFrame`, `SubtitleView`, `TvTheme` & Black Window

### Context
Add `androidx.media3:media3-ui-compose:1.11.1`, swap `AndroidView(PlayerView)` for `ContentFrame` + overlaid `AndroidView(SubtitleView)`, wrap `PlaybackScreen` in `TvTheme` with a black Activity window background, and delete `PlayerView` imports. This phase is GREEN-only.

### Tasks
- [ ] Task 7.1: **GREEN** — Run `:serenity-app:testDebugUnitTest` baseline before dependency and surface swap.
- [ ] Task 7.2: **GREEN** — Add `androidx-media3-ui-compose` (`version.ref = "media3Version"`) to `gradle/libs.versions.toml` and `serenity-app/build.gradle.kts`.
- [ ] Task 7.3: **GREEN** — Replace `AndroidView(PlayerView)` in `PlaybackScreen.kt` with `ContentFrame(player = player, contentScale = ContentScale.Fit, ...)` + overlaid `AndroidView { SubtitleView(context) }` wired via `DisposableEffect(player)` attaching `Player.Listener.onCues` → `subtitleView.setCues(cueGroup.cues)` (clearing cues on `onDispose` or when `player == null`), collecting `Player` from `(surfaceHandle as? Media3PlayerProvider)?.player`. Remove `androidx.media3.ui.PlayerView` import.
- [ ] Task 7.4: **GREEN** — Wrap `PlaybackScreen` in `TvTheme` inside `PlaybackComposeActivity.kt`, pass `viewModel.surfaceHandle`, and set `window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest :serenity-app:assembleDebug
```
Expected: all tests and debug APK build pass; zero `PlayerView` references remain in `PlaybackScreen.kt`.

### [WAIT FOR APPROVAL]

---

## Phase 8: Documentation & Architecture Update

### Tasks
- [ ] Task 8.1: Update `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` with SPEC-004 completion notes and preview verification results.

### Verification
Confirm `memory/phase_manifest.yml` reflects Phases 1–8 completion.

### [WAIT FOR APPROVAL]

---

## Phase 9: Final Verification & Coverage

### Tasks
- [ ] Task 9.1: Run `./gradlew spotlessApply`.
- [ ] Task 9.2: Run `./gradlew :serenity-app:testDebugUnitTest :serenity-app:lintDebug :serenity-app:assembleDebug`.
- [ ] Task 9.3: Visually verify `PlaybackScreen` `@Preview` renders (`Devices.TV_1080p`) via Compose Preview tool.

### Verification
```bash
./gradlew spotlessApply :serenity-app:testDebugUnitTest :serenity-app:lintDebug :serenity-app:assembleDebug
```
Expected: zero lint errors in changed lines, all tests pass, APK builds cleanly.

### [WAIT FOR APPROVAL]
