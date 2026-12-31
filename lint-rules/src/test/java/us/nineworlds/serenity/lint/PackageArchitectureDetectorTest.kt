package us.nineworlds.serenity.lint

import com.android.tools.lint.checks.infrastructure.LintDetectorTest.kotlin
import com.android.tools.lint.checks.infrastructure.TestLintTask.lint
import com.android.tools.lint.checks.infrastructure.TestMode
import org.junit.Test

class PackageArchitectureDetectorTest {

    // ------------------------------------------------------------------
    // ISSUE_DOMAIN_PACKAGE_PURITY (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun domainImportingAndroid_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/domain/model/BadDomainModel.kt",
                """
                package us.nineworlds.serenity.domain.model

                import android.content.Context

                class BadDomainModel
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(PackageArchitectureDetector.ISSUE_DOMAIN_PACKAGE_PURITY)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun domainImportingAndroidXAndOuterLayers_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/domain/repository/BadRepo.kt",
                """
                package us.nineworlds.serenity.domain.repository

                import androidx.lifecycle.ViewModel
                import us.nineworlds.serenity.data.mapper.FooMapper
                import us.nineworlds.serenity.ui.theme.TvTheme
                import us.nineworlds.serenity.activity.main.MainViewModel
                import us.nineworlds.serenity.di.AppModule

                interface BadRepo
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(PackageArchitectureDetector.ISSUE_DOMAIN_PACKAGE_PURITY)
            .run()
            .expectErrorCount(5)
            .expectWarningCount(0)
    }

    @Test
    fun domainImportingPureKotlinAndSerenityCommon_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/domain/repository/GoodRepo.kt",
                """
                package us.nineworlds.serenity.domain.repository

                import kotlinx.coroutines.flow.StateFlow
                import us.nineworlds.serenity.common.repository.Result
                import us.nineworlds.serenity.domain.model.ServerConnection

                interface GoodRepo
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(PackageArchitectureDetector.ISSUE_DOMAIN_PACKAGE_PURITY)
            .run()
            .expectClean()
    }

    @Test
    fun domainTestSourceImportingAndroid_isExempt() {
        lint().files(
            kotlin(
                "src/test/kotlin/us/nineworlds/serenity/domain/model/BadDomainModelTest.kt",
                """
                package us.nineworlds.serenity.domain.model

                import android.content.Context

                class BadDomainModelTest
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(PackageArchitectureDetector.ISSUE_DOMAIN_PACKAGE_PURITY)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ISSUE_FEATURE_OUTSIDE_ACTIVITY_PACKAGE (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun newViewModelOutsideActivityPackage_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/newfeature/NewFeatureViewModel.kt",
                """
                package us.nineworlds.serenity.ui.newfeature

                class NewFeatureViewModel
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_FEATURE_OUTSIDE_ACTIVITY_PACKAGE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun newContractScreenAndComposeActivityOutsideActivityPackage_areReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/features/foo/FooContract.kt",
                """
                package us.nineworlds.serenity.ui.features.foo

                interface FooContract
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/foo/FooScreen.kt",
                """
                package us.nineworlds.serenity.ui.foo

                fun FooScreen() = Unit
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/activity/FooComposeActivity.kt",
                """
                package us.nineworlds.serenity.ui.activity

                class FooComposeActivity
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_FEATURE_OUTSIDE_ACTIVITY_PACKAGE)
            .run()
            .expectErrorCount(3)
            .expectWarningCount(0)
    }

    @Test
    fun featureDirectlyUnderBareActivityPackage_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/BareViewModel.kt",
                """
                package us.nineworlds.serenity.activity

                class BareViewModel
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_FEATURE_OUTSIDE_ACTIVITY_PACKAGE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun featureUnderActivityFeatureAndPlatformSubpackage_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/main/MainViewModel.kt",
                """
                package us.nineworlds.serenity.activity.main

                class MainViewModel
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/main/mobile/MainMobileScreen.kt",
                """
                package us.nineworlds.serenity.activity.main.mobile

                fun MainMobileScreen() = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_FEATURE_OUTSIDE_ACTIVITY_PACKAGE)
            .run()
            .expectClean()
    }

    @Test
    fun legacyDriftedFileUnderUi_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/browse/BrowseViewModel.kt",
                """
                package us.nineworlds.serenity.ui.browse

                class BrowseViewModel
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_FEATURE_OUTSIDE_ACTIVITY_PACKAGE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun nonFeatureFileAndTestSource_areClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/androidtv/TvTheme.kt",
                """
                package us.nineworlds.serenity.ui.androidtv

                object TvTheme
                """.trimIndent()
            ),
            kotlin(
                "src/test/kotlin/us/nineworlds/serenity/ui/foo/FakeViewModel.kt",
                """
                package us.nineworlds.serenity.ui.foo

                class FakeViewModel
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_FEATURE_OUTSIDE_ACTIVITY_PACKAGE)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ISSUE_REPOSITORY_OUTSIDE_DOMAIN_OR_DATA_PACKAGE (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun repositoryInCoreRepository_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/core/repository/LoginRepository.kt",
                """
                package us.nineworlds.serenity.core.repository

                class LoginRepository
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_REPOSITORY_OUTSIDE_DOMAIN_OR_DATA_PACKAGE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun repositoryInUiAndAdapterInCoreRepository_areReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/video/player/PlaybackRepository.kt",
                """
                package us.nineworlds.serenity.ui.video.player

                class PlaybackRepository
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/core/repository/EmbyServerDiscoveryAdapter.kt",
                """
                package us.nineworlds.serenity.core.repository

                class EmbyServerDiscoveryAdapter
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_REPOSITORY_OUTSIDE_DOMAIN_OR_DATA_PACKAGE)
            .run()
            .expectErrorCount(2)
            .expectWarningCount(0)
    }

    @Test
    fun repositoryInDomainDataAndCommon_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/domain/repository/LoginRepository.kt",
                """
                package us.nineworlds.serenity.domain.repository

                interface LoginRepository
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/data/login/LoginRepositoryImpl.kt",
                """
                package us.nineworlds.serenity.data.login

                class LoginRepositoryImpl
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/common/domain/repository/ServerRepository.kt",
                """
                package us.nineworlds.serenity.common.domain.repository

                interface ServerRepository
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_REPOSITORY_OUTSIDE_DOMAIN_OR_DATA_PACKAGE)
            .run()
            .expectClean()
    }

    @Test
    fun repositoryInTestSource_isExempt() {
        lint().files(
            kotlin(
                "src/test/kotlin/us/nineworlds/serenity/core/repository/FakeLoginRepository.kt",
                """
                package us.nineworlds.serenity.core.repository

                class FakeLoginRepository
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_REPOSITORY_OUTSIDE_DOMAIN_OR_DATA_PACKAGE)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ISSUE_UNPROMOTED_UI_PACKAGE (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun fileInUnpromotedUiPackage_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/theme/TvTheme.kt",
                """
                package us.nineworlds.serenity.ui.theme

                object TvTheme
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_UNPROMOTED_UI_PACKAGE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun filesInPromotedUiBuckets_areClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/androidtv/TvTheme.kt",
                """
                package us.nineworlds.serenity.ui.androidtv

                object TvTheme
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/common/SharedAtom.kt",
                """
                package us.nineworlds.serenity.ui.common

                object SharedAtom
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/navigation/AppNavKeys.kt",
                """
                package us.nineworlds.serenity.ui.navigation

                object AppNavKeys
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_UNPROMOTED_UI_PACKAGE)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ISSUE_DATA_LAYER_DEPENDENCY_VIOLATION (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun dataImportingActivityOrUi_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/data/login/LoginRepositoryImpl.kt",
                """
                package us.nineworlds.serenity.data.login

                import us.nineworlds.serenity.activity.login.LoginViewModel
                import us.nineworlds.serenity.ui.androidtv.TvTheme

                class LoginRepositoryImpl
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(PackageArchitectureDetector.ISSUE_DATA_LAYER_DEPENDENCY_VIOLATION)
            .run()
            .expectErrorCount(2)
            .expectWarningCount(0)
    }

    @Test
    fun dataImportingDomainAndAndroid_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/data/login/LoginRepositoryImpl.kt",
                """
                package us.nineworlds.serenity.data.login

                import android.content.Context
                import us.nineworlds.serenity.domain.repository.LoginRepository

                class LoginRepositoryImpl
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(PackageArchitectureDetector.ISSUE_DATA_LAYER_DEPENDENCY_VIOLATION)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ISSUE_DI_MODULE_OUTSIDE_DI_PACKAGE (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun toothpickModuleOutsideDiPackage_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/toothpick/config/Module.kt",
                """
                package toothpick.config

                open class Module
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/injection/modules/SerenityModule.kt",
                """
                package us.nineworlds.serenity.injection.modules

                import toothpick.config.Module

                class SerenityModule : Module()
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_DI_MODULE_OUTSIDE_DI_PACKAGE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun toothpickModuleInsideDiPackage_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/toothpick/config/Module.kt",
                """
                package toothpick.config

                open class Module
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/di/SerenityModule.kt",
                """
                package us.nineworlds.serenity.di

                import toothpick.config.Module

                class SerenityModule : Module()
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(PackageArchitectureDetector.ISSUE_DI_MODULE_OUTSIDE_DI_PACKAGE)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ISSUE_MIXED_PLATFORM_DESIGN_SYSTEM (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun mixedTvAndMobileMaterial3InSameFile_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/main/AdaptiveCard.kt",
                """
                package us.nineworlds.serenity.activity.main

                import androidx.tv.material3.Card
                import androidx.compose.material3.Button

                fun AdaptiveCard() = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(PackageArchitectureDetector.ISSUE_MIXED_PLATFORM_DESIGN_SYSTEM)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun tvMaterial3InCommonAndMobilePackages_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/common/SharedCard.kt",
                """
                package us.nineworlds.serenity.ui.common

                import androidx.tv.material3.Card

                fun SharedCard() = Unit
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/main/mobile/MainMobileScreen.kt",
                """
                package us.nineworlds.serenity.activity.main.mobile

                import androidx.tv.material3.Text

                fun MainMobileScreen() = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(PackageArchitectureDetector.ISSUE_MIXED_PLATFORM_DESIGN_SYSTEM)
            .run()
            .expectErrorCount(2)
            .expectWarningCount(0)
    }

    @Test
    fun singlePlatformDesignSystem_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/main/MainScreen.kt",
                """
                package us.nineworlds.serenity.activity.main

                import androidx.tv.material3.Text

                fun MainScreen() = Unit
                """.trimIndent()
            ),
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/main/mobile/MainMobileScreen.kt",
                """
                package us.nineworlds.serenity.activity.main.mobile

                import androidx.compose.material3.Text

                fun MainMobileScreen() = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(PackageArchitectureDetector.ISSUE_MIXED_PLATFORM_DESIGN_SYSTEM)
            .run()
            .expectClean()
    }
}
