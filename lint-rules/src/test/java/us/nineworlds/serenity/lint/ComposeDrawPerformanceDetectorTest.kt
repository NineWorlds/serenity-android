package us.nineworlds.serenity.lint

import com.android.tools.lint.checks.infrastructure.LintDetectorTest.kotlin
import com.android.tools.lint.checks.infrastructure.TestLintTask.lint
import com.android.tools.lint.checks.infrastructure.TestMode
import org.junit.Test

class ComposeDrawPerformanceDetectorTest {

    // ------------------------------------------------------------------
    // AllocationInDrawScope (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun strokeInsideCanvas_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/androidtv/TvLoadingIndicator.kt",
                """
                package us.nineworlds.serenity.ui.androidtv

                import androidx.compose.foundation.Canvas
                import androidx.compose.ui.geometry.Offset
                import androidx.compose.ui.graphics.StrokeCap
                import androidx.compose.ui.graphics.drawscope.Stroke

                fun TvLoadingIndicator() {
                    Canvas({ }, onDraw = {
                        val stroke = Stroke(width = 4f, cap = StrokeCap.Round)
                        drawArc(Offset.Zero, 0f, 180f, false, style = stroke)
                    })
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_DRAW_SCOPE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun paintInsideDrawBehind_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                import androidx.compose.ui.Modifier

                fun Badge(modifier: Modifier = Modifier) {
                    modifier.drawBehind {
                        val paint = Paint()
                        drawCircle(color, radius = 8f, paint = paint)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_DRAW_SCOPE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun pathInsideDrawWithContent_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                import androidx.compose.ui.Modifier

                fun Progress(modifier: Modifier = Modifier) {
                    modifier.drawWithContent {
                        val path = Path()
                        drawContent()
                        drawPath(path, color)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_DRAW_SCOPE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun brushVerticalGradientInsideCanvas_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.Canvas
                import androidx.compose.ui.graphics.Brush

                fun HeroBackdrop() {
                    Canvas({ }) {
                        drawRect(brush = Brush.verticalGradient(listOf(Color.Black, Color.Transparent)))
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_DRAW_SCOPE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun strokeInsideDrawWithCache_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/androidtv/TvProgressIndicators.kt",
                """
                package us.nineworlds.serenity.ui.androidtv

                import androidx.compose.foundation.layout.Spacer
                import androidx.compose.ui.Modifier
                import androidx.compose.ui.graphics.drawscope.Stroke

                fun TvLinearProgressBar(modifier: Modifier = Modifier) {
                    Spacer(
                        modifier.drawWithCache {
                            val stroke = Stroke(width = 4f)
                            onDrawBehind {
                                drawLine(color, Offset.Zero, Offset(100f, 0f), stroke)
                            }
                        }
                    )
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_DRAW_SCOPE)
            .run()
            .expectClean()
    }

    @Test
    fun hoistedStrokeInsideCanvas_isClean() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                import androidx.compose.foundation.Canvas
                import androidx.compose.ui.graphics.drawscope.Stroke

                private val PROGRESS_STROKE = Stroke(width = 4f)

                fun Gauge() {
                    Canvas({ }) {
                        drawArc(color, 0f, 180f, false, style = PROGRESS_STROKE)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_DRAW_SCOPE)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // AllocationInComposableBody (WARNING)
    // ------------------------------------------------------------------

    @Test
    fun verticalGradientInComposableBody_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/ImmersiveBrowseScreen.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.background
                import androidx.compose.ui.Modifier
                import androidx.compose.ui.graphics.Brush

                @Composable
                fun BrowseItemCard() {
                    Box(
                        Modifier.background(
                            Brush.verticalGradient(
                                listOf(Color.Black, Color.Transparent)
                            )
                        )
                    )
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_COMPOSABLE_BODY)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun chunkedInComposableBody_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/androidtv/TvOnScreenKeyboard.kt",
                """
                package us.nineworlds.serenity.ui.androidtv

                @Composable
                fun TvOnScreenKeyboard() {
                    val rows = KEYBOARD_KEYS.chunked(KEYBOARD_COLUMNS)
                    rows.forEach { row ->
                        Row { }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_COMPOSABLE_BODY)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun verticalGradientWrappedInRemember_isClean() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                import androidx.compose.foundation.background
                import androidx.compose.runtime.remember
                import androidx.compose.ui.Modifier
                import androidx.compose.ui.graphics.Brush

                @Composable
                fun VideoDetailsScreen() {
                    val scrim = remember { Brush.verticalGradient(listOf(Color.Black, Color.Transparent)) }
                    Box(Modifier.background(scrim))
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_COMPOSABLE_BODY)
            .run()
            .expectClean()
    }

    @Test
    fun hoistedChunkedRows_isClean() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui.androidtv

                private val KEYBOARD_ROWS = KEYBOARD_KEYS.chunked(KEYBOARD_COLUMNS)

                @Composable
                fun TvOnScreenKeyboard() {
                    KEYBOARD_ROWS.forEach { row ->
                        Row { }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_ALLOCATION_IN_COMPOSABLE_BODY)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // NestedCrossfadeWithAsyncImage (WARNING)
    // ------------------------------------------------------------------

    @Test
    fun asyncImageInsideCrossfade_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/androidtv/browse/TvArtworkCard.kt",
                """
                package us.nineworlds.serenity.ui.androidtv.browse

                @Composable
                fun TvArtworkCard() {
                    Crossfade(targetState = selected) { artwork ->
                        AsyncImage(
                            model = artwork.url,
                            contentDescription = null
                        )
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_NESTED_CROSSFADE_WITH_ASYNC_IMAGE)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun asyncImageInsideCrossfadeWithCrossfadeTrue_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                @Composable
                fun HeroBanner() {
                    Crossfade(targetState = selected) { artwork ->
                        AsyncImage(
                            model = artwork.url,
                            contentDescription = null,
                            crossfade = true
                        )
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_NESTED_CROSSFADE_WITH_ASYNC_IMAGE)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun asyncImageInsideCrossfadeWithCrossfadeFalse_isClean() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                @Composable
                fun HeroBanner() {
                    Crossfade(targetState = selected) { artwork ->
                        AsyncImage(
                            model = artwork.url,
                            contentDescription = null,
                            crossfade = false
                        )
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_NESTED_CROSSFADE_WITH_ASYNC_IMAGE)
            .run()
            .expectClean()
    }

    @Test
    fun plainImageInsideCrossfade_isClean() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                @Composable
                fun HeroBanner() {
                    Crossfade(targetState = selected) { artwork ->
                        Image(
                            painter = painterResource(artwork.resId),
                            contentDescription = null
                        )
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_NESTED_CROSSFADE_WITH_ASYNC_IMAGE)
            .run()
            .expectClean()
    }

    @Test
    fun asyncImageOutsideCrossfade_isClean() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                @Composable
                fun DetailScreen() {
                    AsyncImage(
                        model = detail.url,
                        contentDescription = null
                    )
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_NESTED_CROSSFADE_WITH_ASYNC_IMAGE)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // EagerProviderLambdaRead (WARNING)
    // ------------------------------------------------------------------

    @Test
    fun providerReadInsideClickable_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/androidtv/browse/TvMenuRow.kt",
                """
                package us.nineworlds.serenity.ui.androidtv.browse

                @Composable
                fun TvMenuRow() {
                    Row(modifier = Modifier.clickable {
                        provider.read { entry -> entry.select() }
                    })
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_EAGER_PROVIDER_LAMBDA_READ)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun providerReadInsideLaunchedEffect_isClean() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                @Composable
                fun Browser() {
                    LaunchedEffect(Unit) {
                        provider.read { entry -> entry.select() }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_EAGER_PROVIDER_LAMBDA_READ)
            .run()
            .expectClean()
    }

    @Test
    fun providerReadInsideClickableWithIsApplicable_isClean() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                @Composable
                fun Browser() {
                    Row(modifier = Modifier.clickable {
                        provider.read({ entry -> entry.select() }, { it.isApplicable })
                    })
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeDrawPerformanceDetector.ISSUE_EAGER_PROVIDER_LAMBDA_READ)
            .run()
            .expectClean()
    }
}
