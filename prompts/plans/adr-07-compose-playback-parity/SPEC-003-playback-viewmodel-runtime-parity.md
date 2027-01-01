# [SPEC] SPEC-003: PlaybackViewModel & Runtime Parity (Lifecycle, Sync, Remote Keys, Queue & Subtitles)

> **TDD Spec — Activate TDD Skill**
> Activate `tdd` and `testing-mockk` before executing any phase.
> All behavior phases follow strict vertical RED→GREEN→REFACTOR. Horizontal slicing is prohibited.

## Goal
- Refactor `PlaybackViewModel` to drive `PlaybackController`, `PlaybackRepository.resolveStreamUrl`, `VideoQueueRepository`, and `PlaybackPreferencesRepository` directly (removing imperative round-trip effects `SeekPlayerTo`, `SetPlayerPlayWhenReady`, `ApplyTrackSelection`).
- Fix `Play` (`autoResume = false`, `initialPosition == 0L`) vs. `Resume` (`autoResume = true` → `video.resumeOffset`) so **Play** never silently resumes from `video.resumeOffset` (keeping `VideoDetailsScreen`'s direct Play/Resume buttons instead of a clumsy blocking Resume/Restart dialog).
- Implement `onStop()` (`OnBackgrounded`) hardware decoder release + `onStart()` (`OnForegrounded`) resume without duplicating `startPlaying` session calls, `FLAG_KEEP_SCREEN_ON` while playing, 10s periodic server progress sync (90% watched threshold), Back-press stop sync with `NonCancellable` timeout guard, full TV/gamepad/keyboard key mapping (configurable seek deltas + `0`–`9` percentage jump), queue `Previous` (`> 5s` restart vs. `<= 5s` history pop) / `Next` / `STATE_ENDED` advancement, and preferred subtitle auto-selection + human-readable track naming.

## Context
- **Current State:** `PlaybackViewModel` emits imperative effects to `PlaybackComposeActivity`, overrides `initialPosition == 0L` with `video.resumeOffset`, has no `onStop()` decoder release, no periodic server progress sync, no Back-press stop reporting, no queue advancement on `STATE_ENDED`, no `PlaybackError` handling, no `isBuffering` / `PlaybackDebugInfo` state, and no preferred subtitle language auto-selection or human-readable track naming.
- **ADR:** `prompts/plans/adr/ADR-20261230-07-compose-playback-feature-parity.md` (Extractions 2, 3, and 5 — authoritative source of truth).
- **Prerequisite:** `SPEC-002` complete (`PlaybackController`, `PlaybackPreferencesRepository`, `VideoQueueRepository`, and relocated `PlaybackComposeActivity` in place).
- **Constraints:**
  - `PlaybackViewModel` must stay 100% pure Kotlin (zero `android.*` or `androidx.media3.*` imports).
  - MockK without annotations (`mockk<T>()`, never `relaxed = true`), AssertK, Turbine, `runTest(UnconfinedTestDispatcher())`, `TestScope`, `clearAllMocks()` + `Toothpick.reset()` in `@After`.
  - Strict vertical TDD: one RED → minimal GREEN → REFACTOR, repeat.
- **Files:**
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackContract.kt` (MODIFIED)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackViewModel.kt` (MODIFIED)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackComposeActivity.kt` (MODIFIED)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/activity/playback/PlaybackContractTest.kt` (MODIFIED)

## Standards Compliance
- [ ] **Architecture**: Pure Kotlin `PlaybackViewModel` (zero Android/Media3 imports), thin `PlaybackComposeActivity` event dispatcher.
- [ ] **Testing**: MockK (no annotations, no `relaxed = true`), `clearAllMocks()` + `Toothpick.reset()` in `@After`, `runTest`, `TestScope`, Turbine, AssertK.
- [ ] **TDD Skill**: Activated before execution; strict vertical RED→GREEN→REFACTOR throughout.
- [ ] **Memory**: `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` updated.

## Impact Surface
- **Dependencies:** `PlaybackController`, `PlaybackRepository`, `VideoQueueRepository`, `PlaybackPreferencesRepository`.
- **Consumers:** `PlaybackComposeActivity`, `PlaybackScreen`, `PlaybackContractTest`, `PlaybackScreenTest`.
- **Test Suites at Risk:** `PlaybackContractTest`, `PlaybackScreenTest`.

## Risk & Rollback
- **Potential Risks:** `onStop()` release + `onStart()` re-prepare could create duplicate server play sessions if `playSessionId` is cleared prematurely; slow servers on Back press could delay `finish()` if timeout guard is omitted.
- **Rollback Strategy:** `git revert` the spec commit; `PlaybackController` and repositories remain intact.

## TDD Behavior Inventory

| # | Behavior | Phase | Test Class |
|---|----------|-------|------------|
| 1 | `PlaybackViewModel` exposes `surfaceHandle` from `PlaybackController` and starts playback via `PlaybackRepository.resolveStreamUrl` + `PlaybackController.prepare` | Phase 2 | `PlaybackContractTest` |
| 2 | `PreparePlayback` with `autoResume = false` (`initialPosition == 0L`) starts at `0L` rather than `video.resumeOffset`; `autoResume = true` starts at `video.resumeOffset` | Phase 3 | `PlaybackContractTest` |
| 3 | `OnBackgrounded` (`onStop()`) saves position, reports progress/stop, and calls `playbackController.release()`; `OnForegrounded` (`onStart()`) re-prepares at saved position without duplicating `startPlaying` | Phase 3 | `PlaybackContractTest` |
| 4 | 10s periodic server progress sync updates `video.resumeOffset` + `updatePlaybackPosition` at `<= 90%` and calls `watched(videoId)` once past `90%` | Phase 4 | `PlaybackContractTest` |
| 5 | `StopPlayback` (on Back) updates `video.resumeOffset`, reports `stopPlaying` + `updatePlaybackPosition` with timeout guard, releases controller, and emits `PlaybackEnded` | Phase 4 | `PlaybackContractTest` |
| 6 | `PlaybackError` transitions to `PlaybackState.Error` and `Retry` re-resolves and re-prepares; `isBuffering` and `PlaybackDebugInfo` propagate into `PlaybackState.Playing` | Phase 4 | `PlaybackContractTest` |
| 7 | `Previous` (`> 5s` restarts at `0L`; `<= 5s` pops `VideoQueueRepository.previous()`), `Next`, and `STATE_ENDED` advance `VideoQueueRepository` or emit `PlaybackEnded` when empty | Phase 5 | `PlaybackContractTest` |
| 8 | Configurable `skipBackwardMs` / `skipForwardMs` deltas and `0`–`9` percentage jump (`SeekTo`) clamp and seek `PlaybackController` directly | Phase 5 | `PlaybackContractTest` |
| 9 | Human-readable subtitle naming (`Locale(lang).displayLanguage`) and preferred subtitle language auto-selection from `PlaybackPreferencesRepository`; `SelectSubtitleTrack(null)` disables text tracks | Phase 6 | `PlaybackContractTest` |
| 10 | Wire `PlaybackComposeActivity` (`FLAG_KEEP_SCREEN_ON`, `onStart`/`onStop`, `OnBackPressedDispatcher`, hardware remote/gamepad/keyboard keys, `RESULT_OK` + `"position"`) | Phase 7 | Regression suite |

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Update `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` to register SPEC-003.
- [ ] Task 1.2: Review existing `PlaybackContractTest.kt` to inventory tests that assert removed effects (`SeekPlayerTo`, `SetPlayerPlayWhenReady`, `ApplyTrackSelection`).
- [ ] Task 1.3: Confirm `PlaybackContract.kt` and `PlaybackViewModel.kt` paths in `activity/playback/`.
- [ ] Task 1.4: Verify `PlaybackController`, `VideoQueueRepository`, and `PlaybackPreferencesRepository` are available from SPEC-002.
- [ ] Task 1.5: Run baseline test suite (`:serenity-app:testDebugUnitTest`) and record passing count in `memory/phase_manifest.yml`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest
```
Expected: baseline suite passes.

### [WAIT FOR APPROVAL]

---

## Phase 2: Tracer Bullet — Direct `PlaybackController` Delegation

### Context
Wire `PlaybackViewModel` to `PlaybackController`, `VideoQueueRepository`, and `PlaybackPreferencesRepository`, exposing `surfaceHandle` and replacing imperative player effects with direct `PlaybackController` calls.

### Tasks
- [ ] Task 2.1: **RED** — Add test in `PlaybackContractTest`: `startFromQueue(autoResume = true)` polls `VideoQueueRepository`, resolves stream URL via `PlaybackRepository.resolveStreamUrl`, loads `hudAutoHideTimeout` from `PlaybackPreferencesRepository.hudAutoHideTimeout()`, calls `PlaybackController.prepare(streamSource.url, position)`, and exposes `playbackController.surfaceHandle`. Verify failure.
- [ ] Task 2.2: **GREEN** — Update `PlaybackContract` and `PlaybackViewModel` constructor (`PlaybackRepository`, `PlaybackController`, `VideoQueueRepository`, `PlaybackPreferencesRepository`) to load `hudAutoHideTimeout` from `PlaybackPreferencesRepository` and delegate `prepare`, `play`, `pause`, `seekTo`, and track selection directly to `PlaybackController`, removing `SeekPlayerTo`, `SetPlayerPlayWhenReady`, and `ApplyTrackSelection`. Verify pass.
- [ ] Task 2.3: **REFACTOR** — Update existing `PlaybackContractTest` assertions from removed effects to `verify { playbackController.seekTo(...) / play() / pause() / selectAudioTrack(...) / selectSubtitleTrack(...) }`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.playback.PlaybackContractTest*"
```
Expected: tracer bullet and migrated `PlaybackContractTest` tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 3: `Play` (`0L`) vs. `Resume` (`resumeOffset`) & `onStop()` / `onStart()` Decoder Lifecycle

### Context
Fix the `autoResume = false` offset bug (keeping `VideoDetailsScreen`'s direct Play/Resume buttons instead of a blocking dialog) and ensure `onStop()` releases Android TV hardware decoders while `onStart()` resumes without duplicating `startPlaying`.

### Tasks
- [ ] Task 3.1: **RED** — Add test: when `video.resumeOffset == 42_000` and `autoResume = false` (`initialPosition == 0L`), `PlaybackController.prepare` is called with `0L` (NOT `42_000L`); when `autoResume = true`, `PlaybackController.prepare` is called with `42_000L`. Verify failure.
- [ ] Task 3.2: **GREEN** — Fix `PlaybackViewModel.preparePlayback` to honor `autoResume` explicitly (`0L` when `autoResume = false`, `video.resumeOffset.toLong().coerceAtLeast(0L)` when `autoResume = true`). Verify pass.
- [ ] Task 3.3: **RED** — Add test: dispatching `PlaybackIntent.OnBackgrounded` (`onStop()`) saves `currentPosition`, reports progress/stop, and calls `playbackController.release()`; subsequent `PlaybackIntent.OnForegrounded` (`onStart()`) re-prepares at saved position and does NOT invoke `playbackRepository.startPlaying` a second time when `playSessionId` is already active. Verify failure.
- [ ] Task 3.4: **GREEN** — Implement `OnBackgrounded` and `OnForegrounded` in `PlaybackViewModel` preserving `playSessionId` across foreground resume. Verify pass.
- [ ] Task 3.5: **REFACTOR** — Ensure `onCleared()` cancels timers and calls `playbackController.release()`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.playback.PlaybackContractTest*"
```
Expected: all `Play`/`Resume` and `onStop()`/`onStart()` lifecycle tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 4: Periodic Progress Sync, Back-Press Stop Guard, Errors & Buffering/Debug State

### Context
Restore watch-history accuracy (10s periodic sync, 90% watched threshold, Back-press stop sync with timeout guard) and propagate `PlaybackError`, `isBuffering`, and `PlaybackDebugInfo` into `PlaybackState.Playing`.

### Tasks
- [ ] Task 4.1: **RED** — Add test using `TestScope` virtual time: while playing, every 10s `video.resumeOffset` is updated and `playbackRepository.updatePlaybackPosition` is called when progress `<= 90%`; once progress exceeds `90%`, `playbackRepository.watched(videoId)` is called. Verify failure.
- [ ] Task 4.2: **GREEN** — Implement the 10s periodic progress sync coroutine job in `PlaybackViewModel` (paused when `isPlaying == false` or backgrounded). Verify pass.
- [ ] Task 4.3: **RED** — Add test: `StopPlayback` updates `video.resumeOffset` from `currentPosition`, calls `stopPlaying` + `updatePlaybackPosition` inside a `NonCancellable` + 2s timeout guard, calls `playbackController.release()`, and emits `PlaybackEffect.PlaybackEnded` even if the server hangs. Verify failure.
- [ ] Task 4.4: **GREEN** — Implement guarded `stopPlayback()` in `PlaybackViewModel`. Verify pass.
- [ ] Task 4.5: **RED** — Add test: controller `errors` flow transitions state to `PlaybackState.Error` and `Retry` re-prepares; controller `isBuffering` and `debugInfo` flows update `PlaybackState.Playing.isBuffering` and `PlaybackState.Playing.debugInfo` (merged with `StreamSource.isTranscoding` and original codecs). Verify failure.
- [ ] Task 4.6: **GREEN** — Collect `playbackController.errors`, `isBuffering`, and `debugInfo` in `PlaybackViewModel`. Verify pass.
- [ ] Task 4.7: **REFACTOR** — Extract helper `mergeDebugInfo(snapshot, video, streamSource)` for clean state updates.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.playback.PlaybackContractTest*"
```
Expected: all progress sync, stop guard, error, buffering, and debug state tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 5: Queue Advancement (`Previous` / `Next` / `STATE_ENDED`) & Configurable Seek / Percentage Jump

### Context
Drive multi-item queue playback through `VideoQueueRepository` and support configurable seek deltas plus `0`–`9` percentage jumping.

### Tasks
- [ ] Task 5.1: **RED** — Add test: `PlaybackIntent.Previous` seeks to `0L` when `currentPosition > 5_000L`, and pops `VideoQueueRepository.previous()` to prepare the prior video when `currentPosition <= 5_000L`. Verify failure.
- [ ] Task 5.2: **GREEN** — Implement `PlaybackIntent.Previous` in `PlaybackViewModel`. Verify pass.
- [ ] Task 5.3: **RED** — Add test: on `STATE_ENDED` or `PlaybackIntent.Next`, `PlaybackViewModel` reports completion and polls `VideoQueueRepository` for the next item; if present, resolves stream URL and prepares it; if empty, emits `PlaybackEffect.PlaybackEnded`. Verify failure.
- [ ] Task 5.4: **GREEN** — Implement `PlaybackIntent.Next` and `STATE_ENDED` queue advancement in `PlaybackViewModel`, updating `hasNext` / `hasPrevious` in `PlaybackState.Playing`. Verify pass.
- [ ] Task 5.5: **RED** — Add test: `SeekBackward` / `SeekForward` use `PlaybackPreferencesRepository.skipBackwardMs()` / `skipForwardMs()` and `SeekToPercentage(digit)` (`0`–`9`) seeks to `0%`–`90%` of `duration`. Verify failure.
- [ ] Task 5.6: **GREEN** — Implement configurable seek deltas and `SeekToPercentage` in `PlaybackViewModel`. Verify pass.
- [ ] Task 5.7: **REFACTOR** — Clamp all seek targets consistently to `0L..maxDuration`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.playback.PlaybackContractTest*"
```
Expected: all queue and seek/jump tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 6: Human-Readable Subtitle Naming & Preferred Subtitle Auto-Selection

### Context
Complete PRD §4.3 subtitle parity by formatting missing track labels via `Locale(lang).displayLanguage` and auto-selecting the user's preferred subtitle language from `PlaybackPreferencesRepository`.

### Tasks
- [ ] Task 6.1: **RED** — Add test: `UpdateTracks` formats a subtitle track with blank `label` and `language = "es"` as `"Spanish"` (matching legacy `SubtitleTrackNameProvider`). Verify failure.
- [ ] Task 6.2: **GREEN** — Implement human-readable language display formatting in `PlaybackViewModel.updateTracks`. Verify pass.
- [ ] Task 6.3: **RED** — Add test: when `PlaybackPreferencesRepository.isAutomaticSubtitleSelectionEnabled()` is `true` and `preferredSubtitleLanguage()` is `"en"`, `UpdateTracks` auto-selects the matching `"en"` subtitle track and calls `playbackController.selectSubtitleTrack(matched)`; when `"Off"` (`SelectSubtitleTrack(null)`) is selected, `playbackController.selectSubtitleTrack(null)` disables text tracks. Verify failure.
- [ ] Task 6.4: **GREEN** — Implement preferred subtitle auto-selection on initial track discovery in `PlaybackViewModel`. Verify pass.
- [ ] Task 6.5: **REFACTOR** — Guard auto-selection so it runs once per prepared video and does not override a manual user selection.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.playback.PlaybackContractTest*"
```
Expected: all subtitle naming and auto-selection tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 7: Wiring & Integration — `PlaybackComposeActivity` Runtime Callbacks

### Context
Wire `PlaybackComposeActivity` to dispatch lifecycle (`onStart`/`onStop`), `FLAG_KEEP_SCREEN_ON`, `OnBackPressedDispatcher`, hardware TV/gamepad/keyboard keys, and `RESULT_OK` + `"position"` exit result. This phase is GREEN-only.

### Tasks
- [ ] Task 7.1: **GREEN** — Run `:serenity-app:testDebugUnitTest` baseline before modifying `PlaybackComposeActivity`.
- [ ] Task 7.2: **GREEN** — Wire `onStart()` → `OnForegrounded`, `onStop()` → `OnBackgrounded`, and `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON` toggled by `PlaybackState.Playing.isPlaying`.
- [ ] Task 7.3: **GREEN** — Wire `OnBackPressedDispatcher` layered handling (close track picker → hide HUD → `StopPlayback`) and `setResult(Activity.RESULT_OK, Intent().putExtra("position", ...))` on `PlaybackEffect.PlaybackEnded`.
- [ ] Task 7.4: **GREEN** — Wire hardware TV remote, gamepad, and keyboard keys (`MEDIA_PLAY_PAUSE`, `MEDIA_PLAY`, `MEDIA_PAUSE`, `SPACE`, `P`, `BUTTON_A`, `MEDIA_REWIND`, `MEDIA_FAST_FORWARD`, `MEDIA_NEXT`, `MEDIA_PREVIOUS`, `MEDIA_STOP`, `0`–`9`, `INFO`, `I`, `MENU`, `BUTTON_Y`, `DPAD_CENTER`) to `PlaybackIntent`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest :serenity-app:assembleDebug
```
Expected: all unit tests and APK build pass.

### [WAIT FOR APPROVAL]

---

## Phase 8: Documentation & Architecture Update

### Tasks
- [ ] Task 8.1: Update `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` with SPEC-003 completion notes.

### Verification
Confirm `memory/phase_manifest.yml` reflects Phases 1–8 completion.

### [WAIT FOR APPROVAL]

---

## Phase 9: Final Verification & Coverage

### Tasks
- [ ] Task 9.1: Run `./gradlew spotlessApply`.
- [ ] Task 9.2: Run `./gradlew :serenity-app:testDebugUnitTest :serenity-app:lintDebug :serenity-app:assembleDebug`.
- [ ] Task 9.3: Confirm JaCoCo coverage >= 80% on `PlaybackViewModel.kt`.

### Verification
```bash
./gradlew spotlessApply :serenity-app:testDebugUnitTest :serenity-app:lintDebug :serenity-app:assembleDebug
```
Expected: zero lint errors in changed lines, all tests pass, APK builds cleanly.

### [WAIT FOR APPROVAL]
