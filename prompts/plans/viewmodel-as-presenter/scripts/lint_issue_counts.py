#!/usr/bin/env python3
"""Summarize a lint-results XML report: per-issue-id counts.

Usage: python3 lint_issue_counts.py path/to/lint-results-debug.xml [issueId ...]

With issueId args, prints counts for just those issues. Without, prints every
issue id with its count, plus the error/warning totals.
"""
import sys
import xml.etree.ElementTree as ET


def main() -> int:
    if len(sys.argv) < 2:
        print("usage: lint_issue_counts.py <lint-results.xml> [issueId ...]")
        return 2

    root = ET.parse(sys.argv[1]).getroot()
    counts: dict[str, int] = {}
    severity_counts: dict[str, int] = {}
    for issue in root.iter("issue"):
        issue_id = issue.get("id", "<unknown>")
        severity = issue.get("severity", "<unknown>")
        counts[issue_id] = counts.get(issue_id, 0) + 1
        severity_counts[severity] = severity_counts.get(severity, 0) + 1

    targets = sys.argv[2:]
    if targets:
        findings = [i for i in targets if counts.get(i, 0) > 0]
        for issue_id in targets:
            print(f"{issue_id}: {counts.get(issue_id, 0)}")
        print(f"SUMMARY: {'CLEAN' if not findings else 'FINDINGS: ' + ', '.join(findings)}")
        return 0

    for issue_id in sorted(counts):
        print(f"{counts[issue_id]:5d}  {issue_id}")
    print(f"TOTALS: {severity_counts.get('Error', 0)} errors, "
          f"{severity_counts.get('Warning', 0)} warnings, "
          f"{severity_counts.get('Information', 0)} info")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
