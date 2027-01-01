plugins {
    id("project-report")
    id("com.google.devtools.ksp")
    id("com.android.application")
    alias(libs.plugins.builtInKotlin)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.legacyKapt)
    id("kotlin-allopen")
    id("com.google.firebase.crashlytics")
    alias(libs.plugins.google.services)
}

apply(from = "../jacoco.gradle")

allOpen {
    annotation("us.nineworlds.serenity.common.annotations.OpenForTesting")
}

android {
    namespace = "us.nineworlds.serenity"

    // AGP 9 DSL: compileSdk minor version must be expressed via release()/minorApiLevel,
    // not a string/int. Compose 1.13.x requires compileSdk 37.1+.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        versionCode = 3000000
        versionName = "3.0.0-M1"
        minSdk =
            libs.versions.minSdkVersion
                .get()
                .toInt()
        targetSdk =
            libs.versions.targetSdkVersion
                .get()
                .toInt()
        multiDexEnabled = true
        multiDexKeepProguard = file("multidex_keep_file.txt")
    }

    buildFeatures {
        viewBinding = true
        compose = true
    }

    sourceSets {
        getByName("main") {
            kotlin.directories += "src/main/kotlin"
            java.directories += "src/main/kotlin"
        }
        getByName("test") {
            kotlin.directories += "src/test/kotlin"
            java.directories += "src/test/kotlin"
        }
    }

    if (project.hasProperty("keystore")) {
        signingConfigs {
            getByName("release") {
                storeFile = file(project.property("keystore") as String)
                storePassword = project.property("storepass") as String?
                keyAlias = project.property("keyalias") as String?
                keyPassword = project.property("keypass") as String?
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true
    }

    buildTypes {
        getByName("debug") {
            isMinifyEnabled = false
            enableUnitTestCoverage = false
            enableAndroidTestCoverage = false
        }
        getByName("release") {
            if (project.hasProperty("keystore")) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false

        // Analyze unit-test sources too (SPEC-03 testing matrix: the detector
        // issues only make sense on test code). Reports only — no build gate
        // until SPEC-06.
        checkTestSources = true

        // Enable reports
        htmlReport = true
        xmlReport = true
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            isIncludeAndroidResources = true
            all {
                it.apply {
                    minHeapSize = "1024m"
                    maxHeapSize = "1512m"
                    setForkEvery(100)
                    maxParallelForks = 2
                    testLogging {
                        setExceptionFormat("full")
                    }
                }
            }
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    lintChecks(project(":lint-rules"))
    lintChecks(libs.compose.lints)

//    implementation(libs.androidx.profileinstaller)
    implementation(platform(libs.firebase.bom))

    implementation(project(":emby-lib"))
    implementation(project(":serenity-common"))
    implementation(libs.eventbus)

    implementation(libs.androidx.recycler.view)
    implementation(libs.androidx.paging.runtime.ktx)
    implementation(libs.androidx.paging.compose)
    implementation(libs.androidx.leanback.paging)

    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)

    implementation(libs.github.glide.okhttp)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.uicompose)
    implementation(libs.androidx.media3.datasource.okhttp)

    implementation(libs.okhttp) {
        exclude(group = "com.android.support")
    }

    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.material)
    implementation(libs.kotlin)
    implementation(libs.kotlin.coroutines.android)
    implementation(libs.moxy.community.moxy)
    implementation(libs.moxy.ktx)
    implementation(libs.github.glide)
    implementation(libs.androidx.lifecycle.process)
    ksp(libs.glide.compiler)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.leanback)
    implementation(libs.androidx.leanback.preference)
    implementation(libs.androidx.legacy.support.v4)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.percentlayout)
    implementation(libs.androidx.annotation)
    implementation(libs.juniversalchardet)
    implementation(libs.okhttp.logging.interceptor)
    implementation(project(":manager"))
    implementation(libs.okhttp.urlconnection)
    implementation(libs.timber)
    implementation(libs.androidx.cardview)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.datastore.preferences)

    releaseImplementation(libs.toothpick.runtime) {
        exclude(group = "javax.inject")
    }
    releaseImplementation(libs.toothpick.smoothie) {
        exclude(group = "javax.inject")
    }

    debugImplementation(libs.toothpick.runtime)

    releaseImplementation(libs.toothpick.javax.annotations)
    ksp(libs.toothpick.ksp.compiler)

    implementation(libs.moshi)
    implementation(libs.retrofit.moshi)
    implementation(libs.retrofit)
    implementation(libs.flexbox)
    // implementation("com.henryblue.library:tvrecyclerview:1.2.2")
    implementation(libs.recyclerview.animators)

    // Compose (SPEC-002 Task 2.0 enablement)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.activity.compose)
    implementation(libs.coil.compose)
    debugImplementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.resourceful) {
        exclude(group = "com.google.guava")
    }

    // https://mvnrepository.com/artifact/org.simpleframework/simple-xml
    implementation(libs.simple.xml) {
        exclude(group = "stax")
        exclude(group = "xpp3")
    }

    testImplementation(libs.mockk)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.commons.lang3)
    testImplementation(libs.kotlin.coroutines.test)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.commons.io)
    testImplementation(libs.toothpick.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.assertj.android) {
        exclude(module = "support-v4")
        exclude(module = "support-annotations")
    }

    testImplementation(libs.assertk.jvm)
    testImplementation(libs.assertj.core)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric.shadows.framework)
    testImplementation(libs.turbine)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.opengl.api)
    testImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.fragment.testing)

    kspTest(libs.toothpick.ksp.compiler)

    kapt(libs.moxy.compiler)
}

// com.google.gms.googleservices.GoogleServicesPlugin.config.disableVersionCheck = true

configurations.all {
    resolutionStrategy {
        force(libs.androidx.fragment)
    }
}

tasks.whenTaskAdded {
    if (name == "uploadCrashlyticsMappingFileBenchmark") {
        enabled = false
    }
}

// apply(plugin = "com.google.gms.google-services")
