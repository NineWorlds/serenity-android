# Frameworks & Core Libraries

## Mission
Adhere to the project's standard stack to ensure maintainability, testability, and architectural consistency.

## Standard Stack & Implementation Skills
For "How-to" guides and code examples, activate the corresponding skill:

- **Dependency Injection**: Use **Toothpick** (Interface bindings & `@InjectConstructor`).
    - Skill: `framework-toothpick`
- **MVI / UDF Architecture**: Pure-Core Pragmatic UDF with `(I, VS, E)` and `StateDelegate`.
    - Reference: [serenity_mvi.md](file:///home/kingargyle/OpenSource/serenity-android/prompts/agents/serenity_mvi.md)
- **Legacy MVP (Model-View-Presenter)**: **Moxy** (Legacy code only; refactoring target).
    - Skill: `framework-moxy`
- **Networking**: Use **Retrofit** and **Moshi**.
    - Skill: `network-retrofit`
- **UI (Android TV & Jetpack Compose)**: **Compose TV Material 3** (`androidx.tv.material3`) for TV/XR screens; **View Binding** and **Glide** for legacy screens.
    - Skills: `ui-leanback`, `@migrate-xml-views-to-jetpack-compose`, `@leanback-to-compose-tv-migration`
- **Architecture**: Follow the **Repository Pattern** and **Clean Architecture**.
    - Skill: `architecture-core`
- **Testing**: Use **MockK** (no annotations) and **JUnit 4** / Coroutine `TestScope`.
    - Skill: `testing-mockk`

## Framework Constraints
- **MVI**: Always program to Presenter interfaces (`FeatureContract.Presenter`). Do not extend base classes; use composition (`StateDelegate`).
- **Moxy (Legacy)**: NEVER use `@InjectPresenter`. Use the `moxyPresenter` delegate with Providers.
- **Retrofit**: NEVER use `.enqueue()`. Use Coroutines.
- **UI**: NEVER use `MotionLayout`. Use XML animations for Views or Compose animations.
- **DI**: Prefer `@InjectConstructor` and interface bindings in Toothpick modules.
