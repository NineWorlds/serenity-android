# [SPEC] SPEC-001: Device Codec Capability Resolver & PlaybackRepository Stream Resolution

> **TDD Spec — Activate TDD Skill**
> Activate `tdd` and `testing-mockk` before executing any phase.
> All behavior phases follow strict vertical RED→GREEN→REFACTOR. Horizontal slicing is prohibited.

## Goal
- Introduce a pure-Kotlin `DeviceCodecCapabilityResolver` contract in `domain/repository/` and `Media3DeviceCodecCapabilityResolver` in `data/playback/` with normalized Emby/Jellyfin MIME mapping, Media3 `MediaCodecUtil` + `AudioCapabilities` passthrough detection, and dynamic device-ranked `preferredAudioMimeTypes` with **AAC (`audio/mp4a-latm`) as guaranteed default fallback**.
- Relocate `PlaybackRepository` from legacy `ui/video/player/` to `domain/repository/PlaybackRepository.kt` + `data/playback/PlaybackRepositoryImpl.kt`, adding `resolveStreamUrl(video, resumeOffset): StreamSource` for Direct Play vs. server Transcode resolution.
- Consolidate `AbstractVideoContentInfo.isDirectPlaySupported(media)` onto the unified codec capability rules and remove legacy `ui/video/player/PlaybackRepository.kt`.
- Keep `:serenity-app:testDebugUnitTest`, `:serenity-app:assembleDebug`, and commit-time lint rules (`PackageArchitectureDetector` & `CleanArchitectureDetector`) passing throughout.

## Context
- **Current State:** `PlaybackComposeActivity` blindly plays `video.directPlayUrl` without checking device codec support. Legacy `MediaCodecInfoUtil` misses modern codecs (`hevc`/`h265`, `av1`, `vp9`, `eac3`, `dts`, `truehd`, `flac`, `opus`), uses case-sensitive lookup over raw `MediaCodecList`, and only inspects a single `video.audioCodec` string. `AndroidHelper.isAudioPassthroughSupported` uses deprecated `AudioCapabilities.getCapabilities(context)` and misses DD+ Atmos (`ENCODING_E_AC3_JOC`) and `ENCODING_DTS_HD`. `ExoplayerVideoActivity` hardcoded a static `preferredAudioMimeTypes` list (`AC3, E_AC3, TRUEHD, DTS, AAC`). `AbstractVideoContentInfo.isDirectPlaySupported` duplicates the legacy check. `PlaybackRepository` lives in legacy `ui/video/player/` (violating `RepositoryOutsideDomainOrDataPackage`).
- **ADR:** `prompts/plans/adr/ADR-20261230-07-compose-playback-feature-parity.md` (Extractions 1, 2, and 6 — authoritative source of truth; read the ADR first whenever a signature or invariant is in doubt).
- **Constraints:**
  - `domain/` must remain pure Kotlin with zero `android.*` or `androidx.*` imports.
  - MockK without annotations (`mockk<T>()`, never `@MockK`, never `relaxed = true`), AssertK, Turbine, `runTest(UnconfinedTestDispatcher())`, `TestScope`, `clearAllMocks()` and `Toothpick.reset()` in `@After`.
  - Strict vertical TDD: one RED → minimal GREEN → REFACTOR, repeat.
- **Files:**
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/domain/model/StreamSource.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/domain/repository/DeviceCodecCapabilityResolver.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/domain/repository/PlaybackRepository.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/data/playback/PlatformCodecCapabilities.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/data/playback/Media3DeviceCodecCapabilityResolver.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/data/playback/PlaybackRepositoryImpl.kt` (NEW)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/core/model/impl/AbstractVideoContentInfo.kt` (MODIFIED)
  - `serenity-app/src/main/kotlin/us/nineworlds/serenity/ui/video/player/PlaybackRepository.kt` (DELETED in wiring phase)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/data/playback/Media3DeviceCodecCapabilityResolverTest.kt` (NEW)
  - `serenity-app/src/test/kotlin/us/nineworlds/serenity/data/playback/PlaybackRepositoryImplTest.kt` (NEW)

## Standards Compliance
- [ ] **Architecture**: Pure Kotlin `domain/model/` & `domain/repository/`, Media3 implementation in `data/playback/`, zero cross-ring imports.
- [ ] **Testing**: MockK (no annotations, no `relaxed = true`), `clearAllMocks()` + `Toothpick.reset()` in `@After`, `runTest`, `TestScope`, AssertK.
- [ ] **TDD Skill**: Activated before execution; strict vertical RED→GREEN→REFACTOR throughout.
- [ ] **Memory**: `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` initialized and maintained.

## Impact Surface
- **Dependencies:** `SerenityClient`, `MediaCodecUtil`, `AudioCapabilities`, `VideoContentInfo`.
- **Consumers:** `PlaybackViewModel`, `PlaybackRepositoryTest`, `AbstractVideoContentInfo`, `ServiceLocator`, and upcoming Specs 2 and 5.
- **Test Suites at Risk:** `PlaybackContractTest`, `PlaybackRepositoryTest`, `MediaCodecInfoUtilTest`.

## Risk & Rollback
- **Potential Risks:** Missing a MIME alias or passthrough encoding could falsely trigger server transcoding on valid Direct Play hardware.
- **Rollback Strategy:** `git revert` the spec commit; `Media3DeviceCodecCapabilityResolver` and `PlaybackRepositoryImpl` are self-contained behind pure-Kotlin interfaces.

## TDD Behavior Inventory

| # | Behavior | Phase | Test Class |
|---|----------|-------|------------|
| 1 | `StreamSource(url, isTranscoding)` holds URL, transcoding flag, and capability rationale | Phase 2 | `Media3DeviceCodecCapabilityResolverTest` |
| 2 | Case-insensitive video MIME normalization (`h265`/`hevc`, `h264`, `av1`/`av01`, `vp9`, `vp8`, `vc1`, `mpeg2`, `mpeg4`, `dolby-vision`) | Phase 3 | `Media3DeviceCodecCapabilityResolverTest` |
| 3 | Case-insensitive audio MIME normalization (`truehd`/`mlp`, `dts-hd`, `eac3`/`ec-3`/`dd+`, `dts`/`dca`, `ac3`, `flac`, `opus`, `aac`, `mp3`, `vorbis`, `pcm`) | Phase 3 | `Media3DeviceCodecCapabilityResolverTest` |
| 4 | Dynamic `preferredAudioMimeTypes` includes only device-supported codecs (passthrough before native decode), replacing static `AC3, E_AC3, TRUEHD, DTS, AAC` and `MediaCodecInfoUtil` | Phase 4 | `Media3DeviceCodecCapabilityResolverTest` |
| 5 | AAC (`audio/mp4a-latm`) is guaranteed default fallback when higher-tier codecs are unsupported and an AAC channel is present | Phase 4 | `Media3DeviceCodecCapabilityResolverTest` |
| 6 | `PlaybackRepository.resolveStreamUrl` returns `StreamSource(url, isTranscoding)` preferring Direct Play when video and any available audio codec (including AAC fallback) are supported | Phase 5 | `PlaybackRepositoryImplTest` |
| 7 | `PlaybackRepository.resolveStreamUrl` falls back to `serenityClient.createTranscodeUrl` with `isTranscoding = true` when video or all audio codecs are unsupported | Phase 5 | `PlaybackRepositoryImplTest` |
| 8 | `PlaybackRepository` delegates `startPlaying`, `stopPlaying`, `updatePlaybackPosition`, and `watched` to `SerenityClient` on `Dispatchers.IO` | Phase 5 | `PlaybackRepositoryImplTest` |

---

## Phase 1: Discovery & Setup

### Tasks
- [x] Task 1.1: Initialize `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` from `prompts/templates/phase_manifest.yml`.
- [x] Task 1.2: Verify test dependencies (`mockk`, `assertk`, `turbine`, `kotlinx-coroutines-test`) are present in `serenity-app/build.gradle.kts`.
- [x] Task 1.3: Confirm test package directory `serenity-app/src/test/kotlin/us/nineworlds/serenity/data/playback/` exists (or create via `.gitkeep`).
- [x] Task 1.4: Confirm target test files `Media3DeviceCodecCapabilityResolverTest.kt` and `PlaybackRepositoryImplTest.kt` do not yet exist.
- [x] Task 1.5: Run baseline test suite (`:serenity-app:testDebugUnitTest`) and record passing count in `memory/phase_manifest.yml`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest
```
Expected: dependencies confirmed; target test files absent; baseline unit test count recorded.

### [WAIT FOR APPROVAL]

---

## Phase 2: Tracer Bullet — `StreamSource` & `DeviceCodecCapabilityResolver` Skeleton

### Context
Prove the pure-Kotlin domain contracts (`StreamSource`, `DeviceCodecCapabilityResolver`) and `Media3DeviceCodecCapabilityResolver` compile and wire cleanly with a single tracer-bullet test.

### Tasks
- [x] Task 2.1: **RED** — Create `Media3DeviceCodecCapabilityResolverTest.kt` with one test asserting `StreamSource(url = "https://srv/v.mkv", isTranscoding = false, reason = "Direct Play")` exposes its fields and `Media3DeviceCodecCapabilityResolver(platformCapabilities).normalizeVideoMimeType("h264")` returns `"video/avc"`. Confirm compile failure.
- [x] Task 2.2: **GREEN** — Create `domain/model/StreamSource.kt`, `domain/repository/DeviceCodecCapabilityResolver.kt`, `data/playback/PlatformCodecCapabilities.kt`, and minimal `data/playback/Media3DeviceCodecCapabilityResolver.kt` to make the test pass.
- [x] Task 2.3: **REFACTOR** — Verify zero `android.*` or `androidx.*` imports in `domain/model/StreamSource.kt` and `domain/repository/DeviceCodecCapabilityResolver.kt`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.data.playback.Media3DeviceCodecCapabilityResolverTest*"
```
Expected: 1 test passes.

### [WAIT FOR APPROVAL]

---

## Phase 3: Normalized Video & Audio MIME Type Resolution

### Context
Drive complete, case-insensitive Emby/Jellyfin codec normalization so modern formats (`hevc`/`h265`, `av1`, `vp9`, `eac3`, `dts`/`dca`, `truehd`, `flac`, `opus`, `aac`) resolve to canonical MIME types instead of failing legacy `MediaCodecInfoUtil` lookups.

### Tasks
- [x] Task 3.1: **RED** — Add test verifying case-insensitive video normalization: `h265`/`HEVC` → `video/hevc`, `av1`/`av01` → `video/av01`, `vp9` → `video/x-vnd.on2.vp9`, `vp8` → `video/x-vnd.on2.vp8`, `vc1`/`wvc1` → `video/wvc1`, `mpeg2` → `video/mpeg2`, `mpeg4` → `video/mp4v-es`, `dolby-vision`/`dvhe`/`dvh1` → `video/dolby-vision`. Verify failure.
- [x] Task 3.2: **GREEN** — Implement complete video codec normalization table in `Media3DeviceCodecCapabilityResolver.normalizeVideoMimeType`. Verify pass.
- [x] Task 3.3: **RED** — Add test verifying case-insensitive audio normalization: `truehd`/`mlp` → `audio/true-hd`, `dts-hd`/`dtshd` → `audio/vnd.dts.hd`, `eac3`/`ec-3`/`e-ac-3`/`dd+` → `audio/eac3`, `dts`/`dca` → `audio/vnd.dts`, `ac3` → `audio/ac3`, `flac` → `audio/flac`, `opus` → `audio/opus`, `aac` → `audio/mp4a-latm`, `mp3` → `audio/mpeg`, `vorbis` → `audio/vorbis`, `pcm`/`lpcm` → `audio/raw`. Verify failure.
- [x] Task 3.4: **GREEN** — Implement complete audio codec normalization table in `Media3DeviceCodecCapabilityResolver.normalizeAudioMimeType`. Verify pass.
- [x] Task 3.5: **REFACTOR** — Extract shared prefix-stripping helper (`"video/"` / `"audio/"` trimming and lowercasing) with no duplicate `when` branches.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.data.playback.Media3DeviceCodecCapabilityResolverTest*"
```
Expected: all MIME normalization tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 4: Device-Ranked `preferredAudioMimeTypes` & AAC Default Fallback

### Context
Replace the static, device-blind `AC3, E_AC3, TRUEHD, DTS, AAC` list and legacy `MediaCodecInfoUtil` checks with dynamic capability ranking over `PlatformCodecCapabilities` (backed by Media3 `MediaCodecUtil` and `AudioCapabilities`), guaranteeing AAC as the default fallback when higher codecs are unsupported.

### Tasks
- [x] Task 4.1: **RED** — Add test: when device supports `TrueHD` and `E-AC3` passthrough plus `AAC` native decode (and not `DTS`), `preferredAudioMimeTypes()` returns `["audio/true-hd", "audio/eac3", "audio/mp4a-latm"]` in fidelity order, omitting unsupported codecs. Verify failure.
- [x] Task 4.2: **GREEN** — Implement `preferredAudioMimeTypes()` querying `PlatformCodecCapabilities` (passthrough tier `TrueHD` → `DTS-HD` → `E-AC3-JOC` → `E-AC3` → `DTS` → `AC3` before native decode tier `FLAC` → `Opus` → `AAC` → `MP3`). Verify pass.
- [x] Task 4.3: **RED** — Add test: when device only supports `AAC` native decode (no passthrough) and a video offers `["truehd", "aac"]`, `isAudioSupported(availableCodecs)` returns `true` selecting `AAC` (`audio/mp4a-latm`) as default fallback instead of forcing transcode. Verify failure.
- [x] Task 4.4: **GREEN** — Implement multi-track-aware `resolveAudioSupport(availableCodecs)` prioritizing the highest-ranked device-supported codec and falling back to `AAC` (`audio/mp4a-latm`) whenever an AAC channel is present and supported. Verify pass.
- [x] Task 4.5: **RED** — Add test: `isVideoSupported(codec)` prefers hardware decoders via `PlatformCodecCapabilities.hasVideoDecoder(mimeType)` and returns `false` when no decoder exists. Verify failure.
- [x] Task 4.6: **GREEN** — Implement `isVideoSupported(codec)` delegating to `PlatformCodecCapabilities`. Verify pass.
- [x] Task 4.7: **REFACTOR** — Keep `Media3PlatformCodecCapabilities` thin (wrapping `MediaCodecUtil.getDecoderInfos` and `AudioCapabilities.getCapabilities(context, audioAttributes, null)` with `ENCODING_E_AC3_JOC`, `ENCODING_DTS_HD`, `ENCODING_DTS_UHD_P2`, `ENCODING_DOLBY_TRUEHD`, `ENCODING_E_AC3`, `ENCODING_DTS`, `ENCODING_AC3`).

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.data.playback.Media3DeviceCodecCapabilityResolverTest*"
```
Expected: all capability ranking and AAC fallback tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 5: Relocated `PlaybackRepository` & Direct Play vs. Transcode `StreamSource`

### Context
Create `domain/repository/PlaybackRepository.kt` and `data/playback/PlaybackRepositoryImpl.kt`, driving `resolveStreamUrl(video, resumeOffset)` to return `StreamSource(url, isTranscoding)` using `DeviceCodecCapabilityResolver` instead of blindly playing `video.directPlayUrl`.

### Tasks
- [x] Task 5.1: **RED** — Create `PlaybackRepositoryImplTest.kt` with test: when video codec (`hevc`) and at least one audio codec (`aac` fallback or `ac3` passthrough) are supported by `DeviceCodecCapabilityResolver`, `resolveStreamUrl(video, 0L)` returns `StreamSource(url = video.directPlayUrl, isTranscoding = false)` without calling `serenityClient.createTranscodeUrl`. Verify failure.
- [x] Task 5.2: **GREEN** — Create `domain/repository/PlaybackRepository.kt` and `data/playback/PlaybackRepositoryImpl.kt` implementing `resolveStreamUrl(video, resumeOffset)` returning `StreamSource(url, isTranscoding)`. Verify pass.
- [x] Task 5.3: **RED** — Add test: when video codec or all audio codecs are unsupported, `resolveStreamUrl(video, 120_000L)` calls `serenityClient.createTranscodeUrl(video.id(), 120_000)` and returns `StreamSource(url = transcodeUrl, isTranscoding = true)`. Verify failure.
- [x] Task 5.4: **GREEN** — Implement the transcode fallback branch in `PlaybackRepositoryImpl.resolveStreamUrl`. Verify pass.
- [x] Task 5.5: **RED** — Add test verifying `startPlaying`, `stopPlaying`, `updatePlaybackPosition` (both watched and unwatched paths), and `watched` delegate to `SerenityClient`. Verify failure.
- [x] Task 5.6: **GREEN** — Port `startPlaying`, `stopPlaying`, `updatePlaybackPosition`, and `watched` into `PlaybackRepositoryImpl` on `Dispatchers.IO`. Verify pass.
- [x] Task 5.7: **REFACTOR** — Ensure `PlaybackRepository` in `domain/repository/` has zero Android imports and clean KDoc.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest --tests "us.nineworlds.serenity.data.playback.PlaybackRepositoryImplTest*"
```
Expected: all `PlaybackRepositoryImplTest` tests pass.

### [WAIT FOR APPROVAL]

---

## Phase 6: Wiring & Integration — Migrate Consumers & Close Legacy Seams

### Context
Wire all existing consumers (`PlaybackViewModel`, `ServiceLocator`, Toothpick bindings, and `AbstractVideoContentInfo`) to the relocated `PlaybackRepository` and unified `DeviceCodecCapabilityResolver`, then remove legacy `ui/video/player/PlaybackRepository.kt`. This phase is GREEN-only.

### Tasks
- [x] Task 6.1: **GREEN** — Run `:serenity-app:testDebugUnitTest` baseline before migrating consumers.
- [x] Task 6.2: **GREEN** — Update imports in `PlaybackViewModel.kt`, `ServiceLocator.kt`, and `PlaybackContractTest.kt` from `us.nineworlds.serenity.ui.video.player.PlaybackRepository` to `us.nineworlds.serenity.domain.repository.PlaybackRepository`.
- [x] Task 6.3: **GREEN** — Update `AbstractVideoContentInfo.isDirectPlaySupported(media)` to delegate to the unified `DeviceCodecCapabilityResolver` rules instead of duplicating legacy `MediaCodecInfoUtil` + `isAudioPassthroughSupported` checks.
- [x] Task 6.4: **GREEN** — Bind `PlaybackRepository` → `PlaybackRepositoryImpl` and `DeviceCodecCapabilityResolver` → `Media3DeviceCodecCapabilityResolver` in Toothpick DI, and delete legacy `ui/video/player/PlaybackRepository.kt` and `ui/video/player/PlaybackRepositoryTest.kt`.

### Verification
```bash
./gradlew :serenity-app:testDebugUnitTest :serenity-app:assembleDebug
```
Expected: all tests and debug APK build pass; zero references to `us.nineworlds.serenity.ui.video.player.PlaybackRepository` remain.

### [WAIT FOR APPROVAL]

---

## Phase 7: Documentation & Architecture Update

### Tasks
- [x] Task 7.1: Update `prompts/plans/adr-07-compose-playback-parity/memory/phase_manifest.yml` with created/deleted artifacts and codec discovery notes.
- [x] Task 7.2: Record any newly discovered Emby/Jellyfin codec aliases in `memory/phase_manifest.yml`.

### Verification
Confirm `memory/phase_manifest.yml` reflects Phases 1–7 completion.

### [WAIT FOR APPROVAL]

---

## Phase 8: Final Verification & Coverage

### Tasks
- [ ] Task 8.1: Run `./gradlew spotlessApply` and verify formatting. *(Skipped per user instruction)*
- [x] Task 8.2: Run full unit test suite (`./gradlew :serenity-app:testDebugUnitTest`) and lint check (`./gradlew :serenity-app:lintDebug`). *(Unit tests passed: 356 passed, 7 skipped, 0 failed; `lintDebug` skipped per user instruction)*
- [x] Task 8.3: Run `:serenity-app:assembleDebug` to confirm working binary.
- [x] Task 8.4: Confirm JaCoCo coverage >= 80% on `Media3DeviceCodecCapabilityResolver.kt` and `PlaybackRepositoryImpl.kt`.

### Verification
```bash
./gradlew spotlessApply :serenity-app:testDebugUnitTest :serenity-app:lintDebug :serenity-app:assembleDebug
```
Expected: zero lint errors in changed lines, all tests pass, APK builds cleanly.

### [WAIT FOR APPROVAL]
