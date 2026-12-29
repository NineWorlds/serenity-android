#!/usr/bin/env bash
# SPEC-001 gate: test java-root population check
# Invariant (R-002/B3): serenity-app/src/test/java must contain ZERO files
# after consolidation. Exit 0 = pass (root empty/absent), exit 1 = fail.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

TARGET="serenity-app/src/test/java"

if [[ ! -d "$TARGET" ]]; then
  echo "PASS: $TARGET does not exist (fully consolidated)"
  exit 0
fi

COUNT=$(find "$TARGET" -type f | wc -l)
if [[ "$COUNT" -eq 0 ]]; then
  echo "PASS: $TARGET contains 0 files"
  exit 0
fi

echo "FAIL: $TARGET contains $COUNT files (expected 0 after consolidation)"
echo "  → consolidation incomplete; see SPEC-001 Task 3.2"
exit 1
