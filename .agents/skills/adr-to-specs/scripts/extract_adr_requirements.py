#!/usr/bin/env python3
"""
extract_adr_requirements.py — Deterministic extractor for ADR requirement manifests.

Parses an ADR markdown file section by section and emits a populated
adr_requirements.yml that is immediately consumable by verify_adr_coverage.py.

Extraction strategy
───────────────────
The script applies the EXTRACTION CHECKLIST from ADR_REQUIREMENTS_TEMPLATE.yml
to each ADR section by scanning for a fixed set of syntactic patterns that
reliably indicate a concrete implementation requirement:

  PATTERN GROUP                   WHAT IT CAPTURES
  ─────────────────────────────── ───────────────────────────────────────────
  Kotlin type signatures           data class, interface, sealed, enum, object
  Exact field / param names        val/var declarations, fun signatures
  Enum variant lists               enum class bodies, sealed subclasses
  "must"/"shall"/"never" prose     behavioural invariants
  "not X" / "instead of Y" prose  naming corrections and prohibitions
  CLI flag values                  -- flags with quoted values
  Module placement comments        package declarations in code fences
  DI scope annotations             @SingleIn, @DependencyGraph, McpScope etc.
  Exit criteria                    "Phase N exit" headings / criterion lists

Each detected candidate is assigned:
  - id:          R-NNN (sequential, 001-padded)
  - section:     the ADR section heading that contains it (§N.N style)
  - category:    one of the CATEGORY LIST labels from the template
  - description: a concise implementation-level statement (derived from context)
  - keywords:    2–4 specific tokens extracted from the surrounding text

Keyword selection rule (mirrors KEYWORD SELF-TEST from template)
────────────────────────────────────────────────────────────────
  1. Prefer exact method/field/type names (e.g. "deregister(name: String)")
  2. Prefer token strings that will appear VERBATIM in spec task text
  3. Never emit bare English words ("name", "tool", "class") as keywords
  4. Minimum 2 keywords per entry; maximum 4

Usage
─────
    python3 .agents/skills/adr-to-specs/scripts/extract_adr_requirements.py \\
        prompts/plans/adr/ADR-20260725-acp-mcp-feature-modularization.md \\
        --plan acp-mcp-modularization \\
        --out  prompts/plans/acp-mcp-modularization/memory/adr_requirements.yml \\
        [--merge]   # merge into existing file rather than overwrite

    --merge   When set, only APPENDS requirements whose id does not already exist
              in the output file. Existing entries are never modified.
              When absent, the output file is OVERWRITTEN (safe on first run).

After running, verify the manifest is valid YAML and parseable:
    python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \\
        prompts/plans/acp-mcp-modularization/memory/adr_requirements.yml \\
        prompts/plans/acp-mcp-modularization/SPEC-*.md

Exit codes
──────────
    0  Extraction completed (check output for warnings)
    1  Input ADR file not found
    2  YAML parse error in existing output file (--merge mode)
"""

from __future__ import annotations

import argparse
import datetime
import re
import sys
from dataclasses import dataclass, field
from pathlib import Path
from textwrap import dedent
from typing import Iterator

try:
    import yaml
except ImportError:
    print("ERROR: PyYAML is required. Install with: pip install pyyaml", file=sys.stderr)
    sys.exit(1)


# ─────────────────────────────────────────────────────────────────────────────
# Data model
# ─────────────────────────────────────────────────────────────────────────────

CATEGORIES = {
    "TYPE_SIGNATURE",
    "ENUM_VARIANTS",
    "TYPE_KIND",
    "MODULE_PLACEMENT",
    "RING_BOUNDARY",
    "DI_SCOPE",
    "COMPUTED_PROPERTY",
    "CALL_TIME_PARAM",
    "LIFECYCLE_ORDER",
    "PERMANENT_BRIDGE",
    "CLI_FLAG_VALUE",
    "EXIT_CRITERION",
    "BUILD_RULE",
    "NAMING",
    "BEHAVIORAL_INVARIANT",
}


@dataclass
class Requirement:
    id: str
    section: str
    category: str
    description: str
    keywords: list[str]
    source_line: int = 0  # line number in ADR where this was detected
    # context: where the keyword must appear in a spec for coverage to count.
    #   'anywhere' — plain mention suffices (types, placement, naming…).
    #   'behavior' — must appear inside a spec task block or behavior-inventory row;
    #                prevents mention-only coverage of behavioral requirements.
    context: str = "anywhere"
    # require_all: when True, EVERY keyword must match (in possibly different task
    # blocks / rows).  Used for retention/enumeration lists where matching one name
    # (e.g. the enclosing class) must not silently satisfy the whole list.
    require_all: bool = False


# ─────────────────────────────────────────────────────────────────────────────
# ADR parser — splits into sections
# ─────────────────────────────────────────────────────────────────────────────

@dataclass
class AdrSection:
    heading: str        # e.g. "### 4.3 Domain Foundation"
    section_ref: str    # e.g. "§4.3"
    start_line: int
    lines: list[str] = field(default_factory=list)

    @property
    def text(self) -> str:
        return "\n".join(self.lines)


def _normalise_section_ref(heading: str) -> str:
    """
    Extract a §N.N style reference from a markdown heading.
    '### 4.3 Domain Foundation' → '§4.3'
    '## 7b.2 Slash Commands'    → '§7b.2'
    'Phase 1b exit'             → 'Phase 1b exit'
    """
    m = re.search(r'\b(\d+[a-z]?(?:\.\d+[a-z]*)*)\b', heading)
    if m:
        return f"§{m.group(1)}"
    # Fall back to the raw heading text (stripped of # and extra whitespace)
    return re.sub(r'^#+\s*', '', heading).strip()


def parse_adr_sections(text: str) -> list[AdrSection]:
    """Split ADR text into AdrSection objects, one per heading."""
    lines = text.splitlines()
    sections: list[AdrSection] = []
    current: AdrSection | None = None

    for i, line in enumerate(lines, start=1):
        if re.match(r'^#{1,4}\s', line):
            if current is not None:
                sections.append(current)
            heading = line.strip()
            current = AdrSection(
                heading=heading,
                section_ref=_normalise_section_ref(heading),
                start_line=i,
            )
        elif current is not None:
            current.lines.append(line)

    if current is not None:
        sections.append(current)

    return sections


# ─────────────────────────────────────────────────────────────────────────────
# Extraction helpers
# ─────────────────────────────────────────────────────────────────────────────

def _clean(s: str) -> str:
    """Strip markdown formatting and leading noise for use in descriptions."""
    s = s.strip()
    # Strip leading bold label BEFORE unbolding (e.g. "**Hard constraint:**", "**Invariant:**")
    # Must run before the ** stripping below so we can match the raw markdown pattern.
    s = re.sub(r'^>\s*\*\*[^*:]+[*:]+\*?\*?:?\s*', '', s)  # > **Label:** or > **Label**:
    s = re.sub(r'^\*\*[^*:]+[*:]+\*?\*?:?\s*', '', s)        # **Label:**
    # Strip blockquote prefix (remaining > after label stripping above)
    s = re.sub(r'^>\s*', '', s)
    # Strip leading list/table punctuation: "- ", "— ", "| ", "1. ", "* "
    s = re.sub(r'^[-—|*]\s+', '', s)
    s = re.sub(r'^\d+\.\s+', '', s)
    # Standard markdown unformatting
    s = re.sub(r'`([^`]+)`', r'\1', s)
    s = re.sub(r'\*\*([^*]+)\*\*', r'\1', s)
    s = re.sub(r'\*([^*]+)\*', r'\1', s)
    # Strip a leading bare identifier fragment followed by ". " (e.g. "tooluse_abc123. Each…" → "Each…")
    # Only strip if the fragment before ". " contains no spaces and the real sentence starts after.
    s = re.sub(r'^\S+\.\s+(?=[A-Z])', '', s)
    return s.strip()


def _is_generic(token: str) -> bool:
    """Return True if a candidate keyword is too generic to be useful."""
    generic = {
        "name", "class", "tool", "type", "list", "data", "fun",
        "val", "var", "interface", "object", "enum", "sealed",
        "string", "int", "boolean", "true", "false", "null",
        "the", "and", "or", "not", "is", "it", "in", "on",
        # Sequencing / refactoring instruction words — not requirement anchors
        "phase", "update", "module", "partial", "spec", "step",
        "implements", "delegates", "upstream", "downstream",
        # Capitalised words that look domain-specific but are actually prose anchors
        "single", "slash",
        # Sentence-initial temporal/modal adverbs — capitalize but anchor nothing
        # ("Future guards…", "Before: all coverage…") — keyword self-test failures.
        "future", "past", "present", "also", "additionally", "moreover",
        "however", "therefore", "thus", "meanwhile", "afterwards",
        "previously", "currently",
    }
    return token.lower().strip() in generic or len(token.strip()) <= 2


# Kotlin reserved words and common English words that are NOT type names
_KOTLIN_NON_TYPE_NAMES = {
    "in", "on", "to", "by", "as", "is", "it", "if", "do",
    "fun", "val", "var", "for", "try", "run",
}

# Common English words that appear after Kotlin keywords in prose sentences but are
# NOT type names (e.g. "pure data class pairing the…", "no domain object references.").
_COMMON_ENGLISH_WORDS = {
    "pairing", "references", "with", "that", "which", "this", "when", "where",
    "from", "into", "over", "under", "above", "below", "without", "through",
    "between", "among", "within", "around", "against", "along", "across",
    "about", "after", "before", "during", "since", "until", "while",
    # Temporal/modal adverbs that capitalize at sentence start but name nothing
    # ("Future guards…", "Before: all coverage…") — keyword self-test failures.
    "future", "past", "present", "also", "additionally", "moreover", "however",
    "therefore", "thus", "meanwhile", "afterwards", "previously", "currently",
    "being", "having", "using", "making", "taking", "giving", "keeping",
    # Generic field/method names too common to be meaningful requirements
    "port", "host", "path", "name", "type", "args", "deps", "data",
    "read", "write", "stop", "start", "init", "load", "save", "send",
    "get", "set", "put", "add", "run", "map", "list", "size", "next",
}

# Field/function names too generic to anchor a meaningful requirement on their own.
_GENERIC_FIELD_NAMES = {
    "port", "host", "path", "name", "type", "args", "deps", "data",
    "read", "write", "stop", "init", "load", "save", "send",
    "get", "set", "put", "add", "run", "map", "list", "size", "next",
    "copy", "hash", "equals", "toString", "value", "key", "index", "count",
    "text", "body", "code", "tag", "id", "uri", "url", "base",
}


def _extract_kotlin_type_name(line: str) -> str | None:
    """Extract a class/interface/enum/object name from a Kotlin declaration line.

    Only fires when the Kotlin keyword appears at the START of the trimmed line
    (after stripping indent, comment markers, and blockquote prefixes).  This
    prevents false matches from prose sentences like
    "a pure data class pairing the two collaborators".
    """
    # Strip indent, comment markers (* /), and blockquote prefix (>)
    stripped = re.sub(r'^[\s*/>`-]+', '', line)
    m = re.match(
        r'(?:data class|data object|class|interface|object|enum class|sealed class|sealed interface|fun interface)\s+(\w+)',
        stripped
    )
    if m:
        name = m.group(1)
        # Reject Kotlin keywords, short names, and common English words
        if (name.lower() in _KOTLIN_NON_TYPE_NAMES
                or name.lower() in _COMMON_ENGLISH_WORDS
                or len(name) <= 2):
            return None
        return name
    return None


def _extract_kotlin_fun_signature(line: str) -> str | None:
    """Extract a function signature stub from a Kotlin fun declaration."""
    m = re.search(r'(fun\s+\w+\s*\([^)]*\)(?:\s*:\s*[\w<>,\s?]+)?)', line)
    if m:
        sig = m.group(1).strip()
        # Truncate at 80 chars to stay readable
        return sig if len(sig) <= 80 else sig[:80]
    return None


def _extract_val_declaration(line: str) -> str | None:
    """Extract a val/var declaration (field name + type)."""
    m = re.search(r'(val\s+\w+\s*:\s*[\w<>?,\s]+)', line)
    if m:
        return m.group(1).strip()[:70]
    return None


def _find_enum_variants(section_text: str) -> list[str]:
    """Extract enum variant names from a Kotlin code block."""
    # Match enum bodies: enum class Foo { A, B, C }
    variants: list[str] = []
    m = re.search(r'enum\s+class\s+\w+[^{]*\{([^}]+)\}', section_text, re.DOTALL)
    if m:
        body = m.group(1)
        for v in re.findall(r'\b([A-Z_][A-Z_0-9]+)\b', body):
            if v not in ("val", "var", "fun", "override"):
                variants.append(v)
    return variants


def _find_sealed_variants(section_text: str) -> list[str]:
    """Extract data object / data class variants under a sealed type."""
    return re.findall(r'(?:data object|data class|object)\s+(\w+)', section_text)


def _find_must_statements(section_text: str) -> list[tuple[int, str]]:
    """
    Return (line_offset, line) pairs for lines that state a concrete behavioural
    constraint.  Two tiers are matched:

    Tier 1 — strong modals (RFC 2119-style):
      must, shall, never, always, exactly, prohibited, invariant,
      do not, cannot, will not, only…may

    Tier 2 — action-verb prose used in numbered Decision bullet lists:
      retains, stops, gains, adds, loses, removes, replaces, wraps, delegates, emits
      These are only matched when the line also contains a backtick-quoted
      type/token name (i.e. a concrete artefact is named), so plain English
      sentences are not accidentally captured.

    Tier 3 — declarative-invariant sentences (no modal verb needed):
      Lines of the form "X returns Y when Z" or "X is Y" that state a
      functional contract. Matched when the line contains a backtick-quoted
      name AND a return/is/equals/resolves verb AND ≥2 good keywords.

    Tier 4 — **Decision:** bold-prefixed lines:
      ADR authoring pattern for explicit architectural decisions.
      Always captured when the line starts with **Decision:** or > **Decision:**.

    Tier 5 — negated prohibition: "No X may" construction:
      Semantically equivalent to "must not" but uses "No X may" phrasing.

    Tier 6 — post-verb backtick retention/enumeration lists:
      Lines where backtick-quoted tokens FOLLOW a retention/enumeration verb, e.g.
      "It retains the existing behavior for `ToolCallStarted`, `TextDelta`, and `ThinkingDelta`".
      The Tier-2 rule requires a backtick BEFORE the verb, which misses this common ADR
      phrasing.  Captured when the line contains a retention verb (retains/preserves/keeps
      /supports/handles) AND at least one backtick AFTER the verb position.

    Tier 7 — numeric composition claims:
      Lines stating a count of concrete sites/variants/blocks, e.g.
      "replacing the three duplicated sequences" or "duplicated three times across".
      These encode a completeness contract (the spec must account for ALL N sites),
      so they are captured as requirements even without a strong modal.
    """
    results = []
    for i, line in enumerate(section_text.splitlines()):
        stripped = line.strip()
        # Tier 1: strong modals — always match
        if re.search(
            r'\b(must|shall|never|always|exactly|prohibited|invariant|'
            r'do not|cannot|will not|only.*may)\b',
            stripped, re.IGNORECASE
        ):
            results.append((i, stripped))
            continue
        # Tier 5: negated prohibition — "No X may" construction
        # Semantically identical to "must not" but the modal is negated via "No".
        if re.search(r'^No\b.{1,60}\bmay\b', stripped):
            results.append((i, stripped))
            continue
        # Tier 4: **Decision:** bold-prefixed lines — explicit architectural decisions
        if re.search(r'^(?:>\s*)?\*\*Decision:\*\*', stripped):
            results.append((i, stripped))
            continue
        # Tier 2: action verbs — only when a backtick-quoted token PRECEDES the verb
        # on the same line, confirming a subject-verb structure like "`TypeName` gains…".
        # This prevents matching wrapped continuation lines where the subject is on the
        # prior line (e.g. "…delegates read() and write() to" with no subject here).
        # 'loses' added alongside 'removes' — consequence bullets use "`:cli` loses …deps"
        if re.search(
            r'\b(retains|stops|gains|adds|loses|removes|replaces|wraps|delegates|emits)\b',
            stripped, re.IGNORECASE
        ):
            # Require at least one backtick-quoted token before the verb
            verb_match = re.search(
                r'\b(retains|stops|gains|adds|loses|removes|replaces|wraps|delegates|emits)\b',
                stripped, re.IGNORECASE
            )
            text_before_verb = stripped[:verb_match.start()] if verb_match else ""
            if '`' in text_before_verb:
                results.append((i, stripped))
                continue
        # Tier 3: declarative-invariant sentences — "X returns Y when Z" / "X is Y"
        # Matched when: backtick-quoted name present AND return/is/resolves/equals verb present.
        if re.search(r'`[^`]+`', stripped) and re.search(
            r'\b(returns?|resolves?|equals?|produces?|yields?|results? in)\b',
            stripped, re.IGNORECASE
        ):
            results.append((i, stripped))
            continue
        # Tier 6: post-verb backtick retention lists — backticks FOLLOW the verb.
        # e.g. "It retains the existing behavior for `ToolCallStarted`, `TextDelta`…"
        verb_m = re.search(
            r'\b(retains?|preserves?|keeps?|supports?|handles?)\b',
            stripped, re.IGNORECASE
        )
        if verb_m:
            after_verb = stripped[verb_m.end():]
            if '`' in after_verb:
                results.append((i, stripped))
                continue
        # Tier 7: numeric composition claims — a count of sites/variants/blocks that a
        # spec must fully account for ("the three duplicated sequences", "duplicated three times").
        if re.search(
            r'\b(one|two|three|four|five|six)\s+\w*\s*(duplicated|repeated|copies|sequences|variants|sites|blocks|paths)\b'
            r'|\b(duplicated|repeated)\s+(one|two|three|four|five|six)\s+times\b',
            stripped, re.IGNORECASE
        ):
            results.append((i, stripped))
            continue
    return results


def _find_not_statements(section_text: str) -> list[tuple[int, str]]:
    """Lines that say 'not X' or 'instead of Y' (naming corrections)."""
    results = []
    for i, line in enumerate(section_text.splitlines()):
        if re.search(r'\bnot\b.*\buse\b|\bnot\b.*\bX\b|instead of|renamed to|'
                     r"not `\w+`", line, re.IGNORECASE):
            results.append((i, line.strip()))
    return results


def _find_cli_flags(section_text: str) -> list[str]:
    """Extract --flag-name values from text. Only real flags, not markdown dividers or file paths."""
    # Use finditer so we can inspect the character immediately before the match
    results: list[str] = []
    for m in re.finditer(r'--[\w-]+(?:\s+[\'\`][\w-]+[\'\`])?', section_text):
        candidate = m.group(0)
        # Must have at least one letter after the dashes (not a pure divider)
        if not re.search(r'--[a-zA-Z]', candidate):
            continue
        # Reject if preceded by a path separator, equals sign, or tilde (i.e. part of a file path)
        start = m.start()
        preceding_char = section_text[start - 1] if start > 0 else ''
        if preceding_char in ('/', '=', '~', '.'):
            continue
        # Reject if the candidate itself contains a path component (slash)
        if '/' in candidate:
            continue
        results.append(candidate)
    return results


def _find_annotations(section_text: str) -> list[str]:
    """Find DI-related annotations and scope names."""
    return re.findall(r'@(?:SingleIn|DependencyGraph|Inject|Component|Provides|Binds)\([^)]*\)', section_text)


def _find_scope_names(section_text: str) -> list[str]:
    """Find custom scope annotation names (e.g. McpScope, AcpScope)."""
    return re.findall(r'\b(?:[A-Z][a-z]+)+Scope\b', section_text)


def _find_module_placements(section_text: str) -> list[str]:
    """Find package declarations in code fences."""
    return re.findall(r'package\s+([\w.]+)', section_text)


def _find_exit_criteria(section_text: str) -> list[str]:
    """Find lines that describe phase exit criteria OR phase checklist items.

    Two sub-patterns:
      1. Lines containing 'exit crit' / 'phase exit' — explicit exit criterion prose.
      2. ADR phase checklist items: lines starting with '- [ ] **Phase' that contain
         a backtick-quoted artefact name — these encode explicit implementation decisions
         that must be tracked as requirements (e.g. '- [ ] **Phase 5a.2** — Remove
         `acp-core`, `acp-model`, `mcp-sdk-client` from `:cli/build.gradle.kts`').
    """
    results = []
    for line in section_text.splitlines():
        stripped = line.strip()
        # Pattern 1: explicit exit criterion prose
        if re.search(r'exit\s+crit|must.*exit|exit.*must|phase.*exit|exit.*phase', stripped, re.IGNORECASE):
            results.append(stripped)
            continue
        # Pattern 2: phase checklist items that name a concrete artefact
        if re.match(r'^-\s*\[\s*[xX ]?\s*\]\s*\*\*Phase', stripped) and '`' in stripped:
            results.append(stripped)
    return results


# ─────────────────────────────────────────────────────────────────────────────
# Core extraction engine
# ─────────────────────────────────────────────────────────────────────────────

# ADR sections that contain rationale / drivers — not concrete implementation requirements
_SKIP_SECTION_PATTERNS = [
    r'^§1\b',          # Context & Problem Statement
    r'^§2\b',          # Decision Drivers
    r'^§3\b',          # Considered Options
    r'Positive\b',     # Pros/cons lists
    r'Negative\b',
    r'Observed Violations',
    r'Context.*Problem',
    r'Decision.*Driver',
    r'Considered.*Option',
    r'Option [A-Z] ',
]

# Headings that are numbered IMPLEMENTATION sections, not boilerplate.  Standard ADR
# boilerplate is numbered "1. Context", "2. Decision Drivers", "3. Options"; but numbered
# headings that name concrete work ("1. Extract TurnProcessor", "2. Unify abortTurn") are
# the core implementation contract and must NEVER be skipped.  A numbered heading is
# treated as implementation content when its title contains a code-contract noun
# (backtick-quoted name, or an imperative verb like Extract/Add/Create/Unify/Remove).
_IMPLEMENTATION_HEADING_VERBS = re.compile(
    r'\b(extract|add|create|unify|remove|replace|introduce|merge|split|rename|absorb)\b',
    re.IGNORECASE,
)


def _is_implementation_heading(heading: str) -> bool:
    if '`' in heading:
        return True
    return bool(_IMPLEMENTATION_HEADING_VERBS.search(heading))


def _is_rationale_section(section: AdrSection) -> bool:
    """Return True if this section is rationale/drivers rather than implementation spec."""
    heading = section.heading
    return any(re.search(p, heading, re.IGNORECASE) for p in _SKIP_SECTION_PATTERNS)


def extract_requirements(sections: list[AdrSection]) -> list[Requirement]:
    """
    Apply the full EXTRACTION CHECKLIST to every ADR section.
    Returns a deduplicated list of Requirement objects.
    """
    reqs: list[Requirement] = []
    seen_descriptions: set[str] = set()
    counter = 1

    def add(
        section_ref: str,
        category: str,
        description: str,
        keywords: list[str],
        line: int = 0,
        context: str = "anywhere",
        require_all: bool = False,
    ) -> None:
        nonlocal counter
        # Deduplicate on normalised description
        norm = re.sub(r'\s+', ' ', description.lower().strip())
        if norm in seen_descriptions:
            return
        # Drop entries with no good keywords
        good_kws = [k for k in keywords if not _is_generic(k) and len(k) > 4]
        # Drop keywords where a Kotlin reserved word appears immediately after a type qualifier
        # e.g. "sealed interface to", "sealed interface on" — these are prose misparsed as types
        good_kws = [
            k for k in good_kws
            if not re.search(
                r'(?:sealed interface|sealed class|data class|interface|class)\s+(?:' +
                '|'.join(_KOTLIN_NON_TYPE_NAMES) + r')\b',
                k, re.IGNORECASE
            )
        ]
        # Threshold: ≥2 distinct good keywords, OR exactly 1 good keyword that is
        # a domain-specific name (len > 4, not generic) — single-named invariants such as
        # "`PureToolResultCache` never caches…" are valid requirements.
        has_single_named_type = (
            len(good_kws) == 1
            and not _is_generic(good_kws[0])
            and len(good_kws[0]) > 4
        )
        if len(good_kws) < 2 and not has_single_named_type:
            return
        seen_descriptions.add(norm)
        reqs.append(Requirement(
            id=f"R-{counter:03d}",
            section=section_ref,
            category=category,
            description=description[:200],
            keywords=good_kws[:6],
            source_line=line,
            context=context,
            require_all=require_all,
        ))
        counter += 1

    for sec in sections:
        # Skip rationale/drivers sections — they contain no implementation requirements.
        # BUT numbered headings that name concrete implementation work ("1. Extract X")
        # collide with the boilerplate §1/§2/§3 skip patterns — never skip those.
        if _is_rationale_section(sec) and not _is_implementation_heading(sec.heading):
            continue
        sr = sec.section_ref
        text = sec.text
        code_blocks = re.findall(r'```(?:kotlin)?(.*?)```', text, re.DOTALL)
        code_text = "\n".join(code_blocks)
        prose_lines = [l for l in text.splitlines()
                       if not l.strip().startswith("```") and not l.strip().startswith("//")]

        # ── TYPE SIGNATURES ────────────────────────────────────────────────

        # data classes, interfaces, sealed types
        for line in text.splitlines():
            type_name = _extract_kotlin_type_name(line)
            if type_name and len(type_name) > 3:
                # Extract adjacent field/param names for keywords
                val_kw = _extract_val_declaration(line)
                fun_kw = _extract_kotlin_fun_signature(line)
                kws = [k for k in [type_name, val_kw, fun_kw] if k]
                # Supplement with the full declaration if short enough
                decl = line.strip().lstrip("/ ").strip()
                if len(decl) <= 80:
                    kws.append(decl)
                add(sr, "TYPE_SIGNATURE",
                    f"{type_name} type defined",
                    kws)

        # val/var declarations (fields, params)
        for line in code_text.splitlines():
            val_kw = _extract_val_declaration(line)
            if val_kw and not _is_generic(val_kw):
                # Only capture if the field name looks domain-specific (not a
                # common English/technical word that carries no requirement weight)
                field_name_m = re.search(r'val\s+(\w+)\s*:', line)
                if field_name_m:
                    field_name = field_name_m.group(1)
                    if (not _is_generic(field_name)
                            and field_name.lower() not in _GENERIC_FIELD_NAMES
                            and len(field_name) > 3):
                        add(sr, "TYPE_SIGNATURE",
                            f"Field '{field_name}' declaration",
                            [val_kw, field_name])

        # fun signatures in code fences
        for line in code_text.splitlines():
            fun_sig = _extract_kotlin_fun_signature(line)
            if fun_sig and not _is_generic(fun_sig):
                fun_name_m = re.search(r'fun\s+(\w+)', fun_sig)
                if fun_name_m:
                    fname = fun_name_m.group(1)
                    if (not _is_generic(fname)
                            and fname.lower() not in _GENERIC_FIELD_NAMES
                            and len(fname) > 3):
                        add(sr, "TYPE_SIGNATURE",
                            f"Function '{fname}' signature",
                            [fun_sig, fname])

        # ── ENUM VARIANTS ──────────────────────────────────────────────────

        variants = _find_enum_variants(text)
        if variants:
            enum_name_m = re.search(r'enum\s+class\s+(\w+)', text)
            enum_name = enum_name_m.group(1) if enum_name_m else "enum"
            variant_str = ", ".join(variants)
            add(sr, "ENUM_VARIANTS",
                f"{enum_name} has exactly {len(variants)} variants: {variant_str}",
                [variant_str, f"values().size == {len(variants)}", enum_name])

        sealed_variants = _find_sealed_variants(code_text)
        if sealed_variants:
            sealed_name_m = re.search(r'sealed\s+(?:interface|class)\s+(\w+)', text)
            sealed_name = sealed_name_m.group(1) if sealed_name_m else "sealed type"
            # Only if there are >1 distinct variants (avoid false positives)
            unique_sv = list(dict.fromkeys(sealed_variants))
            if len(unique_sv) >= 2:
                add(sr, "ENUM_VARIANTS",
                    f"{sealed_name} sealed variants: {', '.join(unique_sv[:6])}",
                    [unique_sv[0], unique_sv[1], sealed_name])

        # ── TYPE KIND ──────────────────────────────────────────────────────

        for m in re.finditer(r'sealed\s+(interface|class)\s+(\w+)', text):
            kind = m.group(1)  # "interface" or "class"
            tname = m.group(2)
            add(sr, "TYPE_KIND",
                f"{tname} is a sealed {kind} (not sealed {'class' if kind == 'interface' else 'interface'})",
                [f"sealed {kind} {tname}", f"sealed interface {tname}" if kind == "interface" else f"sealed class {tname}"])

        # ── DI SCOPE ───────────────────────────────────────────────────────

        annotations = _find_annotations(text)
        for ann in annotations:
            add(sr, "DI_SCOPE",
                f"DI annotation: {ann}",
                [ann, ann.split("(")[0]])

        scope_names = _find_scope_names(text)
        for scope in scope_names:
            add(sr, "DI_SCOPE",
                f"{scope} DI scope defined",
                [scope, f"annotation class {scope}"])

        # ── MODULE PLACEMENT ───────────────────────────────────────────────

        packages = _find_module_placements(text)
        for pkg in packages:
            # Only meaningful packages (not trivially short)
            parts = pkg.split(".")
            if len(parts) >= 3:
                add(sr, "MODULE_PLACEMENT",
                    f"Type placed in package {pkg}",
                    [pkg, ".".join(parts[-2:])])

        # ── CLI FLAGS ──────────────────────────────────────────────────────

        flags = _find_cli_flags(text)
        for flag in flags:
            if len(flag) > 4:
                # Extract the exact accepted value if present
                val_m = re.search(r'[\'\`]([\w-]+)[\'\`]', flag)
                kws = [flag]
                if val_m:
                    kws.append(f"flag value is `{val_m.group(1)}`")
                kws.append(flag.split()[0])  # just the --flag-name
                add(sr, "CLI_FLAG_VALUE",
                    f"CLI flag: {flag.strip()}",
                    kws)

        # ── BEHAVIORAL INVARIANTS (must/shall/never/always) ────────────────

        must_lines = _find_must_statements(text)
        for line_offset, line in must_lines:
            # Skip code-comment lines ("// …" and javadoc-style "* …" continuations).
            # NOTE: must NOT skip bold-markdown lines ("**Interface:** …") — ADR
            # extraction sections lead their contract statements with bold labels, and
            # a naive startswith("*") silently discarded every one of them.
            if line.startswith("//") or (line.startswith("*") and not line.startswith("**")):
                continue
            # Skip blockquote-only annotation lines — reviewer callout boxes such as
            # "> **Test contract note:**" or "> *\"rationale quote\"*".
            # Real constraint blockquotes (> Hard constraint / > Invariant / > Security note)
            # contain 'must', 'never', 'shall' etc. and are kept by the must-check below.
            stripped_line = line.lstrip()
            if stripped_line.startswith('>'):
                # Always skip explicit callout-note labels regardless of content
                if re.search(
                    r'>\s*\*{0,2}(Test contract note|Note|Tip|Warning|Scope summary)',
                    stripped_line, re.IGNORECASE
                ):
                    continue
                # Also skip pure-rationale blockquotes (italic quotes "*\"…\"*")
                if re.match(r'>\s*\*["\u201c]', stripped_line):
                    continue
                # Keep if it contains a constraint keyword — it's a real requirement callout
                has_constraint = re.search(
                    r'\b(must|never|shall|always|constraint|invariant|security|prohibited)\b',
                    stripped_line, re.IGNORECASE
                )
                if not has_constraint:
                    continue
            # Skip table rows — but preserve test-specification table rows which
            # describe required test coverage (first cell is a backtick-quoted type name
            # and the body contains test-execution verbs like mockk/verify/assert).
            is_table_row = (
                line.count(' | ') >= 2
                or (line.startswith('|') and line.count('|') >= 3)
            )
            if is_table_row:
                cells = [c.strip() for c in line.split('|') if c.strip()]
                # A test-specification table row is identified by ANY of:
                #   a) backtick-quoted name in cell[0] + test verb in remaining cells, OR
                #   b) test verb anywhere in the row (covers plain-text subject cells like
                #      "AgentSessionConfig ring purity | Unit test; … has no import from …")
                has_test_verb = bool(re.search(
                    r'\b(mockk|verify|assert|collect|expect|check|unit test|no import|ring purity)\b',
                    ' '.join(cells), re.IGNORECASE
                ))
                is_test_table = cells and has_test_verb
                if not is_test_table:
                    continue
            # Skip mid-sentence continuation fragments — lines whose first non-whitespace
            # word is lowercase (i.e. the sentence started on a prior line) or starts
            # with punctuation.  Real requirement sentences start with a capital letter,
            # a backtick-quoted name, a list bullet, or a Kotlin keyword.
            # Exception: a lowercase line that itself contains a hard-constraint keyword
            # (must/never/shall/always) is kept — it is a real constraint even if the
            # sentence began on the prior line.
            first_char = line.lstrip()[:1]
            if first_char and first_char.islower() and not line.lstrip().startswith(('`', '-', '*', '/', '+')):
                has_modal = re.search(
                    r'\b(must|never|shall|always|prohibited|invariant)\b',
                    line, re.IGNORECASE
                )
                if not has_modal:
                    continue
            # Also skip lines beginning with description verbs that introduce an entity
            # rather than state a constraint (e.g. "Implements FileSystem…",
            # "Constructed per-session with…", "Located in :features:acp").
            if re.match(r'^(Implements|Constructed|Located|Defined|Registered|Provided|Created)\b', line.lstrip()):
                continue
            # Extract meaningful tokens from the line.  Backtick-quoted names are the
            # contract vocabulary (types, methods, event variants) and MUST outrank bare
            # Capitalized words — a long line can carry 6+ backtick names (e.g. a handler
            # retention list), and truncating to the first 4 raw tokens silently dropped
            # the contract names that appeared later in the sentence.
            backtick_tokens = re.findall(r'`([^`]+)`', line)
            bare_tokens = re.findall(r'\b([A-Z][a-zA-Z0-9_]{3,})\b', line)
            ordered: list[str] = []
            for tok in backtick_tokens + bare_tokens:
                if tok not in ordered:
                    ordered.append(tok)
            kws = [k for k in ordered if not _is_generic(k)][:6]
            # Threshold: need ≥2 good keywords OR exactly 1 good keyword that is a
            # backtick-quoted name (the type IS the keyword — single-named invariant).
            backtick_names = re.findall(r'`([^`]+)`', line)
            has_named_type = any(
                not _is_generic(n) and len(n) > 4 for n in backtick_names
            )
            if len(kws) >= 2 or (kws and has_named_type):
                desc = _clean(line)[:160]
                # Behavioral invariants must be exercised in spec tasks / behavior rows,
                # not merely mentioned — set context to 'behavior'.
                # When the invariant enumerates a RETENTION list of 3+ contract names
                # ("retains ... for `ToolCallStarted`, `TextDelta`, `ThinkingDelta`"),
                # the spec must account for EVERY name — a single common keyword like
                # the enclosing class name must not satisfy the whole list.  Emit
                # require_all so partial specs fail coverage.
                # ONLY retention/enumeration verbs trigger this: a prose sentence that
                # merely MENTIONS many backticked names (Testing Strategy narrative)
                # stays single-keyword, otherwise require_all misfires on incidental
                # vocabulary and produces false UNCOVERED verdicts.
                backtick_names = re.findall(r'`([^`]+)`', line)
                has_retention_verb = bool(re.search(
                    r'\b(retains?|preserves?|keeps?|supports?|handles?)\b',
                    line, re.IGNORECASE,
                ))
                require_all = len(backtick_names) >= 3 and has_retention_verb
                effective_kws = backtick_names if require_all else kws
                add(sr, "BEHAVIORAL_INVARIANT", desc, effective_kws,
                    sec.start_line + line_offset,
                    context="behavior", require_all=require_all)

        # ── NAMING CORRECTIONS ─────────────────────────────────────────────

        not_lines = _find_not_statements(text)
        for line_offset, line in not_lines:
            tokens = re.findall(r'`([^`]+)`|\b([A-Z][a-zA-Z0-9_]{3,})\b', line)
            kws = [t[0] or t[1] for t in tokens if (t[0] or t[1])]
            kws = [k for k in kws if not _is_generic(k)][:4]
            if kws:
                desc = _clean(line)[:160]
                add(sr, "NAMING", desc, kws, sec.start_line + line_offset)

        # ── COMPUTED PROPERTIES ────────────────────────────────────────────

        for line in text.splitlines():
            if re.search(r'get\(\)\s*=', line):
                prop_m = re.search(r'val\s+(\w+)', line)
                prop_name = prop_m.group(1) if prop_m else None
                if prop_name and not _is_generic(prop_name):
                    kws = [f"get() =", prop_name]
                    rhs_m = re.search(r'get\(\)\s*=\s*(.+)', line)
                    if rhs_m:
                        kws.append(rhs_m.group(1).strip()[:60])
                    add(sr, "COMPUTED_PROPERTY",
                        f"'{prop_name}' is a computed property (get()), not a stored field",
                        kws)

        # ── EXIT CRITERIA ──────────────────────────────────────────────────

        exit_lines = _find_exit_criteria(text)
        for line in exit_lines:
            tokens = re.findall(r'`([^`]+)`|\b([A-Z][a-zA-Z0-9_]{4,})\b', line)
            kws = [t[0] or t[1] for t in tokens if (t[0] or t[1])]
            kws = [k for k in kws if not _is_generic(k)][:3]
            if kws:
                add(sr, "EXIT_CRITERION", _clean(line)[:160], kws)

    return reqs


# ─────────────────────────────────────────────────────────────────────────────
# YAML serialiser
# ─────────────────────────────────────────────────────────────────────────────

def _yaml_str(s: str) -> str:
    """Wrap a string in double quotes, escaping internal quotes."""
    return '"' + s.replace('\\', '\\\\').replace('"', '\\"') + '"'


def serialize_manifest(
    plan_name: str,
    adr_path: str,
    requirements: list[Requirement],
) -> str:
    today = datetime.date.today().isoformat()
    lines: list[str] = []

    lines.append("# ADR Requirements Manifest")
    lines.append(f"# Source: {adr_path}")
    lines.append(f"# Generated: {today} by .agents/skills/adr-to-specs/scripts/extract_adr_requirements.py")
    lines.append("#")
    lines.append("# Each entry MUST have:")
    lines.append("#   id:          unique identifier (R-NNN)")
    lines.append("#   section:     ADR section reference")
    lines.append("#   description: human-readable requirement statement")
    lines.append("#   keywords:    list of specific token strings — at least ONE must appear verbatim")
    lines.append("#                in at least ONE spec file for the requirement to be considered covered.")
    lines.append("#")
    lines.append("# Run:  python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \\")
    lines.append(f"#         prompts/plans/{plan_name}/memory/adr_requirements.yml \\")
    lines.append(f"#         prompts/plans/{plan_name}/SPEC-*.md")
    lines.append("")
    lines.append(f"plan:")
    lines.append(f"  name: {_yaml_str(plan_name)}")
    lines.append(f"  adr: {_yaml_str(adr_path)}")
    lines.append(f"  extracted_by: .agents/skills/adr-to-specs/scripts/extract_adr_requirements.py")
    lines.append(f"  extraction_date: {_yaml_str(today)}")
    lines.append("")
    lines.append("requirements:")
    lines.append("")

    current_section = None
    for req in requirements:
        if req.section != current_section:
            current_section = req.section
            lines.append(f"  # ── {req.section} ──────────────────────────────────────────────────────────────────")
            lines.append("")

        lines.append(f"  - id: {req.id}")
        lines.append(f"    section: {_yaml_str(req.section)}")
        lines.append(f"    category: {_yaml_str(req.category)}")
        lines.append(f"    description: {_yaml_str(req.description)}")
        lines.append(f"    keywords:")
        for kw in req.keywords:
            lines.append(f"      - {_yaml_str(kw)}")
        if req.context != "anywhere":
            lines.append(f"    context: {_yaml_str(req.context)}")
        if req.require_all:
            lines.append(f"    require_all: true")
        lines.append("")

    return "\n".join(lines)


# ─────────────────────────────────────────────────────────────────────────────
# Merge logic — preserve existing entries, append new ones
# ─────────────────────────────────────────────────────────────────────────────

def load_existing_ids(out_path: Path) -> set[str]:
    """Load the set of requirement IDs already present in an existing manifest."""
    if not out_path.exists():
        return set()
    try:
        data = yaml.safe_load(out_path.read_text(encoding="utf-8"))
    except yaml.YAMLError as e:
        print(f"ERROR: Cannot parse existing manifest {out_path}: {e}", file=sys.stderr)
        sys.exit(2)
    if not isinstance(data, dict) or "requirements" not in data:
        return set()
    return {str(r.get("id", "")) for r in data.get("requirements", []) if isinstance(r, dict)}


def next_available_id(existing_ids: set[str]) -> int:
    """Return the next available R-NNN integer."""
    nums = []
    for id_ in existing_ids:
        m = re.match(r'R-(\d+)', id_)
        if m:
            nums.append(int(m.group(1)))
    return max(nums, default=0) + 1


# ─────────────────────────────────────────────────────────────────────────────
# CLI
# ─────────────────────────────────────────────────────────────────────────────

def main() -> None:
    parser = argparse.ArgumentParser(
        description="Deterministic extractor for ADR requirement manifests.",
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=dedent("""
            Examples
            ────────
            # First-time extraction (overwrites output):
            python3 .agents/skills/adr-to-specs/scripts/extract_adr_requirements.py \\
                prompts/plans/adr/ADR-20260725-acp-mcp-feature-modularization.md \\
                --plan acp-mcp-modularization \\
                --out  prompts/plans/acp-mcp-modularization/memory/adr_requirements.yml

            # Merge new requirements into existing manifest:
            python3 .agents/skills/adr-to-specs/scripts/extract_adr_requirements.py \\
                prompts/plans/adr/ADR-20260725-acp-mcp-feature-modularization.md \\
                --plan acp-mcp-modularization \\
                --out  prompts/plans/acp-mcp-modularization/memory/adr_requirements.yml \\
                --merge

            # Verify after extraction:
            python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \\
                prompts/plans/acp-mcp-modularization/memory/adr_requirements.yml \\
                prompts/plans/acp-mcp-modularization/SPEC-*.md
        """),
    )
    parser.add_argument(
        "adr",
        type=Path,
        help="Path to the ADR markdown file.",
    )
    parser.add_argument(
        "--plan",
        required=True,
        help="Plan name (used in the manifest header and file path hints).",
    )
    parser.add_argument(
        "--out",
        type=Path,
        required=True,
        help="Output path for the adr_requirements.yml manifest.",
    )
    parser.add_argument(
        "--merge",
        action="store_true",
        default=False,
        help=(
            "Merge into existing manifest instead of overwriting. "
            "Only appends IDs not already present. Existing entries are never modified."
        ),
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        default=False,
        help="Print extracted requirements to stdout without writing the output file.",
    )
    args = parser.parse_args()

    # ── Read ADR ────────────────────────────────────────────────────────────
    if not args.adr.exists():
        print(f"ERROR: ADR file not found: {args.adr}", file=sys.stderr)
        sys.exit(1)
    adr_text = args.adr.read_text(encoding="utf-8")

    # ── Parse and extract ───────────────────────────────────────────────────
    sections = parse_adr_sections(adr_text)
    print(f"  Parsed {len(sections)} sections from {args.adr.name}", file=sys.stderr)

    requirements = extract_requirements(sections)
    print(f"  Extracted {len(requirements)} candidate requirements", file=sys.stderr)

    if args.dry_run:
        print(serialize_manifest(args.plan, str(args.adr), requirements))
        return

    # ── Merge mode: filter to only new IDs ─────────────────────────────────
    if args.merge and args.out.exists():
        existing_ids = load_existing_ids(args.out)
        start_counter = next_available_id(existing_ids)

        # Re-number the newly extracted requirements to not collide
        new_reqs: list[Requirement] = []
        c = start_counter
        for req in requirements:
            req.id = f"R-{c:03d}"
            c += 1
        new_reqs = requirements  # all of them are "new" when merging by re-number

        # Append to existing file
        existing_text = args.out.read_text(encoding="utf-8")
        append_lines: list[str] = []
        append_lines.append(f"\n  # ── Merged additions: {datetime.date.today().isoformat()} ────────────────────")
        for req in new_reqs:
            append_lines.append(f"")
            append_lines.append(f"  - id: {req.id}")
            append_lines.append(f"    section: {_yaml_str(req.section)}")
            append_lines.append(f"    category: {_yaml_str(req.category)}")
            append_lines.append(f"    description: {_yaml_str(req.description)}")
            append_lines.append(f"    keywords:")
            for kw in req.keywords:
                append_lines.append(f"      - {_yaml_str(kw)}")

        args.out.write_text(existing_text.rstrip() + "\n" + "\n".join(append_lines) + "\n", encoding="utf-8")
        print(f"  ✅  Appended {len(new_reqs)} requirements to {args.out}", file=sys.stderr)
    else:
        # ── Overwrite mode ──────────────────────────────────────────────────
        args.out.parent.mkdir(parents=True, exist_ok=True)
        manifest = serialize_manifest(args.plan, str(args.adr), requirements)
        args.out.write_text(manifest, encoding="utf-8")
        print(f"  ✅  Wrote {len(requirements)} requirements to {args.out}", file=sys.stderr)

    # ── Summary ─────────────────────────────────────────────────────────────
    section_counts: dict[str, int] = {}
    for req in requirements:
        section_counts[req.section] = section_counts.get(req.section, 0) + 1

    print(f"\n  Requirements by section:", file=sys.stderr)
    for section, count in sorted(section_counts.items()):
        print(f"    {section:<20} {count}", file=sys.stderr)

    print(f"\n  Next step — verify coverage:", file=sys.stderr)
    print(f"    python3 .agents/skills/adr-to-specs/scripts/verify_adr_coverage.py \\", file=sys.stderr)
    print(f"        {args.out} \\", file=sys.stderr)
    print(f"        prompts/plans/{args.plan}/SPEC-*.md", file=sys.stderr)
    print(file=sys.stderr)


if __name__ == "__main__":
    main()
