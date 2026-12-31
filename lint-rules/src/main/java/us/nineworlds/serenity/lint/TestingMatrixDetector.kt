package us.nineworlds.serenity.lint

import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import org.jetbrains.uast.UAnnotation
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UElement
import org.jetbrains.uast.UImportStatement

/**
 * Enforces the testing matrix (ADR-20261228-04, Extraction 3).
 *
 * Lane convention (shared): a presenter-lane test is a test file whose simple name matches
 * `*ContractTest` or whose package path contains a `presenter` segment.
 */
class TestingMatrixDetector :
    Detector(),
    SourceCodeScanner {

    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(
        UImportStatement::class.java,
        UCallExpression::class.java,
        UAnnotation::class.java
    )

    override fun createUastHandler(context: JavaContext): UElementHandler {
        return object : UElementHandler() {
            override fun visitImportStatement(node: UImportStatement) {
                if (!isPresenterLaneTest(context)) return
                val importName = node.importReference?.asSourceString() ?: return
                if (importName.startsWith("org.robolectric.")) {
                    context.report(
                        ISSUE_ROBOLECTRIC_IN_PRESENTER_LAYER,
                        node,
                        context.getLocation(node),
                        "Presenter-lane tests are pure JVM: do not use Robolectric here. Move framework subjects to a framework-as-subject suite."
                    )
                }
            }

            override fun visitCallExpression(node: UCallExpression) {
                reportRelaxedMockCall(context, node)
                reportLegacyActivityLaunch(context, node)
            }

            override fun visitAnnotation(node: UAnnotation) {
                if (node.qualifiedName == "io.mockk.MockK") {
                    context.report(
                        ISSUE_RELAXED_MOCK_IN_PRESENTER_TEST,
                        node,
                        context.getLocation(node),
                        "Explicit stubs only: @MockK annotations bypass constructor injection."
                    )
                }
            }
        }
    }

    private fun reportRelaxedMockCall(context: JavaContext, node: UCallExpression) {
        val callSource = node.asSourceString()
        val isMockCall = node.methodName == "mockk" || callSource.contains("mockk")
        val hasRelaxedArg = callSource.contains("relaxed")
        if (isMockCall && hasRelaxedArg) {
            context.report(
                ISSUE_RELAXED_MOCK_IN_PRESENTER_TEST,
                node,
                context.getLocation(node),
                "Explicit stubs only (MockK without annotations): relaxed mocks hide unstubbed calls."
            )
        }
    }

    private fun reportLegacyActivityLaunch(context: JavaContext, node: UCallExpression) {
        val methodName = node.methodName
        if (methodName != "setupActivity" && methodName != "setupFragment") return
        val declaringClass = node.resolve()?.containingClass?.qualifiedName
        if (declaringClass == "org.robolectric.Robolectric") {
            context.report(
                ISSUE_ACTIVITY_SCENARIO_REQUIRED,
                node,
                context.getLocation(node),
                "Use ActivityScenario.launch instead of Robolectric.setupActivity/setupFragment."
            )
        }
    }

    companion object {
        val ISSUE_ROBOLECTRIC_IN_PRESENTER_LAYER = Issue.create(
            id = "RobolectricInPresenterLayer",
            briefDescription = "Robolectric in a presenter-lane test",
            explanation = """
                Presenter-layer tests must be pure JVM. Importing Robolectric drags the Android
                framework into a contract test; move framework subjects to a framework-as-subject suite.
            """,
            category = Category.CORRECTNESS,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(
                TestingMatrixDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_RELAXED_MOCK_IN_PRESENTER_TEST = Issue.create(
            id = "RelaxedMockInPresenterTest",
            briefDescription = "Relaxed mocks or @MockK banned in test sources",
            explanation = """
                MockK without annotations and explicit stubs only: relaxed mocks hide unstubbed calls
                and @MockK annotations bypass constructor injection (SPEC-03 testing matrix).
            """,
            category = Category.CORRECTNESS,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(
                TestingMatrixDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_ACTIVITY_SCENARIO_REQUIRED = Issue.create(
            id = "ActivityScenarioRequired",
            briefDescription = "Use ActivityScenario instead of Robolectric.setupActivity/setupFragment",
            explanation = """
                ActivityScenario (androidx.test) launches activities through the real Android lifecycle
                and works in instrumentation or Robolectric tests; Robolectric.setupActivity/setupFragment
                bypasses the lifecycle and skips saved-state handling.
            """,
            category = Category.CORRECTNESS,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(
                TestingMatrixDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }
}

/** True when the file is a presenter-lane test: `*ContractTest` name or a `presenter` package segment. */
internal fun isPresenterLaneTest(context: JavaContext): Boolean {
    val fileName = context.file.name
    if (fileName.endsWith("ContractTest.kt")) return true
    val packageName = context.uastFile?.packageName ?: return false
    return packageName.split('.').any { it == "presenter" }
}
