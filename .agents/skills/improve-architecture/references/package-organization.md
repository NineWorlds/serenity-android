# Package Organization Reference (Intra-Module)

Complements the Modularization Guide (which covers module-level structure). This reference
covers how files are organized *inside* a module — a dimension the deepening patterns do
not address.

## House Style (observed convention)

This codebase packages by concept, not by layer-suffix or file-count accident:

| Module | Subpackage Count | Examples |
|--------|------------------|----------|
| `core/domain` | 14 | `agentloop`, `tools`, `messages`, `session`, `extensions` |
| `jvm/cli` | 10 | `tui`, `di`, `commands`, `approval`, `screens` |
| `core/infrastructure` | 10 | `agentloop`, `filesystem`, `skills`, `systemprompt` |

## Checklist (apply when reviewing or creating a module)

1. **One concept per package.** A package name should answer "what concern lives here?"
   in one or two words. If the answer is "everything in this module," the module is flat.
2. **Grow packages before files-per-package exceeds ~7.** When a flat package approaches
   7 files spanning distinguishable concerns, split by concept — do not wait for 10+.
3. **Architectural boundaries become package boundaries.** If a module's key decision is a
   seam (e.g., JVM-testable interface vs Android-bound impl), that seam must be visible in
   the package tree, not just in file names.
4. **Test source sets mirror main.** `commonTest/.../foo.bar` mirrors
   `commonMain/.../foo.bar`. No shared "test utils" dumping ground across concepts.
5. **Public API surface per package.** Each package should export a small, coherent set;
   if two packages always import each other's internals, the boundary is wrong (merge or
   re-split by the real concept).
6. **Package moves are cheapest while the API is young.** Moving public API after
   downstream consumers accumulate is the expensive version of the same change — split
   early, split once.

## When NOT to split

- Fewer than ~3 files with no distinguishable concepts (a split would be ceremony).
- The "concepts" are really one concept split by file size (fix the files, not the tree).
- The split would follow a planned-but-nonexistent seam (package after the class exists —
  see ADR-20261121-provider-package-organization, Candidate 7's composed-only verdict).

## Related

- `deepening-patterns.md` — class/API shape (what to extract, not where to put it)
- `modularization-guide.md` — module-level boundaries (which module, not which package)
