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
import org.jetbrains.uast.UElement
import org.jetbrains.uast.UParameter
import org.jetbrains.uast.UQualifiedReferenceExpression
import org.jetbrains.uast.UVariable

/**
 * Enforces the semantics-not-resources presenter rule (SPEC-04; ADR-20261228-04 Extraction 4).
 *
 * ERROR — [ISSUE_RESOURCE_IN_PRESENTER_LAYER]: zero resource references in presenter-layer
 * main-source files. A presenter-layer file is one whose simple name ends with `ViewModel.kt`
 * or contains `Contract` in the file name. Matching is structural: a qualified reference whose
 * receiver is exactly `R` and whose first selector is a resource namespace (`R.string.foo`,
 * `R.drawable.ic_play`, ...). `R.drawable` stays ERROR — any resource ID in the presenter layer
 * is the same coupling (Amendment 2, decision B).
 *
 * WARNING — [ISSUE_STRING_DISPLAY_FIELD_HEURISTIC]: String-typed properties with
 * UI-mapping-shaped names (labelText / titleText / displayText) in presenter-layer files.
 * Advisory: may be a legitimate non-UI string (e.g. debugTag); `message` / `userMessage` are
 * deliberately excluded (server/domain data, not locale mappings — Amendment 2, decision A).
 *
 * Scope: MAIN sources only — test sources are exempt from both issues (SPEC-03 wired
 * `checkTestSources = true`, so test sources enter lint analysis, but a resource ID inside a fake
 * ViewModel fixture in a screen test is acceptable — Amendment 2, decision C).
 */
class SemanticsPurityDetector :
    Detector(),
    SourceCodeScanner {

    // Kotlin constructor `val` parameters are reachable through more than one UAST traversal
    // path (UParameter via UMethod, UVariable via class body); dedupe on the backing PSI
    // element so each site reports exactly once.
    private val reportedFields = mutableSetOf<com.intellij.psi.PsiElement>()

    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(
        UQualifiedReferenceExpression::class.java,
        UVariable::class.java,
        UParameter::class.java
    )

    override fun createUastHandler(context: JavaContext): UElementHandler {
        return object : UElementHandler() {
            override fun visitQualifiedReferenceExpression(node: UQualifiedReferenceExpression) {
                reportResourceReference(context, node)
            }

            override fun visitVariable(node: UVariable) {
                // Kotlin constructor `val` parameters surface BOTH as UParameter (via UMethod
                // traversal) and as UVariable — visitParameter owns them, so skip here to avoid
                // a duplicate report at the same location.
                if (node is UParameter) return
                reportStringDisplayField(context, node)
            }

            override fun visitParameter(node: UParameter) {
                reportStringDisplayField(context, node)
            }
        }
    }

    private fun reportResourceReference(context: JavaContext, node: UQualifiedReferenceExpression) {
        if (!isPresenterLayerFile(context)) return
        // Rendered form of `R.string.app_name` is exactly "R.string.app_name"; a longer chain
        // (e.g. `R.string.a.b`) cannot occur for resource references.
        val rendered = node.asSourceString().replace(" ", "")
        val match = RESOURCE_REFERENCE_REGEX.matchEntire(rendered) ?: return
        val resourceType = match.groupValues[1]
        if (resourceType !in RESOURCE_TYPES) return

        context.report(
            ISSUE_RESOURCE_IN_PRESENTER_LAYER,
            node as UElement,
            context.getLocation(node),
            "ViewModels emit sealed semantic types only: resource references are forbidden in presenter-layer files."
        )
    }

    private fun reportStringDisplayField(context: JavaContext, node: UVariable) {
        if (!isPresenterLayerFile(context)) return
        val name = node.name ?: return
        if (name !in UI_MAPPING_FIELD_NAMES) return
        val typeName = node.typeReference?.asSourceString()?.trim() ?: return
        if (typeName != "String") return
        if (!reportedFields.add(node.sourcePsi ?: return)) return
        context.report(
            ISSUE_STRING_DISPLAY_FIELD_HEURISTIC,
            node as UElement,
            context.getLocation(node.typeReference),
            "String-typed display fields in contract/state types may leak locale concerns into the presenter layer: prefer semantic types."
        )
    }

    companion object {
        /** Resource namespaces whose use in presenter files is forbidden (R.drawable stays ERROR — Amendment 2, decision B). */
        internal val RESOURCE_TYPES = setOf(
            "string", "plurals", "drawable", "array", "font", "raw", "xml", "layout",
            "animator", "anim", "color", "dimen", "integer", "bool", "id", "menu", "navigation"
        )

        /** UI-mapping-shaped String property names flagged as WARNING. `message`/`userMessage` excluded by design. */
        internal val UI_MAPPING_FIELD_NAMES = setOf("labelText", "titleText", "displayText")

        /** Matches `R.<resourceType>.<name>` exactly (receiver R, one resource-type selector, one entry name). */
        private val RESOURCE_REFERENCE_REGEX = Regex("^R\\.([a-zA-Z]+)\\.[a-zA-Z0-9_]+$")

        val ISSUE_RESOURCE_IN_PRESENTER_LAYER = Issue.create(
            id = "ResourceInPresenterLayer",
            briefDescription = "Resource references in presenter-layer files",
            explanation = """
                ViewModels emit sealed semantic types only: resource references are forbidden in
                presenter-layer files — the Screen layer owns locale mapping entirely (SPEC-04).
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(
                SemanticsPurityDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_STRING_DISPLAY_FIELD_HEURISTIC = Issue.create(
            id = "StringDisplayFieldHeuristic",
            briefDescription = "String-typed UI-mapping display fields in contract/state types",
            explanation = """
                String-typed display fields in contract/state types may leak locale concerns into the
                presenter layer. Advisory only: may be a legitimate non-UI string (e.g. debugTag).
                message/userMessage are excluded (server/domain data, not locale mappings).
            """.trimIndent(),
            category = Category.LINT,
            priority = 5,
            severity = Severity.WARNING,
            implementation = Implementation(
                SemanticsPurityDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }
}

/** Presenter-layer main-source file: `*ViewModel.kt` or `*Contract*.kt` in any package. */
internal fun isPresenterLayerFile(context: JavaContext): Boolean {
    if (isTestSource(context)) return false
    val fileName = context.file.name
    return fileName.endsWith("ViewModel.kt") || fileName.contains("Contract")
}

/** True when the analyzed file comes from a test source set (main sources only — Amendment 2, decision 4). */
internal fun isTestSource(context: JavaContext): Boolean {
    val path = context.file.path.replace('\\', '/')
    return path.contains("/src/test") ||
        path.contains("/src/androidTest") ||
        path.contains("/src/testFixtures")
}
