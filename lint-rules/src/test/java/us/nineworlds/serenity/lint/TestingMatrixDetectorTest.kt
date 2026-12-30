package us.nineworlds.serenity.lint

import com.android.tools.lint.checks.infrastructure.LintDetectorTest.java
import com.android.tools.lint.checks.infrastructure.LintDetectorTest.kotlin
import com.android.tools.lint.checks.infrastructure.TestLintTask.lint
import com.android.tools.lint.checks.infrastructure.TestMode
import org.junit.Test

/**
 * Permanent regression corpus for the three testing-matrix detectors (SPEC-03).
 * Lane convention: a presenter-lane test is a test file whose simple name matches
 * `*ContractTest` or whose package path contains a `presenter` segment.
 */
class TestingMatrixDetectorTest {

    private val robolectricTestRunnerStub = java(
        """
        package org.robolectric;
        public class RobolectricTestRunner {
        }
        """.trimIndent()
    )

    private val robolectricStubs = java(
        """
        package org.robolectric;
        public class Robolectric {
            public static <T> T setupActivity(Class<T> c) { return null; }
            public static <T> T setupFragment(Class<T> c) { return null; }
        }
        """.trimIndent()
    )

    private val activityScenarioStub = java(
        """
        package androidx.test.core.app;
        public class ActivityScenario {
            public static <T> ActivityScenario launch(Class<T> c) { return null; }
        }
        """.trimIndent()
    )

    private val mockkStubs = java(
        """
        package io.mockk;
        public @interface MockK {}
        public class MockKKt {
            public static <T> T mockk(boolean relaxed) { return null; }
            public static <T> T mockk() { return null; }
        }
        """.trimIndent()
    )

    @Test
    fun robolectricImportInContractTest_isReported() {
        lint().files(
            robolectricTestRunnerStub,
            kotlin(
                """
                package us.nineworlds.serenity

                import org.robolectric.RobolectricTestRunner

                class FooContractTest {
                    fun test() { }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(TestingMatrixDetector.ISSUE_ROBOLECTRIC_IN_PRESENTER_LAYER)
            .run()
            .expect(
                """
            src/us/nineworlds/serenity/FooContractTest.kt:3: Error: Presenter-lane tests are pure JVM: do not use Robolectric here. Move framework subjects to a framework-as-subject suite. [RobolectricInPresenterLayer]
            import org.robolectric.RobolectricTestRunner
            ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~
            1 errors, 0 warnings
                """.trimIndent()
            )
    }

    @Test
    fun cleanContractTestWithoutRobolectric_passes() {
        lint().files(
            kotlin(
                """
                package us.nineworlds.serenity

                class FooContractTest {
                    fun test() { }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(TestingMatrixDetector.ISSUE_ROBOLECTRIC_IN_PRESENTER_LAYER)
            .run()
            .expectClean()
    }

    @Test
    fun relaxedMockCall_isReportedGlobally() {
        lint().files(
            mockkStubs,
            kotlin(
                """
                package us.nineworlds.serenity

                import io.mockk.MockKKt.mockk

                class Foo

                class FooScreenTest {
                    fun test() {
                        val foo = mockk<Foo>(relaxed = true)
                    }
                }
                """.trimIndent()
            )
        )
            .allowMissingSdk()
            .issues(TestingMatrixDetector.ISSUE_RELAXED_MOCK_IN_PRESENTER_TEST)
            .run()
            .expectContains("RelaxedMockInPresenterTest")
    }

    @Test
    fun mockKAnnotation_isReportedGlobally() {
        lint().files(
            mockkStubs,
            kotlin(
                """
                package us.nineworlds.serenity

                import io.mockk.MockK

                class Foo

                class FooScreenTest {
                    @MockK
                    lateinit var foo: Foo
                }
                """.trimIndent()
            )
        )
            .allowMissingSdk()
            .issues(TestingMatrixDetector.ISSUE_RELAXED_MOCK_IN_PRESENTER_TEST)
            .run()
            .expectContains("RelaxedMockInPresenterTest")
    }

    @Test
    fun explicitStubbingWithoutRelaxedOrMockK_passes() {
        lint().files(
            mockkStubs,
            kotlin(
                """
                package us.nineworlds.serenity

                import io.mockk.MockKKt.mockk

                class Foo

                class FooScreenTest {
                    fun test() {
                        val foo = mockk<Foo>()
                    }
                }
                """.trimIndent()
            )
        )
            .allowMissingSdk()
            .issues(TestingMatrixDetector.ISSUE_RELAXED_MOCK_IN_PRESENTER_TEST)
            .run()
            .expectClean()
    }

    @Test
    fun setupActivityCall_isReported() {
        lint().files(
            robolectricStubs,
            kotlin(
                """
                package us.nineworlds.serenity

                import org.robolectric.Robolectric

                class FooActivity

                class FooScreenTest {
                    fun test() {
                        Robolectric.setupActivity(FooActivity::class.java)
                    }
                }
                """.trimIndent()
            )
        )
            .allowMissingSdk()
            .issues(TestingMatrixDetector.ISSUE_ACTIVITY_SCENARIO_REQUIRED)
            .run()
            .expectContains("ActivityScenarioRequired")
    }

    @Test
    fun setupFragmentCall_isReported() {
        lint().files(
            robolectricStubs,
            kotlin(
                """
                package us.nineworlds.serenity

                import org.robolectric.Robolectric

                class FooFragment

                class FooScreenTest {
                    fun test() {
                        Robolectric.setupFragment(FooFragment::class.java)
                    }
                }
                """.trimIndent()
            )
        )
            .allowMissingSdk()
            .issues(TestingMatrixDetector.ISSUE_ACTIVITY_SCENARIO_REQUIRED)
            .run()
            .expectContains("ActivityScenarioRequired")
    }

    @Test
    fun activityScenarioLaunch_passes() {
        lint().files(
            robolectricStubs,
            activityScenarioStub,
            kotlin(
                """
                package us.nineworlds.serenity

                import androidx.test.core.app.ActivityScenario

                class FooActivity

                class FooScreenTest {
                    fun test() {
                        ActivityScenario.launch(FooActivity::class.java)
                    }
                }
                """.trimIndent()
            )
        )
            .allowMissingSdk()
            .issues(TestingMatrixDetector.ISSUE_ACTIVITY_SCENARIO_REQUIRED)
            .run()
            .expectClean()
    }

    @Test
    fun robolectricInNonPresenterLaneTest_isNotReported() {
        lint().files(
            robolectricTestRunnerStub,
            kotlin(
                """
                package us.nineworlds.serenity

                import org.robolectric.RobolectricTestRunner

                class FooScreenTest {
                    fun test() { }
                }
                """.trimIndent()
            )
        )
            .testModes(TestMode.DEFAULT)
            .allowMissingSdk()
            .issues(TestingMatrixDetector.ISSUE_ROBOLECTRIC_IN_PRESENTER_LAYER)
            .run()
            .expectClean()
    }
}
