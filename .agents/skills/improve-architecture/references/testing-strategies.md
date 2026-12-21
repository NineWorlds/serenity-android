# Testing Strategies for Architecture Deepening

## Dependency Classification & Testing Strategy

| Category | Examples | Testing Strategy |
|----------|---------|-----------------|
| **In-process** | Pure Kotlin logic, mappers, validators | Merge; test through new interface directly |
| **Local-substitutable** | Room, SharedPrefs, DataStore | In-memory Room or fake DataStore |
| **Remote-owned** | Your backend APIs (Retrofit) | Port interface; MockWebServer or fake |
| **True-external** | Firebase, Braze, third-party SDKs | Injected port; mock adapter |

## Before vs After Deepening

| Before (Shallow) | After (Deep) |
|-----------------|-------------|
| Unit test per mapper/usecase/repo | Integration tests at deepened interface |
| Mocks at every boundary | Mocks only at real seams |
| Tests break on internal refactor | Tests survive internal changes |

## Testing Patterns for Deep Modules

### Pattern: Test at the Interface
- Write tests against the public interface of the deepened module
- Internal refactoring should not break tests
- Use fakes over mocks for collaborators

### Pattern: Integration over Isolation
- After merging UseCase into Repository, test the Repository as a whole
- Use in-memory Room DB or MockWebServer for external boundaries
- Only mock at **true seams** (2+ adapters)

### Pattern: Coroutine Testing
- Use `runTest` from `kotlinx-coroutines-test`
- Inject `TestDispatcher` via DI for deterministic testing
- Assert on `StateFlow` emissions using `Turbine`

### Pattern: Hilt Testing
- Use `@HiltAndroidTest` + `@UninstallModules` to swap real bindings
- Provide fakes via `@TestInstallIn` modules
- For ViewModel tests: use `@HiltViewModel` constructor directly (no Hilt needed)
