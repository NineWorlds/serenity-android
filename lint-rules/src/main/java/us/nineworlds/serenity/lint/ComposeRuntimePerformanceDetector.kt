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
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtFunction
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UElement

/**
 * Enforces Compose runtime recomposition guardrails (ADR-20270101-11 §2).
 *
 * ERROR — [ISSUE_INLINE_COLOR_SCHEME_IN_COMPOSABLE]: `darkColorScheme()`,
 * `lightColorScheme()`, and `tvDarkColorScheme()` construct a fresh
 * `ColorScheme` on every recomposition. Hoist to a top-level `val` or wrap in
 * `remember { }` so the scheme is stable across recompositions.
 *
 * Detection is name-based and lexical (see Phase 2 learnings): unresolved
 * calls have no `methodName`, so callees are matched by source name, and the
 * `@Composable` context is established by walking to the enclosing PSI
 * function and checking its annotation entries.
 */
class ComposeRuntimePerformanceDetector :
    Detector(),
    SourceCodeScanner {

    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(
        UCallExpression::class.java
    )

    override fun createUastHandler(context: JavaContext): UElementHandler = object : UElementHandler() {
        override fun visitCallExpression(node: UCallExpression) {
            reportInlineColorScheme(context, node)
            reportInlineImageRequest(context, node)
            reportUnstableLambdaParameter(context, node)
            reportUnrememberedMutableState(context, node)
            reportProhibitedApis(context, node)
            reportMisplacedSetContent(context, node)
        }
    }

    private fun reportInlineColorScheme(context: JavaContext, call: UCallExpression) {
        val isViolation = call.callNameOrSourceName() in COLOR_SCHEME_FACTORIES &&
            call.isInsideComposableFunction() &&
            !call.isGuardedByRemember()
        if (isViolation) {
            context.report(
                ISSUE_INLINE_COLOR_SCHEME_IN_COMPOSABLE,
                call as UElement,
                context.getLocation(call),
                "Color scheme is constructed inline in a @Composable: a new ColorScheme " +
                    "instance is allocated on every recomposition. Hoist it to a top-level " +
                    "val or wrap it in remember { }. For TV, prefer the shared " +
                    "tvDarkColorScheme() singleton from the theme module."
            )
        }
    }

    /**
     * `ImageRequest.Builder(LocalContext.current)...build()` inside a composable
     * ties the request to a context read that defeats Coil's request-level caching
     * (ADR Finding 2.15). Unlike color schemes, `remember` is NOT an accepted fix —
     * the cached request still binds a context read into composition — so the
     * remember guard does not apply here. Pass a `model` string/URI directly to
     * Coil's composables, or build the request outside composition.
     */
    private fun reportInlineImageRequest(context: JavaContext, call: UCallExpression) {
        val isInlineBuilder = call.callNameOrSourceName() == "Builder" &&
            call.isInsideComposableFunction()
        if (isInlineBuilder) {
            context.report(
                ISSUE_INLINE_IMAGE_REQUEST_IN_COMPOSABLE,
                call as UElement,
                context.getLocation(call),
                "ImageRequest.Builder(...) is constructed inline in a @Composable. Pass a " +
                    "model (url/uri) directly to Coil's composables, or hoist the request " +
                    "out of composition so Coil's request-level caching applies."
            )
        }
    }

    /**
     * A lambda literal passed inline to a composable call from inside another
     * composable allocates a new lambda instance on every recomposition, making the
     * receiving composable's parameters compare as changed and skipping its
     * skippability (ADR Finding 1.5). Wrap the lambda in `remember { }` (or hoist it
     * via method reference) so the instance is stable across recompositions.
     */
    private fun reportUnstableLambdaParameter(context: JavaContext, call: UCallExpression) {
        val hasUnstableLambda = call.hasTrailingLambdaArgument() &&
            call.isInsideComposableFunction() &&
            !call.isGuardedByRemember() &&
            call.callNameOrSourceName() !in LAMBDA_EXEMPT_CALLEES
        if (hasUnstableLambda) {
            context.report(
                ISSUE_UNSTABLE_LAMBDA_PARAMETER,
                call as UElement,
                context.getLocation(call),
                "Lambda passed inline to " + call.callNameOrSourceName() +
                    "() is allocated on every recomposition and breaks skippability. " +
                    "Wrap it in remember { } or hoist it (method reference / remember + key)."
            )
        }
    }

    /**
     * `mutableStateOf(...)` called directly inside a composable body (without
     * `remember`) allocates a fresh MutableState on every recomposition, so writes
     * are lost and readers never invalidate (ADR Finding 1.1). Wrap in
     * `remember { mutableStateOf(...) }` — or use `remember { ... }.value` helpers
     * like `rememberScrollState()`.
     */
    private fun reportUnrememberedMutableState(context: JavaContext, call: UCallExpression) {
        val isUnremembered = call.callNameOrSourceName() == "mutableStateOf" &&
            call.isInsideComposableFunction() &&
            !call.isGuardedByRemember()
        if (isUnremembered) {
            context.report(
                ISSUE_UNREMEMBERED_MUTABLE_STATE,
                call as UElement,
                context.getLocation(call),
                "mutableStateOf(...) inside a @Composable without remember { } allocates a " +
                    "new state holder on every recomposition. Wrap it in remember { } " +
                    "(optionally with keys)."
            )
        }
    }

    /**
     * Prohibited APIs inside @Composable bodies (ADR Finding 5.1): stateful
     * modifier factories (composed / onGloballyPositioned), Handler-based
     * scheduling, TimerTask, per-composition SimpleDateFormat allocation, and
     * PackageManager.getPackageInfo. Each has a Compose-idiomatic replacement
     * (Modifier.Node / onSizeChanged, LaunchedEffect + delay, hoisted
     * DateTimeFormatter, remembered metadata).
     */
    private fun reportProhibitedApis(context: JavaContext, call: UCallExpression) {
        val prohibitedName = findProhibitedApiFinding(call) ?: return

        context.report(
            ISSUE_PROHIBITED_COMPOSE_APIS,
            call as UElement,
            context.getLocation(call),
            "`" + prohibitedName + "` is not allowed inside @Composable. Use the Compose-idiomatic " +
                "alternative: Modifier.Node / onSizeChanged instead of composed / " +
                "onGloballyPositioned, LaunchedEffect + delay instead of Handler / Timer, " +
                "hoisted DateTimeFormatter instead of SimpleDateFormat, and remembered " +
                "package metadata instead of getPackageInfo."
        )
    }

    /** True when the call allocates a prohibited type (SimpleDateFormat, TimerTask). */
    private fun UCallExpression.isProhibitedAllocation(): Boolean {
        val callee = (sourcePsi as? KtCallExpression)?.calleeExpression?.text ?: return false
        return callee in PROHIBITED_CONSTRUCTORS
    }

    /**
     * `setContent { }` must run exactly once per Activity, in `onCreate`. Calling it
     * from `onResume`, helper methods, or any other lifecycle hook re-installs the
     * composition root on every invocation, discarding composition state (ADR
     * Finding 5.1). Calls outside an Activity subclass are ignored (preview hosts,
     * ComposeView wrappers legitimately use it elsewhere).
     */
    private fun reportMisplacedSetContent(context: JavaContext, call: UCallExpression) {
        val isMisplaced =
            call.callNameOrSourceName() == "setContent" &&
                call.isInsideActivitySubclass() &&
                !call.isInsideOnCreate()
        if (isMisplaced) {
            context.report(
                ISSUE_MULTIPLE_SET_CONTENT_CALLS,
                call as UElement,
                context.getLocation(call),
                "setContent must only be called from onCreate. This call re-installs the " +
                    "composition root whenever it runs, discarding composition state. Move " +
                    "it to onCreate and drive updates through state instead."
            )
        }
    }

    /** Returns the prohibited API name, or null when the call is compliant. */
    private fun findProhibitedApiFinding(call: UCallExpression): String? {
        val isAuditable = call.isInsideComposableFunction() && !call.isGuardedByRemember()
        val name = call.callNameOrSourceName()
        val isProhibited = name != null &&
            (
                name in PROHIBITED_METHODS ||
                    (name in PROHIBITED_CONSTRUCTORS && call.isProhibitedAllocation())
                )
        return if (isAuditable && isProhibited) name else null
    }

    companion object {
        /** Color scheme factory calls that must not appear inside composable bodies. */
        internal val COLOR_SCHEME_FACTORIES = setOf(
            "darkColorScheme",
            "lightColorScheme",
            "tvDarkColorScheme"
        )

        /** Prohibited non-Compose methods and modifier factories inside composables. */
        internal val PROHIBITED_METHODS = setOf(
            "postDelayed",
            "post",
            "schedule",
            "getPackageInfo",
            "composed",
            "onGloballyPositioned"
        )

        /** Prohibited constructor allocations inside composable bodies. */
        internal val PROHIBITED_CONSTRUCTORS = setOf(
            "SimpleDateFormat",
            "TimerTask"
        )

        /**
         * Composable callees whose trailing lambda is part of the composition DSL
         * itself (containers, effects, item scopes) rather than a parameter of a
         * skippable leaf — an inline lambda is idiomatic and stable there.
         */
        internal val LAMBDA_EXEMPT_CALLEES = setOf(
            "LazyColumn", "LazyRow", "LazyVerticalGrid", "LazyHorizontalGrid",
            "Column", "Row", "Box", "items", "itemsIndexed",
            "LaunchedEffect", "DisposableEffect", "SideEffect", "remember",
            "MaterialTheme", "Surface", "Scaffold", "Button", "IconButton",
            "TextButton", "OutlinedButton", "Clickable", "Card"
        )

        val ISSUE_INLINE_IMAGE_REQUEST_IN_COMPOSABLE = Issue.create(
            id = "InlineImageRequestInComposable",
            briefDescription = "ImageRequest built inline in composable",
            explanation = """
                Building an ImageRequest inside a @Composable recreates it on every
                recomposition and defeats Coil's request-level caching. Pass a model
                string/URI directly to Coil composables, or hoist the request out of
                composition (e.g. inside remember keyed by stable inputs in a factory).
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(
                ComposeRuntimePerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_MULTIPLE_SET_CONTENT_CALLS = Issue.create(
            id = "MultipleSetContentCalls",
            briefDescription = "setContent called outside onCreate",
            explanation = """
                setContent installs the composition root for an Activity. Calling it
                from onResume, helper methods, or other lifecycle hooks re-installs the
                root and discards composition state. Call it once in onCreate and drive
                UI updates through state reads instead.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 8,
            severity = Severity.ERROR,
            implementation = Implementation(
                ComposeRuntimePerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_PROHIBITED_COMPOSE_APIS = Issue.create(
            id = "ProhibitedComposeApis",
            briefDescription = "Prohibited API inside composable",
            explanation = """
                composed() and onGloballyPositioned() rebuild modifier state on every
                composition; Handler/Timer scheduling and SimpleDateFormat allocation
                per composition are wasteful and not lifecycle-aware. Use Modifier.Node
                or onSizeChanged, LaunchedEffect + delay, and a hoisted
                DateTimeFormatter instead.
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                ComposeRuntimePerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_UNREMEMBERED_MUTABLE_STATE = Issue.create(
            id = "UnrememberedMutableState",
            briefDescription = "mutableStateOf without remember",
            explanation = """
                Calling mutableStateOf() directly inside a @Composable creates a new
                state holder on every recomposition: writes are lost and readers never
                invalidate. Wrap in remember { mutableStateOf(...) } (optionally keyed).
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 8,
            severity = Severity.ERROR,
            implementation = Implementation(
                ComposeRuntimePerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_UNSTABLE_LAMBDA_PARAMETER = Issue.create(
            id = "UnstableLambdaParameter",
            briefDescription = "Inline lambda breaks skippability",
            explanation = """
                A lambda literal passed inline to a composable call allocates a new
                instance on every recomposition, so the receiving composable's parameters
                always compare as changed and it can never skip. Wrap the lambda in
                remember { } or hoist it (method reference / remember + key) to preserve
                skippability.
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(
                ComposeRuntimePerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_INLINE_COLOR_SCHEME_IN_COMPOSABLE = Issue.create(
            id = "InlineColorSchemeInComposable",
            briefDescription = "Color scheme constructed inline in composable",
            explanation = """
                Calling darkColorScheme(), lightColorScheme(), or tvDarkColorScheme()
                inside a @Composable allocates a new ColorScheme on every recomposition,
                invalidating the whole consuming subtree. Hoist the scheme to a top-level
                val or wrap it in remember { }. For TV surfaces, use the shared
                tvDarkColorScheme() singleton from the theme module.
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(
                ComposeRuntimePerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }
}

/**
 * True when the receiver lexically appears inside the body of a function annotated
 * `@Composable`. Works on unresolved code: the enclosing PSI function's
 * annotation entries are matched by short name.
 */
internal fun UCallExpression.isInsideComposableFunction(): Boolean {
    var current: UElement? = this
    while (current != null) {
        val psi = current.sourcePsi
        if (psi is KtFunction) {
            return psi.annotationEntries.any { entry ->
                entry.text.removePrefix("@").removePrefix(":").let { text ->
                    text.startsWith("Composable") || text.startsWith("get:Composable")
                }
            }
        }
        current = current.uastParent
    }
    return false
}

/**
 * True when the call is (directly or inside the lambda of) a `remember { ... }`
 * wrapper — the acceptable remediation for inline construction. Lambda bodies
 * are block expressions, so the walk skips blocks and lambdas transparently;
 * the first call ancestor found is the wrapper candidate.
 */

/**
 * True when the call has a trailing lambda argument (a `KtLambdaArgument` PSI
 * node — only trailing lambdas appear there, matching the rule's scope).
 */
internal fun UCallExpression.hasTrailingLambdaArgument(): Boolean {
    val psiCall = sourcePsi as? KtCallExpression ?: return false
    return psiCall.lambdaArguments.isNotEmpty()
}

internal fun UCallExpression.isGuardedByRemember(): Boolean {
    val wrapper = generateSequence(uastParent) { it.uastParent }
        .firstOrNull { it is UCallExpression }
    return wrapper is UCallExpression && wrapper.callNameOrSourceName() == "remember"
}

/**
 * True when the receiver sits inside the body of a method of a class whose
 * declaration text ends with `Activity` (or inherits from it lexically).
 * Resolution-free: matches `class PlayerActivity : Activity()` and
 * `class X : AppCompatActivity()` by the superclass name text.
 */
internal fun UCallExpression.isInsideActivitySubclass(): Boolean {
    var current: UElement? = this
    while (current != null) {
        val psi = current.sourcePsi
        if (psi is KtClass) {
            val superNames = psi.superTypeListEntries.map { it.text }
            return superNames.any { superName ->
                superName.substringBefore("(").substringBefore("<").endsWith("Activity")
            }
        }
        current = current.uastParent
    }
    return false
}

/** True when the receiver sits inside a function named `onCreate`. */
internal fun UCallExpression.isInsideOnCreate(): Boolean {
    var current: UElement? = this
    while (current != null) {
        val psi = current.sourcePsi
        if (psi is KtFunction) {
            return psi.name == "onCreate"
        }
        current = current.uastParent
    }
    return false
}
