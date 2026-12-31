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
import org.jetbrains.uast.UClass
import org.jetbrains.uast.UElement
import org.jetbrains.uast.UField
import org.jetbrains.uast.UImportStatement
import org.jetbrains.uast.UQualifiedReferenceExpression
import org.jetbrains.uast.UastCallKind

/**
 * Enforces Clean Architecture layer boundaries across presentation, ViewModel,
 * domain, and data layers.
 *
 * 1. [ISSUE_REPOSITORY_IN_UI_LAYER] (ERROR): UI layer files (Activities, Fragments,
 *    Compose Screens, Dialogs, Adapters, and non-ViewModel/Presenter files under
 *    `activity.*` / `ui.*`) must not import `*Repository` types or access
 *    `ServiceLocator.*Repository`. Only ViewModels/Presenters/UseCases may access
 *    repositories.
 *
 * 2. [ISSUE_DATA_LAYER_IN_PRESENTATION] (ERROR): Presentation files (Activities,
 *    Screens, ViewModels, Contracts) must depend on domain repository interfaces
 *    and never import `us.nineworlds.serenity.data.*`, `*RepositoryImpl`, or
 *    `androidx.datastore.*`.
 *
 * 3. [ISSUE_API_CLIENT_IN_PRESENTATION] (ERROR): Presentation files (Activities,
 *    Screens, ViewModels, Presenters) must not import or access raw API clients
 *    (`SerenityClient`, `EmbyAPIClient`, `JellyfinAPIClient`, `retrofit2.*`, or
 *    `ServiceLocator.serenityClient`).
 *
 * 4. [ISSUE_ANDROID_FRAMEWORK_IN_VIEWMODEL] (ERROR): `*ViewModel` and `*Presenter`
 *    files must stay pure Kotlin with zero `android.*`, `androidx.compose.*`,
 *    `androidx.tv.*`, `androidx.fragment.*`, or `androidx.activity.*` imports.
 */
class CleanArchitectureDetector :
    Detector(),
    SourceCodeScanner {

    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(
        UImportStatement::class.java,
        UQualifiedReferenceExpression::class.java,
        UCallExpression::class.java,
        UField::class.java,
        UClass::class.java
    )

    override fun createUastHandler(context: JavaContext): UElementHandler? {
        if (isTestSource(context)) return null
        return object : UElementHandler() {
            override fun visitImportStatement(node: UImportStatement) {
                checkRepositoryImportInUiLayer(context, node)
                checkDataLayerImportInPresentation(context, node)
                checkApiClientImportInPresentation(context, node)
                checkAndroidFrameworkInViewModel(context, node)
            }

            override fun visitQualifiedReferenceExpression(node: UQualifiedReferenceExpression) {
                checkServiceLocatorRepositoryInUiLayer(context, node)
                checkServiceLocatorApiClientInPresentation(context, node)
            }

            override fun visitCallExpression(node: UCallExpression) {
                checkManualViewModelInstantiation(context, node)
            }

            override fun visitField(node: UField) {
                checkUninjectedViewModelField(context, node)
            }

            override fun visitClass(node: UClass) {
                checkViewModelInjectConstructor(context, node)
                checkViewModelConstructorScope(context, node)
            }
        }
    }

    private fun checkRepositoryImportInUiLayer(context: JavaContext, node: UImportStatement) {
        val packageName = context.uastFile?.packageName ?: return
        val fileName = context.file.name
        if (!isUiLayerFile(packageName, fileName)) return

        val importName = node.importReference?.asSourceString() ?: return
        val simpleName = importName.substringAfterLast('.')
        if (isRepositorySymbolName(simpleName)) {
            context.report(
                ISSUE_REPOSITORY_IN_UI_LAYER,
                node as UElement,
                context.getLocation(node),
                "Repository '$simpleName' must not be imported in UI layer file '$fileName': " +
                    "access repositories only from ViewModels or Presenters."
            )
        }
    }

    private fun checkServiceLocatorRepositoryInUiLayer(
        context: JavaContext,
        node: UQualifiedReferenceExpression
    ) {
        val packageName = context.uastFile?.packageName ?: return
        val fileName = context.file.name
        if (!isUiLayerFile(packageName, fileName)) return

        val receiver = node.receiver.asSourceString().trim()
        val selector = node.selector.asSourceString().trim()
        val isServiceLocator = receiver == SERVICE_LOCATOR_NAME || receiver.endsWith(".$SERVICE_LOCATOR_NAME")
        if (isServiceLocator && isRepositorySymbolName(selector)) {
            context.report(
                ISSUE_REPOSITORY_IN_UI_LAYER,
                node as UElement,
                context.getLocation(node),
                "UI layer file '$fileName' must not access '$receiver.$selector': " +
                    "inject or provide a ViewModel instead of pulling repositories into the UI layer."
            )
        }
    }

    private fun checkDataLayerImportInPresentation(context: JavaContext, node: UImportStatement) {
        val packageName = context.uastFile?.packageName ?: return
        val fileName = context.file.name
        if (!isPresentationLayerFile(packageName, fileName)) return

        val importName = node.importReference?.asSourceString() ?: return
        val simpleName = importName.substringAfterLast('.')
        val isForbidden = FORBIDDEN_DATA_LAYER_PREFIXES.any { importName.startsWith(it) } ||
            simpleName.endsWith("RepositoryImpl")
        if (isForbidden) {
            context.report(
                ISSUE_DATA_LAYER_IN_PRESENTATION,
                node as UElement,
                context.getLocation(node),
                "Forbidden data-layer import '$importName' in presentation file '$fileName': " +
                    "depend on domain repository interfaces rather than data implementations or DataStore."
            )
        }
    }

    private fun checkApiClientImportInPresentation(context: JavaContext, node: UImportStatement) {
        val packageName = context.uastFile?.packageName ?: return
        val fileName = context.file.name
        if (!isPresentationLayerFile(packageName, fileName)) return

        val importName = node.importReference?.asSourceString() ?: return
        val simpleName = importName.substringAfterLast('.')
        val isForbidden = simpleName in FORBIDDEN_API_CLIENT_SYMBOLS ||
            FORBIDDEN_API_CLIENT_PREFIXES.any { importName.startsWith(it) }
        if (isForbidden) {
            context.report(
                ISSUE_API_CLIENT_IN_PRESENTATION,
                node as UElement,
                context.getLocation(node),
                "Forbidden API client import '$importName' in presentation file '$fileName': " +
                    "route network access through a domain repository instead."
            )
        }
    }

    private fun checkServiceLocatorApiClientInPresentation(
        context: JavaContext,
        node: UQualifiedReferenceExpression
    ) {
        val packageName = context.uastFile?.packageName ?: return
        val fileName = context.file.name
        if (!isPresentationLayerFile(packageName, fileName)) return

        val receiver = node.receiver.asSourceString().trim()
        val selector = node.selector.asSourceString().trim()
        val isServiceLocator = receiver == SERVICE_LOCATOR_NAME || receiver.endsWith(".$SERVICE_LOCATOR_NAME")
        if (isServiceLocator && selector == SERVICE_LOCATOR_SERENITY_CLIENT) {
            context.report(
                ISSUE_API_CLIENT_IN_PRESENTATION,
                node as UElement,
                context.getLocation(node),
                "Presentation file '$fileName' must not access '$receiver.$selector': " +
                    "route network operations through a domain repository."
            )
        }
    }

    private fun checkAndroidFrameworkInViewModel(context: JavaContext, node: UImportStatement) {
        val packageName = context.uastFile?.packageName ?: return
        val fileName = context.file.name
        if (!isViewModelOrPresenterFile(packageName, fileName)) return

        val importName = node.importReference?.asSourceString() ?: return
        if (FORBIDDEN_VIEWMODEL_FRAMEWORK_PREFIXES.any { importName.startsWith(it) }) {
            context.report(
                ISSUE_ANDROID_FRAMEWORK_IN_VIEWMODEL,
                node as UElement,
                context.getLocation(node),
                "Forbidden Android/UI framework import '$importName' in '$fileName': " +
                    "ViewModels and Presenters must remain pure Kotlin."
            )
        }
    }

    private fun checkManualViewModelInstantiation(context: JavaContext, node: UCallExpression) {
        val packageName = context.uastFile?.packageName ?: return
        val fileName = context.file.name
        if (!isUiLayerFile(packageName, fileName)) return

        val calledName = node.classReference?.resolvedName
            ?: node.methodIdentifier?.name
            ?: node.methodName
            ?: return
        val isConstructorLike = node.kind == UastCallKind.CONSTRUCTOR_CALL ||
            (node.receiver == null && calledName.firstOrNull()?.isUpperCase() == true)
        if (isConstructorLike && calledName.endsWith("ViewModel") && calledName != "ViewModel") {
            context.report(
                ISSUE_VIEWMODEL_NOT_INJECTED,
                node as UElement,
                context.getLocation(node),
                "UI layer file '$fileName' must not directly instantiate '$calledName': " +
                    "inject ViewModelProvider.Factory (via Toothpick @Inject) and use 'by viewModels { viewModelFactory }', " +
                    "or inject the ViewModel via @Inject."
            )
        }
    }

    private fun checkUninjectedViewModelField(context: JavaContext, node: UField) {
        val packageName = context.uastFile?.packageName ?: return
        val fileName = context.file.name
        if (!isActivityOrFragmentFile(packageName, fileName)) return
        if (node.isStatic || node.name.endsWith("\$delegate")) return

        val typeText = node.typeReference?.asSourceString()?.trim()
            ?: node.type.presentableText
        if (!isViewModelTypeText(typeText)) return

        val sourceText = node.sourcePsi?.text.orEmpty()
        val usesViewModelsDelegate = VIEWMODELS_DELEGATE_REGEX.containsMatchIn(sourceText)
        val hasDirectConstructorInit = node.uastInitializer?.asSourceString()
            ?.let { DIRECT_VIEWMODEL_CALL_REGEX.containsMatchIn(it) } == true
        if (hasInjectAnnotation(node.uAnnotations, sourceText) || usesViewModelsDelegate || hasDirectConstructorInit) {
            return
        }

        context.report(
            ISSUE_VIEWMODEL_NOT_INJECTED,
            node as UElement,
            context.getNameLocation(node),
            "ViewModel property '${node.name}' in '$fileName' must be injected with @Inject " +
                "or delegated via 'by viewModels { viewModelFactory }'."
        )
    }

    private fun checkViewModelInjectConstructor(context: JavaContext, node: UClass) {
        val packageName = context.uastFile?.packageName ?: return
        if (!isSerenityPackage(packageName)) return
        val className = node.name ?: return
        if (!className.endsWith("ViewModel") || className == "ViewModel") return
        if (node.isInterface || context.evaluator.isAbstract(node.javaPsi)) return

        val hasClassInjectConstructor = hasInjectConstructorAnnotation(
            node.uAnnotations,
            node.sourcePsi?.text.orEmpty()
        )
        val hasAnnotatedConstructor = node.methods
            .filter { it.isConstructor }
            .any { ctor -> hasInjectAnnotation(ctor.uAnnotations, ctor.sourcePsi?.text.orEmpty()) }

        if (!hasClassInjectConstructor && !hasAnnotatedConstructor) {
            context.report(
                ISSUE_VIEWMODEL_MISSING_INJECT_CONSTRUCTOR,
                node as UElement,
                context.getNameLocation(node),
                "ViewModel '$className' must declare an @Inject constructor (javax.inject.Inject) " +
                    "or @InjectConstructor (toothpick.InjectConstructor) so Toothpick injects its dependencies."
            )
        }
    }

    private fun checkViewModelConstructorScope(context: JavaContext, node: UClass) {
        val packageName = context.uastFile?.packageName ?: return
        if (!isSerenityPackage(packageName)) return
        val className = node.name ?: return
        if (!className.endsWith("ViewModel") || className == "ViewModel") return
        if (node.isInterface || context.evaluator.isAbstract(node.javaPsi)) return

        node.methods
            .filter { it.isConstructor }
            .flatMap { it.uastParameters }
            .forEach { param ->
                val rawType = param.typeReference?.asSourceString()?.trim()
                    ?: param.type.presentableText
                val simpleType = rawType.removeSuffix("?").substringAfterLast('.').trim()
                if (simpleType in FORBIDDEN_VIEWMODEL_CONSTRUCTOR_SCOPE_TYPES) {
                    context.report(
                        ISSUE_VIEWMODEL_COROUTINE_SCOPE_IN_CONSTRUCTOR,
                        param as UElement,
                        context.getLocation(param as UElement),
                        "ViewModel '$className' must not accept '$simpleType' in its constructor: " +
                            "extend androidx.lifecycle.ViewModel and use 'viewModelScope' " +
                            "(with Dispatchers.setMain in unit tests) instead of passing a lifecycle or coroutine scope."
                    )
                }
            }
    }

    companion object {
        private const val ROOT_PACKAGE = "us.nineworlds.serenity"
        private const val ACTIVITY_PACKAGE_PREFIX = "$ROOT_PACKAGE.activity."
        private const val UI_PACKAGE = "$ROOT_PACKAGE.ui"
        private const val SERVICE_LOCATOR_NAME = "ServiceLocator"
        private const val SERVICE_LOCATOR_SERENITY_CLIENT = "serenityClient"
        private const val JAVAX_INJECT_FQN = "javax.inject.Inject"
        private const val TOOTHPICK_INJECT_CONSTRUCTOR_FQN = "toothpick.InjectConstructor"

        private val FORBIDDEN_VIEWMODEL_CONSTRUCTOR_SCOPE_TYPES = setOf(
            "CoroutineScope",
            "LifecycleCoroutineScope",
            "Lifecycle",
            "LifecycleOwner"
        )

        private val VIEWMODELS_DELEGATE_REGEX = Regex("\\bby\\s+(viewModels|activityViewModels|navGraphViewModels)\\b")
        private val DIRECT_VIEWMODEL_CALL_REGEX = Regex("\\b[A-Z][A-Za-z0-9_]*ViewModel\\s*\\(")
        private val INJECT_ANNOTATION_REGEX = Regex("@(?:field:)?(?:javax\\.inject\\.)?Inject\\b")
        private val INJECT_CONSTRUCTOR_ANNOTATION_REGEX = Regex("@(?:toothpick\\.)?InjectConstructor\\b")

        private val FORBIDDEN_DATA_LAYER_PREFIXES = listOf(
            "$ROOT_PACKAGE.data.",
            "androidx.datastore."
        )

        private val FORBIDDEN_API_CLIENT_SYMBOLS = setOf(
            "SerenityClient",
            "EmbyAPIClient",
            "JellyfinAPIClient"
        )

        private val FORBIDDEN_API_CLIENT_PREFIXES = listOf(
            "retrofit2.",
            "$ROOT_PACKAGE.emby.server.api.",
            "$ROOT_PACKAGE.jellyfin.server.api."
        )

        private val FORBIDDEN_VIEWMODEL_FRAMEWORK_PREFIXES = listOf(
            "android.",
            "androidx.compose.",
            "androidx.tv.",
            "androidx.fragment.",
            "androidx.activity."
        )

        private val UI_FILE_SUFFIXES = listOf(
            "Activity",
            "Fragment",
            "Screen",
            "Dialog",
            "ViewHolder",
            "Adapter",
            "View"
        )

        private val VIEWMODEL_OR_PRESENTER_SUFFIXES = listOf(
            "ViewModel",
            "Presenter",
            "PresenterImpl"
        )

        private val NON_UI_PRESENTATION_SUFFIXES = listOf(
            "ViewModel",
            "Presenter",
            "PresenterImpl",
            "Contract",
            "State",
            "Repository",
            "RepositoryImpl"
        )

        private fun isSerenityPackage(packageName: String): Boolean =
            packageName == ROOT_PACKAGE || packageName.startsWith("$ROOT_PACKAGE.")

        private fun isActivityPackage(packageName: String): Boolean =
            packageName.startsWith(ACTIVITY_PACKAGE_PREFIX) &&
                packageName.length > ACTIVITY_PACKAGE_PREFIX.length

        private fun isUiPackage(packageName: String): Boolean =
            packageName == UI_PACKAGE || packageName.startsWith("$UI_PACKAGE.")

        private fun baseFileName(fileName: String): String =
            fileName.substringBeforeLast('.')

        private fun isServiceLocatorFile(fileName: String): Boolean =
            baseFileName(fileName) == SERVICE_LOCATOR_NAME

        private fun isRepositorySymbolName(name: String): Boolean =
            name.endsWith("Repository") || name.endsWith("RepositoryImpl")

        internal fun isViewModelOrPresenterFile(packageName: String, fileName: String): Boolean {
            if (!isSerenityPackage(packageName)) return false
            val base = baseFileName(fileName)
            return VIEWMODEL_OR_PRESENTER_SUFFIXES.any { base.endsWith(it) }
        }

        private fun isActivityOrFragmentFile(packageName: String, fileName: String): Boolean {
            if (!isSerenityPackage(packageName)) return false
            val base = baseFileName(fileName)
            return base.endsWith("Activity") || base.endsWith("Fragment")
        }

        private fun isViewModelTypeText(typeText: String): Boolean {
            val trimmed = typeText.removeSuffix("?").trim()
            if (trimmed.endsWith("ViewModel") && trimmed != "ViewModel") return true
            if (trimmed.startsWith("Provider<") && trimmed.endsWith(">")) {
                val inner = trimmed.removePrefix("Provider<").removeSuffix(">").trim()
                return inner.substringAfterLast('.').endsWith("ViewModel")
            }
            return false
        }

        private fun hasInjectAnnotation(
            annotations: List<org.jetbrains.uast.UAnnotation>,
            sourceText: String = ""
        ): Boolean = annotations.any { ann ->
            val fq = ann.qualifiedName
            val anchor = ann.uastAnchor?.name
            fq == JAVAX_INJECT_FQN ||
                fq?.substringAfterLast('.') == "Inject" ||
                anchor == "Inject"
        } || INJECT_ANNOTATION_REGEX.containsMatchIn(sourceText)

        private fun hasInjectConstructorAnnotation(
            annotations: List<org.jetbrains.uast.UAnnotation>,
            sourceText: String = ""
        ): Boolean = annotations.any { ann ->
            val fq = ann.qualifiedName
            val anchor = ann.uastAnchor?.name
            fq == TOOTHPICK_INJECT_CONSTRUCTOR_FQN ||
                fq?.substringAfterLast('.') == "InjectConstructor" ||
                anchor == "InjectConstructor"
        } || INJECT_CONSTRUCTOR_ANNOTATION_REGEX.containsMatchIn(sourceText)

        internal fun isUiLayerFile(packageName: String, fileName: String): Boolean {
            if (!isSerenityPackage(packageName)) return false
            if (isServiceLocatorFile(fileName)) return false
            val base = baseFileName(fileName)
            if (NON_UI_PRESENTATION_SUFFIXES.any { base.endsWith(it) }) return false
            if (UI_FILE_SUFFIXES.any { base.endsWith(it) }) return true
            return isActivityPackage(packageName) || isUiPackage(packageName)
        }

        internal fun isPresentationLayerFile(packageName: String, fileName: String): Boolean {
            if (!isSerenityPackage(packageName)) return false
            if (isServiceLocatorFile(fileName)) return false
            val base = baseFileName(fileName)
            if (isRepositorySymbolName(base)) return false
            return isUiLayerFile(packageName, fileName) ||
                isViewModelOrPresenterFile(packageName, fileName) ||
                isActivityPackage(packageName) ||
                isUiPackage(packageName)
        }

        val ISSUE_REPOSITORY_IN_UI_LAYER = Issue.create(
            id = "RepositoryInUiLayer",
            briefDescription = "Repository accessed directly from UI layer",
            explanation = """
                Per Clean Architecture, Activities, Fragments, and Compose Screens must not import
                or reference Repository types (including via ServiceLocator.*Repository). Access
                repositories strictly from ViewModels/Presenters and obtain ViewModels through DI
                or a factory.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                CleanArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_DATA_LAYER_IN_PRESENTATION = Issue.create(
            id = "DataLayerInPresentation",
            briefDescription = "Data-layer implementation or DataStore imported in presentation layer",
            explanation = """
                Per Clean Architecture (Dependency Inversion Principle) and serenity_mvi.md Rule 9,
                presentation files (Activities, Screens, ViewModels, Contracts) must depend only
                on domain repository interfaces and never import us.nineworlds.serenity.data.*,
                *RepositoryImpl, or androidx.datastore.*.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                CleanArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_API_CLIENT_IN_PRESENTATION = Issue.create(
            id = "ApiClientInPresentation",
            briefDescription = "Raw API client or Retrofit imported in presentation layer",
            explanation = """
                Per Clean Architecture (architecture.md), Activities, Screens, ViewModels, and
                Presenters must never interact with SerenityClient, EmbyAPIClient,
                JellyfinAPIClient, or Retrofit directly. Route network calls through a domain
                repository interface.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                CleanArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_ANDROID_FRAMEWORK_IN_VIEWMODEL = Issue.create(
            id = "AndroidFrameworkInViewModel",
            briefDescription = "Android or Compose framework imported in ViewModel or Presenter",
            explanation = """
                Per Clean Architecture (serenity_mvi.md Rule 4), ViewModels and Presenters must
                remain pure Kotlin with zero android.*, androidx.compose.*, androidx.tv.*,
                androidx.fragment.*, or androidx.activity.* imports.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                CleanArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_VIEWMODEL_NOT_INJECTED = Issue.create(
            id = "ViewModelNotInjected",
            briefDescription = "ViewModel instantiated manually or declared without DI in UI layer",
            explanation = """
                Per Clean Architecture and Android MVVM best practices (with Toothpick DI),
                Activities, Fragments, and Compose Screens must never manually instantiate a
                *ViewModel(...) or hold an uninjected ViewModel field. Inject
                ViewModelProvider.Factory via @Inject and retrieve ViewModels with
                'by viewModels { viewModelFactory }', or inject the ViewModel/Provider via @Inject.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                CleanArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_VIEWMODEL_MISSING_INJECT_CONSTRUCTOR = Issue.create(
            id = "ViewModelMissingInjectConstructor",
            briefDescription = "Concrete ViewModel is missing @Inject constructor or @InjectConstructor",
            explanation = """
                Per Clean Architecture and Android MVVM best practices (with Toothpick DI),
                every concrete *ViewModel class must declare an @Inject constructor
                (javax.inject.Inject, preferred for DIP) or @InjectConstructor
                (toothpick.InjectConstructor) so Toothpick injects all of its dependencies.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                CleanArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_VIEWMODEL_COROUTINE_SCOPE_IN_CONSTRUCTOR = Issue.create(
            id = "ViewModelCoroutineScopeInConstructor",
            briefDescription = "CoroutineScope or Lifecycle passed into ViewModel constructor",
            explanation = """
                Per Android Jetpack ViewModel best practices, a ViewModel managed by
                ViewModelProvider owns its own lifecycle-bound viewModelScope and must never
                accept CoroutineScope, LifecycleCoroutineScope, Lifecycle, or LifecycleOwner
                in its constructor. Use viewModelScope directly (and Dispatchers.setMain in
                JVM unit tests).
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                CleanArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }
}
