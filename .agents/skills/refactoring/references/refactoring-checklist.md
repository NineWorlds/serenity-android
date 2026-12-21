# Refactoring Checklist

Use this checklist when refactoring code to ensure quality and completeness.

## Pre-Refactoring

- [ ] Tests exist for the code being refactored
- [ ] All existing tests pass
- [ ] Current state committed to version control
- [ ] Feature branch created
- [ ] Clear refactoring goal identified
- [ ] Code smell documented

## During Refactoring

### Code Quality
- [ ] Functions are small (< 50 lines)
- [ ] Each function does one thing
- [ ] No duplicated code
- [ ] Descriptive names for variables, functions, and classes
- [ ] No magic numbers or strings
- [ ] Dead code removed
- [ ] Comments updated or removed if code is self-documenting

### Structure
- [ ] Related code is grouped together
- [ ] Clear module boundaries
- [ ] Dependencies flow in one direction
- [ ] No circular dependencies
- [ ] Proper separation of concerns

### Type Safety (Kotlin)
- [ ] Types defined for all public APIs
- [ ] Minimal use of `Any` type
- [ ] Nullable types explicitly marked with `?`
- [ ] Proper null safety operators used (`?.`, `?:`)
- [ ] `!!` operator used sparingly and safely
- [ ] Data classes used for DTOs
- [ ] Sealed classes for type hierarchies
- [ ] Enum classes for constants

### Testing
- [ ] All tests still pass
- [ ] New tests added for edge cases
- [ ] Tests are readable and maintainable
- [ ] Test coverage maintained or improved

### Performance
- [ ] No performance degradation
- [ ] Memory usage unchanged or improved
- [ ] No new memory leaks introduced
- [ ] Database queries optimized (if applicable)

### Android-Specific
- [ ] No UI blocking operations on main thread
- [ ] Proper lifecycle management
- [ ] Memory leaks checked (LeakCanary)
- [ ] ProGuard/R8 rules updated if needed
- [ ] Resources properly managed

## Post-Refactoring

### Verification
- [ ] All tests pass
- [ ] Manual testing performed
- [ ] Code review completed
- [ ] Performance benchmarks run (if applicable)
- [ ] Static analysis checks pass (lint, detekt)

### Documentation
- [ ] Code comments updated
- [ ] README updated if public API changed
- [ ] CHANGELOG updated
- [ ] Documentation regenerated (KDoc)

### Cleanup
- [ ] Unused imports removed
- [ ] Code formatted consistently
- [ ] No commented-out code
- [ ] No TODO comments without tickets

### Version Control
- [ ] Commits are atomic and logical
- [ ] Commit messages are descriptive
- [ ] Branch rebased on main (if needed)
- [ ] Pull request created
- [ ] CI/CD pipeline passes

## Refactoring Types

### Extract Method
- [ ] Method name describes what it does
- [ ] Method has single responsibility
- [ ] Parameters are minimal
- [ ] Return type is clear

### Extract Class
- [ ] Class has single responsibility
- [ ] Class name is descriptive
- [ ] Public API is minimal
- [ ] Dependencies are injected

### Rename
- [ ] New name is clearer
- [ ] All usages updated
- [ ] Tests updated
- [ ] Documentation updated

### Move Method/Class
- [ ] New location is more appropriate
- [ ] Package structure makes sense
- [ ] Imports updated everywhere
- [ ] Build still works

### Introduce Parameter Object
- [ ] Parameters are logically grouped
- [ ] Data class used (Kotlin)
- [ ] Nullability handled correctly
- [ ] Default values provided where appropriate

## Red Flags to Watch For

- [ ] Tests becoming slower
- [ ] More complex than before
- [ ] Difficult to understand
- [ ] Breaking encapsulation
- [ ] Introducing new dependencies
- [ ] Making testing harder
- [ ] Performance degradation
- [ ] Memory usage increase

## Sign-off

- [ ] I have reviewed all changes
- [ ] All checklist items completed
- [ ] Code is ready for review
- [ ] No known issues remaining

**Refactored by:** _________________  
**Date:** _________________  
**Reviewer:** _________________  
**Approved:** [ ] Yes [ ] No

