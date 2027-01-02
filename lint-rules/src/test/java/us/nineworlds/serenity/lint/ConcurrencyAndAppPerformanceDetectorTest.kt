package us.nineworlds.serenity.lint

import com.android.tools.lint.checks.infrastructure.LintDetectorTest.kotlin
import com.android.tools.lint.checks.infrastructure.LintDetectorTest.kts
import com.android.tools.lint.checks.infrastructure.TestLintTask.lint
import com.android.tools.lint.checks.infrastructure.TestMode
import org.junit.Test

class ConcurrencyAndAppPerformanceDetectorTest {

    // ------------------------------------------------------------------
    // RunBlockingInProduction (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun runBlockingInMainSource_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/repository/EpisodeRepository.kt",
                """
                package us.nineworlds.serenity.repository

                fun fetchEpisodes() {
                    runBlocking {
                        seriesService.seasons(seriesId)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_RUN_BLOCKING_IN_PRODUCTION)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun runBlockingInTestSource_isClean() {
        lint().files(
            kotlin(
                "src/test/kotlin/us/nineworlds/serenity/repository/EpisodeRepositoryTest.kt",
                """
                package us.nineworlds.serenity.repository

                fun givenEpisodes() {
                    runBlocking {
                        seriesService.seasons(seriesId)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_RUN_BLOCKING_IN_PRODUCTION)
            .run()
            .expectClean()
    }

    @Test
    fun runBlockingInAndroidTestSource_isClean() {
        lint().files(
            kotlin(
                "src/androidTest/kotlin/us/nineworlds/serenity/BrowseNavigationTest.kt",
                """
                package us.nineworlds.serenity

                fun navigateAndWait() {
                    runBlocking {
                        browseRobot.selectFirstItem()
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_RUN_BLOCKING_IN_PRODUCTION)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ToothpickInjectInModelClass (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun toothpickInjectInCoreModelClass_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/core/model/Movie.kt",
                """
                package us.nineworlds.serenity.core.model

                class Movie {
                    fun hydrate() {
                        Toothpick.openScope(PROJECT_SCOPE).inject(this)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_TOOTHPICK_INJECT_IN_MODEL_CLASS)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun toothpickInjectInDomainModelClass_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/domain/model/Episode.kt",
                """
                package us.nineworlds.serenity.domain.model

                class Episode {
                    fun hydrate() {
                        Toothpick.openScope(PROJECT_SCOPE).inject(this)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_TOOTHPICK_INJECT_IN_MODEL_CLASS)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun toothpickInjectInActivity_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/MovieActivity.kt",
                """
                package us.nineworlds.serenity.activity.browse

                class MovieActivity {
                    fun onCreate() {
                        Toothpick.openScope(PROJECT_SCOPE).inject(this)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_TOOTHPICK_INJECT_IN_MODEL_CLASS)
            .run()
            .expectClean()
    }

    @Test
    fun toothpickInjectInDiModule_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/di/SerenityModule.kt",
                """
                package us.nineworlds.serenity.di

                class SerenityModule {
                    fun provideRepository() {
                        Toothpick.openScope(PROJECT_SCOPE).inject(repo)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_TOOTHPICK_INJECT_IN_MODEL_CLASS)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // MediaContainerMappingInViewModel (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun movieMediaContainerInViewModel_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/presenter/browse/MovieBrowserViewModel.kt",
                """
                package us.nineworlds.serenity.presenter.browse

                class MovieBrowserViewModel {
                    fun map(movieDto: MovieDto): MovieMediaContainer {
                        return MovieMediaContainer(movieDto.id, movieDto.title)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_MEDIA_CONTAINER_MAPPING_IN_VIEWMODEL)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun seasonsMediaContainerInViewModel_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/presenter/details/SeasonViewModel.kt",
                """
                package us.nineworlds.serenity.presenter.details

                class SeasonViewModel {
                    fun mapSeasons(series: SeriesDto): List<SeasonsMediaContainer> {
                        return series.seasons.map { SeasonsMediaContainer(it.id, it.index) }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_MEDIA_CONTAINER_MAPPING_IN_VIEWMODEL)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun episodeMediaContainerInRepository_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/repository/EpisodeRepository.kt",
                """
                package us.nineworlds.serenity.repository

                class EpisodeRepository {
                    fun map(dto: EpisodeDto): EpisodeMediaContainer {
                        return EpisodeMediaContainer(dto.id, dto.title)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_MEDIA_CONTAINER_MAPPING_IN_VIEWMODEL)
            .run()
            .expectClean()
    }

    @Test
    fun menuMediaContainerInPresenter_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/presenter/MainMenuPresenter.kt",
                """
                package us.nineworlds.serenity.presenter

                class MainMenuPresenter {
                    fun map(menuDto: MenuDto): MenuMediaContainer {
                        return MenuMediaContainer(menuDto.id, menuDto.title)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_MEDIA_CONTAINER_MAPPING_IN_VIEWMODEL)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // SimpleCacheRootCacheDir (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun simpleCacheWithRootCacheDir_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/player/media/PlaybackCacheFactory.kt",
                """
                package us.nineworlds.serenity.player.media

                fun createCache(cacheDir: File): SimpleCache {
                    return SimpleCache(
                        cacheDir,
                        LeastRecentlyUsedCacheEvictor(MAX_CACHE_SIZE),
                        StandaloneDatabaseProvider(context)
                    )
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_SIMPLE_CACHE_ROOT_CACHE_DIR)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun simpleCacheWithResolveSubdirectory_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/player/media/PlaybackCacheFactory.kt",
                """
                package us.nineworlds.serenity.player.media

                fun createCache(cacheDir: File): SimpleCache {
                    return SimpleCache(
                        cacheDir.resolve("media_cache"),
                        LeastRecentlyUsedCacheEvictor(MAX_CACHE_SIZE),
                        StandaloneDatabaseProvider(context)
                    )
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_SIMPLE_CACHE_ROOT_CACHE_DIR)
            .run()
            .expectClean()
    }

    @Test
    fun simpleCacheWithFileConstructorSubdirectory_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/player/media/PlaybackCacheFactory.kt",
                """
                package us.nineworlds.serenity.player.media

                fun createCache(cacheDir: File): SimpleCache {
                    return SimpleCache(
                        File(cacheDir, "media_cache"),
                        LeastRecentlyUsedCacheEvictor(MAX_CACHE_SIZE),
                        StandaloneDatabaseProvider(context)
                    )
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_SIMPLE_CACHE_ROOT_CACHE_DIR)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // UnconditionalDebugLogging (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun timberDebugTreeUnguarded_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/SerenityApplication.kt",
                """
                package us.nineworlds.serenity

                class SerenityApplication {
                    fun initLogging() {
                        Timber.plant(Timber.DebugTree())
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_UNCONDITIONAL_DEBUG_LOGGING)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun timberDebugTreeGuardedByBuildConfig_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/SerenityApplication.kt",
                """
                package us.nineworlds.serenity

                class SerenityApplication {
                    fun initLogging() {
                        if (BuildConfig.DEBUG) {
                            Timber.plant(Timber.DebugTree())
                        }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_UNCONDITIONAL_DEBUG_LOGGING)
            .run()
            .expectClean()
    }

    @Test
    fun httpLoggingBodyUnguarded_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/server/NetworkModule.kt",
                """
                package us.nineworlds.serenity.server

                fun createClient(): OkHttpClient {
                    return OkHttpClient.Builder()
                        .addInterceptor(HttpLoggingInterceptor().apply {
                            level = HttpLoggingInterceptor.Level.BODY
                        })
                        .build()
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_UNCONDITIONAL_DEBUG_LOGGING)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun httpLoggingHeadersGuardedByBuildConfig_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/server/NetworkModule.kt",
                """
                package us.nineworlds.serenity.server

                fun createClient(): OkHttpClient {
                    return OkHttpClient.Builder()
                        .addInterceptor(HttpLoggingInterceptor().apply {
                            level = if (BuildConfig.DEBUG) {
                                HttpLoggingInterceptor.Level.BODY
                            } else {
                                HttpLoggingInterceptor.Level.NONE
                            }
                        })
                        .build()
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_UNCONDITIONAL_DEBUG_LOGGING)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // SequentialSuspendInLoop (WARNING)
    // ------------------------------------------------------------------

    @Test
    fun suspendRepoCallInForEachLoop_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/presenter/browse/MovieBrowserViewModel.kt",
                """
                package us.nineworlds.serenity.presenter.browse

                class MovieBrowserViewModel {
                    suspend fun loadSections() {
                        sectionIds.forEach { id ->
                            repository.section(id)
                        }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_SEQUENTIAL_SUSPEND_IN_LOOP)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun suspendRepoCallInForLoop_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/presenter/details/SeasonViewModel.kt",
                """
                package us.nineworlds.serenity.presenter.details

                class SeasonViewModel {
                    suspend fun loadEpisodes() {
                        for (season in seasons) {
                            repository.episodes(season.id)
                        }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_SEQUENTIAL_SUSPEND_IN_LOOP)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun suspendRepoCallParallelizedWithAsync_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/presenter/browse/MovieBrowserViewModel.kt",
                """
                package us.nineworlds.serenity.presenter.browse

                class MovieBrowserViewModel {
                    suspend fun loadSections() {
                        coroutineScope {
                            sectionIds.map { id ->
                                async { repository.section(id) }
                            }.awaitAll()
                        }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_SEQUENTIAL_SUSPEND_IN_LOOP)
            .run()
            .expectClean()
    }

    @Test
    fun suspendRepoCallOutsideLoop_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/presenter/details/SeasonViewModel.kt",
                """
                package us.nineworlds.serenity.presenter.details

                class SeasonViewModel {
                    suspend fun loadSeason() {
                        repository.season(seasonId)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_SEQUENTIAL_SUSPEND_IN_LOOP)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // DirectOkHttpClientConstruction (WARNING)
    // ------------------------------------------------------------------

    @Test
    fun okHttpBuilderBuildInViewModel_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/presenter/browse/BrowseViewModel.kt",
                """
                package us.nineworlds.serenity.presenter.browse

                class BrowseViewModel {
                    fun createClient(): OkHttpClient {
                        return OkHttpClient.Builder().build()
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_DIRECT_OKHTTP_CLIENT_CONSTRUCTION)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun okHttpClientConstructorInRepository_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/repository/ImageFetcher.kt",
                """
                package us.nineworlds.serenity.repository

                class ImageFetcher {
                    private val client = OkHttpClient()
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_DIRECT_OKHTTP_CLIENT_CONSTRUCTION)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun okHttpBuilderBuildInDiModule_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/di/NetworkModule.kt",
                """
                package us.nineworlds.serenity.di

                class NetworkModule {
                    fun provideClient(): OkHttpClient {
                        return OkHttpClient.Builder().build()
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_DIRECT_OKHTTP_CLIENT_CONSTRUCTION)
            .run()
            .expectClean()
    }

    @Test
    fun okHttpBuilderBuildInInjectionModules_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/injection/modules/NetworkModule.kt",
                """
                package us.nineworlds.serenity.injection.modules

                class NetworkModule {
                    fun provideClient(): OkHttpClient {
                        return OkHttpClient.Builder().build()
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_DIRECT_OKHTTP_CLIENT_CONSTRUCTION)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // UncachedPlatformCodecLookup (WARNING)
    // ------------------------------------------------------------------

    @Test
    fun getCapabilitiesInPlaybackScreen_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/player/PlaybackSetup.kt",
                """
                package us.nineworlds.serenity.player

                fun supportsDolby(context: Context): Boolean {
                    return AudioCapabilities.getCapabilities(context).supportsAc3
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_UNCACHED_PLATFORM_CODEC_LOOKUP)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun mediaCodecListInDecoderFactory_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/player/DecoderFactory.kt",
                """
                package us.nineworlds.serenity.player

                fun listDecoders(): List<String> {
                    val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
                    return codecList.codecInfos.map { it.name }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_UNCACHED_PLATFORM_CODEC_LOOKUP)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun getCapabilitiesInsideCodecCapabilities_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/player/Media3PlatformCodecCapabilities.kt",
                """
                package us.nineworlds.serenity.player

                object Media3PlatformCodecCapabilities {
                    fun current(context: Context): AudioCapabilities {
                        return AudioCapabilities.getCapabilities(context)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_UNCACHED_PLATFORM_CODEC_LOOKUP)
            .run()
            .expectClean()
    }

    @Test
    fun mediaCodecListInsideCodecCapabilities_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/player/Media3PlatformCodecCapabilities.kt",
                """
                package us.nineworlds.serenity.player

                object Media3PlatformCodecCapabilities {
                    fun decoderNames(): List<String> {
                        val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
                        return codecList.codecInfos.map { it.name }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_UNCACHED_PLATFORM_CODEC_LOOKUP)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ReleaseMinifyDisabled (WARNING)
    // ------------------------------------------------------------------

    @Test
    fun minifyDisabledInReleaseBlock_isReported() {
        lint()
            .allowMissingSdk()
            .files(
                kts(
                    """
                android {
                    buildTypes {
                        release {
                            isMinifyEnabled = false
                        }
                    }
                }
                    """.trimIndent()
                )
            )
            .testModes(TestMode.DEFAULT)
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_RELEASE_MINIFY_DISABLED)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun minifyDisabledWithExplicitTrue_isClean() {
        lint()
            .allowMissingSdk()
            .files(
                kts(
                    """
                android {
                    buildTypes {
                        release {
                            isMinifyEnabled = true
                        }
                    }
                }
                    """.trimIndent()
                )
            )
            .testModes(TestMode.DEFAULT)
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_RELEASE_MINIFY_DISABLED)
            .run()
            .expectClean()
    }

    @Test
    fun minifyAbsentFromReleaseBlock_isClean() {
        lint()
            .allowMissingSdk()
            .files(
                kts(
                    """
                android {
                    buildTypes {
                        release {
                        }
                    }
                }
                    """.trimIndent()
                )
            )
            .testModes(TestMode.DEFAULT)
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_RELEASE_MINIFY_DISABLED)
            .run()
            .expectClean()
    }

    @Test
    fun minifyDisabledInDebugBlock_isClean() {
        lint()
            .allowMissingSdk()
            .files(
                kts(
                    """
                android {
                    buildTypes {
                        debug {
                            isMinifyEnabled = false
                        }
                    }
                }
                    """.trimIndent()
                )
            )
            .testModes(TestMode.DEFAULT)
            .issues(ConcurrencyAndAppPerformanceDetector.ISSUE_RELEASE_MINIFY_DISABLED)
            .run()
            .expectClean()
    }
}
