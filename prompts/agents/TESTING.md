# Testing Guidelines (MockK Only)

## Mission
Ensure high reliability and regression safety through standardized, decoupled unit tests using MockK, JUnit 4, and Coroutine TestScope.

## Core Rules
- **MockK Mandatory**: Use MockK for all mocking. No other libraries (e.g., Mockito).
- **NO Annotations**: Do not use `@MockK` or `@RelaxedMockK`. Initialize mocks explicitly via `mockk(relaxed = true)` as class properties.
- **Tear Down**: Always call `clearAllMocks()` and `Toothpick.reset()` in `@After`.
- **Standard JUnit 4 & Coroutines**: Use standard JUnit 4 with `runTest` / `TestScope` for pure Kotlin MVI presenters and UseCases.

## MVI Presenter Testing (Pure JVM)
- **Zero Android Mocks Needed**: MVI Presenter implementations (`DetailsPresenterImpl`) are pure Kotlin. Test state transitions directly against `state.value` or using `TestScope`.
- **Reference Example**: See [serenity_mvi.md](file:///home/kingargyle/OpenSource/serenity-android/prompts/agents/serenity_mvi.md#pure-jvm-unit-testing-standard) for complete unit test code examples.

## DI in Tests (InjectingTest)
- **Requirement**: Extend `us.nineworlds.serenity.test.InjectingTest` ONLY if the class under test uses field-level injection.
- **Setup**: Override `setUp` and call `super.setUp()` as the first action.
- **Implementation Guide**: See `testing-mockk` skill for implementation examples and patterns.
