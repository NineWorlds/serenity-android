package us.nineworlds.serenity.lint

import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.GradleContext
import com.android.tools.lint.detector.api.GradleScanner
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import java.util.EnumSet
import org.jetbrains.uast.UBinaryExpression
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UElement

/**
 * Enforces concurrency and app-performance guardrails (ADR-20270101-11 §4;
 * Audit Finding 1.7; ADR-20270101-12 non-Compose findings).
 *
 * ERROR — [ISSUE_RUN_BLOCKING_IN_PRODUCTION]: `kotlinx.coroutines.runBlocking`
 * blocks the calling thread until the coroutine completes. On the audited TV
 * hardware it stalls either the main thread (ANR risk) or a worker thread
 * (thread-pool starvation). It is allowed in test sources, where blocking the
 * test thread is deliberate.
 *
 * ERROR — [ISSUE_TOOTHPICK_INJECT_IN_MODEL_CLASS]: `Toothpick.inject` must not
 * appear inside the core/model or domain/model packages.
 *
 * WARNING — [ISSUE_RELEASE_MINIFY_DISABLED]: `isMinifyEnabled = false` in the
 * `release` build type (Gradle DSL, audited via [GradleScanner]).
 */
class ConcurrencyAndAppPerformanceDetector :
    Detector(),
    SourceCodeScanner,
    GradleScanner {

    override val customVisitor: Boolean = false

    override fun visitBuildScript(context: GradleContext) {
        // Structured DSL callbacks are used instead of manual traversal.
    }

    override fun checkMethodCall(context: GradleContext, statement: String, parent: String?, parentParent: String?, namedArguments: Map<String, String>, unnamedArguments: List<String>, cookie: Any) {
        // Only property assignments are audited by this detector.
    }

    override fun checkDslPropertyAssignment(
        context: GradleContext,
        property: String,
        value: String,
        parent: String,
        parentParent: String?,
        propertyCookie: Any,
        valueCookie: Any,
        statementCookie: Any
    ) {
        if (property == "isMinifyEnabled" && value == "false" && parent == "release") {
            context.report(
                ISSUE_RELEASE_MINIFY_DISABLED,
                context.getLocation(statementCookie),
                "`isMinifyEnabled = false` in the `release` build type ships unshrunken " +
                    "code: R8 tree-shaking, obfuscation, and resource shrinking are all " +
                    "disabled, inflating APK size and DEX method counts. Set " +
                    "`isMinifyEnabled = true` and provide keep rules where needed."
            )
        }
    }

    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(
        UCallExpression::class.java,
        UBinaryExpression::class.java
    )

    override fun createUastHandler(context: JavaContext): UElementHandler = object : UElementHandler() {
        override fun visitCallExpression(node: UCallExpression) {
            reportRunBlockingInProduction(context, node)
            reportToothpickInjectInModelClass(context, node)
            reportMediaContainerMappingInViewModel(context, node)
            reportSimpleCacheRootCacheDir(context, node)
            reportTimberDebugTreePlanting(context, node)
            reportSequentialSuspendInLoop(context, node)
            reportDirectOkHttpClientConstruction(context, node)
            reportUncachedPlatformCodecLookup(context, node)
        }

        override fun visitBinaryExpression(node: UBinaryExpression) {
            reportHttpLoggingLevelAssignment(context, node)
        }
    }

    private fun reportSequentialSuspendInLoop(context: JavaContext, call: UCallExpression) {
        if (!isViewModelClass(context.file.path)) return
        if (call.callNameOrSourceName() == null) return
        if (!isInsideLoop(call)) return
        if (isInsideParallelScope(call)) return

        context.report(
            ISSUE_SEQUENTIAL_SUSPEND_IN_LOOP,
            call as UElement,
            context.getLocation(call),
            "Suspending call inside a loop in a `*ViewModel` runs the iterations " +
                "sequentially. Parallelize with `coroutineScope { }` + `async { }` + " +
                "`awaitAll()`, or move the loop into a repository batch call."
        )
    }

    private fun reportDirectOkHttpClientConstruction(context: JavaContext, call: UCallExpression) {
        val name = call.callNameOrSourceName()
        if (name !in OKHTTP_CONSTRUCTION_NAMES) return
        if (!isOkHttpConstruction(call, name)) return
        if (isInsideDiModule(context.file.path)) return

        context.report(
            ISSUE_DIRECT_OKHTTP_CLIENT_CONSTRUCTION,
            call as UElement,
            context.getLocation(call),
            "`OkHttpClient` constructed outside `di/` or `injection/modules/` bypasses " +
                "the shared client: each instance keeps its own connection and thread " +
                "pool. Inject the shared client from the DI module instead."
        )
    }

    private fun reportUncachedPlatformCodecLookup(context: JavaContext, call: UCallExpression) {
        val name = call.callNameOrSourceName()
        if (name !in PLATFORM_CODEC_LOOKUP_NAMES) return
        if (!isPlatformCodecLookup(call, name)) return
        if (isInsideCodecCapabilitiesCache(context.file.path)) return

        context.report(
            ISSUE_UNCACHED_PLATFORM_CODEC_LOOKUP,
            call as UElement,
            context.getLocation(call),
            "Platform codec lookup outside `Media3PlatformCodecCapabilities` runs on " +
                "every call site instead of once at startup. Route the lookup through " +
                "the cached `Media3PlatformCodecCapabilities` accessor."
        )
    }

    private fun reportMediaContainerMappingInViewModel(context: JavaContext, call: UCallExpression) {
        val name = call.callNameOrSourceName()
        if (name == null || !isMediaContainerType(name)) return
        if (!isViewModelClass(context.file.path)) return

        context.report(
            ISSUE_MEDIA_CONTAINER_MAPPING_IN_VIEWMODEL,
            call as UElement,
            context.getLocation(call),
            "`*MediaContainer` mapping inside a `*ViewModel` couples view-model state " +
                "to the media-container DTO layer. Map inside a repository instead and " +
                "pass the mapped domain result to the ViewModel."
        )
    }

    private fun reportSimpleCacheRootCacheDir(context: JavaContext, call: UCallExpression) {
        if (call.callNameOrSourceName() != "SimpleCache") return
        val firstArg = call.valueArguments.firstOrNull()?.asSourceString()?.trim() ?: return
        if (firstArg != "cacheDir") return

        context.report(
            ISSUE_SIMPLE_CACHE_ROOT_CACHE_DIR,
            call as UElement,
            context.getLocation(call),
            "`SimpleCache` is pointed at the root `cacheDir`. SimpleCache takes " +
                "exclusive ownership of its directory and will delete unrelated files " +
                "stored there. Pass a dedicated subdirectory, such as " +
                "`cacheDir.resolve('media_cache')` or `File(cacheDir, 'media_cache')`."
        )
    }

    private fun reportTimberDebugTreePlanting(context: JavaContext, call: UCallExpression) {
        if (!isTimberDebugTreePlanting(call, call.callNameOrSourceName())) return
        if (isGuardedByBuildConfigDebug(call)) return

        context.report(
            ISSUE_UNCONDITIONAL_DEBUG_LOGGING,
            call as UElement,
            context.getLocation(call),
            "`Timber.plant(Timber.DebugTree())` is not guarded by `BuildConfig.DEBUG`, " +
                "so it ships in release builds. Guard it with `if (BuildConfig.DEBUG)`."
        )
    }

    private fun reportHttpLoggingLevelAssignment(context: JavaContext, node: UBinaryExpression) {
        if (!isHttpLoggingLevelAssignment(node)) return
        if (isGuardedByBuildConfigDebug(node)) return

        context.report(
            ISSUE_UNCONDITIONAL_DEBUG_LOGGING,
            node as UElement,
            context.getLocation(node),
            "The `HttpLoggingInterceptor` level is not guarded by `BuildConfig.DEBUG`, " +
                "so request/response logging ships in release builds. Select the level " +
                "conditionally: `level = if (BuildConfig.DEBUG) Level.BODY else " +
                "Level.NONE`."
        )
    }

    private fun reportRunBlockingInProduction(context: JavaContext, call: UCallExpression) {
        if (call.callNameOrSourceName() != "runBlocking") return
        if (isInTestSourceSet(context.file.path)) return

        context.report(
            ISSUE_RUN_BLOCKING_IN_PRODUCTION,
            call as UElement,
            context.getLocation(call),
            "`runBlocking` blocks the calling thread until the coroutine completes. " +
                "In production code this stalls the main thread (ANR risk) or starves " +
                "a worker pool. Use suspending functions end-to-end, or scope the work " +
                "to an explicit dispatcher."
        )
    }

    private fun reportToothpickInjectInModelClass(context: JavaContext, call: UCallExpression) {
        if (call.callNameOrSourceName() != "inject") return
        if (!isToothpickInject(call)) return
        if (!isModelPackage(context.file.path)) return

        context.report(
            ISSUE_TOOTHPICK_INJECT_IN_MODEL_CLASS,
            call as UElement,
            context.getLocation(call),
            "`Toothpick.inject` inside a `core/model/**` or `domain/model/**` class " +
                "couples the model to the DI framework. Inject in the Activity, " +
                "Fragment, or DI module instead, and pass dependencies to the model " +
                "through its constructor."
        )
    }

    companion object {
        /** Platform codec lookup entry points audited outside the codec cache. */
        internal val PLATFORM_CODEC_LOOKUP_NAMES = setOf(
            "getCapabilities",
            "MediaCodecList"
        )

        /** OkHttp construction entry points audited outside DI modules. */
        internal val OKHTTP_CONSTRUCTION_NAMES = setOf("build", "OkHttpClient")

        /** Loop entry points whose body suspends sequentially when awaited inline. */
        internal val LOOP_NAMES = setOf("forEach", "forEachIndexed", "map", "mapIndexed")

        /** Concurrency wrappers whose blocks run their children in parallel. */
        internal val PARALLEL_SCOPE_NAMES = setOf("coroutineScope", "async", "awaitAll")

        /** `HttpLoggingInterceptor.Level` constants audited in release builds. */
        internal val HTTP_LOGGING_LEVELS = setOf("BASIC", "BODY", "HEADERS")

        val ISSUE_RELEASE_MINIFY_DISABLED = Issue.create(
            id = "ReleaseMinifyDisabled",
            briefDescription = "isMinifyEnabled false in release build type",
            explanation = """
                `isMinifyEnabled = false` in the `release` build type disables R8
                tree-shaking, obfuscation, and resource shrinking, inflating APK size
                and DEX method counts on TV devices with limited disk space. Set
                `isMinifyEnabled = true` and provide keep rules where needed.
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 5,
            severity = Severity.WARNING,
            implementation = Implementation(
                ConcurrencyAndAppPerformanceDetector::class.java,
                EnumSet.of(Scope.GRADLE_FILE)
            )
        )

        val ISSUE_UNCACHED_PLATFORM_CODEC_LOOKUP = Issue.create(
            id = "UncachedPlatformCodecLookup",
            briefDescription = "Uncached platform codec lookup",
            explanation = """
                `AudioCapabilities.getCapabilities(...)` and `MediaCodecList(...)`
                interrogate platform media codecs, which is expensive. Outside the
                `Media3PlatformCodecCapabilities` cache they run per call site;
                route the lookup through the cache so it runs once. (Heuristic:
                exempted inside `Media3PlatformCodecCapabilities.kt`.)
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 5,
            severity = Severity.WARNING,
            implementation = Implementation(
                ConcurrencyAndAppPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_DIRECT_OKHTTP_CLIENT_CONSTRUCTION = Issue.create(
            id = "DirectOkHttpClientConstruction",
            briefDescription = "OkHttpClient constructed outside DI",
            explanation = """
                Constructing an `OkHttpClient` outside `di/` or `injection/modules/`
                creates a client with its own connection pool and thread pool instead
                of reusing the shared, tuned instance. Inject the shared client from
                the DI module. (Heuristic: exempted inside DI module packages.)
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 5,
            severity = Severity.WARNING,
            implementation = Implementation(
                ConcurrencyAndAppPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_SEQUENTIAL_SUSPEND_IN_LOOP = Issue.create(
            id = "SequentialSuspendInLoop",
            briefDescription = "Suspending call inside a loop",
            explanation = """
                A suspending call inside a `for`/`forEach` loop in a `*ViewModel`
                runs each iteration sequentially, so N remote reads take N round-trip
                times. Parallelize with `coroutineScope { }` + `async { }` +
                `awaitAll()`, or replace the loop with a single repository batch
                call. (Heuristic: exempted inside `coroutineScope`/`async` blocks.)
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 5,
            severity = Severity.WARNING,
            implementation = Implementation(
                ConcurrencyAndAppPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_UNCONDITIONAL_DEBUG_LOGGING = Issue.create(
            id = "UnconditionalDebugLogging",
            briefDescription = "Unguarded debug logging configuration",
            explanation = """
                `Timber.plant(Timber.DebugTree())` and
                `HttpLoggingInterceptor.Level.BASIC/BODY/HEADERS` write debug logs in
                release builds unless guarded by `if (BuildConfig.DEBUG)`, leaking
                timing, navigation, and request/response metadata to anyone with adb
                access. Guard the plant/level assignment with `BuildConfig.DEBUG`.
            """.trimIndent(),
            category = Category.SECURITY,
            priority = 8,
            severity = Severity.ERROR,
            implementation = Implementation(
                ConcurrencyAndAppPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        /** DTO types whose construction is banned inside `*ViewModel` classes. */
        internal val MEDIA_CONTAINER_TYPES = listOf(
            "MovieMediaContainer",
            "EpisodeMediaContainer",
            "SeriesMediaContainer",
            "SeasonsMediaContainer",
            "MenuMediaContainer"
        )

        val ISSUE_MEDIA_CONTAINER_MAPPING_IN_VIEWMODEL = Issue.create(
            id = "MediaContainerMappingInViewModel",
            briefDescription = "*MediaContainer mapping inside *ViewModel",
            explanation = """
                Instantiating a `*MediaContainer` DTO (`MovieMediaContainer`,
                `EpisodeMediaContainer`, `SeriesMediaContainer`,
                `SeasonsMediaContainer`, `MenuMediaContainer`) inside a `*ViewModel`
                couples view-model state to the mapping layer. Mapping belongs in a
                repository; pass the mapped domain result to the ViewModel.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 8,
            severity = Severity.ERROR,
            implementation = Implementation(
                ConcurrencyAndAppPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_SIMPLE_CACHE_ROOT_CACHE_DIR = Issue.create(
            id = "SimpleCacheRootCacheDir",
            briefDescription = "SimpleCache rooted at cacheDir",
            explanation = """
                `SimpleCache` takes exclusive ownership of the directory it is given
                and deletes unrelated files in it. Pointing it at the root `cacheDir`
                can wipe files written by other libraries or app components. Always
                pass a dedicated subdirectory (`cacheDir.resolve("media_cache")` or
                `File(cacheDir, "media_cache")`).
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 8,
            severity = Severity.ERROR,
            implementation = Implementation(
                ConcurrencyAndAppPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_RUN_BLOCKING_IN_PRODUCTION = Issue.create(
            id = "RunBlockingInProduction",
            briefDescription = "runBlocking in production sources",
            explanation = """
                `kotlinx.coroutines.runBlocking` blocks the calling thread until the
                coroutine completes. In production sources this stalls the main thread
                (ANR risk) or starves a worker thread pool. Use suspending functions
                end-to-end instead. (Blocked calls are permitted in test sources.)
            """.trimIndent(),
            category = Category.PERFORMANCE,
            priority = 8,
            severity = Severity.ERROR,
            implementation = Implementation(
                ConcurrencyAndAppPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_TOOTHPICK_INJECT_IN_MODEL_CLASS = Issue.create(
            id = "ToothpickInjectInModelClass",
            briefDescription = "Toothpick.inject in model class",
            explanation = """
                `Toothpick.inject` inside a `core/model/**` or `domain/model/**` class
                couples the model layer to the DI framework and hides real
                dependencies behind framework calls. Inject at the composition root
                (Activity/Fragment) or in the DI module, and pass dependencies to
                models through constructors.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 8,
            severity = Severity.ERROR,
            implementation = Implementation(
                ConcurrencyAndAppPerformanceDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }
}

/**
 * True when [call] is a platform codec lookup (`AudioCapabilities
 * .getCapabilities(...)` or `MediaCodecList(...)`), matched on call name +
 * receiver/argument source text without a resolved classpath.
 */
internal fun isPlatformCodecLookup(call: UCallExpression, name: String?): Boolean = when (name) {
    "getCapabilities" ->
        call.receiver?.asSourceString()?.contains("AudioCapabilities") == true

    "MediaCodecList" ->
        call.asSourceString().startsWith("MediaCodecList(")

    else -> false
}

/**
 * True when the analyzed file is `Media3PlatformCodecCapabilities.kt` — the
 * accepted cache location for platform codec lookups.
 */
internal fun isInsideCodecCapabilitiesCache(filePath: String): Boolean = filePath.substringAfterLast('/').startsWith("Media3PlatformCodecCapabilities")

/**
 * True when [call] is an OkHttp client construction (`OkHttpClient.Builder()
 * ...build()` or a direct `OkHttpClient()`), matched on call name + receiver/
 * argument source text without a resolved classpath.
 */
internal fun isOkHttpConstruction(call: UCallExpression, name: String?): Boolean = when (name) {
    "build" ->
        call.receiver?.asSourceString()?.contains("OkHttpClient.Builder") == true

    "OkHttpClient" ->
        call.valueArgumentCount == 0 &&
            call.asSourceString().startsWith("OkHttpClient()")

    else -> false
}

/**
 * True when the analyzed file lives in a DI module package (`di/` or
 * `injection/modules/`) — the accepted location for `OkHttpClient` construction.
 */
internal fun isInsideDiModule(filePath: String): Boolean = filePath.contains("/di/") ||
    filePath.contains("/injection/modules/") ||
    filePath.contains("\\di\\") ||
    filePath.contains("\\injection\\modules\\")

/**
 * True when [call] sits inside a loop body (`forEach { }`, a Kotlin `for`
 * statement, ...) whose iterations execute sequentially.
 */
internal fun isInsideLoop(call: UCallExpression): Boolean {
    var current: UElement? = call.uastParent
    while (current != null) {
        if (current is UCallExpression &&
            current.callNameOrSourceName() in ConcurrencyAndAppPerformanceDetector.LOOP_NAMES
        ) {
            return true
        }
        if (current.sourcePsi is org.jetbrains.kotlin.psi.KtForExpression) return true
        current = current.uastParent
    }
    return false
}

/**
 * True when [call] sits inside a `coroutineScope { }` / `async { }` block, whose
 * children run concurrently — the accepted remediation for sequential suspend
 * calls in a loop.
 */
internal fun isInsideParallelScope(call: UCallExpression): Boolean {
    var current: UElement? = call.uastParent
    while (current != null) {
        if (current is UCallExpression &&
            current.callNameOrSourceName() in ConcurrencyAndAppPerformanceDetector.PARALLEL_SCOPE_NAMES
        ) {
            return true
        }
        current = current.uastParent
    }
    return false
}

/**
 * True when [name] is one of the DTO types banned inside `*ViewModel` classes.
 */
internal fun isMediaContainerType(name: String): Boolean = ConcurrencyAndAppPerformanceDetector.MEDIA_CONTAINER_TYPES.any(name::endsWith)

/**
 * True when [call] is `Timber.plant(...)` with a `Timber.DebugTree()` argument.
 */
internal fun isTimberDebugTreePlanting(call: UCallExpression, name: String?): Boolean {
    if (name != "plant") return false
    if (call.receiver?.asSourceString()?.endsWith("Timber") != true) return false
    return call.valueArguments.any { it.asSourceString().contains("DebugTree") }
}

/**
 * True when [node] assigns `HttpLoggingInterceptor.Level.BASIC/BODY/HEADERS` to
 * `level` and the assignment text carries no `BuildConfig.DEBUG` guard of its
 * own (e.g. `level = if (BuildConfig.DEBUG) Level.BODY else Level.NONE`).
 */
internal fun isHttpLoggingLevelAssignment(node: UBinaryExpression): Boolean {
    val source = node.asSourceString()
    if (!source.contains("HttpLoggingInterceptor.Level")) return false
    if (source.contains("BuildConfig.DEBUG")) return false
    return ConcurrencyAndAppPerformanceDetector.HTTP_LOGGING_LEVELS.any(source::contains)
}

/**
 * True when [node] sits inside an `if (BuildConfig.DEBUG)` guard — the accepted
 * remediation for debug-only logging configuration.
 */
internal fun isGuardedByBuildConfigDebug(node: UElement): Boolean = generateSequence(node.uastParent) { it.uastParent }
    .any { current -> current.asSourceString().startsWith("if (BuildConfig.DEBUG)") }

/**
 * True when the analyzed file is a `*ViewModel` class file — the layer that must
 * not construct `*MediaContainer` DTOs.
 */
internal fun isViewModelClass(filePath: String): Boolean = filePath.substringAfterLast('/').contains("ViewModel")

/**
 * True when the `inject` [call] is chained off a `Toothpick.openScope(...)`
 * receiver (matched on receiver source text; no resolved classpath needed).
 */
internal fun isToothpickInject(call: UCallExpression): Boolean = call.receiver?.asSourceString()?.contains("Toothpick") == true

/**
 * True when the analyzed file lives in a model package (core/model or
 * domain/model) — the layer Toothpick injection must not reach.
 */
internal fun isModelPackage(filePath: String): Boolean = filePath.contains("/core/model/") ||
    filePath.contains("/domain/model/") ||
    filePath.contains("\\core\\model\\") ||
    filePath.contains("\\domain\\model\\")

/** True when the analyzed file lives under a test source set. */
internal fun isInTestSourceSet(filePath: String): Boolean = filePath.contains("/src/test/") ||
    filePath.contains("/src/androidTest/") ||
    filePath.contains("\\src\\test\\") ||
    filePath.contains("\\src\\androidTest\\")
