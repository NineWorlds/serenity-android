plugins {
    id("com.android.test")
}

android {
    namespace = "us.nineworlds.serenity.baselineprofile"
    // AGP 9 DSL: compileSdk minor version must be expressed via release()/minorApiLevel,
    // not a string/int. Compose 1.13.x requires compileSdk 37.1+.
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 2
            }
    }

    defaultConfig {
        minSdk = 25
        targetSdk =
            libs.versions.targetSdkVersion
                .get()
                .toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Increase the delay before killing the process to allow profiles to flush
        testInstrumentationRunnerArguments["androidx.benchmark.killProcessDelayMillis"] = "30000"

        // Specifically for the 'Waiting for app processes to flush' error:
        // This gives the 'pm dump-profiles' command more time to return success
        testInstrumentationRunnerArguments["androidx.benchmark.compilation.waitTimeout"] = "60000"
    }

    targetProjectPath = ":serenity-app"
    experimentalProperties["android.experimental.self-instrumenting"] = true

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true
    }
}

dependencies {
    implementation("androidx.benchmark:benchmark-macro-junit4:1.4.1")
    implementation("androidx.test.uiautomator:uiautomator:2.3.0")
    implementation("androidx.test.ext:junit:1.3.0")
    implementation("androidx.test:rules:1.7.0")
    implementation("androidx.test:runner:1.7.0")
    implementation(project(":serenity-app"))

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
}
