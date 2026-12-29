---
name: jacoco-coverage
description: JaCoCo unit test coverage analysis for Kotlin/JVM projects. Use when checking, reporting, or enforcing code coverage thresholds via JaCoCo — e.g. "check coverage", "jacoco report", "coverage for this file", or "does this meet the 80% threshold".
compatibility: "Kotlin, JVM, Gradle, JaCoCo"
metadata:
  version: "1.0.0"
  category: "testing"
  tags: "kotlin, jvm, gradle, jacoco, coverage, unit-tests, quality-gate"
  activation_phrase: "activate skill jacoco-coverage"
---

# JaCoCo Coverage

Analyse and enforce JaCoCo unit-test coverage for Kotlin/JVM projects. Use the bundled `check_coverage.py` script to parse JaCoCo XML reports and extract per-file metrics against a configurable threshold.

## Tooling

The `.claude/skills/jacoco-coverage/scripts/check_coverage.py` script is the single source of truth for reading JaCoCo XML output. It:

- Parses a JaCoCo XML report for a specific source file
- Prints INSTRUCTION / BRANCH / LINE / METHOD / CLASS metrics
- Exits `0` when INSTRUCTION coverage ≥ 80 %, `1` otherwise

## Script Usage

```bash
# Generic form
python3 .claude/skills/jacoco-coverage/scripts/check_coverage.py <jacoco-xml-path> "<package/path/ClassName.kt>"

# Check coverage for a file in a single-module project
python3 .claude/skills/jacoco-coverage/scripts/check_coverage.py \
  build/reports/jacoco/test/coverage.xml \
  "com/example/feature/MyClass.kt"

# Check coverage for a file in a multi-module project (domain module)
python3 .claude/skills/jacoco-coverage/scripts/check_coverage.py \
  domain/build/reports/jacoco/test/coverage.xml \
  "com/example/domain/usecase/MyUseCase.kt"

# Check coverage for a file in a differently-named report
python3 .claude/skills/jacoco-coverage/scripts/check_coverage.py \
  app/build/reports/jacoco/debugUnitTest/jacocoDebugReport.xml \
  "com/example/app/viewmodel/MainViewModel.kt"
```

The `<file-path>` argument must mirror the package/class path exactly as it appears inside the JaCoCo XML (replace `.` separators with `/`, keep the `.kt` extension).

## Workflow

### Step 1 — Generate the JaCoCo Report

Run the Gradle task that produces the XML report for the module under test:

```bash
# All modules
./gradlew test jacocoTestReport

# Single module (faster)
./gradlew :<module>:test :<module>:jacocoTestReport
```

The report is written somewhere under:
```
<module>/build/reports/jacoco/*/*.xml
```

The exact subdirectory name and filename vary by project configuration (e.g. `test/jacocoTestReport.xml`, `debugUnitTest/jacocoDebugReport.xml`, `coverage/report.xml`). Discover the actual path with:

```bash
find <module>/build/reports/jacoco -name "*.xml"
```

### Step 2 — Identify the File Path

Derive the `<file-path>` argument from the fully qualified class name:

| Fully Qualified Class | Script Argument |
|---|---|
| `com.example.domain.usecase.MyUseCase` | `com/example/domain/usecase/MyUseCase.kt` |
| `com.example.data.repository.UserRepository` | `com/example/data/repository/UserRepository.kt` |
| `com.example.app.viewmodel.MainViewModel` | `com/example/app/viewmodel/MainViewModel.kt` |

### Step 3 — Run the Coverage Check

First locate the XML report (the filename and subdirectory vary by project):

```bash
find <module>/build/reports/jacoco -name "*.xml"
```

Then pass the discovered path to the script:

```bash
python3 .claude/skills/jacoco-coverage/scripts/check_coverage.py \
  <path/to/report.xml> \
  "<com/example/package/ClassName.kt>"
```

**Example output (pass):**
```
Checking coverage for: com/example/domain/usecase/MyUseCase.kt
Report: domain/build/reports/jacoco/test/coverage.xml

Coverage Metrics:
------------------------------------------------------------
INSTRUCTION   87/ 95 ( 91.6%)
BRANCH         6/  8 ( 75.0%)
LINE          22/ 24 ( 91.7%)
METHOD         9/ 10 ( 90.0%)
CLASS          1/  1 (100.0%)
------------------------------------------------------------

✓ SUCCESS: Coverage 91.6% >= 80%
```

**Example output (fail):**
```
Checking coverage for: com/example/domain/usecase/MyUseCase.kt
Report: domain/build/reports/jacoco/test/coverage.xml

Coverage Metrics:
------------------------------------------------------------
INSTRUCTION   45/ 95 ( 47.4%)
BRANCH         2/  8 ( 25.0%)
LINE          12/ 24 ( 50.0%)
METHOD         5/ 10 ( 50.0%)
CLASS          1/  1 (100.0%)
------------------------------------------------------------

✗ FAIL: Coverage 47.4% < 80%
```

### Step 4 — Interpret Results & Decide Next Steps

Based on the script's exit code and printed metrics, determine the appropriate action:

| Outcome | Exit Code | Recommended Action |
|---|---|---|
| Coverage ≥ 80 % | `0` | Coverage gate passes — no action needed |
| Coverage < 80 % | `1` | Identify uncovered branches/lines, add targeted tests |
| File not found in report | `1` | Re-check the file path argument or regenerate the report |
| XML report missing | `1` | Run `./gradlew test jacocoTestReport` first, then locate the XML with `find <module>/build/reports/jacoco -name "*.xml"` |

## Hard Rules

1. **Always regenerate the report** before checking — stale XML produces misleading results
2. **Use the script** — do not manually parse the XML or estimate coverage
3. **Target INSTRUCTION coverage** as the primary gate metric (the script enforces this)
4. **Fix coverage gaps with targeted tests** — do not exclude classes from the JaCoCo report to inflate numbers
5. **Derive the file path precisely** — a single path segment mismatch causes "file not found"

## Coverage Gap Analysis

When coverage is below the threshold, use the metrics to guide test additions:

- **Low BRANCH coverage** → add tests for untested `if`/`when`/`try-catch` branches
- **Low LINE coverage** → add tests that exercise uncovered statements
- **Low METHOD coverage** → identify and test uncovered public methods
- **Low INSTRUCTION coverage** → the primary metric; combined effect of all above gaps

After adding tests, re-run (substituting your actual module name and discovered XML path):

```bash
./gradlew :<module>:test :<module>:jacocoTestReport && \
python3 .claude/skills/jacoco-coverage/scripts/check_coverage.py \
  <path/to/report.xml> \
  "<com/example/package/ClassName.kt>"
```

## References

- `.claude/skills/jacoco-coverage/scripts/check_coverage.py` — the coverage parsing script bundled with this skill

