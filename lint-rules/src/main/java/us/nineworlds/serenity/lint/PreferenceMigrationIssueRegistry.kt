package us.nineworlds.serenity.lint

import com.android.tools.lint.client.api.IssueRegistry
import com.android.tools.lint.client.api.Vendor
import com.android.tools.lint.detector.api.CURRENT_API
import com.android.tools.lint.detector.api.Issue

class PreferenceMigrationIssueRegistry : IssueRegistry() {
    override val issues: List<Issue>
        get() = listOf(
            LegacyPreferenceDetector.ISSUE,
            TestingMatrixDetector.ISSUE_ROBOLECTRIC_IN_PRESENTER_LAYER,
            TestingMatrixDetector.ISSUE_RELAXED_MOCK_IN_PRESENTER_TEST,
            TestingMatrixDetector.ISSUE_ACTIVITY_SCENARIO_REQUIRED,
            SemanticsPurityDetector.ISSUE_RESOURCE_IN_PRESENTER_LAYER,
            SemanticsPurityDetector.ISSUE_STRING_DISPLAY_FIELD_HEURISTIC,
            PackageArchitectureDetector.ISSUE_DOMAIN_PACKAGE_PURITY,
            PackageArchitectureDetector.ISSUE_FEATURE_OUTSIDE_ACTIVITY_PACKAGE,
            PackageArchitectureDetector.ISSUE_REPOSITORY_OUTSIDE_DOMAIN_OR_DATA_PACKAGE,
            PackageArchitectureDetector.ISSUE_UNPROMOTED_UI_PACKAGE,
            PackageArchitectureDetector.ISSUE_DATA_LAYER_DEPENDENCY_VIOLATION,
            PackageArchitectureDetector.ISSUE_DI_MODULE_OUTSIDE_DI_PACKAGE,
            PackageArchitectureDetector.ISSUE_MIXED_PLATFORM_DESIGN_SYSTEM,
            CleanArchitectureDetector.ISSUE_REPOSITORY_IN_UI_LAYER,
            CleanArchitectureDetector.ISSUE_DATA_LAYER_IN_PRESENTATION,
            CleanArchitectureDetector.ISSUE_API_CLIENT_IN_PRESENTATION,
            CleanArchitectureDetector.ISSUE_ANDROID_FRAMEWORK_IN_VIEWMODEL,
            CleanArchitectureDetector.ISSUE_VIEWMODEL_NOT_INJECTED,
            CleanArchitectureDetector.ISSUE_VIEWMODEL_MISSING_INJECT_CONSTRUCTOR,
            CleanArchitectureDetector.ISSUE_VIEWMODEL_COROUTINE_SCOPE_IN_CONSTRUCTOR
        )

    override val api: Int
        get() = CURRENT_API

    override val vendor: Vendor = Vendor(
        vendorName = "Serenity for Android",
        identifier = "us.nineworlds.serenity",
        feedbackUrl = "https://github.com/kingargyle/serenity-android/issues"
    )
}
