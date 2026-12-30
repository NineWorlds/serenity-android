#!/usr/bin/env python3
"""SPEC-06 Task 3.8 — severity-mapping robustness check.

Loads the hook module from config/hooks/precommit/020-lint-violations.py and
exercises classify_severity() with the known vocabulary plus unknown strings,
then parses a synthetic lint XML fixture (unknown severity) through the same
ET-based extraction the hook uses, feeding each extracted severity into
classify_severity(). Expects: unknown strings classify ADVISORY with a stderr
warning; Error/Fatal classify BLOCKING; never an exception.

Usage: python3 verify_severity_classifier.py
"""
import importlib.util
import os
import sys
import tempfile
import xml.etree.ElementTree as ET

HOOK_PATH = os.path.join(
    os.path.dirname(os.path.abspath(__file__)),
    "..", "..", "..", "..", "config", "hooks", "precommit", "020-lint-violations.py",
)

spec = importlib.util.spec_from_file_location("lint_hook", HOOK_PATH)
hook = importlib.util.module_from_spec(spec)
spec.loader.exec_module(hook)

failures = []

def check(severity, expected_tier, expect_warning):
    captured = []

    original_stderr_write = sys.stderr.write
    def stderr_write(text):
        captured.append(text)
        return original_stderr_write(text)
    sys.stderr.write = stderr_write
    try:
        tier = hook.classify_severity(severity)
    finally:
        sys.stderr.write = original_stderr_write

    warned = any("unknown lint severity" in c for c in captured)
    if tier != expected_tier:
        failures.append("{}: expected {} got {}".format(severity, expected_tier, tier))
    if expect_warning and not warned:
        failures.append("{}: expected stderr warning, none emitted".format(severity))
    if not expect_warning and warned:
        failures.append("{}: unexpected stderr warning".format(severity))
    print("classify_severity({!r}) -> {} (warning={})".format(severity, tier, warned))

# Known vocabulary.
check("Error", "BLOCKING", False)
check("Fatal", "BLOCKING", False)
check("Warning", "ADVISORY", False)
check("Informational", "ADVISORY", False)

# Unknown strings must fail OPEN (advisory) with a warning — including the
# real-world 'Hint' observed in lint 9.5.3 reports and synthetic junk.
check("Hint", "ADVISORY", True)
check("FatalError", "ADVISORY", True)
check("bogus", "ADVISORY", True)
check("", "ADVISORY", True)

# Synthetic XML fixture carrying an unknown severity, parsed the way the hook
# parses real reports.
fixture_xml = """<?xml version="1.0" encoding="UTF-8"?>
<issues format="6" by="lint 9.5.3">
    <issue
        id="HypotheticalNewCheck"
        severity="FatalError"
        message="Synthetic unknown-severity finding">
        <location file="/tmp/example/ExampleViewModel.kt" line="17"/>
    </issue>
</issues>
"""
with tempfile.NamedTemporaryFile("w", suffix=".xml", delete=False) as handle:
    handle.write(fixture_xml)
    fixture_path = handle.name

try:
    severities = [
        issue.get("severity", "")
        for issue in ET.parse(fixture_path).getroot().findall("issue")
    ]
finally:
    os.remove(fixture_path)

for severity in severities:
    check(severity, "ADVISORY", True)

if failures:
    print("FAILURES:")
    for failure in failures:
        print("  " + failure)
    sys.exit(1)
print("ALL SEVERITY-MAPPING CHECKS PASSED (fail-open verified)")
