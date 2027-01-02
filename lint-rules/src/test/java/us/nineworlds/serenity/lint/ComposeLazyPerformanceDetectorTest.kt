package us.nineworlds.serenity.lint

import com.android.tools.lint.checks.infrastructure.LintDetectorTest.kotlin
import com.android.tools.lint.checks.infrastructure.TestLintTask.lint
import com.android.tools.lint.checks.infrastructure.TestMode
import org.junit.Test

class ComposeLazyPerformanceDetectorTest {

    // ------------------------------------------------------------------
    // LazyListMissingKeyOrContentType (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun lazyColumnItemsWithoutKeyOrContentType_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseScreen.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.lazy.LazyColumn
                import androidx.compose.runtime.Composable

                @Composable
                fun BrowseScreen(items: List<String>) {
                    LazyColumn {
                        items(items) { item ->
                            ItemRow(item)
                        }
                    }
                }

                @Composable
                private fun ItemRow(item: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun lazyVerticalGridItemsWithoutKeyOrContentType_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/BrowseGrid.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
                import androidx.compose.runtime.Composable

                @Composable
                fun BrowseGrid(items: List<String>) {
                    LazyVerticalGrid(columns = GridCells.Fixed(3)) {
                        items(items) { item ->
                            ItemCard(item)
                        }
                    }
                }

                @Composable
                private fun ItemCard(item: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun lazyRowItemsWithKeyAndContentType_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/Rail.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.lazy.LazyRow
                import androidx.compose.runtime.Composable

                @Composable
                fun Rail(items: List<String>) {
                    LazyRow {
                        items(items, key = { it }, contentType = { "movie" }) { item ->
                            RailCard(item)
                        }
                    }
                }

                @Composable
                private fun RailCard(item: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE)
            .run()
            .expectClean()
    }

    @Test
    fun nonLazyColumnItemsCall_isExempt() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/StaticList.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.layout.Column
                import androidx.compose.runtime.Composable

                @Composable
                fun StaticList(items: List<String>) {
                    Column {
                        items(items) { item ->
                            ItemRow(item)
                        }
                    }
                }

                @Composable
                private fun ItemRow(item: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE)
            .run()
            .expectClean()
    }

    @Test
    fun itemsCallOutsideAnyScope_isIgnored() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/Standalone.kt",
                """
                package us.nineworlds.serenity.activity.browse

                @Composable
                fun Standalone(items: List<String>) {
                    items(items) { item ->
                        ItemRow(item)
                    }
                }

                @Composable
                private fun ItemRow(item: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // LazyListIndexKey (ERROR)
    // ------------------------------------------------------------------

    @Test
    fun itemsIndexedKeyUsingBareIndex_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/IndexKey1.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.lazy.LazyColumn
                import androidx.compose.runtime.Composable

                @Composable
                fun Screen1(items: List<String>) {
                    LazyColumn {
                        itemsIndexed(items, key = { index, item -> index }) { _, item ->
                            ItemRow(item)
                        }
                    }
                }

                @Composable
                private fun ItemRow(item: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_INDEX_KEY)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun itemsIndexedKeyUsingIndexAsFallback_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/IndexKey2.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.lazy.LazyColumn
                import androidx.compose.runtime.Composable

                @Composable
                fun Screen2(items: List<String>) {
                    LazyColumn {
                        itemsIndexed(items, key = { index, item -> item.id ?: index }) { _, item ->
                            ItemRow(item)
                        }
                    }
                }

                @Composable
                private fun ItemRow(item: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_INDEX_KEY)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun itemsIndexedKeyUsingIndexInStringTemplate_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/IndexKey3.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.lazy.LazyColumn
                import androidx.compose.runtime.Composable

                @Composable
                fun Screen3(items: List<String>) {
                    LazyColumn {
                        itemsIndexed(items, key = { index, item -> "prefix_${'$'}index" }) { _, item ->
                            ItemRow(item)
                        }
                    }
                }

                @Composable
                private fun ItemRow(item: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_INDEX_KEY)
            .run()
            .expectErrorCount(1)
            .expectWarningCount(0)
    }

    @Test
    fun itemsIndexedKeyUsingOnlyItemId_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/IndexKeyClean.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.lazy.LazyColumn
                import androidx.compose.runtime.Composable

                @Composable
                fun ScreenClean(items: List<String>) {
                    LazyColumn {
                        itemsIndexed(items, key = { _, item -> item.id }) { _, item ->
                            ItemRow(item)
                        }
                    }
                }

                @Composable
                private fun ItemRow(item: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_INDEX_KEY)
            .run()
            .expectClean()
    }

    // ------------------------------------------------------------------
    // CompositionLocalInLazyItem (WARNING)
    // ------------------------------------------------------------------

    @Test
    fun compositionLocalCurrentReadInsideItemLambda_isReported() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/CompLocal1.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.lazy.LazyColumn
                import androidx.compose.runtime.Composable

                @Composable
                fun ScreenA(items: List<String>) {
                    LazyColumn {
                        items(items, key = { it }, contentType = { "row" }) { item ->
                            Row(item, LocalDensity.current)
                        }
                    }
                }

                @Composable
                private fun Row(item: String, density: Any) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_COMPOSITION_LOCAL_IN_LAZY_ITEM)
            .run()
            .expectErrorCount(0)
            .expectWarningCount(1)
    }

    @Test
    fun compositionLocalReadHoistedBeforeLazyContainer_isClean() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/CompLocal2.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.lazy.LazyColumn
                import androidx.compose.runtime.Composable

                @Composable
                fun ScreenB(items: List<String>) {
                    val density = LocalDensity.current
                    LazyColumn {
                        items(items, key = { it }, contentType = { "row" }) { item ->
                            Row(item, density)
                        }
                    }
                }

                @Composable
                private fun Row(item: String, density: Any) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_COMPOSITION_LOCAL_IN_LAZY_ITEM)
            .run()
            .expectClean()
    }

    @Test
    fun compositionLocalReadOutsideLazyScope_isIgnored() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/CompLocal3.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.layout.Column
                import androidx.compose.runtime.Composable

                @Composable
                fun ScreenC(items: List<String>) {
                    Column {
                        Row(items.first(), LocalDensity.current)
                    }
                }

                @Composable
                private fun Row(item: String, density: Any) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_COMPOSITION_LOCAL_IN_LAZY_ITEM)
            .run()
            .expectClean()
    }

    @Test
    fun nestedAnonymousObjectInsideLazyScope_doesNotCrash() {
        lint().files(
            kotlin(
                "src/main/kotlin/us/nineworlds/serenity/activity/browse/Nested.kt",
                """
                package us.nineworlds.serenity.activity.browse

                import androidx.compose.foundation.lazy.LazyColumn
                import androidx.compose.runtime.Composable

                @Composable
                fun Nested(items: List<String>) {
                    LazyColumn {
                        val helper = object : Runnable {
                            override fun run() {
                                items(items) { item -> ItemRow(item) }
                            }
                        }
                    }
                }

                @Composable
                private fun ItemRow(item: String) = Unit
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .allowCompilationErrors()
            .issues(ComposeLazyPerformanceDetector.ISSUE_LAZY_LIST_MISSING_KEY_OR_CONTENT_TYPE)
            .run()
            .expectClean()
    }
}
