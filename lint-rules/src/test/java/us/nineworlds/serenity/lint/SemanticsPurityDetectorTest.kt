package us.nineworlds.serenity.lint

import com.android.tools.lint.checks.infrastructure.LintDetectorTest.kotlin
import com.android.tools.lint.checks.infrastructure.TestLintTask.lint
import com.android.tools.lint.checks.infrastructure.TestMode
import org.junit.Test

/**
 * Permanent regression corpus for SemanticsPurityDetector (SPEC-04).
 *
 * Rule: `*ViewModel.kt` / `*Contract*.kt` main-source files must reference zero Android
 * resources (R.string.*, R.drawable.*, stringResource(...)) — reported as
 * [SemanticsPurityDetector.ISSUE_RESOURCE_IN_PRESENTER_LAYER] (ERROR).
 *
 * Advisory heuristic: String-typed properties with UI-mapping-shaped names
 * (labelText / titleText / displayText) in contract/state types are flagged as
 * [SemanticsPurityDetector.ISSUE_STRING_DISPLAY_FIELD_HEURISTIC] (WARNING). `message` /
 * `userMessage` are deliberately NOT flagged (server/domain data, not locale mappings).
 *
 * Scope: MAIN sources only. Test-source files are exempt from both issues (SPEC-03 wired
 * checkTestSources = true, so test sources enter lint analysis; a resource ID inside a fake
 * ViewModel fixture in a screen test is acceptable).
 */
class SemanticsPurityDetectorTest {

    // ------------------------------------------------------------------
    // ISSUE_RESOURCE_IN_PRESENTER_LAYER (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun viewModelReferencingRString_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity

                class FooViewModel {
                    val labelRes: Int = R.string.app_name
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(SemanticsPurityDetector.ISSUE_RESOURCE_IN_PRESENTER_LAYER)
            .run()
            .expect(
                """
            src/us/nineworlds/serenity/FooViewModel.kt:4: Error: ViewModels emit sealed semantic types only: resource references are forbidden in presenter-layer files. [ResourceInPresenterLayer]
                val labelRes: Int = R.string.app_name
                                    ~~~~~~~~~~~~~~~~~
            1 errors, 0 warnings
                """.trimIndent()
            )
    }

    @Test
    fun contractCallingStringResource_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity

                class FooContract {
                    fun label(): String = stringResource(
                        R.string.foo
                    )
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(SemanticsPurityDetector.ISSUE_RESOURCE_IN_PRESENTER_LAYER)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun viewModelReferencingRDrawable_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity

                class FooViewModel {
                    val iconRes: Int = R.drawable.ic_play
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(SemanticsPurityDetector.ISSUE_RESOURCE_IN_PRESENTER_LAYER)
            .run()
            .expect(
                """
            src/us/nineworlds/serenity/FooViewModel.kt:4: Error: ViewModels emit sealed semantic types only: resource references are forbidden in presenter-layer files. [ResourceInPresenterLayer]
                val iconRes: Int = R.drawable.ic_play
                                   ~~~~~~~~~~~~~~~~~~
            1 errors, 0 warnings
                """.trimIndent()
            )
    }

    // ------------------------------------------------------------------
    // ISSUE_STRING_DISPLAY_FIELD_HEURISTIC (WARNING)
    // ------------------------------------------------------------------

    @Test
    fun contractWithUiMappingStringField_isReportedAsWarning() {
        lint().files(
            kotlin(
                "src/us/nineworlds/serenity/FooContract.kt",
                """
                package us.nineworlds.serenity

                data class FooState(val labelText: String)
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(SemanticsPurityDetector.ISSUE_STRING_DISPLAY_FIELD_HEURISTIC)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun contractWithMessageField_isNotReported() {
        lint().files(
            kotlin(
                "src/us/nineworlds/serenity/FooContract.kt",
                """
                package us.nineworlds.serenity

                data class FooState(val message: String)
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(SemanticsPurityDetector.ISSUE_STRING_DISPLAY_FIELD_HEURISTIC)
            .run()
            .expectClean()
    }

    @Test
    fun contractWithUserMessageField_isNotReported() {
        lint().files(
            kotlin(
                "src/us/nineworlds/serenity/FooContract.kt",
                """
                package us.nineworlds.serenity

                data class FooState(val userMessage: String)
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(SemanticsPurityDetector.ISSUE_STRING_DISPLAY_FIELD_HEURISTIC)
            .run()
            .expectClean()
    }

    @Test
    fun contractWithDebugTagField_isNotReported() {
        lint().files(
            kotlin(
                "src/us/nineworlds/serenity/FooContract.kt",
                """
                package us.nineworlds.serenity

                data class FooState(val debugTag: String)
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(SemanticsPurityDetector.ISSUE_STRING_DISPLAY_FIELD_HEURISTIC)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // SCOPE: main sources only
    // ------------------------------------------------------------------

    @Test
    fun resourceReferenceInTestSource_isNotReported() {
        lint().files(
            kotlin(
                "src/test/java/FakeViewModelForScreenTest.kt",
                """
                package us.nineworlds.serenity

                class FakeViewModelForScreenTest {
                    val labelRes: Int = R.string.app_name
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(SemanticsPurityDetector.ISSUE_RESOURCE_IN_PRESENTER_LAYER)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // Non-presenter files are out of scope for the resource ERROR too
    // ------------------------------------------------------------------

    @Test
    fun resourceReferenceInNonPresenterFile_isNotReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity

                class SomeScreen {
                    val labelRes: Int = R.string.app_name
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(SemanticsPurityDetector.ISSUE_RESOURCE_IN_PRESENTER_LAYER)
            .run()
            .expectClean()
    }
}
