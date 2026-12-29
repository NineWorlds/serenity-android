#!/usr/bin/env bash
# SPEC-001 gate: build-config source-set reference check
# Invariant (R-003/B4): serenity-app/build.gradle.kts must not name
# src/main/java or src/test/java after consolidation.
# Exit 0 = pass (no references), exit 1 = fail.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

TARGET="serenity-app/build.gradle.kts"

MATCHES=$(grep -n 'src/main/java\|src/test/java' "$TARGET" || true)
if [[ -z "$MATCHES" ]]; then
  echo "PASS: $TARGET contains no java-root references"
  exit 0
fi

echo "FAIL: $TARGET still references java source roots:"
echo "$MATCHES"
echo "  → see SPEC-001 Task 4.2"
exit 1
