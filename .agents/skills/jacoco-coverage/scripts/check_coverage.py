#!/usr/bin/env python3
"""
Parse Jacoco XML report and extract coverage metrics for a specific file.
Usage: python3 check_coverage.py <jacoco-xml-path> <file-path>
Example: python3 scripts/check_coverage.py domain/build/reports/jacoco/test/jacocoTestReport.xml "q/domain/agentloop/AgentLoop.kt"
"""
import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def parse_coverage(xml_path: str, target_file: str) -> dict:
    """Parse Jacoco XML and extract coverage for target file."""
    tree = ET.parse(xml_path)
    root = tree.getroot()

    # Find the target file's package and class
    target_parts = target_file.replace('.kt', '').split('/')
    package_name = '.'.join(target_parts[:-1])
    class_name = target_parts[-1]

    for package in root.findall(".//package[@name='{}']".format(package_name.replace('.', '/'))):
        for sourcefile in package.findall(".//sourcefile[@name='{}.kt']".format(class_name)):
            counters = {}
            for counter in sourcefile.findall('counter'):
                counter_type = counter.get('type')
                missed = int(counter.get('missed', 0))
                covered = int(counter.get('covered', 0))
                total = missed + covered
                coverage = (covered / total * 100) if total > 0 else 0
                counters[counter_type] = {
                    'missed': missed,
                    'covered': covered,
                    'total': total,
                    'coverage': coverage
                }
            return counters

    return None


def main():
    if len(sys.argv) != 3:
        print("Usage: python3 check_coverage.py <jacoco-xml-path> <file-path>")
        sys.exit(1)

    xml_path = sys.argv[1]
    target_file = sys.argv[2]

    if not Path(xml_path).exists():
        print(f"Error: XML report not found at {xml_path}")
        sys.exit(1)

    print(f"Checking coverage for: {target_file}")
    print(f"Report: {xml_path}\n")

    counters = parse_coverage(xml_path, target_file)

    if counters is None:
        print(f"Error: File '{target_file}' not found in coverage report")
        sys.exit(1)

    # Print coverage metrics
    print("Coverage Metrics:")
    print("-" * 60)
    for counter_type in ['INSTRUCTION', 'BRANCH', 'LINE', 'METHOD', 'CLASS']:
        if counter_type in counters:
            data = counters[counter_type]
            print(f"{counter_type:12} {data['covered']:4}/{data['total']:4} ({data['coverage']:5.1f}%)")

    print("-" * 60)

    # Check if minimum coverage reached
    if 'INSTRUCTION' in counters:
        instruction_coverage = counters['INSTRUCTION']['coverage']
        if instruction_coverage >= 80.0:
            print(f"\n✓ SUCCESS: Coverage {instruction_coverage:.1f}% >= 80%")
            sys.exit(0)
        else:
            print(f"\n✗ FAIL: Coverage {instruction_coverage:.1f}% < 80%")
            sys.exit(1)
    else:
        print("\nWarning: No instruction coverage data found")
        sys.exit(1)


if __name__ == '__main__':
    main()

