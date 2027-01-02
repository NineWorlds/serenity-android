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
            CleanArchitectureDetector.ISSUE_VIEWMODEL_COROUTINE_SCOPE_IN_CONSTRUCTOR,
            ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE,
            ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_INDEX_KEY,
            ComposeLazyPerformanceDetector.ISSUE_COMPOSITION_LOCAL_IN_LAZY_ITEM,
            ComposeRuntimePerformanceDetector.ISSUE_INLINE_COLOR_SCHEME_IN_COMPOSABLE,
            ComposeRuntimePerformanceDetector.ISSUE_INLINE_IMAGE_REQUEST_IN_COMPOSABLE,
            ComposeRuntimePerformanceDetector.ISSUE_UNSTABLE_LAMBDA_PARAMETER,
            ComposeRuntimePerformanceDetector.ISSUE_UNREMEMBERED_MUTABLE_STATE,
            ComposeRuntimePerformanceDetector.ISSUE_PROHIBITED_COMPOSE_APIS,
            ComposeRuntimePerformanceDetector.ISSUE_MULTIPLE_SET_CONTENT_CALLS,
            ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_DRAW_SCOPE,
            ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_COMPOSABLE_BODY,
            ComposeDrawPerformanceDetector.ISSUE_NESTED_CROSSFADE_WITH_ASYNC_IMAGE,
            ComposeDrawPerformanceDetector.ISSUE_EAGER_PROVIDER_LAMBDA_READ,
            ConcurrencyAndAppPerformanceDetector.ISSUE_RUN_BLOCKING_IN_PRODUCTION,
            ConcurrencyAndAppPerformanceDetector.ISSUE_TOOTHPICK_INJECT_IN_MODEL_CLASS,
            ConcurrencyAndAppPerformanceDetector.ISSUE_MEDIA_CONTAINER_MAPPING_IN_VIEWMODEL,
            ConcurrencyAndAppPerformanceDetector.ISSUE_SIMPLE_CACHE_ROOT_CACHE_DIR,
            ConcurrencyAndAppPerformanceDetector.ISSUE_UNCONDITIONAL_DEBUG_LOGGING,
            ConcurrencyAndAppPerformanceDetector.ISSUE_SEQUENTIAL_SUSPEND_IN_LOOP,
            ConcurrencyAndAppPerformanceDetector.ISSUE_DIRECT_OKHTTP_CLIENT_CONSTRUCTION,
            ConcurrencyAndAppPerformanceDetector.ISSUE_UNCACHED_PLATFORM_CODEC_LOOKUP,
            ConcurrencyAndAppPerformanceDetector.ISSUE_RELEASE_MINIFY_DISABLED
        )

    override val api: Int
        get() = CURRENT_API

    override val vendor: Vendor = Vendor(
        vendorName = "Serenity for Android",
        identifier = "us.nineworlds.serenity",
        feedbackUrl = "https://github.com/kingargyle/serenity-android/issues"
    )
}
