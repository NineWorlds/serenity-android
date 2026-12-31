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
import org.jetbrains.uast.UClass
import org.jetbrains.uast.UElement
import org.jetbrains.uast.UFile
import org.jetbrains.uast.UImportStatement

/**
 * Enforces the D5 Activity-First package architecture (ADR-20261228-01).
 *
 * 1. [ISSUE_DOMAIN_PACKAGE_PURITY] (ERROR): `us.nineworlds.serenity.domain.**` main sources
 *    must remain pure Kotlin — zero `android.*` / `androidx.*` imports and zero dependencies on
 *    outer layers (`data`, `ui`, `activity`, `di`).
 *
 * 2. [ISSUE_FEATURE_OUTSIDE_ACTIVITY_PACKAGE] (ERROR): all feature `*ViewModel`, `*Contract`,
 *    `*Screen`, and `*ComposeActivity` main-source files must live under
 *    `us.nineworlds.serenity.activity.<feature>.*`.
 *
 * 3. [ISSUE_REPOSITORY_OUTSIDE_DOMAIN_OR_DATA_PACKAGE] (ERROR): all `*Repository` /
 *    `*RepositoryImpl` main-source files must live under `domain.repository`, `data.*`, or
 *    `common.domain.repository`, and no main-source files may remain under `core.repository`.
 *
 * 4. [ISSUE_UNPROMOTED_UI_PACKAGE] (ERROR): `ui.*` is reserved strictly for promoted shared
 *    buckets (`ui.androidtv`, `ui.common`, `ui.navigation`).
 *
 * 5. [ISSUE_DATA_LAYER_DEPENDENCY_VIOLATION] (ERROR): `data.**` must not import `activity.*`
 *    or `ui.*`.
 *
 * 6. [ISSUE_DI_MODULE_OUTSIDE_DI_PACKAGE] (ERROR): Toothpick `Module` subclasses must live
 *    under `di.*`.
 *
 * 7. [ISSUE_MIXED_PLATFORM_DESIGN_SYSTEM] (ERROR): a single file must not mix
 *    `androidx.tv.material3.*` and `androidx.compose.material3.*`, and `ui.common.*` /
 *    `activity.*.mobile.*` must not import `androidx.tv.material3.*`.
 */
class PackageArchitectureDetector :
    Detector(),
    SourceCodeScanner {

    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(
        UImportStatement::class.java,
        UFile::class.java,
        UClass::class.java
    )

    override fun createUastHandler(context: JavaContext): UElementHandler? {
        if (isTestSource(context)) return null
        return object : UElementHandler() {
            override fun visitImportStatement(node: UImportStatement) {
                checkDomainPurity(context, node)
                checkDataLayerDependency(context, node)
            }

            override fun visitFile(node: UFile) {
                checkFeaturePlacement(context, node)
                checkRepositoryPlacement(context, node)
                checkUiBucketPlacement(context, node)
                checkPlatformDesignSystemIsolation(context, node)
            }

            override fun visitClass(node: UClass) {
                checkDiModulePlacement(context, node)
            }
        }
    }

    private fun checkDomainPurity(context: JavaContext, node: UImportStatement) {
        val packageName = context.uastFile?.packageName
        val importName = node.importReference?.asSourceString()
        val isViolation = packageName != null &&
            importName != null &&
            isDomainPackage(packageName) &&
            FORBIDDEN_DOMAIN_IMPORT_PREFIXES.any { importName.startsWith(it) }
        if (isViolation) {
            context.report(
                ISSUE_DOMAIN_PACKAGE_PURITY,
                node as UElement,
                context.getLocation(node),
                "Forbidden import '$importName' in domain package '$packageName': " +
                    "domain must remain pure Kotlin with no Android or outer-layer dependencies (ADR-20261228-01)."
            )
        }
    }

    private fun checkDataLayerDependency(context: JavaContext, node: UImportStatement) {
        val packageName = context.uastFile?.packageName
        val importName = node.importReference?.asSourceString()
        val isViolation = packageName != null &&
            importName != null &&
            isDataPackage(packageName) &&
            FORBIDDEN_DATA_IMPORT_PREFIXES.any { importName.startsWith(it) }
        if (isViolation) {
            context.report(
                ISSUE_DATA_LAYER_DEPENDENCY_VIOLATION,
                node as UElement,
                context.getLocation(node),
                "Forbidden import '$importName' in data package '$packageName': " +
                    "data layer must not depend on presentation (activity or ui) packages (ADR-20261228-01)."
            )
        }
    }

    private fun checkFeaturePlacement(context: JavaContext, node: UFile) {
        val packageName = node.packageName
        val fileName = context.file.name
        val baseName = fileName.substringBeforeLast('.', missingDelimiterValue = fileName)
        val isFeatureFile = isSerenityPackage(packageName) &&
            FEATURE_FILE_SUFFIXES.any { baseName.endsWith(it) }
        val isViolation = isFeatureFile && !isValidActivityFeaturePackage(packageName)
        if (isViolation) {
            context.report(
                ISSUE_FEATURE_OUTSIDE_ACTIVITY_PACKAGE,
                node as UElement,
                context.getLocation(node),
                "Feature file '$fileName' in package '$packageName' must live under " +
                    "'$ACTIVITY_PACKAGE_PREFIX<feature>' per PRD §D5 / ADR-20261228-01."
            )
        }
    }

    private fun checkRepositoryPlacement(context: JavaContext, node: UFile) {
        val packageName = node.packageName
        val fileName = context.file.name
        val baseName = fileName.substringBeforeLast('.', missingDelimiterValue = fileName)
        val isLegacyCoreRepo = isCoreRepositoryPackage(packageName)
        val isMisplacedRepoFile = isSerenityPackage(packageName) &&
            REPOSITORY_FILE_SUFFIXES.any { baseName.endsWith(it) } &&
            !isValidRepositoryPackage(packageName)
        if (isLegacyCoreRepo || isMisplacedRepoFile) {
            context.report(
                ISSUE_REPOSITORY_OUTSIDE_DOMAIN_OR_DATA_PACKAGE,
                node as UElement,
                context.getLocation(node),
                "Repository file '$fileName' in package '$packageName' must live under " +
                    "'$DOMAIN_REPOSITORY_PACKAGE' (interface) or '$DATA_PACKAGE.*' (implementation) per PRD §D5 / ADR-20261228-01."
            )
        }
    }

    private fun checkUiBucketPlacement(context: JavaContext, node: UFile) {
        val packageName = node.packageName
        val isUiPackage = packageName == UI_PACKAGE || packageName.startsWith("$UI_PACKAGE.")
        if (isUiPackage && !isPromotedUiBucket(packageName)) {
            context.report(
                ISSUE_UNPROMOTED_UI_PACKAGE,
                node as UElement,
                context.getLocation(node),
                "Package '$packageName' is not a promoted ui/ bucket: only ui.androidtv, ui.common, " +
                    "and ui.navigation are allowed under '$UI_PACKAGE' (ADR-20261228-01)."
            )
        }
    }

    private fun checkDiModulePlacement(context: JavaContext, node: UClass) {
        val packageName = context.uastFile?.packageName
        val isMisplacedModule = packageName != null &&
            isSerenityPackage(packageName) &&
            !isDiPackage(packageName) &&
            context.evaluator.extendsClass(node.javaPsi, TOOTHPICK_MODULE_FQN, true)
        if (isMisplacedModule) {
            context.report(
                ISSUE_DI_MODULE_OUTSIDE_DI_PACKAGE,
                node as UElement,
                context.getNameLocation(node),
                "Toothpick Module '${node.name}' in package '$packageName' must live under '$DI_PACKAGE' (ADR-20261228-01)."
            )
        }
    }

    private fun checkPlatformDesignSystemIsolation(context: JavaContext, node: UFile) {
        val packageName = node.packageName
        if (!isSerenityPackage(packageName)) return
        val imports = node.imports.mapNotNull { it.importReference?.asSourceString() }
        val hasTvMaterial3 = imports.any { it.startsWith(TV_MATERIAL3_PREFIX) }
        val hasMobileMaterial3 = imports.any { it.startsWith(COMPOSE_MATERIAL3_PREFIX) }
        val message = when {
            hasTvMaterial3 && hasMobileMaterial3 ->
                "File '${context.file.name}' mixes '$TV_MATERIAL3_PREFIX*' and '$COMPOSE_MATERIAL3_PREFIX*': " +
                    "use separate platform packages as the seam instead (ADR-20261228-01)."
            hasTvMaterial3 && (isUiCommonPackage(packageName) || isMobileActivitySubpackage(packageName)) ->
                "Package '$packageName' must not import '$TV_MATERIAL3_PREFIX*' (ADR-20261228-01)."
            else -> null
        }
        if (message != null) {
            context.report(
                ISSUE_MIXED_PLATFORM_DESIGN_SYSTEM,
                node as UElement,
                context.getLocation(node),
                message
            )
        }
    }

    companion object {
        private const val ROOT_PACKAGE = "us.nineworlds.serenity"
        private const val DOMAIN_PACKAGE = "$ROOT_PACKAGE.domain"
        private const val DOMAIN_REPOSITORY_PACKAGE = "$DOMAIN_PACKAGE.repository"
        private const val COMMON_DOMAIN_REPOSITORY_PACKAGE = "$ROOT_PACKAGE.common.domain.repository"
        private const val DATA_PACKAGE = "$ROOT_PACKAGE.data"
        private const val UI_PACKAGE = "$ROOT_PACKAGE.ui"
        private const val UI_COMMON_PACKAGE = "$UI_PACKAGE.common"
        private const val DI_PACKAGE = "$ROOT_PACKAGE.di"
        private const val CORE_REPOSITORY_PACKAGE = "$ROOT_PACKAGE.core.repository"
        private const val ACTIVITY_PACKAGE_PREFIX = "$ROOT_PACKAGE.activity."
        private const val TOOTHPICK_MODULE_FQN = "toothpick.config.Module"
        private const val TV_MATERIAL3_PREFIX = "androidx.tv.material3."
        private const val COMPOSE_MATERIAL3_PREFIX = "androidx.compose.material3."

        private val PROMOTED_UI_BUCKETS = listOf(
            "$UI_PACKAGE.androidtv",
            "$UI_PACKAGE.common",
            "$UI_PACKAGE.navigation"
        )

        internal val FORBIDDEN_DOMAIN_IMPORT_PREFIXES = listOf(
            "android.",
            "androidx.",
            "$ROOT_PACKAGE.data.",
            "$ROOT_PACKAGE.ui.",
            "$ROOT_PACKAGE.activity.",
            "$ROOT_PACKAGE.di."
        )

        internal val FORBIDDEN_DATA_IMPORT_PREFIXES = listOf(
            "$ROOT_PACKAGE.activity.",
            "$ROOT_PACKAGE.ui."
        )

        internal val FEATURE_FILE_SUFFIXES = listOf(
            "ViewModel",
            "Contract",
            "Screen",
            "ComposeActivity"
        )

        internal val REPOSITORY_FILE_SUFFIXES = listOf(
            "Repository",
            "RepositoryImpl"
        )

        private fun isSerenityPackage(packageName: String): Boolean = packageName == ROOT_PACKAGE || packageName.startsWith("$ROOT_PACKAGE.")

        private fun isDomainPackage(packageName: String): Boolean = packageName == DOMAIN_PACKAGE || packageName.startsWith("$DOMAIN_PACKAGE.")

        private fun isDataPackage(packageName: String): Boolean = packageName == DATA_PACKAGE || packageName.startsWith("$DATA_PACKAGE.")

        private fun isCoreRepositoryPackage(packageName: String): Boolean =
            packageName == CORE_REPOSITORY_PACKAGE || packageName.startsWith("$CORE_REPOSITORY_PACKAGE.")

        private fun isValidRepositoryPackage(packageName: String): Boolean =
            packageName == DOMAIN_REPOSITORY_PACKAGE ||
                packageName.startsWith("$DOMAIN_REPOSITORY_PACKAGE.") ||
                packageName == DATA_PACKAGE ||
                packageName.startsWith("$DATA_PACKAGE.") ||
                packageName == COMMON_DOMAIN_REPOSITORY_PACKAGE ||
                packageName.startsWith("$COMMON_DOMAIN_REPOSITORY_PACKAGE.")

        private fun isValidActivityFeaturePackage(packageName: String): Boolean = packageName.startsWith(ACTIVITY_PACKAGE_PREFIX) &&
            packageName.length > ACTIVITY_PACKAGE_PREFIX.length

        private fun isPromotedUiBucket(packageName: String): Boolean =
            PROMOTED_UI_BUCKETS.any { bucket -> packageName == bucket || packageName.startsWith("$bucket.") }

        private fun isDiPackage(packageName: String): Boolean =
            packageName == DI_PACKAGE || packageName.startsWith("$DI_PACKAGE.")

        private fun isUiCommonPackage(packageName: String): Boolean =
            packageName == UI_COMMON_PACKAGE || packageName.startsWith("$UI_COMMON_PACKAGE.")

        private fun isMobileActivitySubpackage(packageName: String): Boolean =
            packageName.startsWith(ACTIVITY_PACKAGE_PREFIX) &&
                packageName.removePrefix(ACTIVITY_PACKAGE_PREFIX).split('.').contains("mobile")

        val ISSUE_DOMAIN_PACKAGE_PURITY = Issue.create(
            id = "DomainPackagePurity",
            briefDescription = "Forbidden Android or outer-layer import in domain package",
            explanation = """
                Packages under us.nineworlds.serenity.domain.** must remain pure Kotlin with zero
                android.* / androidx.* imports and no dependencies on outer layers (data, ui,
                activity, di) per PRD §D5 / ADR-20261228-01.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                PackageArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_FEATURE_OUTSIDE_ACTIVITY_PACKAGE = Issue.create(
            id = "FeatureOutsideActivityPackage",
            briefDescription = "Feature presentation file placed outside activity.<feature>.*",
            explanation = """
                Per PRD §D5 / ADR-20261228-01, all feature *ViewModel, *Contract, *Screen, and
                *ComposeActivity files must live under us.nineworlds.serenity.activity.<feature>.*
                rather than ui/<feature>/, ui/features/, ui/activity/, or ui/preferences/.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                PackageArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_REPOSITORY_OUTSIDE_DOMAIN_OR_DATA_PACKAGE = Issue.create(
            id = "RepositoryOutsideDomainOrDataPackage",
            briefDescription = "Repository or repository adapter placed outside domain/repository or data",
            explanation = """
                Per PRD §D5 / ADR-20261228-01, repository interfaces must live under
                us.nineworlds.serenity.domain.repository (or common.domain.repository) and
                repository implementations/adapters must live under us.nineworlds.serenity.data.*,
                not core.repository.* or ui.*.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                PackageArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_UNPROMOTED_UI_PACKAGE = Issue.create(
            id = "UnpromotedUiPackage",
            briefDescription = "File placed in non-promoted ui/ subpackage",
            explanation = """
                Per PRD §D5 / ADR-20261228-01, us.nineworlds.serenity.ui.* is reserved strictly
                for promoted shared buckets: ui.androidtv, ui.common, and ui.navigation.
                Feature code belongs in activity.<feature>.*.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                PackageArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_DATA_LAYER_DEPENDENCY_VIOLATION = Issue.create(
            id = "DataLayerDependencyViolation",
            briefDescription = "Data layer depends on presentation (activity or ui) package",
            explanation = """
                Per PRD §D5 / ADR-20261228-01, us.nineworlds.serenity.data.** implements domain
                contracts and mappers and must never import us.nineworlds.serenity.activity.* or
                us.nineworlds.serenity.ui.*.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                PackageArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_DI_MODULE_OUTSIDE_DI_PACKAGE = Issue.create(
            id = "DiModuleOutsideDiPackage",
            briefDescription = "Toothpick Module subclass placed outside di/ package",
            explanation = """
                Per PRD §D5 / ADR-20261228-01, all Toothpick Module subclasses must live under
                us.nineworlds.serenity.di.* rather than injection.modules.* or ui.*.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                PackageArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_MIXED_PLATFORM_DESIGN_SYSTEM = Issue.create(
            id = "MixedPlatformDesignSystem",
            briefDescription = "Mixed TV and mobile Material 3 design systems or TV UI in common/mobile package",
            explanation = """
                Per PRD §D5 / ADR-20261228-01, the package is the platform seam: a single file must
                not import both androidx.tv.material3.* and androidx.compose.material3.*, and
                ui.common.* / activity.*.mobile.* packages must not import androidx.tv.material3.*.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                PackageArchitectureDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }
}
