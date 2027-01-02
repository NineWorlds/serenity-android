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
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UElement

/**
 * Enforces draw-phase performance guardrails for Compose UI (ADR-20270101-11
 * Extraction 4; Audit Findings 2.11, 2.12, 3.8, 3.11; Skill Category 6).
 *
 * ERROR — [ISSUE_ALLOCATION_IN_DRAW_SCOPE]: objects allocated directly inside a
 * draw-scope lambda (`Canvas { }`, `drawBehind { }`, `drawWithContent { }`) run on
 * every draw frame — at 60 Hz on the audited TV hardware that is 60 allocations
 * per second per site, feeding GC pressure on 2 GB devices. `Stroke`, `Paint`,
 * `Path`, and `Brush.verticalGradient` must instead be cached in
 * `Modifier.drawWithCache` (recreated only when size changes) or hoisted to a
 * top-level constant.
 *
 * Detection is structural (name-based), not resolution-based, so it works on test
 * fixtures compiled without the Compose classpath (`allowCompilationErrors`).
 */
class ComposeDrawPerformanceDetector :
    Detector(),
    SourceCodeScanner {

    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(
        UCallExpression::class.java
    )

    override fun createUastHandler(context: JavaContext): UElementHandler = object : UElementHandler() {
        override fun visitCallExpression(node: UCallExpression) {
            reportAllocationInDrawScope(context, node)
            reportAllocationInComposableBody(context, node)
            reportNestedCrossfadeWithAsyncImage(context, node)
            reportEagerProviderLambdaRead(context, node)
        }
    }

    private fun reportAllocationInDrawScope(context: JavaContext, call: UCallExpression) {
        val isAuditable =
            isDrawScopeAllocation(call) && isInsideDrawScope(call) && !isInsideDrawWithCache(call)
        if (!isAuditable) return

        context.report(
            ISSUE_ALLOCATION_IN_DRAW_SCOPE,
            call as UElement,
            context.getLocation(call),
            "Allocating `" + call.callNameOrSourceName() + "` inside a draw-scope lambda " +
                "runs on every draw frame. Cache it in `Modifier.drawWithCache` or hoist " +
                "it to a top-level constant."
        )
    }

    private fun reportAllocationInComposableBody(context: JavaContext, call: UCallExpression) {
        if (!isEagerComposableAllocation(call)) return
        if (isInsideRemember(call)) return
        if (!isInsideComposableFun(call)) return
        // Report one finding per allocation site: a nested call that is itself an
        // argument of an outer audited allocation (e.g. `listOf` inside
        // `Brush.verticalGradient`) is part of the same site.
        if (isArgumentOfOuterAuditedAllocation(call)) return

        context.report(
            ISSUE_ALLOCATION_IN_COMPOSABLE_BODY,
            call as UElement,
            context.getLocation(call),
            "`" + call.callNameOrSourceName() + "` allocates on every recomposition here. " +
                "Wrap it in `remember { }` or hoist it outside the composable."
        )
    }

    private fun reportEagerProviderLambdaRead(context: JavaContext, call: UCallExpression) {
        if (call.callNameOrSourceName() != "read") return
        if (call.receiver?.asSourceString()?.endsWith("provider") != true) return
        if (!isInsideUiLambda(call)) return
        if (isGuardedRead(call)) return

        context.report(
            ISSUE_EAGER_PROVIDER_LAMBDA_READ,
            call as UElement,
            context.getLocation(call),
            "`provider.read { }` runs eagerly inside a UI event lambda. Use the " +
                "guarded form `provider.read(action, isApplicable)` or defer to an " +
                "effect (`LaunchedEffect`) so it runs once, not on every composition."
        )
    }

    private fun reportNestedCrossfadeWithAsyncImage(context: JavaContext, call: UCallExpression) {
        if (call.callNameOrSourceName() != "AsyncImage") return
        if (!isInsideCrossfade(call)) return
        if (isCrossfadeDisabled(call)) return

        context.report(
            ISSUE_NESTED_CROSSFADE_WITH_ASYNC_IMAGE,
            call as UElement,
            context.getLocation(call),
            "`AsyncImage` nested inside a `Crossfade`/`AnimatedContent` block triggers a " +
                "fresh fetch + fade-in on every state change. Pass `crossfade = false` " +
                "so the outer transition is the only animation, or hoist the image out " +
                "of the animated container."
        )
    }

    companion object {
        /** Allocation calls audited inside draw-scope lambdas. */
        internal val DRAW_SCOPE_ALLOCATIONS = setOf(
            "Stroke",
            "Paint",
            "Path"
        )

        /** Draw-scope entry points whose trailing lambda runs every draw frame. */
        internal val DRAW_SCOPE_NAMES = setOf(
            "Canvas",
            "drawBehind",
            "drawWithContent"
        )

        /** UI event/interaction lambdas audited for eager `provider.read` calls. */
        internal val UI_EVENT_LAMBDA_OWNERS = setOf(
            "clickable",
            "combinedClickable",
            "onKeyEvent",
            "onPreviewKey",
            "onGloballyPositioned"
        )

        /** Transition containers audited for nested AsyncImage fetching. */
        internal val CROSSFADE_COMPOSABLES = setOf(
            "Crossfade",
            "AnimatedContent"
        )

        /** Composable-body calls audited for eager per-recomposition allocation. */
        internal val COMPOSABLE_BODY_ALLOCATIONS = setOf(
            "verticalGradient",
            "chunked",
            "listOf",
            "mutableStateOf"
        )

        val ISSUE_EAGER_PROVIDER_LAMBDA_READ = Issue.create(
            id = "EagerProviderLambdaRead",
            briefDescription = "Eager `provider.read` in UI lambda",
            explanation = """
                A `provider.read { }` call inside a UI event lambda (`clickable`,
                `onKeyEvent`, ...) runs eagerly on every composition instead of only
                when the event fires or the guard passes. Use the guarded form
                `provider.read(action, isApplicable)` or defer to an effect such as
                `LaunchedEffect` so it runs once.
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 5,
            severity = Severity.WARNING,
            implementation = Implementation(
                ComposeDrawPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_NESTED_CROSSFADE_WITH_ASYNC_IMAGE = Issue.create(
            id = "NestedCrossfadeWithAsyncImage",
            briefDescription = "AsyncImage nested inside Crossfade",
            explanation = """
                An `AsyncImage` inside a `Crossfade`/`AnimatedContent` block triggers a
                fresh network fetch and fade-in on every state change, compounding with
                the container's own transition animation. Disable the image's own
                crossfade (`crossfade = false`) so the outer transition is the only
                animation, or hoist the image out of the animated container.
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 5,
            severity = Severity.WARNING,
            implementation = Implementation(
                ComposeDrawPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_ALLOCATION_IN_COMPOSABLE_BODY = Issue.create(
            id = "AllocationInComposableBody",
            briefDescription = "Eager allocation in composable body",
            explanation = """
                Calls that allocate (`Brush.verticalGradient`, `chunked`, `listOf`,
                `mutableStateOf`) directly in a composable body re-run on every
                recomposition. Wrap them in `remember { }` so the allocation is reused
                across recompositions, or hoist them to a top-level constant when they
                do not depend on composable state.
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 5,
            severity = Severity.WARNING,
            implementation = Implementation(
                ComposeDrawPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_ALLOCATION_IN_DRAW_SCOPE = Issue.create(
            id = "AllocationInDrawScope",
            briefDescription = "Object allocation inside draw-scope lambda",
            explanation = """
                Objects allocated inside a `Canvas { }`, `drawBehind { }`, or
                `drawWithContent { }` lambda are re-created on every draw frame, feeding
                GC pressure at 60 Hz. Cache the allocation in `Modifier.drawWithCache`
                (recreated only when size changes) or hoist it to a top-level constant.
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(
                ComposeDrawPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }
}

/**
 * True when [call] sits anywhere inside a draw-scope lambda (`Canvas { }`,
 * `drawBehind { }`, `drawWithContent { }`). Name-based so it works without a
 * resolved Compose classpath.
 */
internal fun isInsideDrawScope(call: UCallExpression): Boolean = generateSequence(call.uastParent) { it.uastParent }
    .map(::classifyDrawScopeAncestor)
    .firstOrNull { it != DrawScopeAncestor.TRANSPARENT } == DrawScopeAncestor.DRAW_SCOPE

/**
 * True when [call] is one of the audited per-recomposition allocation sites
 * (`Brush.verticalGradient`, `.chunked`, `listOf`, `mutableStateOf`).
 * `verticalGradient` is matched on name + `Brush` receiver text (same rule as the
 * draw-scope audit).
 */
internal fun isEagerComposableAllocation(call: UCallExpression): Boolean = call.callNameOrSourceName() in ComposeDrawPerformanceDetector.COMPOSABLE_BODY_ALLOCATIONS ||
    isBrushVerticalGradient(call)

/**
 * `Brush.verticalGradient(...)` surfaces as call name `verticalGradient` with a
 * `Brush` receiver, so it is matched on name + receiver text (no resolved
 * classpath needed).
 */
internal fun isBrushVerticalGradient(call: UCallExpression): Boolean {
    if (call.callNameOrSourceName() != "verticalGradient") return false
    val receiver = call.receiver?.asSourceString()?.substringAfterLast('.') ?: return false
    return receiver.contains("Brush")
}

/**
 * True when [call] is an argument of an outer audited allocation call, so it is
 * already covered by the finding reported on that outer call.
 */
private fun isArgumentOfOuterAuditedAllocation(call: UCallExpression): Boolean {
    var parent = call.uastParent
    while (parent is UCallExpression) {
        if (isEagerComposableAllocation(parent)) return true
        parent = parent.uastParent
    }
    return false
}

/**
 * True when [call] sits inside a `remember { }` block, which is the accepted
 * remediation for eager composable-body allocations.
 */
internal fun isInsideRemember(call: UCallExpression): Boolean = generateSequence(call.uastParent) { it.uastParent }
    .filterIsInstance<UCallExpression>()
    .any { it.callNameOrSourceName() == "remember" }

/**
 * True when [call] sits in the body of a `@Composable` function — declared via
 * the Kotlin `@Composable` annotation on the enclosing function declaration.
 */
internal fun isInsideComposableFun(call: UCallExpression): Boolean {
    var current: UElement? = call.uastParent
    while (current != null) {
        if (current is org.jetbrains.uast.UMethod && isComposableMethod(current)) return true
        current = current.uastParent
    }
    return false
}

/**
 * Detected on the Kotlin PSI annotation entries by text so fixtures compiled
 * without a Compose classpath (`allowCompilationErrors`) still resolve.
 */
private fun isComposableMethod(method: org.jetbrains.uast.UMethod): Boolean {
    val function = method.sourcePsi as? org.jetbrains.kotlin.psi.KtNamedFunction
        ?: return false
    return function.annotationEntries.any {
        it.text.contains("Composable")
    }
}

/**
 * True when [call] sits inside a `Modifier.drawWithCache { }` block, whose
 * initialization block is executed only on size changes and therefore IS an
 * accepted location for cached draw allocations.
 */
internal fun isInsideDrawWithCache(call: UCallExpression): Boolean = generateSequence(call.uastParent) { it.uastParent }
    .map(::classifyDrawScopeAncestor)
    .firstOrNull { it != DrawScopeAncestor.TRANSPARENT } == DrawScopeAncestor.DRAW_WITH_CACHE

private enum class DrawScopeAncestor { DRAW_SCOPE, DRAW_WITH_CACHE, NON_DRAW_BOUNDARY, TRANSPARENT }

private fun classifyDrawScopeAncestor(current: UElement): DrawScopeAncestor = when (current) {
    is org.jetbrains.uast.UClass -> DrawScopeAncestor.NON_DRAW_BOUNDARY

    is UCallExpression ->
        when (current.callNameOrSourceName()) {
            in ComposeDrawPerformanceDetector.DRAW_SCOPE_NAMES -> DrawScopeAncestor.DRAW_SCOPE
            "drawWithCache" -> DrawScopeAncestor.DRAW_WITH_CACHE
            else -> DrawScopeAncestor.TRANSPARENT
        }

    else -> DrawScopeAncestor.TRANSPARENT
}

/**
 * True when [call] sits inside a UI event lambda (`Modifier.clickable { }`,
 * `onKeyEvent { }`, ...), whose block runs on every composition even though the
 * work it contains should only run when the event fires.
 */
internal fun isInsideUiLambda(call: UCallExpression): Boolean {
    var current: UElement? = call.uastParent
    while (current != null) {
        if (current is UCallExpression &&
            current.callNameOrSourceName() in ComposeDrawPerformanceDetector.UI_EVENT_LAMBDA_OWNERS
        ) {
            return true
        }
        current = current.uastParent
    }
    return false
}

/**
 * True when the `provider.read` [call] uses the guarded form
 * `provider.read(action, isApplicable)` — two or more arguments, the last being
 * a guard lambda — which is the accepted remediation.
 */
private fun isGuardedRead(call: UCallExpression): Boolean = call.valueArgumentCount >= 2

/**
 * True when [call] sits inside a `Crossfade`/`AnimatedContent` lambda.
 */
internal fun isInsideCrossfade(call: UCallExpression): Boolean {
    var current: UElement? = call.uastParent
    while (current != null) {
        if (current is UCallExpression &&
            current.callNameOrSourceName() in ComposeDrawPerformanceDetector.CROSSFADE_COMPOSABLES
        ) {
            return true
        }
        current = current.uastParent
    }
    return false
}

/**
 * True when the `AsyncImage` [call] passes `crossfade = false`, which is the
 * accepted remediation when the image must stay inside an animated container.
 */
private fun isCrossfadeDisabled(call: UCallExpression): Boolean {
    val callPsi = call.sourcePsi as? org.jetbrains.kotlin.psi.KtCallExpression
        ?: return false
    return callPsi.valueArguments.any { arg ->
        arg.text.replace("\\s+", " ").trim() == "crossfade = false"
    }
}

/**
 * Minimal recognizer for the audited allocation sites (Task 6.2 scope).
 */
private fun isDrawScopeAllocation(call: UCallExpression): Boolean = call.callNameOrSourceName() in ComposeDrawPerformanceDetector.DRAW_SCOPE_ALLOCATIONS ||
    isBrushVerticalGradient(call)
