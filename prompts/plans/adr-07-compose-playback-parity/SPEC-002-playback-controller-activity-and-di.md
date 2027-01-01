# [SPEC] SPEC-002: Clean Architecture PlaybackController, Activity Relocation & DI Wiring

> **TDD Spec — Activate TDD Skill**
> Activate `tdd`, `testing-mockk`, `architecture-core`, and `framework-toothpick` before executing any phase.
> All behavior phases follow strict vertical RED→GREEN→REFACTOR. Horizontal slicing is prohibited.

## Goal
- Introduce pure-Kotlin `PlaybackController`, `PlaybackSurfaceHandle`, `PlaybackDebugInfo`, `PlaybackPreferencesRepository`, and `VideoQueueRepository` (with `playedHistory` stack) in `domain/`.
- Implement `ExoPlayerPlaybackController` (owning OkHttp `DataSource.Factory`, `DefaultTrackSelector` using `DeviceCodecCapabilityResolver`, `DefaultRenderersFactory`, `DefaultLoadControl`, `AudioAttributes`, tunneling error fallback, `isBuffering`, and `PlaybackDebugInfo` snapshots + `Media3PlayerProvider`), `DataStorePlaybackPreferencesRepository` (backed by DataStore `SettingsRepository`), and `VideoQueueRepositoryImpl` in `data/playback/`.
- Consolidate Toothpick bindings into `di/PlaybackModule.kt` in `APPLICATION_SCOPE` (retiring unused `ExoplayerVideoModule.java` and `EXOPLAYER_SCOPE`).
- Relocate `PlaybackComposeActivity` from `ui/activity/` to `activity/playback/PlaybackComposeActivity.kt` (updating `AndroidManifest.xml` and `VideoPlayerIntentUtils.java`), removing all `ServiceLocator`, `PreferenceManager`, and non-UI Media3 construction from the Activity.

## Context
- **Current State:** `PlaybackComposeActivity` lives in `ui/activity/` instead of `activity/playback/`, constructs a bare `ExoPlayer.Builder(this)` directly, pulls `ServiceLocator.videoQueue`, and reads `PreferenceManager.getDefaultSharedPreferences` directly instead of using the DataStore-backed `SettingsRepository`. `ExoplayerVideoModule` and `EXOPLAYER_SCOPE` are unused orphans.
- **ADR:** `prompts/plans/adr/ADR-20261230-07-compose-playback-feature-parity.md` (Extractions 1 and 2 — authoritative source of truth).
- **Prerequisite:** `SPEC-001` complete (`DeviceCodecCapabilityResolver` and relocated `PlaybackRepository` in place).
- **Constraints:**
  - `domain/` must have zero `android.*` or `androidx.media3.*` imports.
  - `PlaybackComposeActivity` must have zero imports of `ServiceLocator`, `PreferenceManager`, `ExoPlayer`, `DataSource`, or `TrackSelector`.
  - `PlaybackController` is bound as a **non-singleton** (1:1 per `PlaybackViewModel`) so `PlaybackSurfaceHandle` / `Media3PlayerProvider` guarantees exact instance identity without Toothpick subscopes.
  - MockK without annotations (`mockk<T>()`, never `relaxed = true`), AssertK, Turbine, `runTest(UnconfinedTestDispatcher())`, `TestScope`, `clearAllMocks()` + `Toothpick.reset()` in `@After`.
- **Files:**
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/domain/model/PlaybackDebugInfo.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/domain/repository/PlaybackController.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/domain/repository/PlaybackPreferencesRepository.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/domain/repository/VideoQueueRepository.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/data/playback/Media3PlayerProvider.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/data/playback/ExoPlayerPlaybackController.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/data/playback/DataStorePlaybackPreferencesRepository.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/data/playback/VideoQueueRepositoryImpl.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/di/PlaybackModule.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/playback/PlaybackComposeActivity.kt` (NEW — replaces `ui/activity/PlaybackComposeActivity.kt`)
  - `serenity-app/src/main/AndroidManifest.xml` (MODIFIED)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/util/VideoPlayerIntentUtils.java` (MODIFIED)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/injection/modules/ExoplayerVideoModule.java` (DELETED in wiring phase)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/data/playback/DataStorePlaybackPreferencesRepositoryTest.kt` (NEW)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/data/playback/VideoQueueRepositoryImplTest.kt` (NEW)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/data/playback/ExoPlayerPlaybackControllerTest.kt` (NEW)

## Standards Compliance
- [ ] **Architecture**: Pure Kotlin `domain/`, DataStore & Media3 adapters in `data/playback/`, DI in `di/PlaybackModule`, Activity in `activity/playback/`.
- [ ] **Testing**: MockK (no annotations, no `relaxed = true`), `clearAllMocks()` + `Toothpick.reset()` in `@After`, `runTest`, `TestScope`, Turbine, AssertK.
- [ ] **TDD Skill**: Activated before execution; strict vertical RED→GREEN→REFACTOR throughout.
- [ ] **Memory**: `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` updated.

## Impact Surface
- **Dependencies:** `SettingsRepository` (DataStore), `DeviceCodecCapabilityResolver`, `DataSource.Factory` (OkHttp), `DefaultTrackSelector`, `AndroidHelper`.
- **Consumers:** `PlaybackComposeActivity`, `VideoPlayerIntentUtils`, `AndroidManifest.xml`, `SerenityApplication` (Toothpick module registration), upcoming `SPEC-003` & `SPEC-004`.
- **Test Suites at Risk:** `VideoPlayerIntentUtilsTest`, `PlaybackContractTest`, `PlaybackScreenTest`.

## Risk & Rollback
- **Potential Risks:** Misconfigured Toothpick binding for `PlaybackModule` could break `PlaybackViewModel` instantiation at runtime.
- **Rollback Strategy:** `git revert` the spec commit; `PlaybackComposeActivity` manifest & intent path revert cleanly.

## TDD Behavior Inventory

| # | Behavior | Phase | Test Class |
|---|----------|-------|------------|
| 1 | `DataStorePlaybackPreferencesRepository` defaults `osd_display_time` (5s), `skip_backward_time` (10s), `skip_forward_time` (30s) when unset | Phase 2 | `DataStorePlaybackPreferencesRepositoryTest` |
| 2 | `DataStorePlaybackPreferencesRepository` reads configured `osd_display_time`, seek deltas, subtitle auto-select, and preferred subtitle language from DataStore `SettingsRepository` | Phase 3 | `DataStorePlaybackPreferencesRepositoryTest` |
| 3 | `VideoQueueRepository` polls next video, records `playedHistory`, and reports `hasNext()` / `hasPrevious()` accurately | Phase 4 | `VideoQueueRepositoryImplTest` |
| 4 | `VideoQueueRepository.previous()` pops prior video from `playedHistory` and pushes current video back to front of queue | Phase 4 | `VideoQueueRepositoryImplTest` |
| 5 | `ExoPlayerPlaybackController` exposes `PlaybackSurfaceHandle` implementing `Media3PlayerProvider` (`StateFlow<Player?>`), nulls it on `release()`, and tracks `isBuffering` + `PlaybackDebugInfo` | Phase 5 | `ExoPlayerPlaybackControllerTest` |
| 6 | `ExoPlayerPlaybackController` disables tunneling and re-prepares at current position on `ERROR_CODE_DECODER_INIT_FAILED` / `ERROR_CODE_AUDIO_TRACK_INIT_FAILED` when tunneling is enabled, and emits fatal errors otherwise | Phase 5 | `ExoPlayerPlaybackControllerTest` |
| 7 | `PlaybackComposeActivity` relocated to `activity/playback/`, wired via `di/PlaybackModule`, with zero `ServiceLocator`, `PreferenceManager`, or non-UI Media3 imports | Phase 6 | Regression suite + lint |

---

## Phase 1: Discovery & Setup

### Tasks
- [x] Task 1.1: Update `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` to register SPEC-002.
- [x] Task 1.2: Verify `SettingsRepository`, `DataSourceFactoryProvider`, and `HttpDataSourceFactoryProvider` signatures in `serenity-app`.
- [x] Task 1.3: Confirm test package directory `serenity-app/src/test/kotlin/us/nineworlds/serenity/data/playback/` exists.
- [x] Task 1.4: Confirm target test files (`DataStorePlaybackPreferencesRepositoryTest.kt`, `VideoQueueRepositoryImplTest.kt`, `ExoPlayerPlaybackControllerTest.kt`) do not exist.
- [x] Task 1.5: Run baseline test suite (`:serenity-app:testDebugUnitTest`) and record passing count in `memory/phase_manifest.yml`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest
```
Expected: baseline suite passes; target test files absent.

### [WAIT FOR APPROVAL]

---

## Phase 2: Tracer Bullet — `PlaybackPreferencesRepository` Defaults

### Context
Establish `domain/repository/PlaybackPreferencesRepository.kt` and `data/playback/DataStorePlaybackPreferencesRepository.kt` backed by DataStore `SettingsRepository`.

### Tasks
- [x] Task 2.1: **RED** — Create `DataStorePlaybackPreferencesRepositoryTest.kt` with one test: when `SettingsRepository` returns `null` for `osd_display_time`, `hudAutoHideTimeout()` returns `5.seconds`. Confirm compile failure.
- [x] Task 2.2: **GREEN** — Create `domain/repository/PlaybackPreferencesRepository.kt` and minimal `data/playback/DataStorePlaybackPreferencesRepository.kt` returning `5.seconds` when `osd_display_time` is null/invalid. Verify pass.
- [x] Task 2.3: **REFACTOR** — Verify zero `android.*` imports in `PlaybackPreferencesRepository.kt`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.data.playback.DataStorePlaybackPreferencesRepositoryTest*"
```
Expected: 1 test passes.

### [WAIT FOR APPROVAL]

---

## Phase 3: DataStore Playback Preferences (Seek Deltas & Subtitle Preferences)

### Context
Drive all playback preference reads (`osd_display_time`, `skip_backward_time`, `skip_forward_time`, automatic subtitle selection, and preferred subtitle language) through DataStore `SettingsRepository`.

### Tasks
- [x] Task 3.1: **RED** — Add test verifying `skipBackwardMs()` returns `10_000L` by default and parses stored `"skip_backward_time"` (e.g. `"15000"` → `15_000L`), and `skipForwardMs()` returns `30_000L` by default and parses `"skip_forward_time"`. Verify failure.
- [x] Task 3.2: **GREEN** — Implement `skipBackwardMs()` and `skipForwardMs()` in `DataStorePlaybackPreferencesRepository`. Verify pass.
- [x] Task 3.3: **RED** — Add test verifying `isAutomaticSubtitleSelectionEnabled()` and `preferredSubtitleLanguage()` read from `SettingsRepository` with safe defaults (`false`, `null`). Verify failure.
- [x] Task 3.4: **GREEN** — Implement subtitle preference methods in `DataStorePlaybackPreferencesRepository`. Verify pass.
- [x] Task 3.5: **REFACTOR** — Consolidate preference key constants in a private `companion object`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.data.playback.DataStorePlaybackPreferencesRepositoryTest*"
```
Expected: all `DataStorePlaybackPreferencesRepositoryTest` tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 4: `VideoQueueRepository` with `playedHistory` Stack

### Context
Move `videoQueue` access out of `PlaybackComposeActivity` (`ServiceLocator.videoQueue`) into a pure-Kotlin `VideoQueueRepository` that tracks `playedHistory` for `Previous` and `Next` navigation.

### Tasks
- [x] Task 4.1: **RED** — Create `VideoQueueRepositoryImplTest.kt` with test: `pollNext()` removes and returns the head video from the queue, updates `hasNext()`, and records the item in history when a subsequent item is polled. Verify failure.
- [x] Task 4.2: **GREEN** — Create `domain/repository/VideoQueueRepository.kt` and minimal `data/playback/VideoQueueRepositoryImpl.kt` implementing `pollNext()`, `hasNext()`, and `hasPrevious()`. Verify pass.
- [x] Task 4.3: **RED** — Add test: after playing `videoA` then `videoB`, `previous()` returns `videoA` and pushes `videoB` back to the front of the queue so `hasNext()` becomes `true` and the next `pollNext()` returns `videoB`. Verify failure.
- [x] Task 4.4: **GREEN** — Implement `previous()` with `playedHistory` stack push/pop and queue `addFirst` restoration. Verify pass.
- [x] Task 4.5: **REFACTOR** — Guard `previous()` when `playedHistory` is empty (returns `null` without mutating queue).

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.data.playback.VideoQueueRepositoryImplTest*"
```
Expected: all `VideoQueueRepositoryImplTest` tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 5: `PlaybackController`, `PlaybackSurfaceHandle` & `ExoPlayerPlaybackController`

### Context
Encapsulate all non-UI Media3 components (OkHttp `DataSource.Factory`, `DefaultTrackSelector` with `DeviceCodecCapabilityResolver.preferredAudioMimeTypes()`, `DefaultRenderersFactory`, `DefaultLoadControl`, `AudioAttributes`, tunneling fallback, `isBuffering`, and `PlaybackDebugInfo`) inside `ExoPlayerPlaybackController`.

### Tasks
- [x] Task 5.1: **RED** — Create `ExoPlayerPlaybackControllerTest.kt` with test: `surfaceHandle` implements `Media3PlayerProvider` (`player: StateFlow<Player?>`), emits the created `Player` on `prepare(url, positionMs)`, and emits `null` on `release()`. Verify failure.
- [x] Task 5.2: **GREEN** — Create `domain/model/PlaybackDebugInfo.kt`, `domain/repository/PlaybackController.kt` (including `PlaybackSurfaceHandle`), `data/playback/Media3PlayerProvider.kt`, and minimal `data/playback/ExoPlayerPlaybackController.kt` (accepting a testable player factory seam). Verify pass.
- [x] Task 5.3: **RED** — Add test: when `onPlayerError` receives `ERROR_CODE_DECODER_INIT_FAILED` or `ERROR_CODE_AUDIO_TRACK_INIT_FAILED` while tunneling is enabled, `ExoPlayerPlaybackController` disables tunneling on `DefaultTrackSelector`, restores media item & position, re-prepares, and does NOT emit a fatal error. Verify failure.
- [x] Task 5.4: **GREEN** — Implement tunneling fallback handling in `ExoPlayerPlaybackController`'s `Player.Listener.onPlayerError`. Verify pass.
- [x] Task 5.5: **RED** — Add test: when `onPlayerError` occurs with tunneling disabled (or another fatal error), `ExoPlayerPlaybackController` emits an error message on its `errors` flow; `Player.STATE_BUFFERING` toggles `isBuffering` to `true` and `STATE_READY` resets it to `false`; `Player.STATE_ENDED` emits a completion event; `onTracksChanged` emits `PlaybackDebugInfo` and `TrackOption` lists. Verify failure.
- [x] Task 5.6: **GREEN** — Implement error emission, `isBuffering` state flow, `STATE_ENDED` completion flow, track extraction, and `PlaybackDebugInfo` snapshot emission in `ExoPlayerPlaybackController`. Verify pass.
- [x] Task 5.7: **RED** — Add test: while `ExoPlayerPlaybackController` is prepared and playing, its `position` flow emits `(currentPositionMs, durationMs)` updates periodically and stops emitting on `release()`. Verify failure.
- [x] Task 5.8: **GREEN** — Implement internal 1s position/duration polling flow in `ExoPlayerPlaybackController` cancelled cleanly on `release()`. Verify pass.
- [x] Task 5.9: **REFACTOR** — Verify `ExoPlayerPlaybackController` builds `DefaultRenderersFactory` (decoder fallback + legacy `TextRenderer`), `DefaultLoadControl` (30s/50s/2.5s/5s), `AudioAttributes` (`USAGE_MEDIA`/`CONTENT_TYPE_MOVIE`, audio focus), `DefaultTrackSelector` (populated with `DeviceCodecCapabilityResolver.preferredAudioMimeTypes()`, disabling `AudioOffloadPreferences` + generating `AudioManager.generateAudioSessionId()` when tunneling is enabled, and enabling offload when tunneling is disabled), and `ProgressiveMediaSource.Factory` with OkHttp `DataSource.Factory` + `DefaultExtractorsFactory`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.data.playback.ExoPlayerPlaybackControllerTest*"
```
Expected: all `ExoPlayerPlaybackControllerTest` tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 6: Wiring & Integration — `di/PlaybackModule` & `PlaybackComposeActivity` Relocation

### Context
Install `di/PlaybackModule` in `APPLICATION_SCOPE`, retire `ExoplayerVideoModule` / `EXOPLAYER_SCOPE`, and relocate `PlaybackComposeActivity` from `ui/activity/` to `activity/playback/PlaybackComposeActivity.kt` with zero `ServiceLocator`, `PreferenceManager`, or non-UI Media3 imports. This phase is GREEN-only.

### Tasks
- [x] Task 6.1: **GREEN** — Run `:serenity-app:testDebugUnitTest` baseline before wiring changes.
- [x] Task 6.2: **GREEN** — Create `di/PlaybackModule.kt` binding `HttpDataSource.Factory`, `DataSource.Factory`, `TrackSelector`, `DeviceCodecCapabilityResolver`, `PlaybackRepository`, `PlaybackPreferencesRepository`, `VideoQueueRepository`, and non-singleton `PlaybackController` → `ExoPlayerPlaybackController`; install `PlaybackModule` in `SerenityApplication`.
- [x] Task 6.3: **GREEN** — Create `activity/playback/PlaybackComposeActivity.kt` injecting `@Inject lateinit var viewModelFactory: ViewModelProvider.Factory` (zero `ServiceLocator`, zero `PreferenceManager`, zero `ExoPlayer.Builder`), update `AndroidManifest.xml` and `VideoPlayerIntentUtils.java`, and delete `ui/activity/PlaybackComposeActivity.kt`.
- [x] Task 6.4: **GREEN** — Delete unused `injection/modules/ExoplayerVideoModule.java` and remove `EXOPLAYER_SCOPE` from `AppInjectionConstants.java`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest :serenity-app:assembleDebug
```
Expected: all tests and APK assemble pass; `PlaybackComposeActivity` resides in `activity/playback/` with zero `ServiceLocator`/`PreferenceManager`/`ExoPlayer` imports; `ExoplayerVideoModule` removed.

### [WAIT FOR APPROVAL]

---

## Phase 7: Documentation & Architecture Update

### Tasks
- [x] Task 7.1: Update `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` with SPEC-002 artifacts and DI wiring notes.

### Verification
Confirm `memory/phase_manifest.yml` reflects Phases 1–7 completion.

### [WAIT FOR APPROVAL]

---

## Phase 8: Final Verification & Coverage

### Tasks
- [x] Task 8.1: Run `./gradlew spotlessApply` (skipped per user instruction).
- [x] Task 8.2: Run `./gradlew :serenity-app:testDebugUnitTest :serenity-app:lintDebug :serenity-app:assembleDebug`.
- [x] Task 8.3: Confirm JaCoCo coverage >= 80% on `DataStorePlaybackPreferencesRepository.kt`, `VideoQueueRepositoryImpl.kt`, and `ExoPlayerPlaybackController.kt`.

### Verification
```bash
./gradlew spotlessApply :serenity-app:testDebugUnitTest :serenity-app:lintDebug :serenity-app:assembleDebug
```
Expected: zero lint errors in changed lines, all tests pass, APK builds cleanly.

### [WAIT FOR APPROVAL]
