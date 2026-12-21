#!/usr/bin/env python3
"""
verify_adr_coverage.py — Verify that every ADR requirement is covered by at least one spec.

Usage:
    python3 scripts/verify_adr_coverage.py <requirements.yml> <spec1.md> [spec2.md ...]
    python3 scripts/verify_adr_coverage.py --help

Exit codes:
    0  All requirements covered
    1  One or more requirements uncovered
    2  File not found / unreadable / malformed YAML

Requirements manifest format (YAML):
    Each entry in `requirements` must have:
      - id:          R-001          # unique identifier
        section:     "§4.3"         # ADR section reference
        description: "ExternalToolServer has field 'name', not 'serverName'"
        keywords:    ["ExternalToolServer", "val name", "name:"]
        # keywords: list of strings — at least ONE must appear in at least ONE spec
        # for the requirement to be considered covered.
        # Use exact token strings, not regexes.
        # Good keywords are specific enough to be meaningful:
        #   BAD:  ["name", "field"]         ← too generic
        #   GOOD: ["ExternalToolServer", "val name", ".name ="]

    Example:
        requirements:
          - id: R-001
            section: "§4.3"
            description: "ExternalToolServer field is 'name', not 'serverName'"
            keywords: ["ExternalToolServer.name", "val name: String", "copy(name"]

          - id: R-002
            section: "§4.3"
            description: "ToolSource has exactly 3 variants: BUILTIN, EXTENSION, MCP"
            keywords: ["BUILTIN, EXTENSION, MCP", "values().size == 3", "three variants"]

          - id: R-003
            section: "§4.6"
            description: "RunEnvironment third variant is Server not Acp"
            keywords: ["RunEnvironment.Server", "data object Server", "Server   : RunEnvironment"]

Coverage rule:
    A requirement is COVERED if its keywords appear (case-sensitive substring match)
    in at least one spec file — BUT the location of the match is checked against the
    requirement's `context` field:

      context: anywhere   (default) — keyword may match anywhere in the spec text.
      context: behavior   — keyword must match inside a BEHAVIORAL segment of the spec:
                            a task block (a '- [ ] Task N.N' bullet plus its continuation
                            lines) or a behavior-inventory table row ('| ... |').
                            This prevents 'mention-only' coverage, where a keyword like
                            `MaxTurnsReached` matches a variant list but the required
                            *test/classification behavior* was never specified.

    require_all: true                — ALL keywords must match (in the allowed segments,
                                        possibly different segments/files).
    require_all: false  (default)   — at least ONE keyword must match.

    A requirement is UNCOVERED if its context/require_all rule is not satisfied by any spec.

    This is deliberately conservative — it flags gaps without false-positives on
    requirements that happen to share common English words.  Author keywords carefully.
"""

import argparse
import re
import sys
from pathlib import Path

try:
    import yaml
except ImportError:
    print(
        "ERROR: PyYAML is required. Install with: pip install pyyaml",
        file=sys.stderr,
    )
    sys.exit(2)


# ---------------------------------------------------------------------------
# Data
# ---------------------------------------------------------------------------

class Requirement:
    def __init__(
        self,
        id_: str,
        section: str,
        description: str,
        keywords: list[str],
        context: str = "anywhere",
        require_all: bool = False,
    ):
        self.id = id_
        self.section = section
        self.description = description
        self.keywords = keywords
        self.context = context if context in ("anywhere", "behavior", "task") else "anywhere"
        self.require_all = require_all
        self.covered_by: list[str] = []      # spec filenames where coverage found
        self.matched_keywords: list[str] = []  # which keywords triggered coverage


# ---------------------------------------------------------------------------
# Loading
# ---------------------------------------------------------------------------

def load_requirements(path: Path) -> list[Requirement]:
    try:
        text = path.read_text(encoding="utf-8")
    except FileNotFoundError:
        print(f"ERROR: Requirements file not found: {path}", file=sys.stderr)
        sys.exit(2)
    except OSError as e:
        print(f"ERROR: Cannot read {path}: {e}", file=sys.stderr)
        sys.exit(2)

    try:
        data = yaml.safe_load(text)
    except yaml.YAMLError as e:
        print(f"ERROR: Malformed YAML in {path}: {e}", file=sys.stderr)
        sys.exit(2)

    if not isinstance(data, dict) or "requirements" not in data:
        print(
            f"ERROR: {path} must have a top-level 'requirements:' key.",
            file=sys.stderr,
        )
        sys.exit(2)

    reqs = []
    for i, entry in enumerate(data["requirements"]):
        if not isinstance(entry, dict):
            print(f"ERROR: Entry {i} in {path} is not a mapping.", file=sys.stderr)
            sys.exit(2)
        missing = [k for k in ("id", "section", "description", "keywords") if k not in entry]
        if missing:
            print(
                f"ERROR: Entry {i} in {path} is missing required keys: {missing}",
                file=sys.stderr,
            )
            sys.exit(2)
        kws = entry["keywords"]
        if not isinstance(kws, list) or not kws:
            print(
                f"ERROR: 'keywords' for requirement {entry['id']} must be a non-empty list.",
                file=sys.stderr,
            )
            sys.exit(2)
        reqs.append(Requirement(
            id_=str(entry["id"]),
            section=str(entry["section"]),
            description=str(entry["description"]),
            keywords=[str(k) for k in kws],
            context=str(entry.get("context", "anywhere")),
            require_all=bool(entry.get("require_all", False)),
        ))
    return reqs


def load_spec(path: Path) -> str:
    try:
        return path.read_text(encoding="utf-8")
    except FileNotFoundError:
        print(f"ERROR: Spec file not found: {path}", file=sys.stderr)
        sys.exit(2)
    except OSError as e:
        print(f"ERROR: Cannot read {path}: {e}", file=sys.stderr)
        sys.exit(2)


# ---------------------------------------------------------------------------
# Spec segmentation — for contextual (behavior/task) matching
# ---------------------------------------------------------------------------

_TASK_LINE_RE = re.compile(r"^\s*-\s*\[\s*[xX ]\s*\]\s*\*{0,2}Task\b")
_TABLE_ROW_RE = re.compile(r"^\s*\|.*\|\s*$")
_HEADING_RE = re.compile(r"^#{1,6}\s")


def segment_spec(text: str) -> tuple[set[str], set[str], set[str]]:
    """Split a spec into (task_blocks, behavior_rows, full_text) keyword haystacks.

    task_blocks: one string per task bullet, including continuation lines that belong
                 to the same task (indented/wrapped lines until the next task bullet,
                 table row, or heading).  Continuation lines carry most requirement
                 detail, so they must be part of the task's haystack.
    behavior_rows: '|' table rows (the TDD Behavior Inventory and verification tables).
    """
    task_blocks: list[str] = []
    behavior_rows: list[str] = []
    current_block: list[str] = []

    def flush() -> None:
        nonlocal current_block
        if current_block:
            task_blocks.append("\n".join(current_block))
            current_block = []

    for line in text.splitlines():
        if _TASK_LINE_RE.match(line):
            flush()
            current_block = [line]
            continue
        if _TABLE_ROW_RE.match(line):
            flush()
            behavior_rows.append(line)
            continue
        if _HEADING_RE.match(line):
            flush()
            continue
        if current_block:
            current_block.append(line)
    flush()

    return set(task_blocks), set(behavior_rows), {text}


# ---------------------------------------------------------------------------
# Coverage check
# ---------------------------------------------------------------------------

def _keyword_matches(
    kw: str,
    spec_name: str,
    haystacks: tuple[set[str], set[str], set[str]],
    req: Requirement,
    matched: list[tuple[str, str]],
) -> bool:
    """Try to match one keyword against a spec's segments per the requirement's context.

    Returns True when the requirement's context rule is satisfied by this spec.
    Appends (kw, spec_name) to `matched` for every successful match.
    """
    task_blocks, behavior_rows, full_text = haystacks
    if req.context == "anywhere":
        if any(kw in t for t in full_text):
            matched.append((kw, spec_name))
            return True
        return False

    # context: behavior / task — must land inside a task block or behavior row.
    task_hit = any(kw in t for t in task_blocks)
    row_hit = req.context == "behavior" and any(kw in t for t in behavior_rows)
    if task_hit or row_hit:
        matched.append((kw, spec_name))
        return True
    return False


def check_coverage(
    requirements: list[Requirement],
    spec_paths: list[Path],
) -> tuple[list[Requirement], list[Requirement]]:
    """
    Returns (covered, uncovered) requirement lists.
    Populates req.covered_by and req.matched_keywords for covered requirements.
    Honors per-requirement `context` (anywhere / behavior / task) and `require_all`.
    """
    spec_segments: dict[str, tuple[set[str], set[str], set[str]]] = {}
    spec_texts: dict[str, str] = {}
    for sp in spec_paths:
        text = load_spec(sp)
        spec_texts[sp.name] = text
        spec_segments[sp.name] = segment_spec(text)

    for req in requirements:
        matched: list[tuple[str, str]] = []
        for spec_name, haystacks in spec_segments.items():
            for kw in req.keywords:
                if _keyword_matches(kw, spec_name, haystacks, req, matched):
                    if not req.require_all:
                        break  # one match suffices
            if matched and not req.require_all:
                break
        if req.require_all:
            matched_kws = {kw for kw, _ in matched}
            if all(kw in matched_kws for kw in req.keywords):
                pass  # keep matched
            else:
                matched = []  # not all keywords found — treat as uncovered
        if matched:
            req.covered_by = sorted({s for _, s in matched})
            req.matched_keywords = [kw for kw, _ in matched]

    covered   = [r for r in requirements if r.covered_by]
    uncovered = [r for r in requirements if not r.covered_by]
    return covered, uncovered


# ---------------------------------------------------------------------------
# Reporting
# ---------------------------------------------------------------------------

def print_report(
    requirements: list[Requirement],
    covered: list[Requirement],
    uncovered: list[Requirement],
    spec_paths: list[Path],
) -> None:
    sep = "=" * 70

    print(f"\n{sep}")
    print("  ADR Coverage Verifier")
    print(sep)
    print(f"  Spec files checked : {len(spec_paths)}")
    print(f"  Requirements total : {len(requirements)}")
    print(f"  Covered            : {len(covered)}")
    print(f"  Uncovered          : {len(uncovered)}")
    print()

    if covered:
        print(f"  {'ID':<8}  {'Section':<8}  {'Description'}")
        print(f"  {'-'*8}  {'-'*8}  {'-'*50}")
        for r in covered:
            desc_short = (r.description[:50] + "..") if len(r.description) > 52 else r.description
            specs_short = ", ".join(r.covered_by[:2])
            if len(r.covered_by) > 2:
                specs_short += f" (+{len(r.covered_by)-2})"
            print(f"  ✅ {r.id:<6}  {r.section:<8}  {desc_short}")
            print(f"             {'':8}  → matched '{r.matched_keywords[0]}' in {specs_short}")
        print()

    if uncovered:
        print(f"  ❌  {len(uncovered)} UNCOVERED REQUIREMENT(S):\n")
        for r in uncovered:
            ctx = f"  [context: {r.context}{' + require_all' if r.require_all else ''}]" \
                if r.context != "anywhere" or r.require_all else ""
            print(f"  [{r.id}]  {r.section}: {r.description} {ctx}")
            print(f"          Keywords tried (no qualifying match in any spec):")
            for kw in r.keywords:
                print(f"            - {repr(kw)}")
            print()

    if not uncovered:
        print(f"  ✅  ALL REQUIREMENTS COVERED — every ADR requirement appears in at least one spec.\n")
    else:
        print(
            f"  ACTION REQUIRED: Add the missing requirements to the relevant spec(s).\n"
            f"  For each uncovered requirement, ensure at least one keyword from its\n"
            f"  'keywords' list appears verbatim in the spec text (in a task, context,\n"
            f"  or behavior inventory row).\n"
        )

    print(sep)
    print()


# ---------------------------------------------------------------------------
# CLI
# ---------------------------------------------------------------------------

def main() -> None:
    parser = argparse.ArgumentParser(
        description=(
            "Verify that every ADR requirement is covered by at least one spec file."
        ),
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=__doc__,
    )
    parser.add_argument(
        "requirements",
        type=Path,
        help="Path to the requirements YAML manifest.",
    )
    parser.add_argument(
        "specs",
        type=Path,
        nargs="+",
        help="One or more TDD spec .md files to check.",
    )
    args = parser.parse_args()

    requirements = load_requirements(args.requirements)
    covered, uncovered = check_coverage(requirements, args.specs)
    print_report(requirements, covered, uncovered, args.specs)

    sys.exit(0 if not uncovered else 1)


if __name__ == "__main__":
    main()
