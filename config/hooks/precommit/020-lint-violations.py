#!/usr/bin/env python3
#
# detekt pre-commit sub-hook (for multihooks.py).
#
# Installed by gradle/plugins/git-hooks.gradle.kts into
# .git/hooks/pre-commit.d/ and executed by multihooks.py with the repo root
# as the working directory. Runs AFTER 010-ktlint-format.sh so detekt lints
# the freshly formatted, re-staged content.
#
# Blocks the commit when any detekt violation falls inside the staged change
# set. "Change set" means the full span of every hunk in `git diff --cached`
# (-U3), i.e. added lines plus their surrounding context lines — including
# pre-existing violations that sit inside a hunk you touched. The staged
# hunk diff is computed against the index, so it is unaffected by the
# stash-restore dance performed below.
#
# Violations outside any staged hunk span are reported as informational and
# do not block. Deleted files are skipped; renames are NOT detected
# (--no-renames, matching 010-ktlint-format.sh), so every line of a renamed
# file counts as changed.
#
# All violations intersecting the change set are written to
# build/reports/detekt-staged-violations.txt (repo-root build dir) in an
# LLM-friendly format: file, rule id, message, and line number per finding.
#
# Modules with the detekt plugin applied. Only the modules that contain
# staged files are linted. Edit this list when the module set changes.
#
# Bypass: git commit --no-verify skips this hook along with all others.

import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

# Modules with the detekt plugin applied, mapped to (gradle_task, report_xml).
# Only modules containing staged files are linted.
# Edit this mapping when the module set changes.
DETEKT_MODULE_TASKS = {
    "core:domain": ("detektMainJvm", "mainJvm.xml"),
    "core:infrastructure": ("detektMainJvm", "mainJvm.xml"),
    "core:presentation": ("detektMainJvm", "mainJvm.xml"),
    "core:providers:koog": ("detektMainJvm", "mainJvm.xml"),
    "features:acp": ("detektMainJvm", "mainJvm.xml"),
    "features:mcp": ("detektMainJvm", "mainJvm.xml"),
    "jvm:cli": ("detektMain", "main.xml"),
    "jvm:scripting": ("detektMain", "main.xml"),
}

KOTLIN_EXTENSIONS = (".kt", ".kts")
UNSTAGED_DIFF_FILE = ".git/unstaged-detekt-git-hook.diff"
REPORT_FILE = os.path.join("build", "reports", "detekt-staged-violations.txt")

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
    for module in DETEKT_MODULE_TASKS:
        module_dir = module.replace(":", "/")
        if path.startswith(module_dir + "/"):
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


def run_detekt(modules):
    """Run the type-resolved detekt task for each affected module. Returns True on success."""
    for module in modules:
        task, _ = DETEKT_MODULE_TASKS[module]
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


def parse_detekt_report(module, repo_root):
    """Extract violations from a module's type-resolved Checkstyle XML report."""
    _, report_name = DETEKT_MODULE_TASKS[module]
    report = os.path.join(
        module.replace(":", os.sep), "build", "reports", "detekt", report_name
    )
    if not os.path.isfile(report):
        return []
    violations = []
    try:
        tree = ET.parse(report)
    except ET.ParseError as error:
        sys.stderr.write(
            "Warning: could not parse {}: {}\n".format(report, error)
        )
        return []
    for file_element in tree.getroot().findall("file"):
        absolute_path = file_element.get("name", "")
        if absolute_path.startswith(repo_root + os.sep):
            path = absolute_path[len(repo_root) + 1:]
        else:
            path = absolute_path
        for error in file_element.findall("error"):
            violations.append({
                "path": path,
                "line": int(error.get("line", "0")),
                "rule": error.get("source", "").replace("detekt.", ""),
                "message": error.get("message", ""),
            })
    return violations


def staged_hunk_spans():
    """Full new-side line span of every hunk, per staged Kotlin file.

    The span covers added lines plus their -U3 context lines, so
    pre-existing violations inside a touched hunk are included.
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
    """True when the violation's line falls inside any staged hunk span."""
    for start, end in spans.get(violation["path"], []):
        if start <= violation["line"] <= end:
            return True
    return False


def write_report(blocking, informational):
    """Write the LLM-facing violation report. Returns the report text."""
    lines = []
    lines.append("DETEKT PRE-COMMIT VIOLATIONS")
    lines.append("============================")
    if blocking:
        lines.append(
            "Commit blocked: {} violation(s) found on staged change-set lines.".format(
                len(blocking)
            )
        )
        lines.append("Report: {}".format(REPORT_FILE))
        lines.append("Fix each violation below, re-stage, and commit again.")
    else:
        lines.append(
            "No violations on staged change-set lines. "
            "{} informational violation(s) elsewhere in staged files.".format(
                len(informational)
            )
        )
    lines.append("")

    def emit(violations, tag):
        current_file = None
        for violation in sorted(violations, key=lambda v: (v["path"], v["line"])):
            if violation["path"] != current_file:
                current_file = violation["path"]
                lines.append("FILE: {}".format(current_file))
            lines.append(
                "  [{}] [L{}] {} | message: \"{}\"".format(
                    tag, violation["line"], violation["rule"],
                    violation["message"]
                )
            )

    emit(blocking, "BLOCKING")
    emit(informational, "INFO")
    lines.append("")
    if blocking:
        lines.append(
            "SUMMARY: {} violation(s) on staged lines; {} informational. Commit refused.".format(
                len(blocking), len(informational)
            )
        )
    else:
        lines.append(
            "SUMMARY: 0 violation(s) on staged lines; {} informational. Commit allowed.".format(
                len(informational)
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
        print("No staged files in detekt-enabled modules.")
        return 0

    clear_stale_report()

    print("Running detekt over these files:")
    for path in staged:
        print(path)

    stashed = stash_unstaged()
    try:
        if not run_detekt(modules):
            return 1

        spans = staged_hunk_spans()
        all_violations = []
        for module in modules:
            all_violations.extend(parse_detekt_report(module, repo_root))

        blocking = [
            v for v in all_violations if violation_in_change_set(v, spans)
        ]
        staged_paths = set(spans.keys())
        informational = [
            v for v in all_violations
            if not violation_in_change_set(v, spans) and v["path"] in staged_paths
        ]
    finally:
        if stashed:
            restore_unstaged()

    write_report(blocking, informational)

    if blocking:
        print(
            "{} detekt violation(s) found on staged change-set lines. "
            "Commit refused.".format(len(blocking)),
            file=sys.stderr,
        )
        print(
            "See {} for the full list: rule, message, and line number.".format(
                REPORT_FILE
            ),
            file=sys.stderr,
        )
        return 1

    print("Completed detekt hook. No violations on staged change-set lines.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
