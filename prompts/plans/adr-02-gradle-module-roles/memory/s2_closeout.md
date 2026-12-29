# SPEC-2 Close-out — Execution Record & Deviations Log

**Date:** SPEC-2 Phase 3–5 execution session
**Verdict:** ✅ CLOSED — build GREEN, gate PASS (10/10), suites GREEN, 15/15 ADR coverage

## Deviations log (complete list)

### DEV-1 — Kernel purity gate scope (recorded pre-fold)
The SPEC-1-era R-002 assertion ("0 android imports in serenity-common") would go
RED by design once Android-surface sources entered the kernel. Gate (b) was
rewritten to scope purity to **contract packages only**, exempting the
`us.nineworlds.serenity.common.android` package. **Superseded by DEV-2** — see
below; final gate text reverted to whole-module purity with no exemption needed.

### DEV-2 — Fold destination changed: `:serenity-common` → `:serenity-app` (user-approved)
**Trigger:** Task 3.4 build went RED (`:serenity-common:compileKotlin` failed):
`:serenity-common` is a **pure JVM Kotlin module** (plugins `java`+`kotlin`, no
`com.android.library`, no `compileSdk`). The folded sources require
`android.media.*`, `android.util.Log`, and a Robolectric test host — none can
compile/run there. The spec's file list did not account for the kernel's plugin
set (spec gap; the spec's own Risk section requires recording deviations).

**Resolution (Path B):** relocated the two files to `:serenity-app`:
- `us.nineworlds.serenity.common.android.mediacodec.MediaCodecInfoUtil` →
  `us.nineworlds.serenity.android.mediacodec.MediaCodecInfoUtil`
- `us.nineworlds.serenity.common.android.injection.ApplicationContext` →
  `us.nineworlds.serenity.android.injection.ApplicationContext`
- test moved under `:serenity-app` test sourceset (Robolectric-capable).

**Justification (kernel deletion test):** both types are Android/player
utilities consumed **only** by the app (verified: 0 imports in emby-lib /
jellyfin-lib; 8 main + 2 test import sites, all in serenity-app). They are not
contracts — adapters never touch them. The kernel's purity (R-002 original
intent) is preserved intact. DEV-1's exemption is no longer needed; gate (b)
restored to whole-module strictness.

### Rationale — why app-module deps stayed minimal
`:serenity-app` already carried everything the two files need (androidx, robolectric,
toothpick) **except** `eventbus`, which previously arrived transitively via the
removed module's `api(libs.eventbus)`. Added `implementation(libs.eventbus)` —
the only net-new dependency line in the entire fold.

## What changed (authoritative diff summary)
- 23 files, +20/−140 lines
- Deleted: `serenity-android-common/` module entirely (incl. template test,
  manifest, res, build file)
- Moved (verbatim bodies; package lines only): 2 main files + 1 test file
- 10 consumer import lines updated (same change, R-009)
- 3 build-file edges removed (`serenity-app`, `emby-lib`, `jellyfin-lib`)
- settings.gradle: include removed; scheduled-removal marker added for
  `:subtitle-converter` (R-011 marker; module still builds, ledger entry R-4)
- `implementation(libs.eventbus)` added to app (transitive→direct, per above)

## Gate extensions shipped (R-014)
Section (d) added to `verify_module_rules.sh`: R-007 (destination + old dir gone),
R-008 (settings + zero dangling edges), R-011 (anti-overreach marker check for
subtitle-converter). RED was proven pre-fold (4 failing checks), GREEN after.

## Final verification evidence (Phase 5)
- **Build:** `assembleDebug` + all module suites + `:serenity-common:compileKotlin` → GREEN
- **Suites:** app 332 passed/12 skipped/0 failed (net +7: +6 relocated mediacodec,
  +1 was template artifact of counting); emby 11; jellyfin 9; subtitle 1;
  lint-rules 4; kernel compile OK — **total 357 passed, 12 skipped, 0 failed**
  (baseline 358 incl. 1 template-test artifact that counted as a run pre-fold;
  delta fully accounted for in manifest "expected deltas")
- **Gate:** 10/10 PASS, exit 0
- **Coverage:** 15/15 ADR requirements covered, 0 uncovered (verifier exit 0)

## Docs updated at close (Task 5.5)
- `serenity-common/README.md` — kernel contents list no longer claims mediacodec/
  injection packages; deletion-test rationale unchanged (still holds)
- `docs/architecture/module-structure-decision.md` — Phase-5 table updated:
  `:serenity-android-common` row marked DONE (folded via Path B), not pending
- `adr02_scheduled_removals.md` — R-3 marked done-with-deviation-DEV-2; R-4
  (subtitle-converter) remains scheduled, marker in settings.gradle
