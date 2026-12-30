#!/usr/bin/env python3
#
# Android Lint pre-commit sub-hook (for multihooks.py).
#
# Installed by gradle/plugins/git-hooks.gradle.kts into
# .git/hooks/pre-commit.d/ and executed by multihooks.py with the repo root
# as the working directory. Runs AFTER 010-ktlint-format.sh so lint analyzes
# the freshly formatted, re-staged content.
#
# Blocks the commit when any lint issue with severity Error or Fatal falls
# inside the staged change set. "Change set" means the full span of every
# hunk in `git diff --cached` (-U3), i.e. added lines plus their surrounding
# context lines — including pre-existing issues that sit inside a hunk you
# touched. The staged hunk diff is computed against the index, so it is
# unaffected by the stash-restore dance performed below.
#
# The gate is issue-agnostic: classification reads only the report's
# severity attribute, never an issue id. Stock AGP issues, the custom
# :lint-rules detectors, and future detectors all flow through the same
# policy. Severity strings outside the known vocabulary (Error, Fatal,
# Warning, Informational) are treated as advisory (fail-open) and logged.
#
# Issues outside any staged hunk span are reported as context and do not
# block, regardless of severity. Deleted files are skipped; renames are NOT
# detected (--no-renames, matching 010-ktlint-format.sh), so every line of a
# renamed file counts as changed.
#
# Findings intersecting the change set are written to
# build/reports/lint-staged-violations.txt (repo-root build dir) in an
# LLM-friendly format: file, issue id, severity, message, and line number
# per finding, grouped into BLOCKING and ADVISORY sections.
#
# Modules with lint enabled. Only the modules that contain staged files are
# linted. Edit this mapping when the module set changes.
#
# Bypass: git commit --no-verify skips this hook along with all others.

import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

# Modules with lint wired, mapped to (gradle_task, report_xml).
# serenity-common uses the standalone com.android.lint plugin: variant-less
# task and variant-less report name. The Android modules use variant-suffixed
# reports (verified against real reports, SPEC-06 Phase 1 discovery).
# Only modules containing staged files are linted.
# Edit this mapping when the module set changes.
LINT_MODULE_TASKS = {
    "serenity-app": ("lintDebug", "lint-results-debug.xml"),
    "emby-lib": ("lintDebug", "lint-results-debug.xml"),
    "jellyfin-lib": ("lintDebug", "lint-results-debug.xml"),
    "serenity-common": ("lint", "lint-results.xml"),
}

# Severity strings lint writes into the XML report's severity attribute that
# refuse the commit when they intersect the staged change set. Everything
# else is advisory; unknown strings fail open (advisory) with a warning.
BLOCKING_SEVERITIES = frozenset(("Error", "Fatal"))
KNOWN_ADVISORY_SEVERITIES = frozenset(("Warning", "Informational"))

KOTLIN_EXTENSIONS = (".kt", ".kts")
UNSTAGED_DIFF_FILE = ".git/unstaged-lint-git-hook.diff"
REPORT_FILE = os.path.join("build", "reports", "lint-staged-violations.txt")

# @@ -a,b +c,d @@  — capture the new-side start line (c) and count (d).
HUNK_HEADER_RE = re.compile(r"^@@ -\d+(?:,\d+)? \+(\d+)(?:,(\d+))? @@")


def git(*args):
    """Run a git command, returning stdout as text."""
    result = subprocess.run(
        ["git"] + list(args), capture_output=True, text=True
    )
    if result.returncode != 0:
        sys.stderr.write(result.stderr)
        raise SystemExit("Error: git {} failed.".format(" ".join(args)))
    return result.stdout


def staged_kotlin_files():
    """Staged .kt/.kts files, excluding deletions. Repo-relative paths."""
    output = git("diff", "--cached", "--no-renames", "--name-status", "--no-color")
    files = []
    for line in output.splitlines():
        parts = line.split("\t")
        if len(parts) < 2 or parts[0] == "D":
            continue
        path = parts[-1]
        if path.endswith(KOTLIN_EXTENSIONS):
            files.append(path)
    return files


def module_for(path):
    """Map a repo-relative file path to its Gradle project id, or None."""
    for module in LINT_MODULE_TASKS:
        if path.startswith(module + "/"):
            return module
    return None


def affected_modules(files):
    modules = set()
    for path in files:
        module = module_for(path)
        if module is not None:
            modules.add(module)
    return sorted(modules)


def stash_unstaged():
    """Revert unstaged changes so the working tree matches the index."""
    result = subprocess.run(
        ["git", "diff", "--binary", "--color=never", "--diff-filter=d"],
        capture_output=True, text=True
    )
    if result.returncode != 0:
        sys.stderr.write(result.stderr)
        raise SystemExit("Error: git diff (unstaged) failed.")
    if not result.stdout:
        return False
    with open(UNSTAGED_DIFF_FILE, "w") as handle:
        handle.write(result.stdout)
    apply_result = subprocess.run(
        ["git", "apply", "-R", UNSTAGED_DIFF_FILE], capture_output=True, text=True
    )
    if apply_result.returncode != 0:
        sys.stderr.write(apply_result.stderr)
        raise SystemExit("Error: could not stash unstaged changes.")
    return True


def restore_unstaged():
    """Re-apply the stashed unstaged changes."""
    if not os.path.isfile(UNSTAGED_DIFF_FILE):
        return
    subprocess.run(
        ["git", "apply", "--ignore-whitespace", UNSTAGED_DIFF_FILE],
        capture_output=True, text=True
    )
    os.remove(UNSTAGED_DIFF_FILE)


def run_lint(modules):
    """Run the lint task for each affected module. Returns True on success."""
    for module in modules:
        task, _ = LINT_MODULE_TASKS[module]
        print("Running :{}:{}...".format(module, task))
        result = subprocess.run(
            ["./gradlew", ":{}:{}".format(module, task)]
        )
        if result.returncode != 0:
            print(
                "Error: {} task failed for module {}. "
                "Aborting commit.".format(task, module),
                file=sys.stderr,
            )
            return False
    return True


def classify_severity(severity):
    """Map a lint XML severity string to BLOCKING or ADVISORY (fail-open).

    Unknown severity strings are treated as advisory and logged to stderr so
    an unexpected lint vocabulary change can never escalate to a block.
    """
    if severity in BLOCKING_SEVERITIES:
        return "BLOCKING"
    if severity not in KNOWN_ADVISORY_SEVERITIES:
        sys.stderr.write(
            "Warning: unknown lint severity '{}' treated as advisory.\n".format(
                severity
            )
        )
    return "ADVISORY"


def parse_lint_report(module, repo_root):
    """Extract findings from a module's lint XML report.

    Returns one finding per <location> carrying a file attribute (an issue
    can span several locations); each finding carries path (repo-relative),
    line, issue id, severity, message, and the classified tier.
    """
    _, report_name = LINT_MODULE_TASKS[module]
    report = os.path.join(module, "build", "reports", report_name)
    if not os.path.isfile(report):
        return []
    findings = []
    try:
        tree = ET.parse(report)
    except ET.ParseError as error:
        sys.stderr.write(
            "Warning: could not parse {}: {}\n".format(report, error)
        )
        return []
    for issue in tree.getroot().findall("issue"):
        severity = issue.get("severity", "")
        tier = classify_severity(severity)
        for location in issue.findall("location"):
            absolute_path = location.get("file", "")
            if not absolute_path:
                continue
            if absolute_path.startswith(repo_root + os.sep):
                path = absolute_path[len(repo_root) + 1:]
            else:
                path = absolute_path
            findings.append({
                "path": path,
                "line": int(location.get("line", "0") or "0"),
                "rule": issue.get("id", ""),
                "severity": severity,
                "tier": tier,
                "message": issue.get("message", ""),
            })
    return findings


def staged_hunk_spans():
    """Full new-side line span of every hunk, per staged Kotlin file.

    The span covers added lines plus their -U3 context lines, so
    pre-existing issues inside a touched hunk are included.
    """
    output = git("diff", "--cached", "--no-renames", "--no-color", "-U3")
    spans = {}
    current_file = None
    for line in output.splitlines():
        if line.startswith("+++ b/"):
            current_file = line[len("+++ b/"):]
        elif line.startswith("+++ /dev/null"):
            current_file = None
        elif line.startswith("diff --git"):
            header_match = re.search(r"^diff --git a/(\S+) b/(\S+)$", line)
            if header_match:
                current_file = header_match.group(2)
        elif line.startswith("@@"):
            if current_file is None or not current_file.endswith(KOTLIN_EXTENSIONS):
                continue
            match = HUNK_HEADER_RE.match(line)
            if match:
                start = int(match.group(1))
                count = int(match.group(2) or "1")
                if count > 0:
                    spans.setdefault(current_file, []).append((start, start + count - 1))
    return spans


def violation_in_change_set(violation, spans):
    """True when the finding's line falls inside any staged hunk span."""
    for start, end in spans.get(violation["path"], []):
        if start <= violation["line"] <= end:
            return True
    return False


def write_report(blocking, advisory, staged_paths):
    """Write the LLM-facing findings report. Returns the report text."""
    lines = []
    lines.append("LINT PRE-COMMIT VIOLATIONS")
    lines.append("==========================")
    if blocking:
        lines.append(
            "Commit blocked: {} Error/Fatal finding(s) on staged change-set lines.".format(
                len(blocking)
            )
        )
        lines.append("Report: {}".format(REPORT_FILE))
        lines.append("Fix each finding below, re-stage, and commit again.")
    else:
        lines.append(
            "No blocking findings on staged change-set lines. "
            "{} advisory finding(s) in staged files.".format(
                len(advisory)
            )
        )
    lines.append("")

    def emit(findings, tag_for):
        current_file = None
        for finding in sorted(findings, key=lambda v: (v["path"], v["line"])):
            if finding["path"] != current_file:
                current_file = finding["path"]
                lines.append("FILE: {}".format(current_file))
            lines.append(
                "  [{}] [L{}] [{}] {} | message: \"{}\"".format(
                    tag_for(finding), finding["line"], finding["severity"],
                    finding["rule"], finding["message"]
                )
            )

    def advisory_tag(finding):
        if finding["path"] not in staged_paths:
            return "CONTEXT"
        return "ADVISORY"

    emit(blocking, lambda finding: "BLOCKING")
    emit(advisory, advisory_tag)
    lines.append("")
    if blocking:
        lines.append(
            "SUMMARY: {} blocking finding(s) on staged lines; {} advisory. Commit refused.".format(
                len(blocking), len(advisory)
            )
        )
    else:
        lines.append(
            "SUMMARY: 0 blocking finding(s) on staged lines; {} advisory. Commit allowed.".format(
                len(advisory)
            )
        )
    report_text = "\n".join(lines) + "\n"
    report_dir = os.path.dirname(REPORT_FILE)
    if report_dir:
        os.makedirs(report_dir, exist_ok=True)
    with open(REPORT_FILE, "w") as handle:
        handle.write(report_text)
    return report_text


def clear_stale_report():
    """Remove a leftover report from an earlier failed run."""
    try:
        os.remove(REPORT_FILE)
    except OSError:
        pass


def main():
    repo_root = git("rev-parse", "--show-toplevel").strip()

    staged = staged_kotlin_files()
    if not staged:
        print("No Kotlin staged files.")
        return 0

    modules = affected_modules(staged)
    if not modules:
        print("No staged files in lint-enabled modules.")
        return 0

    clear_stale_report()

    print("Running lint over these files:")
    for path in staged:
        print(path)

    stashed = stash_unstaged()
    try:
        if not run_lint(modules):
            return 1

        spans = staged_hunk_spans()
        all_findings = []
        for module in modules:
            all_findings.extend(parse_lint_report(module, repo_root))

        staged_paths = set(spans.keys())
        blocking = [
            f for f in all_findings
            if f["tier"] == "BLOCKING" and violation_in_change_set(f, spans)
        ]
        advisory = []
        for finding in all_findings:
            if finding in blocking:
                continue
            if finding["path"] not in staged_paths:
                continue
            if not violation_in_change_set(finding, spans):
                advisory.append(finding)
            elif finding["tier"] == "ADVISORY":
                advisory.append(finding)
    finally:
        if stashed:
            restore_unstaged()

    write_report(blocking, advisory, staged_paths)

    if blocking:
        print(
            "{} lint finding(s) with Error/Fatal severity on staged change-set lines. "
            "Commit refused.".format(len(blocking)),
            file=sys.stderr,
        )
        print(
            "See {} for the full list: issue id, severity, message, and line number.".format(
                REPORT_FILE
            ),
            file=sys.stderr,
        )
        return 1

    print("Completed lint hook. No blocking findings on staged change-set lines.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
