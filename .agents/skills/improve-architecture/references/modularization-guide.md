# Modularization Guide

## Standard Module Structure

| Module | Purpose |
|--------|---------|
| `:app` | Entry point, connects features |
| `:core:model` | Shared domain models (pure Kotlin) |
| `:core:data` | Repositories, DataSources, DB, Network |
| `:core:domain` | UseCases + Repository interfaces |
| `:core:ui` | Shared Composables, Theme, Resources |
| `:feature:[name]` | Standalone feature (UI + ViewModel). Depends on `:core:domain` + `:core:ui` |

## Module Dependency Rules

- Domain layer has **zero** Android dependencies
- Repositories default to main-safe suspend functions (use `Dispatchers.IO` internally)
- ViewModels expose `StateFlow` to UI
- Features NEVER depend on other features directly
- Shared logic between features goes into `:core:domain`

## DI with Hilt/Dagger

- `@HiltAndroidApp` on Application; `@AndroidEntryPoint` on Activities/Fragments
- `@HiltViewModel` with constructor injection for ViewModels
- `@Binds` (abstract class) preferred over `@Provides` for interface bindings
- `@InstallIn(SingletonComponent::class)` for app-wide singletons
- Each `:feature` module has its own `@Module` for internal bindings
- `:core:data` provides `@Binds` for Repository interfaces defined in `:core:domain`

## Layer Dependency Diagram

```
:feature:payments ──→ :core:domain ←── :core:data
        │                                    │
        └──→ :core:ui                   :core:model
                                             ↑
                                    (all layers use)
```

## When to Create a New Module

| Signal | Action |
|--------|--------|
| Feature has 10+ files and distinct navigation graph | Extract to `:feature:[name]` |
| Shared logic used by 3+ features | Move to `:core:domain` |
| Shared UI components used by 2+ features | Move to `:core:ui` |
| Single consumer, <5 files | Keep as package within existing module |

## When NOT to Modularize

- Module with a single consumer (over-modularization)
- Pure configuration (Dagger `@Module` with only `@Provides`)
- Code that changes together should stay together (locality principle)
