# [SPEC] SPEC-005: VideoDetailsScreen Hero Media Format, Content Rating Badges & Resume Timestamp

> **TDD Spec — Activate TDD Skill**
> Activate `tdd`, `testing-mockk`, and `leanback-to-compose-tv-migration` before executing any phase.
> All behavior phases follow strict vertical RED→GREEN→REFACTOR. Horizontal slicing is prohibited.

## Goal
- Compute a pure-Kotlin `MediaBadgeInfo` in `VideoDetailsViewModel` via `DeviceCodecCapabilityResolver` for movies and `focusedEpisode`s, surfacing the **effective** audio/video format that will actually play on this device (including AAC fallback or transcoding), plus content rating, resolution, audio channels, and aspect ratio.
- Render a Compose `MediaInfographicBadgeRow` in `VideoDetailsScreen`'s hero section using a Compose-native `@DrawableRes` mapper over existing legacy drawables (`mpaa_*`, `tv*`, `res*`, `aspect_*`, `h264`, `aac`/`ac3`/`eac3`/`dts`/`flac`, `audio_*`) with styled text-pill fallbacks for modern formats (`HEVC`, `AV1`, `TrueHD`, `4K`) — replacing legacy `ImageInfographicUtils` `ImageView` calls.
- Show the formatted resume timestamp on `VideoDetailsScreen`'s **Resume** button (`Resume (42:15)` / `Resume (1:12:30)`) and a `Resume at <time>` metadata line for partially watched `focusedEpisode`s.

## Context
- **Current State:** `VideoDetailsScreen` omits legacy media format and content rating icons in its hero section, and its **Resume** button displays only `"Resume"` without indicating the timestamp where playback will resume. `AbstractVideoContentInfo` codec consolidation lands in `SPEC-001`, making `DeviceCodecCapabilityResolver` available to `VideoDetailsViewModel`.
- **ADR:** `prompts/plans/adr/ADR-20261230-07-compose-playback-feature-parity.md` (Extraction 6 — authoritative source of truth).
- **Prerequisite:** `SPEC-001` complete (`DeviceCodecCapabilityResolver` available in `domain/repository/`).
- **Constraints:**
  - `VideoDetailsViewModel` remains pure Kotlin (zero `android.*` or `R.drawable.*` imports); `@DrawableRes` mapping lives in `activity/videodetails/`.
  - Use `androidx.tv.material3` and `Devices.TV_1080p` previews with DI-free `PreviewVideoContentInfo`.
  - MockK without annotations (`mockk<T>()`, never `relaxed = true`), AssertK, `TestScope`, `clearAllMocks()` + `Toothpick.reset()` in `@After`.
  - Strict vertical TDD: one RED → minimal GREEN → REFACTOR, repeat.
- **Files:**
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsContract.kt` (MODIFIED — add `MediaBadgeInfo`)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsViewModel.kt` (MODIFIED — inject `DeviceCodecCapabilityResolver`)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/MediaBadgeDrawableMapper.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreen.kt` (MODIFIED — `MediaInfographicBadgeRow` + `Resume (<time>)` + focused-episode resume text)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsContractTest.kt` (MODIFIED)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/activity/videodetails/MediaBadgeDrawableMapperTest.kt` (NEW)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/activity/videodetails/VideoDetailsScreenTest.kt` (MODIFIED)

## Standards Compliance
- [ ] **Architecture**: Pure Kotlin `VideoDetailsViewModel` & `MediaBadgeInfo`; `@DrawableRes` mapping isolated in `activity/videodetails/`; `DeviceCodecCapabilityResolver` reused with zero duplication.
- [ ] **UI / TV**: `androidx.tv.material3`, legacy `@DrawableRes` assets + clean modern pill fallbacks, `Devices.TV_1080p` populated previews.
- [ ] **Testing**: MockK (no annotations, no `relaxed = true`), `clearAllMocks()` + `Toothpick.reset()` in `@After`, `runTest`, `TestScope`, AssertK, Compose UI tests.
- [ ] **TDD Skill**: Activated before execution; strict vertical RED→GREEN→REFACTOR throughout.
- [ ] **Memory**: `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` updated.

## Impact Surface
- **Dependencies:** `DeviceCodecCapabilityResolver`, `VideoContentInfo`, `res/drawable/` legacy badge icons (`mpaa_*`, `tv*`, `res*`, `aspect_*`, `audio_*`, codec drawables).
- **Consumers:** `VideoDetailsComposeActivity`, `VideoDetailsContractTest`, `VideoDetailsScreenTest`.
- **Test Suites at Risk:** `VideoDetailsContractTest`, `VideoDetailsScreenTest`.

## Risk & Rollback
- **Potential Risks:** Missing a content rating string variant (e.g. `"TV-Y7-FV"`, `"Approved"`) could show an unexpected `"NR"` badge; fallback behavior should match `ImageInfographicUtils`.
- **Rollback Strategy:** `git revert` the spec commit; `VideoDetailsScreen` remains functional without badges.

## TDD Behavior Inventory

| # | Behavior | Phase | Test Class |
|---|----------|-------|------------|
| 1 | `MediaBadgeInfo` models content rating, effective video/audio codec, resolution, channels, aspect ratio, and `isDirectPlay` | Phase 2 | `VideoDetailsContractTest` |
| 2 | `VideoDetailsViewModel` computes `MediaBadgeInfo` via `DeviceCodecCapabilityResolver` (reflecting effective audio format / AAC fallback or transcoding) and updates it when `focusedEpisode` changes | Phase 3 | `VideoDetailsContractTest` |
| 3 | `MediaBadgeDrawableMapper` maps MPAA/TV content ratings, video/audio codecs, resolutions, channels, and aspect ratios to legacy `@DrawableRes` IDs and returns `null` for modern formats without drawables (`HEVC`, `AV1`, `TrueHD`, `4K`) | Phase 4 | `MediaBadgeDrawableMapperTest` |
| 4 | `VideoDetailsScreen` renders `MediaInfographicBadgeRow` (legacy icons + pill fallbacks) in the hero section for movies and focused episodes | Phase 5 | `VideoDetailsScreenTest` |
| 5 | `VideoDetailsScreen` renders formatted `Resume (42:15)` / `Resume (1:12:30)` on the Resume button and `Resume at <time>` metadata for partially watched `focusedEpisode`s | Phase 6 | `VideoDetailsScreenTest` |
| 6 | Wire Toothpick injection and update `Devices.TV_1080p` previews for `VideoDetailsScreen` | Phase 7 | Regression suite |

---

## Phase 1: Discovery & Setup

### Tasks
- [ ] Task 1.1: Update `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` to register SPEC-005.
- [ ] Task 1.2: Verify `DeviceCodecCapabilityResolver` is bound in Toothpick DI (from SPEC-001) and `AbstractVideoContentInfo` codec consolidation is complete.
- [ ] Task 1.3: Confirm test package directory `serenity-app/src/test/kotlin/us/nineworlds/serenity/activity/videodetails/` exists.
- [ ] Task 1.4: Confirm `MediaBadgeDrawableMapperTest.kt` does not yet exist.
- [ ] Task 1.5: Run baseline test suite (`:serenity-app:testDebugUnitTest`) and record passing count in `memory/phase_manifest.yml`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest
```
Expected: baseline suite passes.

### [WAIT FOR APPROVAL]

---

## Phase 2: Tracer Bullet — `MediaBadgeInfo` Model in `VideoDetailsContract`

### Context
Add pure-Kotlin `MediaBadgeInfo` to `VideoDetailsState.Content` so the hero badge state is strongly typed and unit-testable.

### Tasks
- [ ] Task 2.1: **RED** — Add test in `VideoDetailsContractTest`: `VideoDetailsState.Content` exposes `mediaBadges: MediaBadgeInfo?` carrying `contentRating`, `videoCodec`, `videoResolution`, `aspectRatio`, `audioCodec`, `audioChannels`, and `isDirectPlay`. Confirm compile failure.
- [ ] Task 2.2: **GREEN** — Add `data class MediaBadgeInfo(...)` and `val mediaBadges: MediaBadgeInfo? = null` to `VideoDetailsContract.kt`. Verify pass.
- [ ] Task 2.3: **REFACTOR** — Ensure `MediaBadgeInfo` uses immutable `val` properties with zero Android imports.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.videodetails.VideoDetailsContractTest*"
```
Expected: tracer bullet test passes.

### [WAIT FOR APPROVAL]

---

## Phase 3: Device-Aware `MediaBadgeInfo` Computation in `VideoDetailsViewModel`

### Context
Have `VideoDetailsViewModel` query `DeviceCodecCapabilityResolver` so the hero displays the **effective** audio/video format that will actually play on the device (including AAC fallback or transcoded format), updating dynamically as the user focuses different episodes.

### Tasks
- [ ] Task 3.1: **RED** — Add test in `VideoDetailsContractTest`: loading a movie with `videoCodec = "hevc"`, `audioCodec = "truehd"`, `contentRating = "PG-13"` on a device where `DeviceCodecCapabilityResolver` resolves AAC fallback produces `mediaBadges` with `audioCodec = "aac"`, `videoCodec = "hevc"`, `contentRating = "PG-13"`, `isDirectPlay = true`. Verify failure.
- [ ] Task 3.2: **GREEN** — Inject `DeviceCodecCapabilityResolver` into `VideoDetailsViewModel` and compute `mediaBadges` on movie load. Verify pass.
- [ ] Task 3.3: **RED** — Add test in `VideoDetailsContractTest`: dispatching `FocusEpisode(episode)` updates `mediaBadges` to reflect the focused episode's effective audio/video format and content rating. Verify failure.
- [ ] Task 3.4: **GREEN** — Recompute `mediaBadges` in `VideoDetailsViewModel` when `FocusEpisode` updates `focusedEpisode`. Verify pass.
- [ ] Task 3.5: **REFACTOR** — Extract `private fun buildMediaBadges(video: VideoContentInfo): MediaBadgeInfo` helper.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.videodetails.VideoDetailsContractTest*"
```
Expected: all `VideoDetailsContractTest` tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 4: Compose `@DrawableRes` Mapper (`MediaBadgeDrawableMapper`)

### Context
Replace `ImageInfographicUtils`'s legacy `ImageView` factory with a pure, unit-tested `@DrawableRes` mapper covering MPAA/TV content ratings, audio/video codecs, resolutions, channels, and aspect ratios.

### Tasks
- [ ] Task 4.1: **RED** — Create `MediaBadgeDrawableMapperTest.kt` verifying MPAA ratings (`G`, `PG`, `PG-13`, `R`, `NC-17`, unknown → `mpaa_nr`) and TV ratings (`TV-G`, `TV-PG`, `TV-14`, `TV-MA`, `TV-Y`, `TV-Y7`, unknown → `tvnr`) map to exact `@DrawableRes` IDs. Confirm compile failure.
- [ ] Task 4.2: **GREEN** — Create `MediaBadgeDrawableMapper.kt` implementing `contentRatingDrawable(rating, isTv)` with `@DrawableRes`. Verify pass.
- [ ] Task 4.3: **RED** — Add tests verifying audio codec (`aac`, `ac3`, `eac3`, `dts`, `dca`, `flac`, `mp3`, `ogg`, `wma`), audio channels (`0`, `1`, `2`, `6`, `8`), video codec (`h264`, `mpeg2`, `vc-1`, `divx`, `xvid`), resolution (`480`, `576`, `720`, `1080`, `hd`), and aspect ratio (`1.33`–`2.35`) mappings, plus verifying `null` is returned for modern formats without drawables (`hevc`, `av1`, `truehd`, `2160`). Verify failure.
- [ ] Task 4.4: **GREEN** — Implement `audioCodecDrawable`, `audioChannelsDrawable`, `videoCodecDrawable`, `resolutionDrawable`, and `aspectRatioDrawable` in `MediaBadgeDrawableMapper.kt`. Verify pass.
- [ ] Task 4.5: **REFACTOR** — Normalize all input strings case-insensitively and trim whitespace.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.videodetails.MediaBadgeDrawableMapperTest*"
```
Expected: all `MediaBadgeDrawableMapperTest` tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 5: `MediaInfographicBadgeRow` in `VideoDetailsScreen` Hero

### Context
Display the legacy `@DrawableRes` badges and modern text-pill fallbacks in `VideoDetailsScreen`'s hero section for both movies and focused episodes.

### Tasks
- [ ] Task 5.1: **RED** — Add test in `VideoDetailsScreenTest`: when `content.mediaBadges` has `contentRating = "PG-13"`, `videoResolution = "1080"`, `videoCodec = "hevc"`, `audioCodec = "aac"`, `audioChannels = "6"`, `VideoDetailsScreen` renders `testTag("media_badge_row")` with drawable icons for mapped assets and a styled pill badge `"HEVC"` for the modern codec without a legacy drawable. Verify failure.
- [ ] Task 5.2: **GREEN** — Implement `MediaInfographicBadgeRow` in `VideoDetailsScreen.kt` rendering `@DrawableRes` `Image` items (with `contentDescription`) and styled pill fallbacks for unmapped modern codecs/resolutions (`HEVC`, `AV1`, `TrueHD`, `4K`). Verify pass.
- [ ] Task 5.3: **REFACTOR** — Ensure `MediaInfographicBadgeRow` hides gracefully when `mediaBadges == null` and scales cleanly in `Devices.TV_1080p` hero layout.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.videodetails.VideoDetailsScreenTest*"
```
Expected: all hero badge UI tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 6: Formatted Resume Timestamp (`Resume (<time>)` & Focused Episode Resume Indicator)

### Context
Give users clear 10-foot visibility into where playback will resume on both the movie **Resume** button and partially watched `focusedEpisode`s.

### Tasks
- [ ] Task 6.1: **RED** — Add test in `VideoDetailsScreenTest`: when `content.resumePosition == 2_535_000L` (42m 15s), the Resume button displays `"Resume (42:15)"`; when `content.resumePosition == 4_350_000L` (1h 12m 30s), it displays `"Resume (1:12:30)"`; when `0L`, the Resume button is not rendered. Verify failure.
- [ ] Task 6.2: **GREEN** — Format `content.resumePosition` on the Resume button (`"Resume (${formatResumeTime(content.resumePosition)})"`) in `VideoDetailsScreen.kt`. Verify pass.
- [ ] Task 6.3: **RED** — Add test in `VideoDetailsScreenTest`: when `focusedEpisode` has `resumeOffset == 862_000` (14m 22s), the hero displays `"Resume at 14:22"`. Verify failure.
- [ ] Task 6.4: **GREEN** — Render `"Resume at ${formatResumeTime(focusedEp.resumeOffset.toLong())}"` in the focused-episode hero section when `focusedEp.resumeOffset > 0`. Verify pass.
- [ ] Task 6.5: **REFACTOR** — Share `formatResumeTime(ms: Long)` cleanly with zero duplication.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.activity.videodetails.VideoDetailsScreenTest*"
```
Expected: all Resume timestamp UI tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 7: Wiring & Integration — DI Verification & Compose Previews

### Context
Confirm Toothpick injects `DeviceCodecCapabilityResolver` into `VideoDetailsViewModel` cleanly and update populated `Devices.TV_1080p` previews on `VideoDetailsScreen`. This phase is GREEN-only.

### Tasks
- [ ] Task 7.1: **GREEN** — Run `:serenity-app:testDebugUnitTest` baseline before preview updates.
- [ ] Task 7.2: **GREEN** — Update `VideoDetailsScreen` `@Preview` functions (`Devices.TV_1080p`) with populated `MediaBadgeInfo` and `resumePosition > 0` using `PreviewVideoContentInfo`.
- [ ] Task 7.3: **GREEN** — Confirm `VideoDetailsComposeActivity` and `VideoDetailsViewModel` compile and resolve cleanly via `ToothpickViewModelFactory`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest :serenity-app:assembleDebug
```
Expected: all tests and APK assemble pass.

### [WAIT FOR APPROVAL]

---

## Phase 8: Documentation & Architecture Update

### Tasks
- [ ] Task 8.1: Update `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` with SPEC-005 completion notes.

### Verification
Confirm `memory/phase_manifest.yml` reflects Phases 1–8 completion.

### [WAIT FOR APPROVAL]

---

## Phase 9: Final Verification & Coverage

### Tasks
- [ ] Task 9.1: Run `./gradlew spotlessApply`.
- [ ] Task 9.2: Run `./gradlew :serenity-app:testDebugUnitTest :serenity-app:lintDebug :serenity-app:assembleDebug`.
- [ ] Task 9.3: Confirm JaCoCo coverage >= 80% on `MediaBadgeDrawableMapper.kt` and updated `VideoDetailsViewModel.kt`, and verify `VideoDetailsScreen` `@Preview` renders.

### Verification
```bash
./gradlew spotlessApply :serenity-app:testDebugUnitTest :serenity-app:lintDebug :serenity-app:assembleDebug
```
Expected: zero lint errors in changed lines, all tests pass, APK builds cleanly.

### [WAIT FOR APPROVAL]
