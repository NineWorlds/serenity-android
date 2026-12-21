---
name: refactoring
description: 'Surgical code refactoring to improve maintainability without changing behavior. Covers extracting functions, renaming variables, breaking down god functions, improving type safety, eliminating code smells, and applying design patterns. Use for gradual improvements.'
license: MIT
compatibility: "Android, Kotlin, IntelliJ IDEA"
metadata:
  version: "2.0.0"
  type: "refactoring"
  tags: "kotlin, code-quality, clean-code, technical-debt, maintainability, android"
  triggers: "refactor, clean-code, code-smell, technical-debt, improve-code, extract-method, code-quality"
  activation_phrase: "activate skill refactor"
  applies_to: "Kotlin/Android code requiring structural improvements without behavior changes"
  prerequisites: "Existing test coverage, IntelliJ IDEA, Kotlin plugin, detekt/ktlint (optional)"
---

# Refactor

## Overview

Improve code structure and readability without changing external behavior. Refactoring is gradual evolution, not revolution. Use this for improving existing code, not rewriting from scratch.

## Standards Reference

- **`AGENTS.md`** - Android architecture standards and workflow patterns this should be read from the root of the project
- **[Refactoring Checklist](./references/refactoring-checklist.md)** - Complete pre/during/post refactoring checklist
- **[Code Smells Detailed](./references/code-smells-detailed.md)** - Extended examples for all code smells
- **[Design Patterns](./references/design-patterns.md)** - Full pattern implementations

## When to Use

Use this skill when:

- Code is hard to understand or maintain
- Functions/classes are too large
- Code smells need addressing
- Adding features is difficult due to code structure
- User asks "clean up this code", "refactor this", "improve this"

---

## Hard Rules (DO NOT Violate)

1. **DO NOT refactor without tests** - If tests don't exist, write them first
2. **DO NOT change external behavior** - Refactoring preserves functionality
3. **DO NOT mix refactoring with feature changes** - Keep commits separate
4. **DO NOT refactor on tight deadlines** - Rushed refactoring introduces bugs
5. **DO NOT use `!!` operator liberally** - Maintain Kotlin null safety
6. **DO NOT skip the verification step** - Always run tests after each change
7. **DO NOT refactor critical paths without benchmarks** - Measure performance impact
8. **DO NOT commit until all tests pass** - Ensure clean state before committing

## Refactoring Principles

### The Golden Rules

1. **Behavior is preserved** - Refactoring doesn't change what the code does, only how
2. **Small steps** - Make tiny changes, test after each
3. **Version control is your friend** - Commit before and after each safe state
4. **Tests are essential** - Without tests, you're not refactoring, you're editing
5. **One thing at a time** - Don't mix refactoring with feature changes

### When NOT to Refactor

- Code that works and won't change again (if it ain't broke...)
- Critical production code without tests (add tests first)
- When you're under a tight deadline
- "Just because" - need a clear purpose

---

## Common Code Smells & Quick Fixes

> 📚 **Detailed Examples with Anti-Patterns:** See [./references/code-smells-detailed.md](./references/code-smells-detailed.md) for:
> - Extended BAD → GOOD transformations (200+ line examples)
> - Anti-patterns to avoid with explanations
> - Multiple variations for each code smell
> - Production-ready refactoring examples

### 1. Long Method/Function
**Smell:** Function > 50 lines doing multiple things  
**Fix:** Extract methods for each responsibility
```kotlin
// Extract focused functions
suspend fun processOrder(orderId: String) = OrderResult(
    fetchOrder(orderId), calculatePricing(order), createShipment(order)
)
```

### 2. Duplicated Code
**Smell:** Same logic in multiple places  
**Fix:** Extract common logic to shared function
```kotlin
fun getMembershipDiscountRate(membership: String) = 
    mapOf("gold" to 0.2, "silver" to 0.1)[membership] ?: 0.0
```

### 3. Large Class/Module
**Smell:** Class with 10+ methods, multiple responsibilities  
**Fix:** Split into focused classes (Single Responsibility)
```kotlin
// Split: UserService, EmailService, PaymentService, ReportService
```

### 4. Long Parameter List
**Smell:** Function with > 4 parameters  
**Fix:** Use data class or builder pattern
```kotlin
data class UserData(val email: String, val name: String, val age: Int? = null)
fun createUser(data: UserData)
```

### 5. Feature Envy
**Smell:** Method uses another object's data more than its own  
**Fix:** Move logic to where the data lives
```kotlin
// Move getDiscountRate() to User class, Order just calls it
```

### 6. Primitive Obsession
**Smell:** Using String/Int for domain concepts  
**Fix:** Create domain types with value classes
```kotlin
@JvmInline
value class Email private constructor(val value: String) {
    companion object { fun create(value: String): Email }
}
```

### 7. Magic Numbers/Strings
**Smell:** Unexplained literals in code  
**Fix:** Use named constants or enum classes
```kotlin
enum class UserStatus(val code: Int) { ACTIVE(1), INACTIVE(2) }
object DiscountRates { const val PREMIUM = 0.15 }
```

### 8. Nested Conditionals
**Smell:** > 3 levels of nesting (arrow code)  
**Fix:** Use guard clauses / early returns
```kotlin
fun process(order: Order?): ProcessResult {
    if (order == null) return ProcessResult.Error("No order")
    if (order.user == null) return ProcessResult.Error("No user")
    return processOrder(order)
}
```

### 9. Dead Code
**Smell:** Unused functions, variables, imports  
**Fix:** Delete it (version control has history)

### 10. Inappropriate Intimacy
**Smell:** Deep chaining (order.user.profile.address.street)  
**Fix:** Ask, don't tell - use proper encapsulation
```kotlin
order.getShippingAddress()  // Order knows how to get it
```

---

## Key Refactoring Techniques

### Extract Method
Turn code fragment into well-named method:
```kotlin
fun printReport(users: List<User>) {
    printHeader("USER REPORT")
    printUserSection("ACTIVE", users.filter { it.isActive })
    printUserSection("INACTIVE", users.filter { !it.isActive })
}
```

### Introduce Type Safety
Replace `Any` with proper types:
```kotlin
enum class Membership { BRONZE, SILVER, GOLD }
data class User(val id: String, val membership: Membership)
fun calculateDiscount(user: User, total: Double): DiscountResult
```

---

## Design Patterns

> 📚 **Full Implementations:** See [./references/design-patterns.md](./references/design-patterns.md)

### Strategy Pattern
Replace conditional logic with pluggable strategies:
```kotlin
interface ShippingStrategy {
    fun calculate(order: Order): Double
}
class StandardShipping : ShippingStrategy { /* ... */ }
fun calculateShipping(order: Order, strategy: ShippingStrategy) = strategy.calculate(order)
```

### Chain of Responsibility
Replace nested validation with a chain:
```kotlin
abstract class Validator {
    private var next: Validator? = null
    fun setNext(validator: Validator): Validator
    fun validate(user: User): String?
    protected abstract fun doValidate(user: User): String?
}

val validator = EmailRequiredValidator()
    .setNext(EmailFormatValidator())
    .setNext(NameRequiredValidator())
```

---

## Safe Refactoring Process

> 📋 **Use the Checklist:** Follow [./references/refactoring-checklist.md](./references/refactoring-checklist.md) for comprehensive quality checks

```
1. PREPARE
   - Ensure tests exist (write if missing)
   - Run full test suite and verify all pass
   - Commit current state
   - Create feature branch
   - Review refactoring-checklist.md

2. IDENTIFY
   - Find code smell to address
   - Understand current behavior
   - Plan refactoring approach
   - Identify affected tests

3. REFACTOR (small steps)
   - Make one small change
   - Run tests after each change
   - Commit if tests pass
   - Repeat until complete

4. VERIFY
   - Run full test suite: ./gradlew test
   - Run static analysis: ./gradlew detekt
   - Check test coverage maintained
   - Manual testing of affected features
   - Performance benchmarks (if applicable)

5. CLEAN UP
   - Update/remove outdated comments
   - Update documentation
   - Run code formatter
   - Final test run
   - Commit and push
```

---

## Verification

Ensure refactoring preserved behavior and maintained quality:

### Required Checks
```bash
# Run all tests
./gradlew test

# Run static analysis
./gradlew detekt

# Check lint
./gradlew lint

# For Android: Check test coverage
./gradlew jacocoTestReport
```

### Android-Specific Verification
- **Memory Leaks:** Run LeakCanary in debug builds
- **ProGuard/R8:** Verify `proguard-rules.pro` updated if adding reflection/serialization
- **APK Size:** Check APK size impact with `./gradlew assembleRelease`
- **Performance:** Run baseline profile tests if refactoring hot paths

### IDE Verification Tools
- **IntelliJ IDEA:** Analyze → Inspect Code
- **Code Coverage:** Run → Run with Coverage
- **Structural Search:** Edit → Find → Search Structurally (for pattern verification)

### Success Criteria
- ✅ All tests pass (no new failures)
- ✅ Test coverage ≥ before refactoring
- ✅ No new lint warnings
- ✅ No new detekt violations
- ✅ Performance benchmarks unchanged or improved
- ✅ Code review approved

---

## Refactoring Checklist

> 📋 **Full Checklist:** See [./references/refactoring-checklist.md](./references/refactoring-checklist.md)

### Code Quality
- [ ] Functions < 50 lines, single responsibility
- [ ] No duplicated code
- [ ] Descriptive names
- [ ] No magic numbers/strings
- [ ] Dead code removed

### Structure
- [ ] Related code together
- [ ] Clear module boundaries
- [ ] One-way dependencies
- [ ] No circular dependencies

### Type Safety (Kotlin)
- [ ] Types for all public APIs
- [ ] Minimal `Any` usage
- [ ] Nullable types marked with `?`
- [ ] Proper null safety (`?.`, `?:`, minimal `!!`)

### Testing
- [ ] All tests pass
- [ ] Edge cases covered

---

## Common Refactoring Operations

| Operation | Description | When to Use |
|-----------|-------------|-------------|
| Extract Method | Turn code fragment into method | Long functions, duplicated code |
| Extract Class | Move behavior to new class | Classes doing too much |
| Extract Interface | Create interface from implementation | Need abstraction |
| Rename Method/Variable | Improve clarity | Unclear naming |
| Introduce Parameter Object | Group related parameters | Long parameter lists |
| Replace Conditional with Polymorphism | Use polymorphism vs switch/if | Complex conditionals by type |
| Replace Magic Number with Constant | Named constants | Unexplained literals |
| Replace Nested Conditional | Early returns | Deep nesting |
| Replace Type Code with Enum | Strong typing | String/int type constants |
| Replace Inheritance with Delegation | Composition over inheritance | Inappropriate inheritance |

---

## Kotlin Best Practices

### Use Kotlin Idioms
```kotlin
// Data classes for DTOs
data class User(val id: String, val name: String)

// Sealed classes for type hierarchies  
sealed class Result<T> {
    data class Success<T>(val value: T) : Result<T>()
    data class Error<T>(val message: String) : Result<T>()
}

// Extension functions for clarity
fun String.isValidEmail() = matches(Regex("^[^@]+@[^@]+$"))

// Scope functions
val user = User.Builder().apply {
    email = "test@openai.com"
    name = "Test User"
}.build()

// When expressions instead of if-else chains
when (status) {
    UserStatus.ACTIVE -> activate()
    UserStatus.INACTIVE -> deactivate()
    UserStatus.SUSPENDED -> suspend()
}
```

### IntelliJ IDEA Refactoring Shortcuts

| Operation | Shortcut (Mac) | Shortcut (Win/Linux) |
|-----------|----------------|----------------------|
| Extract Method | ⌥⌘M | Ctrl+Alt+M |
| Extract Variable | ⌥⌘V | Ctrl+Alt+V |
| Extract Constant | ⌥⌘C | Ctrl+Alt+C |
| Extract Parameter | ⌥⌘P | Ctrl+Alt+P |
| Inline | ⌥⌘N | Ctrl+Alt+N |
| Rename | ⇧F6 | Shift+F6 |
| Change Signature | ⌘F6 | Ctrl+F6 |
| Move | F6 | F6 |
| Safe Delete | ⌘⌦ | Alt+Delete |
| Refactor This (menu) | ⌃T | Ctrl+Alt+Shift+T |

**Tip:** Use **Refactor This** (⌃T / Ctrl+Alt+Shift+T) to see all available refactorings for current context.

---

## Resources

- **[Code Smells Detailed](./references/code-smells-detailed.md)** - Extended examples with BAD/GOOD comparisons and anti-patterns
- **[Design Patterns](./references/design-patterns.md)** - Full pattern implementations with before/after examples
- **[Refactoring Checklist](./assets/refactoring-checklist.md)** - Complete quality checklist
- **[README.md](./README.md)** - Overview and quick reference

> 💡 **Pro Tip:** The references/ directory contains detailed anti-patterns and what NOT to do. Read these first to avoid common mistakes!

---

## Quick Reference: Code Smell Detection

| Smell | Warning Signs | Fix |
|-------|---------------|-----|
| Long Method | > 50 lines | Extract Method |
| Large Class | > 10 methods | Extract Class |
| Long Parameter List | > 4 parameters | Parameter Object |
| Duplicated Code | Copy-paste logic | Extract Method |
| Feature Envy | Uses other class data | Move Method |
| Primitive Obsession | Domain concepts as primitives | Domain Types |
| Magic Numbers | Unexplained literals | Constants |
| Nested Conditionals | > 3 levels deep | Guard Clauses |
| Dead Code | Unused code | Delete It |
| Inappropriate Intimacy | Deep chaining | Encapsulation |

