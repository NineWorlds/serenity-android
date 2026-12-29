---
name: testing-mockk
description: "Trigger: Unit Testing. Writing unit tests using MockK (no annotations), constructor injection, and InjectingTest patterns."
---

# Testing with MockK & Toothpick

## ViewModel-as-Presenter Tests (MVI, post-SPEC-001)
Under MVI there is no View interface to mock. The unit under test is a **ViewModel-as-presenter** — a class implementing `MviPresenter<S, I, E>` backed by [StateDelegate](file:///home/kingargyle/OpenSource/serenity-android/serenity-common/src/main/kotlin/us/nineworlds/serenity/common/mvi/StateDelegateImpl.kt). Mock only system boundaries (repositories, APIs, DataStore); assert on `state` and `effect` flows.

### Standard ViewModel Test Skeleton (Turbine + runTest + backgroundScope)

```kotlin
@OptIn(ExperimentalCoroutinesApi::class)
class TvSettingsContractTest {

    private val settingsRepository: SettingsRepository = mockk(relaxed = true)

    private fun TestScope.underTest(): TvSettingsViewModel = TvSettingsViewModel(
        settingsRepository = settingsRepository,
        scope = backgroundScope,
    )

    @Test
    fun `Toggle saves through repository and updates state`() = runTest {
        every { settingsRepository.getBoolean(any(), any()) } returns false
        every { settingsRepository.getString(any(), any()) } returns "all"
        val underTest = underTest()
        runCurrent()

        underTest.processIntent(TvSettingsIntent.Toggle(key = "overscan_compensation", value = true))
        runCurrent()

        verify { settingsRepository.setBoolean("overscan_compensation", true) }
        val ready = underTest.state.value as TvSettingsState.Ready
        assertThat(ready.items.first { it.key == "overscan_compensation" }.isChecked).isEqualTo(true)
    }

    @Test
    fun `OpenManualServer emits NavigateToManualServer effect`() = runTest {
        every { settingsRepository.getBoolean(any(), any()) } returns false
        every { settingsRepository.getString(any(), any()) } returns "all"
        val underTest = underTest()
        runCurrent()

        underTest.effect.test {
            underTest.processIntent(TvSettingsIntent.OpenManualServer)
            runCurrent()
            assertThat(awaitItem()).isInstanceOf(TvSettingsEffect.NavigateToManualServer::class)
        }
    }
}
```

### Key rules for ViewModel-as-presenter tests

- **Mock only system boundaries.** Repositories, APIs, DataStore. Never a View interface — under MVI, assertions go on `state` (StateFlow) and `effect` (Flow) instead of `verify { view.showX() }`.
- **Drive an injected scope with `backgroundScope`.** When the ViewModel takes a `CoroutineScope` parameter, pass the `runTest` scope's `backgroundScope` via a `TestScope.underTest()` helper — `Dispatchers.setMain` alone does not advance an externally-injected scope (SPEC-002 Phase 5 lesson).
- **`runCurrent()` after construction and after each intent.** ViewModel init typically launches collection on the injected scope; `runCurrent()` flushes it before assertions.
- **Effects: Turbine `effect.test { }`.** Wrap `processIntent` inside the test block; `awaitItem()` then assert the effect type. Channel-backed effects don't replay — don't assert outside the test block.
- **Save-then-re-read round-trips:** assert the intent applied the change to state, and `verify` the repository save. Don't assert a relaxed-mock re-read returns the saved value — the relaxed fake returns defaults on re-read (SPEC-002 Phase 6 lesson).
- **Deterministic time:** ViewModels that re-render on ticks must keep last-known time (e.g. `lastNowMillis`) or take an injected clock — never call `System.currentTimeMillis()` mid-test (SPEC-002 Phase 4 lesson).
- **AssertK, not JUnit asserts.** `assertThat(x).isEqualTo(y)`; use `isInstanceOf` for effect/state subclass checks.

## Mock Setup (No Annotations)
Standardized mocking requires explicit initialization to avoid reflection overhead and maintain consistency.

```kotlin
class MyRepositoryTest {
    private val mockApi: MyApi = mockk(relaxed = true)
    private val mockRepo: MyRepository = mockk(relaxed = true)
    
    // ...
}
```

## Toothpick DI in Tests
When testing components that rely on field injection (Activities, Fragments), use the `TestModule` pattern.

### InjectingTest Base Class
Extend `us.nineworlds.serenity.test.InjectingTest` and install your mocks.

```kotlin
class MyActivityTest : InjectingTest() {
    private val mockPresenter: MyPresenter = mockk(relaxed = true)

    override fun installTestModules() {
        scope.installModules(TestModule())
    }

    inner class TestModule : Module() {
        init {
            bind(MyPresenter::class.java).toInstance(mockPresenter)
        }
    }

    @Before
    override fun setUp() {
        super.setUp()
        // Activity/Fragment initialization logic
    }
}
```

## Tear Down & Cleanup
Crucial for preventing state leakage between tests.

```kotlin
@After
fun tearDown() {
    clearAllMocks()
    Toothpick.reset()
}
```

## Standard JUnit 4 Setup
For pure logic classes (Repositories, Use Cases), use constructor injection and standard JUnit 4.

```kotlin
class MyRepositoryTest {
    private val mockApi: MyApi = mockk(relaxed = true)
    private lateinit var repository: MyRepository

    @Before
    fun setUp() {
        repository = MyRepository(mockApi)
    }
}
```
