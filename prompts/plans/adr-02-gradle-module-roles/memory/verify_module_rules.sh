#!/usr/bin/env bash
# verify_module_rules.sh — ADR-20261228-02 executable module rules gate (SPEC-1 Phase 3)
#
# Checks:
#   (a) dependency direction (R-006)
#   (b) kernel purity (R-002)
#   (c) kernel role documentation (R-013)
#
# Usage: bash prompts/plans/adr-02-gradle-module-roles/memory/verify_module_rules.sh
# Exit 0 = pass, non-zero = fail. Additive; reusable by SPEC-2.

set -u
# Root = repo root (this script lives in <repo>/prompts/plans/adr-02-gradle-module-roles/memory/)
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../../.." && pwd)"
cd "$ROOT"

fail=0
report() { # $1 = check id, $2 = status, $3 = detail
  printf '[%s] %-6s %s\n' "$1" "$2" "$3"
}

# ---------------------------------------------------------------- (a) R-006
# Dependency direction:
#  1. No source file in a UI-facing module (serenity-app) imports protocol-lib
#     internals except through the two approved integration points.
#  2. UI-facing module must not declare api(project(":emby-lib")) etc.
#  3. Protocol libs must not leak :manager/:serenity-android-common via api().
echo "== (a) dependency direction (R-006) =="

# serenity-app must not import jellyfin internals at all (jellyfin integration is
# not wired); emby imports are confined to the approved server-integration files.
jellyfin_hits=$(grep -rl "import us.nineworlds.serenity.jellyfin" serenity-app/src --include="*.kt" --include="*.java" 2>/dev/null | wc -l)
if [ "$jellyfin_hits" -eq 0 ]; then
  report "R-006a1" PASS   "serenity-app has 0 imports of jellyfin-lib types"
else
  report "R-006a1" FAIL   "serenity-app imports jellyfin-lib in $jellyfin_hits files"
  fail=1
fi

# emby-lib usage is confined to the two approved integration points in main
# (ServerSelectionActivity, SerenityApplication, AndroidModule DI wiring) plus
# pre-existing test fixtures referencing emby model fixtures; growth beyond this
# set is flagged.
emby_files=$(grep -rl "import us.nineworlds.serenity.emby" serenity-app/src --include="*.kt" --include="*.java" 2>/dev/null || true)
emby_count=$(echo "$emby_files" | grep -c . || true)
if [ "$emby_count" -le 5 ]; then
  report "R-006a2" PASS   "serenity-app emby-lib usage confined ($emby_count files, threshold 5)"
else
  report "R-006a2" FAIL   "serenity-app emby-lib usage grew beyond 5 files ($emby_count)"
  fail=1
fi

bad_api=$(grep -n 'api(project(":emby-lib"))\|api(project(":jellyfin-lib"))\|api(project(":manager"))\|api(project(":serenity-android-common"))' serenity-app/build.gradle.kts emby-lib/build.gradle.kts jellyfin-lib/build.gradle.kts 2>/dev/null | wc -l)
if [ "$bad_api" -eq 0 ]; then
  report "R-006a3" PASS   "no api(project(...)) leaks of protocol-libs, :manager, or :serenity-android-common"
else
  report "R-006a3" FAIL   "api() leaks found:"
  grep -n 'api(project(":emby-lib"))\|api(project(":jellyfin-lib"))\|api(project(":manager"))\|api(project(":serenity-android-common"))' serenity-app/build.gradle.kts emby-lib/build.gradle.kts jellyfin-lib/build.gradle.kts
  fail=1
fi

# ---------------------------------------------------------------- (b) R-002
# Kernel purity (DEV-1 scope): contract packages must have zero Android SDK
# imports. The us.nineworlds.serenity.common.android.* subpackage is the
# kernel's designated Android surface (folded in SPEC-2) and is exempt.
echo "== (b) kernel purity (R-002, contract packages only per DEV-1) =="
android_imports=$(grep -rE '^\s*import (android|androidx)\.' serenity-common/src/main --include="*.kt" --include="*.java" 2>/dev/null \
  | grep -v '/us/nineworlds/serenity/common/android/' | wc -l)
if [ "$android_imports" -eq 0 ]; then
  report "R-002"  PASS   "contract packages have 0 android/androidx imports (android/ surface exempt per DEV-1)"
else
  report "R-002"  FAIL   "$android_imports android/androidx imports outside the android/ surface:"
  grep -rEn '^\s*import (android|androidx)\.' serenity-common/src/main | grep -v '/us/nineworlds/serenity/common/android/'
  fail=1
fi

# ---------------------------------------------------------------- (c) R-013
# Kernel role documentation must name the kernel contents and the rationale.
echo "== (c) kernel role documentation (R-013) =="
docfile="serenity-common/README.md"
if [ ! -f "$docfile" ]; then
  report "R-013"  FAIL   "$docfile missing"
  fail=1
else
  missing=0
  for term in "mvi" "Result" "media contract" "SerenityClient" "deletion test" "two-adapter"; do
    if ! grep -qi "$term" "$docfile"; then
      report "R-013"  FAIL   "$docfile does not mention '$term'"
      missing=1
      fail=1
    fi
  done
  [ "$missing" -eq 0 ] && report "R-013" PASS "kernel contents + deletion-test/two-adapter rationale documented"
fi

# ---------------------------------------------------------------- (d) R-007/R-008/R-011
# SPEC-2 fold assertions — module fold & scheduled removals.
# R-007: folded sources exist ONLY in the kernel, package path unchanged.
# R-008: :serenity-android-common fully removed (settings + directory + edges).
# R-011: :subtitle-converter still present (anti-overreach) with removal marker.
echo "== (d) module fold assertions (SPEC-2) =="

# R-007 — folded sources live in the app module (Path B, DEV-2), NOT the kernel.
# DEV-2: kernel is pure JVM; Android-surface utilities moved to :serenity-app.
kernel_mc="serenity-app/src/main/kotlin/us/nineworlds/serenity/android/mediacodec/MediaCodecInfoUtil.kt"
kernel_ctx="serenity-app/src/main/kotlin/us/nineworlds/serenity/android/injection/ApplicationContext.kt"
if [ -f "$kernel_mc" ] && [ -f "$kernel_ctx" ]; then
  report "R-007" PASS   "folded sources present in :serenity-app (DEV-2 destination, verbatim from :serenity-android-common)"
else
  report "R-007" FAIL   "missing $kernel_mc and/or $kernel_ctx"
  fail=1
fi
if [ -d serenity-android-common ]; then
  report "R-007" FAIL   "serenity-android-common/ directory still exists (fold incomplete)"
  fail=1
else
  report "R-007" PASS   "old module directory removed"
fi

# R-008 — settings must not include the folded module; no dangling edges.
if grep -q 'serenity-android-common' settings.gradle 2>/dev/null; then
  report "R-008" FAIL   "settings.gradle still references serenity-android-common"
  fail=1
else
  report "R-008" PASS   "settings.gradle has no serenity-android-common include"
fi
edge_hits=$(grep -rn 'project(":serenity-android-common")' --include="*.gradle.kts" . 2>/dev/null | grep -v '/build/' | wc -l)
if [ "$edge_hits" -eq 0 ]; then
  report "R-008" PASS   "no project(:serenity-android-common) edges remain"
else
  report "R-008" FAIL   "$edge_hits dangling edges to :serenity-android-common:"
  grep -rn 'project(":serenity-android-common")' --include="*.gradle.kts" . | grep -v '/build/'
  fail=1
fi

# R-011 — subtitle-converter must STILL be present (scheduled, not executed).
if grep -q ":subtitle-converter" settings.gradle 2>/dev/null; then
  if grep -B3 ':subtitle-converter' settings.gradle | grep -qi 'scheduled'; then
    report "R-011" PASS   ":subtitle-converter present with scheduled-removal marker"
  else
    report "R-011" FAIL   ":subtitle-converter present but missing scheduled-removal marker"
    fail=1
  fi
else
  report "R-011" FAIL   ":subtitle-converter missing from settings (removed without approval — anti-overreach violation)"
  fail=1
fi

echo
if [ "$fail" -eq 0 ]; then
  echo "GATE: PASS"
else
  echo "GATE: FAIL"
fi
exit $fail
