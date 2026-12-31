package us.nineworlds.serenity.lint

import com.android.tools.lint.checks.infrastructure.LintDetectorTest.kotlin
import com.android.tools.lint.checks.infrastructure.TestLintTask.lint
import com.android.tools.lint.checks.infrastructure.TestMode
import org.junit.Test

class CleanArchitectureDetectorTest {

    // ------------------------------------------------------------------
    // ISSUE_REPOSITORY_IN_UI_LAYER (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun activityImportingRepository_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/BadActivity.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                import us.nineworlds.serenity.common.domain.repository.PreferencesRepository
                import us.nineworlds.serenity.common.domain.repository.ServerRepository

                class BadActivity
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_REPOSITORY_IN_UI_LAYER)
            .run()
            .expectErrorCount(2)
            .expectWarningCount(0)
    }

    @Test
    fun activityAccessingServiceLocatorRepository_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionComposeActivity.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                import us.nineworlds.serenity.ui.activity.ServiceLocator

                class ServerSelectionComposeActivity {
                    private val serverRepository = ServiceLocator.serverRepository
                    private val preferencesRepository = ServiceLocator.preferencesRepository
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_REPOSITORY_IN_UI_LAYER)
            .run()
            .expectErrorCount(2)
            .expectWarningCount(0)
    }

    @Test
    fun composeScreenImportingRepository_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseScreen.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import us.nineworlds.serenity.domain.repository.CategoryRepository

                fun BrowseScreen(repo: CategoryRepository) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_REPOSITORY_IN_UI_LAYER)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun fragmentImportingRepository_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/LegacyFragment.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import us.nineworlds.serenity.core.repository.VideoRepository

                class LegacyFragment
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_REPOSITORY_IN_UI_LAYER)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun viewModelImportingRepository_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionViewModel.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                import us.nineworlds.serenity.common.domain.repository.PreferencesRepository
                import us.nineworlds.serenity.common.domain.repository.ServerRepository

                class ServerSelectionViewModel(
                    private val serverRepository: ServerRepository,
                    private val preferencesRepository: PreferencesRepository
                )
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_REPOSITORY_IN_UI_LAYER)
            .run()
            .expectClean()
    }

    @Test
    fun diModuleAndServiceLocatorAndTestImportingRepository_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/di/AppModule.kt",
                """
                package us.nineworlds.serenity.di

                import us.nineworlds.serenity.common.domain.repository.ServerRepository

                class AppModule
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/activity/ServiceLocator.kt",
                """
                package us.nineworlds.serenity.ui.activity

                import us.nineworlds.serenity.common.domain.repository.ServerRepository

                internal object ServiceLocator
                """.trimIndent()
            ),
            kotlin(
                "src/test/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionComposeActivityTest.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                import us.nineworlds.serenity.common.domain.repository.ServerRepository

                class ServerSelectionComposeActivityTest
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_REPOSITORY_IN_UI_LAYER)
            .run()
            .expectClean()
    }

    @Test
    fun activityImportingRepositoryResultType_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/GoodActivity.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import us.nineworlds.serenity.common.repository.Result

                class GoodActivity
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_REPOSITORY_IN_UI_LAYER)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ISSUE_DATA_LAYER_IN_PRESENTATION (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun viewModelImportingDataImplAndDataStore_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/BadViewModel.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                import androidx.datastore.core.DataStore
                import us.nineworlds.serenity.common.domain.repository.ServerRepositoryImpl
                import us.nineworlds.serenity.data.DataStorePreferencesRepository

                class BadViewModel
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_DATA_LAYER_IN_PRESENTATION)
            .run()
            .expectErrorCount(3)
            .expectWarningCount(0)
    }

    @Test
    fun activityImportingDataLayer_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/main/BadMainActivity.kt",
                """
                package us.nineworlds.serenity.activity.main

                import us.nineworlds.serenity.data.mapper.MovieMapper

                class BadMainActivity
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_DATA_LAYER_IN_PRESENTATION)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun diAndDataAndViewModelWithDomainInterface_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/di/DataStoreModule.kt",
                """
                package us.nineworlds.serenity.di

                import androidx.datastore.core.DataStore
                import us.nineworlds.serenity.data.DataStorePreferencesRepository

                class DataStoreModule
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/data/DataStorePreferencesRepository.kt",
                """
                package us.nineworlds.serenity.data

                import androidx.datastore.core.DataStore

                class DataStorePreferencesRepository
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/GoodViewModel.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                import us.nineworlds.serenity.common.domain.repository.PreferencesRepository

                class GoodViewModel
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_DATA_LAYER_IN_PRESENTATION)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ISSUE_API_CLIENT_IN_PRESENTATION (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun viewModelImportingApiClientsAndRetrofit_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/login/BadAuthViewModel.kt",
                """
                package us.nineworlds.serenity.activity.login

                import retrofit2.Call
                import us.nineworlds.serenity.common.rest.SerenityClient
                import us.nineworlds.serenity.emby.server.api.EmbyAPIClient
                import us.nineworlds.serenity.jellyfin.server.api.JellyfinAPIClient

                class BadAuthViewModel
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_API_CLIENT_IN_PRESENTATION)
            .run()
            .expectErrorCount(4)
            .expectWarningCount(0)
    }

    @Test
    fun activityAccessingServiceLocatorSerenityClient_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/login/AuthenticationComposeActivity.kt",
                """
                package us.nineworlds.serenity.activity.login

                import us.nineworlds.serenity.ui.activity.ServiceLocator

                class AuthenticationComposeActivity {
                    private val client = ServiceLocator.serenityClient
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_API_CLIENT_IN_PRESENTATION)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun dataRepositoryAndDiAndServiceLocatorUsingApiClient_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/data/login/LoginRepositoryImpl.kt",
                """
                package us.nineworlds.serenity.data.login

                import retrofit2.Call
                import us.nineworlds.serenity.common.rest.SerenityClient

                class LoginRepositoryImpl
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/di/NetworkModule.kt",
                """
                package us.nineworlds.serenity.di

                import us.nineworlds.serenity.common.rest.SerenityClient

                class NetworkModule
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/activity/ServiceLocator.kt",
                """
                package us.nineworlds.serenity.ui.activity

                import us.nineworlds.serenity.common.rest.SerenityClient

                internal object ServiceLocator
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_API_CLIENT_IN_PRESENTATION)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ISSUE_ANDROID_FRAMEWORK_IN_VIEWMODEL (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun viewModelImportingAndroidOrCompose_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/BadBrowseViewModel.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import android.content.Context
                import android.content.SharedPreferences
                import androidx.compose.runtime.Composable
                import androidx.tv.material3.Text

                class BadBrowseViewModel
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_ANDROID_FRAMEWORK_IN_VIEWMODEL)
            .run()
            .expectErrorCount(4)
            .expectWarningCount(0)
    }

    @Test
    fun presenterImportingAndroid_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/details/BadDetailsPresenter.kt",
                """
                package us.nineworlds.serenity.activity.details

                import android.os.Bundle

                class BadDetailsPresenter
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_ANDROID_FRAMEWORK_IN_VIEWMODEL)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun pureKotlinViewModelAndAndroidScreenAndTest_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/GoodBrowseViewModel.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import kotlinx.coroutines.CoroutineScope
                import kotlinx.coroutines.flow.StateFlow
                import us.nineworlds.serenity.domain.repository.CategoryRepository

                class GoodBrowseViewModel
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/GoodBrowseScreen.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import android.content.Context
                import androidx.compose.runtime.Composable
                import androidx.tv.material3.Text

                @Composable
                fun GoodBrowseScreen() = Unit
                """.trimIndent()
            ),
            kotlin(
                "src/test/kotlin/us/nineworlds/serenity/activity/browse/BrowseViewModelTest.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import android.content.Context

                class BrowseViewModelTest
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_ANDROID_FRAMEWORK_IN_VIEWMODEL)
            .run()
            .expectClean()
    }

    @Test
    fun registryIncludesAllCleanArchitectureIssues() {
        val registeredIds = PreferenceMigrationIssueRegistry().issues.map { it.id }.toSet()
        val expected = setOf(
            "RepositoryInUiLayer",
            "DataLayerInPresentation",
            "ApiClientInPresentation",
            "AndroidFrameworkInViewModel",
            "ViewModelNotInjected",
            "ViewModelMissingInjectConstructor",
            "ViewModelCoroutineScopeInConstructor"
        )
        org.junit.Assert.assertTrue(
            "Missing registered issues: ${expected - registeredIds}",
            registeredIds.containsAll(expected)
        )
    }

    // ------------------------------------------------------------------
    // ISSUE_VIEWMODEL_NOT_INJECTED (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun activityManuallyConstructingViewModel_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionViewModel.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                class ServerSelectionViewModel
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionComposeActivity.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                class ServerSelectionComposeActivity {
                    private val viewModel by lazy { ServerSelectionViewModel() }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_VIEWMODEL_NOT_INJECTED)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun composeScreenManuallyConstructingViewModel_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseViewModel.kt",
                """
                package us.nineworlds.serenity.activity.browse

                class BrowseViewModel
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseScreen.kt",
                """
                package us.nineworlds.serenity.activity.browse

                fun BrowseScreen() {
                    val vm = BrowseViewModel()
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_VIEWMODEL_NOT_INJECTED)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun activityWithUninjectedViewModelField_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseViewModel.kt",
                """
                package us.nineworlds.serenity.activity.browse

                class BrowseViewModel
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseActivity.kt",
                """
                package us.nineworlds.serenity.activity.browse

                class BrowseActivity {
                    lateinit var viewModel: BrowseViewModel
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_VIEWMODEL_NOT_INJECTED)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun activityUsingViewModelsDelegateOrInjectAnnotation_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionViewModel.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                class ServerSelectionViewModel
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/GoodFactoryActivity.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                import androidx.lifecycle.ViewModelProvider
                import javax.inject.Inject

                class GoodFactoryActivity {
                    @Inject
                    lateinit var viewModelFactory: ViewModelProvider.Factory

                    private val viewModel: ServerSelectionViewModel by viewModels { viewModelFactory }
                }
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/GoodInjectActivity.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                import javax.inject.Inject
                import javax.inject.Provider

                class GoodInjectActivity {
                    @Inject
                    lateinit var viewModel: ServerSelectionViewModel

                    @Inject
                    lateinit var viewModelProvider: Provider<ServerSelectionViewModel>
                }
                """.trimIndent()
            ),
            kotlin(
                "src/test/kotlin/us/nineworlds/serenity/activity/serverselection/ServerSelectionTest.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                class ServerSelectionTest {
                    private val vm = ServerSelectionViewModel()
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_VIEWMODEL_NOT_INJECTED)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ISSUE_VIEWMODEL_MISSING_INJECT_CONSTRUCTOR (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun viewModelWithoutInjectConstructor_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/UnannotatedViewModel.kt",
                """
                package us.nineworlds.serenity.activity.browse

                class UnannotatedViewModel(
                    private val repo: Any
                )
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_VIEWMODEL_MISSING_INJECT_CONSTRUCTOR)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun viewModelWithJavaxInjectOrToothpickInjectConstructor_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/JavaxInjectViewModel.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import javax.inject.Inject

                class JavaxInjectViewModel @Inject constructor(
                    private val repo: Any
                )
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/SecondaryInjectViewModel.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import javax.inject.Inject

                class SecondaryInjectViewModel(
                    private val repo: Any,
                    private val testFlag: Boolean
                ) {
                    @Inject
                    constructor(repo: Any) : this(repo, false)
                }
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/ToothpickInjectViewModel.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import toothpick.InjectConstructor

                @InjectConstructor
                class ToothpickInjectViewModel(
                    private val repo: Any
                )
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/AbstractBaseViewModel.kt",
                """
                package us.nineworlds.serenity.activity.browse

                abstract class AbstractBaseViewModel
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_VIEWMODEL_MISSING_INJECT_CONSTRUCTOR)
            .run()
            .expectClean()
    }

    @Test
    fun viewModelImportingAndroidXViewModelAndViewModelScope_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/LifecycleBrowseViewModel.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.lifecycle.ViewModel
                import androidx.lifecycle.viewModelScope
                import javax.inject.Inject

                class LifecycleBrowseViewModel @Inject constructor() : ViewModel()
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_ANDROID_FRAMEWORK_IN_VIEWMODEL)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ISSUE_VIEWMODEL_COROUTINE_SCOPE_IN_CONSTRUCTOR (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun viewModelAcceptingCoroutineScopeOrLifecycleInConstructor_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/BadScopedViewModel.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                import androidx.lifecycle.Lifecycle
                import androidx.lifecycle.LifecycleCoroutineScope
                import androidx.lifecycle.LifecycleOwner
                import javax.inject.Inject
                import kotlinx.coroutines.CoroutineScope

                class BadScopedViewModel @Inject constructor(
                    private val scope: CoroutineScope,
                    private val lifecycleScope: LifecycleCoroutineScope,
                    private val lifecycle: Lifecycle,
                    private val owner: LifecycleOwner
                )
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_VIEWMODEL_COROUTINE_SCOPE_IN_CONSTRUCTOR)
            .run()
            .expectErrorCount(4)
            .expectWarningCount(0)
    }

    @Test
    fun viewModelUsingViewModelScopeAndRepositoryAcceptingCoroutineScope_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/serverselection/GoodViewModel.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                import androidx.lifecycle.ViewModel
                import androidx.lifecycle.viewModelScope
                import javax.inject.Inject
                import kotlinx.coroutines.CoroutineDispatcher
                import us.nineworlds.serenity.domain.repository.ServerRepository

                class GoodViewModel @Inject constructor(
                    private val serverRepository: ServerRepository,
                    private val ioDispatcher: CoroutineDispatcher
                ) : ViewModel()
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/data/server/ServerRepositoryImpl.kt",
                """
                package us.nineworlds.serenity.data.server

                import kotlinx.coroutines.CoroutineScope

                class ServerRepositoryImpl(
                    private val externalScope: CoroutineScope
                )
                """.trimIndent()
            ),
            kotlin(
                "src/test/kotlin/us/nineworlds/serenity/activity/serverselection/FakeViewModel.kt",
                """
                package us.nineworlds.serenity.activity.serverselection

                import kotlinx.coroutines.CoroutineScope

                class FakeViewModel(private val scope: CoroutineScope)
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(CleanArchitectureDetector.ISSUE_VIEWMODEL_COROUTINE_SCOPE_IN_CONSTRUCTOR)
            .run()
            .expectClean()
    }
}
