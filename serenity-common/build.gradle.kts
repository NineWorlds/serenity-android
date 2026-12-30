import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    id("java")
    id("kotlin")
    id("jacoco")
    id("com.android.lint")
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

sourceSets {
    main {
        java {
            // ADR-01 source-root consolidation: Java sources may live alongside
            // Kotlin under src/main/kotlin; include them so JavaCompile sees them.
            srcDir("src/main/kotlin")
        }
    }
}

dependencies {
    lintChecks(project(":lint-rules"))

    implementation(libs.kotlin)

    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.androidx.annotation)

    implementation(libs.toothpick.runtime) {
        exclude(group = "javax.inject")
    }

    implementation(libs.kotlin.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.assertk.jvm)
    testImplementation(libs.turbine)
    testImplementation(libs.kotlin.coroutines.test)
}

lint {
    // Analyze unit-test sources (SPEC-03 testing matrix: the detector issues only
    // make sense on test code). Reports only — no build gate until SPEC-06.
    checkTestSources = true
}

tasks.named<JacocoReport>("jacocoTestReport") {
    reports {
        xml.required = true
        html.required = true
    }
}
