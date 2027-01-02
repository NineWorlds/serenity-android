package us.nineworlds.serenity.lint

import com.android.tools.lint.checks.infrastructure.LintDetectorTest.kotlin
import com.android.tools.lint.checks.infrastructure.TestLintTask.lint
import com.android.tools.lint.checks.infrastructure.TestMode
import org.junit.Test

class ComposeRuntimePerformanceDetectorTest {

    // ------------------------------------------------------------------
    // InlineColorSchemeInComposable (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun darkColorSchemeInsideComposable_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/theme/Theme1.kt",
                """
                package us.nineworlds.serenity.ui.theme

                import androidx.compose.material3.darkColorScheme
                import androidx.compose.runtime.Composable

                @Composable
                fun SerenityTheme(content: @Composable () -> Unit) {
                    val scheme = darkColorScheme()
                    MaterialTheme(scheme, content = content)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_INLINE_COLOR_SCHEME_IN_COMPOSABLE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun tvDarkColorSchemeInsideComposable_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/theme/Theme2.kt",
                """
                package us.nineworlds.serenity.ui.theme

                import androidx.compose.runtime.Composable

                @Composable
                fun TvTheme(content: @Composable () -> Unit) {
                    val scheme = tvDarkColorScheme()
                    MaterialTheme(scheme, content = content)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_INLINE_COLOR_SCHEME_IN_COMPOSABLE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun lightColorSchemeInsideComposable_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/theme/Theme3.kt",
                """
                package us.nineworlds.serenity.ui.theme

                import androidx.compose.material3.lightColorScheme
                import androidx.compose.runtime.Composable

                @Composable
                fun AltTheme(content: @Composable () -> Unit) {
                    MaterialTheme(colorScheme = lightColorScheme()) { }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_INLINE_COLOR_SCHEME_IN_COMPOSABLE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun colorSchemeHoistedToTopLevelVal_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/theme/Theme4.kt",
                """
                package us.nineworlds.serenity.ui.theme

                import androidx.compose.material3.darkColorScheme
                import androidx.compose.runtime.Composable

                private val TvScheme = darkColorScheme()

                @Composable
                fun HoistedTheme(content: @Composable () -> Unit) {
                    MaterialTheme(TvScheme, content = content)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_INLINE_COLOR_SCHEME_IN_COMPOSABLE)
            .run()
            .expectClean()
    }

    @Test
    fun colorSchemeWrappedInRemember_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/theme/Theme5.kt",
                """
                package us.nineworlds.serenity.ui.theme

                import androidx.compose.material3.darkColorScheme
                import androidx.compose.runtime.Composable
                import androidx.compose.runtime.remember

                @Composable
                fun RememberedTheme(content: @Composable () -> Unit) {
                    val scheme = remember { darkColorScheme() }
                    MaterialTheme(scheme, content = content)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_INLINE_COLOR_SCHEME_IN_COMPOSABLE)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // InlineImageRequestInComposable (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun imageRequestBuilderInsideComposable_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/poster/Poster.kt",
                """
                package us.nineworlds.serenity.ui.poster

                import androidx.compose.runtime.Composable

                @Composable
                fun Poster(url: String) {
                    val request = ImageRequest.Builder(LocalContext.current)
                        .data(url)
                        .build()
                    AsyncImage(request, contentDescription = null)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_INLINE_IMAGE_REQUEST_IN_COMPOSABLE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun imageRequestInRememberInsideComposable_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/poster/PosterRemembered.kt",
                """
                package us.nineworlds.serenity.ui.poster

                import androidx.compose.runtime.Composable
                import androidx.compose.runtime.remember

                @Composable
                fun PosterRemembered(url: String) {
                    val request = remember(url) {
                        ImageRequest.Builder(LocalContext.current).data(url).build()
                    }
                    AsyncImage(request, contentDescription = null)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_INLINE_IMAGE_REQUEST_IN_COMPOSABLE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun imageRequestPassedAsModelString_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/poster/PosterClean.kt",
                """
                package us.nineworlds.serenity.ui.poster

                import androidx.compose.runtime.Composable

                @Composable
                fun PosterClean(url: String) {
                    AsyncImage(model = url, contentDescription = null)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_INLINE_IMAGE_REQUEST_IN_COMPOSABLE)
            .run()
            .expectClean()
    }

    @Test
    fun imageRequestOutsideComposable_isIgnored() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/poster/PosterFactory.kt",
                """
                package us.nineworlds.serenity.ui.poster

                class PosterFactory {
                    fun build(url: String) =
                        ImageRequest.Builder(appContext).data(url).build()
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_INLINE_IMAGE_REQUEST_IN_COMPOSABLE)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // UnstableLambdaParameter (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun trailingLambdaIntoStableComposable_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/card/Card1.kt",
                """
                package us.nineworlds.serenity.ui.card

                import androidx.compose.runtime.Composable

                @Composable
                fun CardHost(item: MediaItem) {
                    StableCard(item) { clicked ->
                        ItemDetail(clicked)
                    }
                }

                @Composable
                private fun ItemDetail(id: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_UNSTABLE_LAMBDA_PARAMETER)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun rememberWrappedLambda_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/card/Card2.kt",
                """
                package us.nineworlds.serenity.ui.card

                import androidx.compose.runtime.Composable
                import androidx.compose.runtime.remember

                @Composable
                fun CardHost2(item: MediaItem) {
                    val onClick = remember { { id: String -> ItemDetail(id) } }
                    StableCard(item, onClick)
                }

                @Composable
                private fun ItemDetail(id: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_UNSTABLE_LAMBDA_PARAMETER)
            .run()
            .expectClean()
    }

    @Test
    fun lambdaOutsideComposable_isIgnored() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/card/Card3.kt",
                """
                package us.nineworlds.serenity.ui.card

                class CardFactory {
                    fun build() {
                        val handler = { id: String -> println(id) }
                        register(handler)
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_UNSTABLE_LAMBDA_PARAMETER)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // UnrememberedMutableState (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun mutableStateOfInsideComposable_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/player/Player1.kt",
                """
                package us.nineworlds.serenity.ui.player

                import androidx.compose.material3.Text
                import androidx.compose.runtime.Composable
                import androidx.compose.runtime.mutableStateOf

                @Composable
                fun PlayerOverlay() {
                    val visible = mutableStateOf(false)
                    if (visible.value) Text("controls")
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_UNREMEMBERED_MUTABLE_STATE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun mutableStateOfWrappedInRemember_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/player/Player2.kt",
                """
                package us.nineworlds.serenity.ui.player

                import androidx.compose.material3.Text
                import androidx.compose.runtime.Composable
                import androidx.compose.runtime.mutableStateOf
                import androidx.compose.runtime.remember

                @Composable
                fun PlayerOverlayRemembered() {
                    val visible = remember { mutableStateOf(false) }
                    if (visible.value) Text("controls")
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_UNREMEMBERED_MUTABLE_STATE)
            .run()
            .expectClean()
    }

    @Test
    fun mutableStateOfOutsideComposable_isIgnored() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/player/Player3.kt",
                """
                package us.nineworlds.serenity.ui.player

                import androidx.compose.runtime.mutableStateOf

                class PlayerStateHolder {
                    private val visible = mutableStateOf(false)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_UNREMEMBERED_MUTABLE_STATE)
            .run()
            .expectClean()
    }

    @Test
    fun colorSchemeOutsideComposable_isIgnored() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/ui/theme/Theme6.kt",
                """
                package us.nineworlds.serenity.ui.theme

                import androidx.compose.material3.darkColorScheme

                class ThemeFactory {
                    fun build() = darkColorScheme()
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_INLINE_COLOR_SCHEME_IN_COMPOSABLE)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // ProhibitedComposeApis (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun composedModifierInsideComposable_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                import androidx.compose.runtime.Composable

                @Composable
                fun Banner(text: String) {
                    Text(
                        text = text,
                        modifier = Modifier.composed { }
                    )
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_PROHIBITED_COMPOSE_APIS)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun onGloballyPositionedInsideComposable_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                import androidx.compose.runtime.Composable

                @Composable
                fun SizeProbe() {
                    Box(modifier = Modifier.onGloballyPositioned { })
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_PROHIBITED_COMPOSE_APIS)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun postDelayedInsideComposable_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                import androidx.compose.runtime.Composable

                @Composable
                fun DelayedGreeting() {
                    val handler = Handler()
                    handler.postDelayed({ show() }, 500L)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_PROHIBITED_COMPOSE_APIS)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun timerScheduleInsideComposable_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                import java.util.TimerTask

                @Composable
                fun Ticker() {
                    val task = object : TimerTask() {
                        override fun run() { tick() }
                    }
                    timer.schedule(task, 1000L)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_PROHIBITED_COMPOSE_APIS)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun simpleDateFormatInsideComposable_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                import androidx.compose.runtime.Composable

                @Composable
                fun Timestamp(value: Long) {
                    val format = SimpleDateFormat("yyyy-MM-dd")
                    Text(format.format(value))
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_PROHIBITED_COMPOSE_APIS)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun getPackageInfoInsideComposable_isReported() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                import androidx.compose.runtime.Composable

                @Composable
                fun VersionBadge() {
                    val info = packageManager.getPackageInfo(packageName, 0)
                    Text(info.versionName)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_PROHIBITED_COMPOSE_APIS)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    // ------------------------------------------------------------------
    // MultipleSetContentCalls (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun setContentInOnResume_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/player/PlayerActivity.kt",
                """
                package us.nineworlds.serenity.player

                import android.app.Activity
                import android.os.Bundle
                import androidx.compose.runtime.Composer

                class PlayerActivity : Activity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                    }

                    override fun onResume() {
                        super.onResume()
                        setContent {
                            PlayerScreen()
                        }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_MULTIPLE_SET_CONTENT_CALLS)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun setContentInHelperMethod_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/player/SettingsActivity.kt",
                """
                package us.nineworlds.serenity.player

                import android.app.Activity
                import android.os.Bundle

                class SettingsActivity : Activity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        renderSettings()
                    }

                    private fun renderSettings() {
                        setContent {
                            SettingsScreen()
                        }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_MULTIPLE_SET_CONTENT_CALLS)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun setContentInOnCreate_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/player/BrowseActivity.kt",
                """
                package us.nineworlds.serenity.player

                import android.app.Activity
                import android.os.Bundle

                class BrowseActivity : Activity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        setContent {
                            BrowseScreen()
                        }
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_MULTIPLE_SET_CONTENT_CALLS)
            .run()
            .expectClean()
    }

    @Test
    fun setContentOutsideActivity_isIgnored() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/player/PreviewHost.kt",
                """
                package us.nineworlds.serenity.player

                fun renderPreview() {
                    setContent {
                        PreviewScreen()
                    }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_MULTIPLE_SET_CONTENT_CALLS)
            .run()
            .expectClean()
    }

    @Test
    fun compliantAlternatives_areClean() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity.ui

                import androidx.compose.runtime.Composable
                import androidx.compose.runtime.LaunchedEffect
                import java.time.format.DateTimeFormatter

                private val DATE_FORMAT: DateTimeFormatter =
                    DateTimeFormatter.ofPattern("yyyy-MM-dd")

                @Composable
                fun Compliant(text: String) {
                    val modifier = Modifier.onSizeChanged { }
                    LaunchedEffect(text) {
                        delay(500L)
                        show()
                    }
                    Text(text, modifier = modifier)
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeRuntimePerformanceDetector.ISSUE_PROHIBITED_COMPOSE_APIS)
            .run()
            .expectClean()
    }
}
