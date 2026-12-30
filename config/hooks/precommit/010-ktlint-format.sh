#!/bin/sh
#
# ktlint pre-commit sub-hook (for multihooks.py).
#
# DISABLED (SPEC-06 Phase 4, 2026-12-30): NOT distributed by
# gradle/plugins/git-hooks.gradle.kts — no ktlint Gradle plugin is applied in
# this build (formatting is Spotless, which has no staged-subset mode), so
# the :$module:ktlintFormat invocations below have no task to call and the
# MODULES list (core:* / jvm:* / features:*) is stale for the current tree.
# Keeping this file for re-enable when the ktlint plugin lands; see the
# subHooks comment in git-hooks.gradle.kts.
#
# Adapted from the ktlint-gradle-plugin's generated pre-commit hook
# (https://github.com/jlleitschuh/ktlint-gradle, Apache-2.0).
#
# Formats only Kotlin files (.kt/.kts) staged for the commit, then re-stages
# any file the formatter rewrote. Unstaged work is temporarily pulled out of
# the way so the commit only picks up formatter output for staged content.
#
# Modules formatted: all core, jvm, and features modules.
# Edit MODULES below when the module set changes.

set +e

# Modules with the ktlint plugin applied. Filtered by the plugin per module:
# each module's tasks only see files under its own directory.
MODULES="core:domain core:infrastructure core:presentation core:providers:koog jvm:cli jvm:scripting jvm:extensions features:acp features:mcp features:acp-validation-test-suite"

CHANGED_FILES="$(git --no-pager diff --no-renames --name-status --no-color --cached | awk '$1 != "D" && $NF ~ /\.kts?$/ { print $NF }')"

if [ -z "$CHANGED_FILES" ]; then
    echo "No Kotlin staged files."
    exit 0
fi

# Stash-format-restore: format must see the staged content only. Any unstaged
# edits are saved to a diff, reverted, and re-applied after formatting.
# Exclude deleted files (--diff-filter=d) so git apply -R does not re-create deleted files.
diff_file=.git/unstaged-ktlint-git-hook.diff
git diff --binary --color=never --diff-filter=d > "$diff_file"
if [ -s "$diff_file" ]; then
    git apply -R "$diff_file"
fi

# Filter CHANGED_FILES to only include files that actually exist on disk after stash
EXISTING_FILES=""
for file in $CHANGED_FILES; do
    if [ -f "$file" ]; then
        EXISTING_FILES="$EXISTING_FILES $file"
    fi
done

if [ -z "$EXISTING_FILES" ]; then
    echo "No existing Kotlin staged files to format."
    if [ -s "$diff_file" ]; then
        git apply --ignore-whitespace "$diff_file"
    fi
    rm -f "$diff_file"
    exit 0
fi

echo "Running ktlint over these files:"
echo "$EXISTING_FILES"

gradle_exit_code=0
for module in $MODULES; do
    # Run without --quiet so that formatting errors are printed to the screen
    ./gradlew ":$module:ktlintFormat" -PinternalKtlintGitFilter="$EXISTING_FILES"
    gradle_exit_code=$?
    if [ $gradle_exit_code -ne 0 ]; then
        echo "Error: ktlintFormat failed in module $module. Aborting commit." >&2
        break
    fi
done

if [ $gradle_exit_code -eq 0 ]; then
    echo "Completed ktlint run."

    # Re-stage formatted files so the commit contains the formatted content.
    for file in $EXISTING_FILES; do
        if [ -f "$file" ]; then
            git add "$file"
            gradle_exit_code=$?
            if [ $gradle_exit_code -ne 0 ]; then
                echo "Error: git add failed for $file." >&2
                break
            fi
        fi
    done
else
    echo "ktlint run failed. Restoring unstaged changes and aborting commit." >&2
fi

if [ -s "$diff_file" ]; then
    git apply --ignore-whitespace "$diff_file"
fi
rm -f "$diff_file"
unset diff_file

if [ $gradle_exit_code -eq 0 ]; then
    echo "Completed ktlint hook."
else
    echo "ktlint hook failed with exit code $gradle_exit_code." >&2
fi
exit $gradle_exit_code
