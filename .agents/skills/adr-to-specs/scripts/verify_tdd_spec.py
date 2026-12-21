#!/usr/bin/env python3
"""
verify_tdd_spec.py — Enforce the RED→GREEN→REFACTOR gold standard on a TDD spec file.

Validates that a TDD spec Markdown file strictly follows the pattern established in:
  prompts/plans/agentloop_state_machine/agentloop_state_machine.md

Usage:
    python3 scripts/verify_tdd_spec.py <path/to/spec.md>
    python3 scripts/verify_tdd_spec.py <path/to/spec.md> --strict
    python3 scripts/verify_tdd_spec.py --help

Exit codes:
    0  All checks passed
    1  One or more violations found
    2  File not found / unreadable

Task label vocabulary (as seen in the gold standard)
-----------------------------------------------------
    RED        — starts a new failing-test cycle that requires a GREEN task to follow
    RED_FREE   — starts a new test that Verify **GREEN** with no additional code
                 (the existing production code already satisfies it; no GREEN task needed)
    GREEN      — adds minimal production code to make the preceding RED pass
    REFACTOR   — cleans up after GREEN; never while RED
    OTHER      — setup / verify / baseline / documentation tasks

Rules enforced:
    R01  Phase 1 must be named "Discovery" or "Setup" (case-insensitive)
    R02  Phase 1 must contain tasks 1.1 through 1.5
    R03  A documentation/diagram update phase must exist before the final phase
    R04  The final phase must be named "Final Verification" or "Coverage" (case-insensitive)
    R05  Every behaviour phase must contain at least one RED or RED_FREE task
    R06  Every behaviour phase must contain at least one GREEN task
    R07  Every behaviour phase must contain at least one REFACTOR task
    R08  No pure horizontal slicing — a RED (non-free) task must not follow another RED (non-free)
         without an intervening GREEN
    R09  RED→GREEN vertical order: every plain RED task must be followed (within the phase)
         by a GREEN before the next plain RED appears
    R10  REFACTOR must never appear before the first GREEN in a phase
    R11  Every phase must end with [WAIT FOR APPROVAL]
    R12  A TDD Behavior Inventory table must be present in the spec
    R13  The wiring/integration phase must not contain any RED or RED_FREE tasks
         (it is GREEN-only; the regression harness is the existing test suite)
    R14  Phase 1 must not contain any RED, RED_FREE, GREEN, or REFACTOR task labels
         (it is discovery/setup only — no TDD cycles here)
"""

import argparse
import re
import sys
from dataclasses import dataclass, field
from pathlib import Path
from typing import Optional


# ---------------------------------------------------------------------------
# Data structures
# ---------------------------------------------------------------------------

@dataclass
class Task:
    phase_index: int       # 1-based phase number
    task_number: str       # e.g. "3.2"
    label: str             # RED | RED_FREE | GREEN | REFACTOR | OTHER
    raw_line: str
    line_number: int


@dataclass
class Phase:
    index: int             # 1-based
    title: str             # Full heading text
    tasks: list = field(default_factory=list)
    has_wait_for_approval: bool = False
    line_number: int = 0


@dataclass
class Violation:
    rule: str
    phase_index: Optional[int]
    line_number: Optional[int]
    message: str

    def __str__(self) -> str:
        location = []
        if self.phase_index is not None:
            location.append(f"Phase {self.phase_index}")
        if self.line_number is not None:
            location.append(f"line {self.line_number}")
        loc_str = f" [{', '.join(location)}]" if location else ""
        return f"  {self.rule}{loc_str}: {self.message}"


# ---------------------------------------------------------------------------
# Parsing
# ---------------------------------------------------------------------------

PHASE_HEADING_RE = re.compile(r"^##\s+Phase\s+(\S+):\s+(.+)$", re.IGNORECASE)

# A task line is the checkbox line itself.  The body text of a multi-line task
# continues on indented lines — we collect those too to detect "free GREEN" markers.
TASK_LINE_RE = re.compile(
    r"^-\s+\[[ xX]\]\s+Task\s+([\d\.N\-]+):\s+(.+)$",
    re.IGNORECASE,
)

# Continuation line: indented (2+ spaces) and not a new task / heading / fence
CONTINUATION_RE = re.compile(r"^ {2,}(.+)$")

RED_BOLD_RE      = re.compile(r"\*\*RED\*\*",      re.IGNORECASE)
GREEN_BOLD_RE    = re.compile(r"\*\*GREEN\*\*",     re.IGNORECASE)
REFACTOR_BOLD_RE = re.compile(r"\*\*REFACTOR\*\*", re.IGNORECASE)

# Bold markers stripped for free-GREEN detection (text contains **GREEN** not plain 'green')
BOLD_STRIP_RE = re.compile(r"\*{1,3}")

# Phrases that indicate "this RED resolves without new production code".
# Matched against the bold-stripped full task text so **GREEN** → GREEN before matching.
FREE_GREEN_RE = re.compile(
    r"(verify\s+green\s+with\s+no\s+(additional|new)\s+code"
    r"|falls?\s+out\s+for\s+free"
    r"|no\s+(additional|new)\s+code\s+needed"
    r"|green\s+with\s+no\s+additional)",
    re.IGNORECASE,
)

# A RED task whose verify line ends with bare "Verify GREEN." (no "with no additional code"
# qualifier) AND whose task body contains NO second RED verification (i.e. the final
# stated outcome is GREEN, not RED) is also a self-resolving / free-GREEN RED.
# This pattern catches the gold-standard usage:  "Add field if missing. Verify GREEN."
VERIFY_GREEN_TERMINAL_RE = re.compile(
    r"verify\s+green\s*[.!]?\s*$",
    re.IGNORECASE,
)
VERIFY_RED_TERMINAL_RE = re.compile(
    r"verify\s+red\s*[.!]?\s*$",
    re.IGNORECASE,
)

WAIT_FOR_APPROVAL_RE = re.compile(r"\[WAIT FOR APPROVAL\]", re.IGNORECASE)

BEHAVIOR_INVENTORY_RE = re.compile(r"##\s+TDD\s+Behavior\s+Inventory", re.IGNORECASE)


def _task_label(task_text_lines: list[str]) -> str:
    """
    Determine the label for a task given all its text lines (including continuations).

    Label hierarchy:
      1. If body contains **RED** AND any free-GREEN phrase → RED_FREE
      2. If body contains **RED** AND terminal verify line is GREEN (not RED) → RED_FREE
      3. If body contains **RED** (without free-GREEN signal) → RED
      4. If body contains **GREEN** (and no RED) → GREEN
      5. If body contains **REFACTOR** → REFACTOR
      6. Otherwise → OTHER

    NOTE: FREE_GREEN_RE is applied against bold-stripped text so that
    "Verify **GREEN** with no additional code" matches as expected.
    """
    full_text  = " ".join(task_text_lines)
    # Strip bold markers for free-GREEN phrase matching
    plain_text = BOLD_STRIP_RE.sub("", full_text)
    # Last non-empty line is the most reliable terminal-verify indicator
    last_line  = BOLD_STRIP_RE.sub("", task_text_lines[-1].strip()) if task_text_lines else ""

    has_red      = bool(RED_BOLD_RE.search(full_text))
    has_green    = bool(GREEN_BOLD_RE.search(full_text))
    has_refactor = bool(REFACTOR_BOLD_RE.search(full_text))

    # Primary free-GREEN signal: explicit "no additional code" phrase
    has_free = bool(FREE_GREEN_RE.search(plain_text))

    # Secondary free-GREEN signal: task opens with RED but the terminal verify
    # outcome stated in the body is GREEN (not RED).
    # This covers the gold-standard pattern:
    #   "**RED** — Add test: ...  Add field if missing. Verify **GREEN**."
    # where the author signals the test will pass without a dedicated GREEN task.
    if not has_free and has_red and has_green:
        ends_green = bool(VERIFY_GREEN_TERMINAL_RE.search(last_line))
        ends_red   = bool(VERIFY_RED_TERMINAL_RE.search(last_line))
        if ends_green and not ends_red:
            has_free = True

    if has_red and has_free:
        return "RED_FREE"
    if has_red:
        return "RED"
    if has_green:
        return "GREEN"
    if has_refactor:
        return "REFACTOR"
    return "OTHER"


def parse_spec(lines: list[str]) -> tuple[list[Phase], bool]:
    """
    Parse the spec file into Phase objects with Task children.
    Multi-line task bodies are accumulated so FREE_GREEN detection works correctly.
    Returns (phases, has_behavior_inventory).
    """
    phases: list[Phase] = []
    current_phase: Optional[Phase] = None
    has_behavior_inventory = False

    # State for accumulating multi-line task body
    pending_task_num: Optional[str] = None
    pending_task_lines: list[str] = []
    pending_task_lineno: int = 0

    def _flush_pending():
        nonlocal pending_task_num, pending_task_lines, pending_task_lineno
        if pending_task_num is not None and current_phase is not None:
            label = _task_label(pending_task_lines)
            current_phase.tasks.append(Task(
                phase_index=current_phase.index,
                task_number=pending_task_num,
                label=label,
                raw_line=pending_task_lines[0] if pending_task_lines else "",
                line_number=pending_task_lineno,
            ))
        pending_task_num = None
        pending_task_lines = []
        pending_task_lineno = 0

    for lineno, raw in enumerate(lines, start=1):
        line = raw.rstrip("\n")

        if BEHAVIOR_INVENTORY_RE.search(line):
            has_behavior_inventory = True

        # Phase heading — flush any pending task first
        phase_match = PHASE_HEADING_RE.match(line)
        if phase_match:
            _flush_pending()
            phase_num_str = phase_match.group(1)
            phase_title   = phase_match.group(2).strip()
            if phase_num_str.isdigit():
                phase_idx = int(phase_num_str)
            else:
                phase_idx = 1000 + len(phases)
            current_phase = Phase(
                index=phase_idx,
                title=phase_title,
                line_number=lineno,
            )
            phases.append(current_phase)
            continue

        if current_phase is None:
            continue

        # [WAIT FOR APPROVAL]
        if WAIT_FOR_APPROVAL_RE.search(line):
            _flush_pending()
            current_phase.has_wait_for_approval = True
            continue

        # New task line — flush previous task first
        task_match = TASK_LINE_RE.match(line)
        if task_match:
            _flush_pending()
            pending_task_num   = task_match.group(1)
            pending_task_lines = [task_match.group(2)]
            pending_task_lineno = lineno
            continue

        # Continuation line for the current task
        if pending_task_num is not None and CONTINUATION_RE.match(line):
            pending_task_lines.append(line.strip())
            continue

        # Any other line (heading, blank, fence, etc.) flushes pending
        _flush_pending()

    _flush_pending()
    return phases, has_behavior_inventory


# ---------------------------------------------------------------------------
# Classification helpers
# ---------------------------------------------------------------------------

def _title_matches(title: str, *keywords: str) -> bool:
    t = title.lower()
    return any(kw.lower() in t for kw in keywords)


def _is_discovery_phase(phase: Phase) -> bool:
    return _title_matches(phase.title, "discovery", "setup")


def _is_documentation_phase(phase: Phase) -> bool:
    return _title_matches(phase.title, "documentation", "diagram", "doc update", "docs")


def _is_final_phase(phase: Phase) -> bool:
    return _title_matches(phase.title, "final verification", "coverage", "final verif")


def _is_wiring_phase(phase: Phase) -> bool:
    return _title_matches(phase.title, "wiring", "integration", "migrate", "migration")


def _is_tracer_bullet_phase(phase: Phase) -> bool:
    return _title_matches(phase.title, "tracer bullet", "tracer")


def _is_behaviour_phase(phase: Phase) -> bool:
    """
    A behaviour phase drives new functionality with RED→GREEN→REFACTOR cycles.
    Excluded: Phase 1 (discovery), Tracer Bullet, Wiring, Documentation, Final Verification.
    """
    return (
        not _is_discovery_phase(phase)
        and not _is_tracer_bullet_phase(phase)
        and not _is_wiring_phase(phase)
        and not _is_documentation_phase(phase)
        and not _is_final_phase(phase)
        and phase.index != 1
    )


# ---------------------------------------------------------------------------
# Rule checkers
# ---------------------------------------------------------------------------

def check_r01_discovery_phase(phases: list[Phase]) -> list[Violation]:
    """R01: Phase 1 must be named Discovery or Setup."""
    if not phases:
        return [Violation("R01", None, None, "No phases found in spec.")]
    p1 = phases[0]
    if not _is_discovery_phase(p1):
        return [Violation(
            "R01", p1.index, p1.line_number,
            f'Phase 1 title "{p1.title}" does not contain "Discovery" or "Setup". '
            f'Phase 1 must always be the Discovery & Setup phase.',
        )]
    return []


def check_r02_phase1_tasks(phases: list[Phase]) -> list[Violation]:
    """R02: Phase 1 must contain tasks 1.1 through 1.5."""
    if not phases:
        return []
    p1 = phases[0]
    task_numbers = {t.task_number for t in p1.tasks}
    missing = {"1.1", "1.2", "1.3", "1.4", "1.5"} - task_numbers
    if missing:
        return [Violation(
            "R02", 1, p1.line_number,
            f"Phase 1 is missing required tasks: {sorted(missing)}. "
            f"Tasks 1.1–1.5 (manifest init, dep check, dir check, file-absent check, "
            f"baseline GREEN run) are mandatory.",
        )]
    return []


def check_r03_documentation_phase(phases: list[Phase]) -> list[Violation]:
    """R03: A documentation/diagram update phase must exist."""
    if not any(_is_documentation_phase(p) for p in phases):
        return [Violation(
            "R03", None, None,
            "No documentation/diagram update phase found. "
            "A dedicated phase for updating docs and .puml diagrams is required "
            "(see Phase 13 in agentloop_state_machine.md). "
            'Phase title must contain "Documentation", "Diagram", or "Docs".',
        )]
    return []


def check_r04_final_phase(phases: list[Phase]) -> list[Violation]:
    """R04: The final phase must be named Final Verification or Coverage."""
    if not phases:
        return []
    last = phases[-1]
    if not _is_final_phase(last):
        return [Violation(
            "R04", last.index, last.line_number,
            f'Last phase title "{last.title}" does not match "Final Verification" or "Coverage". '
            f'The final phase must always be Final Verification & Coverage.',
        )]
    return []


def check_r05_r06_r07_behaviour_phases_have_rgr(phases: list[Phase]) -> list[Violation]:
    """
    R05: Every behaviour phase has at least one RED or RED_FREE task.
    R06: Every behaviour phase has at least one GREEN task.
    R07: Every behaviour phase has at least one REFACTOR task.
    """
    violations = []
    for phase in phases:
        if not _is_behaviour_phase(phase):
            continue
        labels = {t.label for t in phase.tasks}
        if "RED" not in labels and "RED_FREE" not in labels:
            violations.append(Violation(
                "R05", phase.index, phase.line_number,
                f'Phase "{phase.title}" has no RED or RED_FREE tasks. '
                f"Every behaviour phase must start at least one RED cycle.",
            ))
        if "GREEN" not in labels:
            violations.append(Violation(
                "R06", phase.index, phase.line_number,
                f'Phase "{phase.title}" has no GREEN tasks. '
                f"Every behaviour phase must have at least one GREEN task "
                f"(RED_FREE tasks do not substitute for a GREEN task — they assert "
                f"existing code satisfies the test, but the first RED in the phase "
                f"still needs its own GREEN).",
            ))
        if "REFACTOR" not in labels:
            violations.append(Violation(
                "R07", phase.index, phase.line_number,
                f'Phase "{phase.title}" has no REFACTOR task. '
                f"Every behaviour phase must close with a REFACTOR task "
                f'(even if it states "No structural changes needed").',
            ))
    return violations


def check_r08_no_horizontal_slicing(phases: list[Phase]) -> list[Violation]:
    """
    R08: No horizontal slicing.
    A plain RED task must not follow another plain RED task without an intervening GREEN.
    RED_FREE tasks are exempt — they are self-contained and do not require a following GREEN task.
    """
    violations = []
    for phase in phases:
        if not _is_behaviour_phase(phase):
            continue
        last_plain_label = None
        for task in phase.tasks:
            if task.label == "RED":
                if last_plain_label == "RED":
                    violations.append(Violation(
                        "R08", phase.index, task.line_number,
                        f'Task {task.task_number}: plain RED follows plain RED with no GREEN in between. '
                        f'This is horizontal slicing. '
                        f'If the second test falls out for free, mark it RED_FREE '
                        f'(add "Verify GREEN with no additional code" to the task body).',
                    ))
                last_plain_label = "RED"
            elif task.label == "GREEN":
                last_plain_label = "GREEN"
            elif task.label == "REFACTOR":
                last_plain_label = "REFACTOR"
            # RED_FREE does not update last_plain_label — it is self-contained
    return violations


def check_r09_red_green_vertical_order(phases: list[Phase]) -> list[Violation]:
    """
    R09: Every plain RED task must be followed by a GREEN before the next plain RED.
    RED_FREE tasks are self-resolving and are excluded from this check.
    Sequence  RED … REFACTOR  (without an intervening GREEN) is a violation.
    """
    violations = []
    for phase in phases:
        if not _is_behaviour_phase(phase):
            continue
        # Filter to only plain RED, GREEN, REFACTOR (exclude RED_FREE and OTHER)
        labelled = [t for t in phase.tasks if t.label in ("RED", "GREEN", "REFACTOR")]
        for i, task in enumerate(labelled):
            if task.label == "RED" and i + 1 < len(labelled):
                next_task = labelled[i + 1]
                if next_task.label != "GREEN":
                    violations.append(Violation(
                        "R09", phase.index, task.line_number,
                        f'Task {task.task_number} is RED but the next labelled task '
                        f'({next_task.task_number}) is {next_task.label}, not GREEN. '
                        f'Every plain RED must be immediately followed by its GREEN. '
                        f'If the next test resolves without new code, '
                        f'mark it RED_FREE (add "Verify GREEN with no additional code").',
                    ))
    return violations


def check_r10_refactor_after_green(phases: list[Phase]) -> list[Violation]:
    """
    R10: REFACTOR must not appear before the first GREEN in any behaviour phase.
    """
    violations = []
    for phase in phases:
        if not _is_behaviour_phase(phase):
            continue
        seen_green = False
        for task in phase.tasks:
            if task.label == "GREEN":
                seen_green = True
            if task.label == "REFACTOR" and not seen_green:
                violations.append(Violation(
                    "R10", phase.index, task.line_number,
                    f'Task {task.task_number}: REFACTOR appears before the first GREEN. '
                    f'Never refactor while RED — reach GREEN first.',
                ))
    return violations


def check_r11_wait_for_approval(phases: list[Phase]) -> list[Violation]:
    """R11: Every phase must end with [WAIT FOR APPROVAL]."""
    violations = []
    for phase in phases:
        if not phase.has_wait_for_approval:
            violations.append(Violation(
                "R11", phase.index, phase.line_number,
                f'Phase "{phase.title}" is missing ### [WAIT FOR APPROVAL]. '
                f'Every phase must end with this gate — no exceptions.',
            ))
    return violations


def check_r12_behavior_inventory(has_inventory: bool) -> list[Violation]:
    """R12: The spec must contain a TDD Behavior Inventory table."""
    if not has_inventory:
        return [Violation(
            "R12", None, None,
            "No '## TDD Behavior Inventory' section found. "
            "This table is mandatory — it drives the phase count (behaviors first, "
            "phases second). Every TDD anchor from the spec-to-plan becomes a row.",
        )]
    return []


def check_r13_wiring_phase_green_only(phases: list[Phase]) -> list[Violation]:
    """R13: The wiring/integration phase must not contain RED or RED_FREE tasks."""
    violations = []
    for phase in phases:
        if not _is_wiring_phase(phase):
            continue
        bad_tasks = [t for t in phase.tasks if t.label in ("RED", "RED_FREE")]
        for t in bad_tasks:
            violations.append(Violation(
                "R13", phase.index, t.line_number,
                f'Task {t.task_number}: {t.label} task found in wiring/integration phase '
                f'"{phase.title}". This phase is GREEN-only — no new tests. '
                f'The existing test suites are the regression harness.',
            ))
    return violations


def check_r14_phase1_no_tdd_labels(phases: list[Phase]) -> list[Violation]:
    """R14: Phase 1 must not contain RED, RED_FREE, GREEN, or REFACTOR labels."""
    violations = []
    if not phases:
        return violations
    p1 = phases[0]
    for task in p1.tasks:
        if task.label in ("RED", "RED_FREE", "GREEN", "REFACTOR"):
            violations.append(Violation(
                "R14", 1, task.line_number,
                f'Task {task.task_number}: Phase 1 contains a {task.label} task. '
                f'Phase 1 is Discovery & Setup only — no TDD cycles belong here.',
            ))
    return violations


# ---------------------------------------------------------------------------
# Runner
# ---------------------------------------------------------------------------

ALL_CHECKERS = [
    check_r01_discovery_phase,
    check_r02_phase1_tasks,
    check_r03_documentation_phase,
    check_r04_final_phase,
    check_r05_r06_r07_behaviour_phases_have_rgr,
    check_r08_no_horizontal_slicing,
    check_r09_red_green_vertical_order,
    check_r10_refactor_after_green,
    check_r11_wait_for_approval,
    check_r13_wiring_phase_green_only,
    check_r14_phase1_no_tdd_labels,
]


def verify(spec_path: Path, strict: bool = False) -> int:
    try:
        lines = spec_path.read_text(encoding="utf-8").splitlines(keepends=True)
    except FileNotFoundError:
        print(f"ERROR: File not found: {spec_path}", file=sys.stderr)
        return 2
    except OSError as e:
        print(f"ERROR: Cannot read {spec_path}: {e}", file=sys.stderr)
        return 2

    phases, has_inventory = parse_spec(lines)

    violations: list[Violation] = []
    for checker in ALL_CHECKERS:
        violations.extend(checker(phases))
    violations.extend(check_r12_behavior_inventory(has_inventory))

    violations.sort(key=lambda v: (v.phase_index or 9999, v.line_number or 0))

    # ------------------------------------------------------------------
    # Summary header
    # ------------------------------------------------------------------
    print(f"\n{'='*70}")
    print(f"  TDD Spec Verifier — {spec_path.name}")
    print(f"{'='*70}")
    print(f"  Phases found    : {len(phases)}")
    print(f"  Behavior table  : {'YES' if has_inventory else 'NO ← VIOLATION'}")

    behaviour_phases = [p for p in phases if _is_behaviour_phase(p)]
    wiring_phases    = [p for p in phases if _is_wiring_phase(p)]
    doc_phases       = [p for p in phases if _is_documentation_phase(p)]
    print(f"  Behaviour phases: {len(behaviour_phases)}")
    print(f"  Wiring phases   : {len(wiring_phases)}")
    print(f"  Doc phases      : {len(doc_phases)}")

    # Per-phase label summary
    print()
    print(f"  {'Phase':<8}  {'Title':<45}  {'Labels'}")
    print(f"  {'-'*8}  {'-'*45}  {'-'*30}")
    for p in phases:
        label_counts: dict[str, int] = {}
        for t in p.tasks:
            label_counts[t.label] = label_counts.get(t.label, 0) + 1
        label_str = "  ".join(f"{lbl}×{cnt}" for lbl, cnt in sorted(label_counts.items()))
        flag = ""
        if _is_behaviour_phase(p):
            flag = " [behaviour]"
        elif _is_wiring_phase(p):
            flag = " [wiring]"
        elif _is_documentation_phase(p):
            flag = " [docs]"
        elif _is_final_phase(p):
            flag = " [final]"
        elif p.index == 1 or _is_discovery_phase(p):
            flag = " [discovery]"
        elif _is_tracer_bullet_phase(p):
            flag = " [tracer]"
        title_short = (p.title[:43] + "..") if len(p.title) > 45 else p.title
        print(f"  P{p.index:<7}  {title_short:<45}  {label_str or '(none)'}{flag}")

    print()

    if not violations:
        print("  ✅  ALL CHECKS PASSED — spec follows the RED→GREEN→REFACTOR gold standard.\n")
        return 0

    by_rule: dict[str, list[Violation]] = {}
    for v in violations:
        by_rule.setdefault(v.rule, []).append(v)

    print(f"  ❌  {len(violations)} VIOLATION(S) FOUND across {len(by_rule)} rule(s):\n")
    for rule_id in sorted(by_rule.keys()):
        rule_violations = by_rule[rule_id]
        print(f"  [{rule_id}]  ({len(rule_violations)} occurrence(s))")
        for v in rule_violations:
            print(str(v))
        print()

    print(f"{'='*70}\n")
    return 1


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------

def main() -> None:
    parser = argparse.ArgumentParser(
        description=(
            "Verify a TDD spec Markdown file enforces strict RED→GREEN→REFACTOR "
            "per the agentloop_state_machine.md gold standard."
        ),
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=__doc__,
    )
    parser.add_argument(
        "spec",
        type=Path,
        help="Path to the TDD spec .md file to verify.",
    )
    parser.add_argument(
        "--strict",
        action="store_true",
        default=False,
        help="Exit 1 on any violation (default behaviour; flag is for CI labelling).",
    )
    args = parser.parse_args()
    sys.exit(verify(args.spec, strict=args.strict))


if __name__ == "__main__":
    main()
