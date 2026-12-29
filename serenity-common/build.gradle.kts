import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    id("java")
    id("kotlin")
    id("jacoco")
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

tasks.named<JacocoReport>("jacocoTestReport") {
    reports {
        xml.required = true
        html.required = true
    }
}
