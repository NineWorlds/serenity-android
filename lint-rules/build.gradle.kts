import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    `java-library`
    kotlin("jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    compileOnly("com.android.tools.lint:lint-api:32.4.1")
    compileOnly("com.android.tools.lint:lint-checks:32.4.1")

    testImplementation("com.android.tools.lint:lint:32.4.1")
    testImplementation("com.android.tools.lint:lint-tests:32.4.1")
    testImplementation("junit:junit:4.13.2")
}

tasks.jar {
    manifest {
        attributes("Lint-Registry-v2" to "us.nineworlds.serenity.lint.PreferenceMigrationIssueRegistry")
    }
}
