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
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UClass
import org.jetbrains.uast.UElement

/**
 * Enforces lazy-layout performance guardrails for Compose lazy containers
 * (ADR-20270101-11 Extraction 1).
 *
 * ERROR — [ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE]: every `items` / `itemsIndexed`
 * call inside a `LazyColumn`, `LazyRow`, `LazyVerticalGrid`, or `LazyHorizontalGrid`
 * scope must pass both `key` and `contentType`. Missing keys force full-item
 * recomposition on insertions, removals, and reorders; missing `contentType` defeats
 * item-type reuse and content-type based recomposition skipping. Non-lazy `Column` /
 * `Row` loops are exempt — they have no item reuse to optimize.
 *
 * Detection is structural (name-based), not resolution-based, so it works on test
 * fixtures compiled without the Compose classpath (`allowCompilationErrors`).
 */
class ComposeLazyPerformanceDetector :
    Detector(),
    SourceCodeScanner {

    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(
        UCallExpression::class.java
    )

    override fun createUastHandler(context: JavaContext): UElementHandler = object : UElementHandler() {
        override fun visitCallExpression(node: UCallExpression) {
            reportMissingKeyOrContentType(context, node)
            reportIndexKeyUsage(context, node)
            reportCompositionLocalReadInItem(context, node)
        }
    }

    private fun reportMissingKeyOrContentType(context: JavaContext, call: UCallExpression) {
        val isAuditable =
            call.callNameOrSourceName() in ITEM_CALL_NAMES && isInsideLazyScope(call)
        if (!isAuditable) return
        if (hasNamedArgument(call, "key") && hasNamedArgument(call, "contentType")) return

        context.report(
            ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE,
            call as UElement,
            context.getLocation(call),
            "Lazy list items must pass both `key` and `contentType` so items reuse their " +
                "composition state instead of being fully recreated during scroll."
        )
    }

    /**
     * `itemsIndexed(key = { index, item -> ... })` must not derive the key from the
     * positional index. The first lambda parameter is the index, so any reference to
     * it — bare, as an elvis fallback, or inside a string template — produces unstable
     * keys that break item reuse on insertions and reorders (ADR Finding 3.3).
     *
     * Detection is lexical: the PSI lambda body text is scanned for identifiers
     * matching the first parameter's name, which works without a resolved Compose
     * classpath. This includes template interpolations, since they appear in
     * `KtStringTemplateExpression.text` as literal `${'$'}index` source text.
     */
    private fun reportIndexKeyUsage(context: JavaContext, call: UCallExpression) {
        val finding = findIndexKeyFinding(call)
        if (finding != null) {
            context.report(
                ISSUE_LAZY_LIST_INDEX_KEY,
                call as UElement,
                context.getLocation(call),
                "The itemsIndexed key derives from the positional index (`" + finding + "`), " +
                    "which is unstable on insertions and reorders. Key on a stable domain " +
                    "identity instead (e.g. `key = { _, item -> item.id }`)."
            )
        }
    }

    /** Returns the offending index parameter name, or null when the key is stable. */
    private fun findIndexKeyFinding(call: UCallExpression): String? {
        val isAuditable =
            call.callNameOrSourceName() == "itemsIndexed" && isInsideLazyScope(call)
        if (!isAuditable) return null
        return keyLambdaOf(call)?.let { lambda ->
            val indexParam = lambda.valueParameters.firstOrNull()?.name
            val bodyText = lambda.bodyExpression?.text
            val pattern = indexParam?.let { Regex("\\b" + Regex.escape(it) + "\\b") }
            if (pattern != null && bodyText != null && pattern.containsMatchIn(bodyText)) {
                indexParam
            } else {
                null
            }
        }
    }

    /** The `key = { ... }` lambda argument of an `itemsIndexed` call, if present. */
    private fun keyLambdaOf(call: UCallExpression): KtLambdaExpression? {
        val psiCall = call.sourcePsi as? KtCallExpression
        val keyArgument = psiCall?.valueArguments
            ?.firstOrNull { it.getArgumentName()?.asName?.identifier == "key" }
        return keyArgument?.getArgumentExpression() as? KtLambdaExpression
    }

    /**
     * Reading a `LocalX.current` inside a lazy item lambda makes every item depend on
     * that CompositionLocal; a change to it recomposes the whole visible list instead
     * of hoisting the read above the container (ADR Finding 3.4).
     *
     * Detection is lexical: the item lambda's source text is scanned for a
     * `Local<Name>.current` access. The read must be hoisted above the lazy container
     * and passed down as a parameter. Warning severity because a hoisted read is not
     * always possible (e.g. locals that genuinely vary per item).
     */
    private fun reportCompositionLocalReadInItem(context: JavaContext, call: UCallExpression) {
        if (hasCompositionLocalReadInItem(call)) {
            context.report(
                ISSUE_COMPOSITION_LOCAL_IN_LAZY_ITEM,
                call as UElement,
                context.getLocation(call),
                "CompositionLocal is read (`Local*.current`) inside this lazy item lambda. " +
                    "Hoist the read above the lazy container and pass it down as a parameter " +
                    "so item recomposition is not triggered by local changes."
            )
        }
    }

    private fun hasCompositionLocalReadInItem(call: UCallExpression): Boolean {
        val isAuditable =
            call.callNameOrSourceName() in ITEM_CALL_NAMES && isInsideLazyScope(call)
        return isAuditable &&
            itemLambdaOf(call)?.bodyExpression?.text
                ?.let(COMPOSITION_LOCAL_READ::containsMatchIn) == true
    }

    /** The trailing item lambda of an `items`/`itemsIndexed` call, if present. */
    private fun itemLambdaOf(call: UCallExpression): KtLambdaExpression? {
        val psiCall = call.sourcePsi as? KtCallExpression
        val lastArgument = psiCall?.valueArguments?.lastOrNull()?.getArgumentExpression()
        return lastArgument as? KtLambdaExpression
    }

    /**
     * Kotlin UAST does not surface named arguments as `UNamedExpression` nodes, so the
     * check goes through the PSI `KtValueArgument` list, which resolves argument names
     * lexically without requiring a resolved call.
     */
    private fun hasNamedArgument(call: UCallExpression, name: String): Boolean {
        val psiCall = call.sourcePsi as? KtCallExpression ?: return false
        return psiCall.valueArguments.any { argument ->
            argument.getArgumentName()?.asName?.identifier == name
        }
    }

    companion object {
        /** Item loader calls audited inside lazy scopes. */
        internal val ITEM_CALL_NAMES = setOf("items", "itemsIndexed")

        /** Lazy container calls whose trailing lambda defines a lazy item scope. */
        internal val LAZY_CONTAINER_NAMES = setOf(
            "LazyColumn",
            "LazyRow",
            "LazyVerticalGrid",
            "LazyHorizontalGrid"
        )

        /** Matches `Local<Name>.current` (with optional whitespace around the dot). */
        private val COMPOSITION_LOCAL_READ = Regex("\\bLocal[A-Za-z0-9_]+\\s*\\.\\s*current\\b")

        val ISSUE_COMPOSITION_LOCAL_IN_LAZY_ITEM = Issue.create(
            id = "CompositionLocalInLazyItem",
            briefDescription = "CompositionLocal read inside lazy item lambda",
            explanation = """
                Reading `LocalX.current` inside a lazy item lambda makes every item depend
                on that CompositionLocal: a change recomposes the whole visible list.
                Hoist the read above the lazy container and pass the value down as a
                parameter so items only recompose when their own inputs change.
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 5,
            severity = Severity.WARNING,
            implementation = Implementation(
                ComposeLazyPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_LAZY_LIST_INDEX_KEY = Issue.create(
            id = "LazyListIndexKey",
            briefDescription = "Lazy list key derived from positional index",
            explanation = """
                `itemsIndexed` keys that reference the positional index are unstable: on
                insertions and reorders every following item is treated as changed and is
                fully recomposed, defeating item reuse. Key on stable domain identity
                instead (e.g. `key = { _, item -> item.id }`).
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(
                ComposeLazyPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE = Issue.create(
            id = "LazyListMissingKeyOrContentType",
            briefDescription = "Lazy list item missing key or contentType",
            explanation = """
                Every item call inside a LazyColumn, LazyRow, LazyVerticalGrid, or
                LazyHorizontalGrid must pass both `key` and `contentType`. Missing keys force
                full-item recomposition during insertions, removals, and reorders; missing
                `contentType` defeats item-type reuse and prevents content-type based
                recomposition skipping.
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(
                ComposeLazyPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }
}

/**
 * True when [call] sits anywhere inside the trailing lambda of a lazy container call
 * (`LazyColumn { ... }`, `LazyRow { ... }`, ...). Name-based so it works without a
 * resolved Compose classpath.
 */
internal fun isInsideLazyScope(call: UCallExpression): Boolean = generateSequence(call.uastParent) { it.uastParent }
    .map(::classifyAncestor)
    .firstOrNull { it != AncestorScope.TRANSPARENT } == AncestorScope.LAZY_CONTAINER

private enum class AncestorScope { LAZY_CONTAINER, NON_LAZY_BOUNDARY, TRANSPARENT }

private fun classifyAncestor(current: UElement): AncestorScope = when (current) {
    is UClass -> AncestorScope.NON_LAZY_BOUNDARY

    is UCallExpression ->
        if (current.callNameOrSourceName() in ComposeLazyPerformanceDetector.LAZY_CONTAINER_NAMES) {
            AncestorScope.LAZY_CONTAINER
        } else {
            AncestorScope.TRANSPARENT
        }

    else -> AncestorScope.TRANSPARENT
}

/**
 * Resolved name of a call, falling back to the leading callee text of the source
 * representation when the call is unresolved (no Compose classpath in tests and
 * no type binding), where UAST returns a null method name.
 */
internal fun UCallExpression.callNameOrSourceName(): String? {
    methodName?.let { return it }
    val source = asSourceString().trim()
    val candidate = source.substringBefore("(").substringBefore(" ").trim()
    val simpleName = candidate.substringAfterLast(".")
    return simpleName.takeIf { it.isNotEmpty() && it[0].isLetterOrDigit() }
}
