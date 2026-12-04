plugins {
    id("com.android.library")
}

android {
    namespace = "me.jessyan.retrofiturlmanager"
    buildFeatures {
        buildConfig = true
    }
    defaultConfig {
        minSdk = libs.versions.minSdkVersion.get().toInt()
    }

    compileSdk =
        libs.versions.targetSdkVersion
            .get()
            .toInt()
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    sourceSets {
        getByName("main") {
            kotlin.directories += listOf("src/main/kotlin", "src/main/java")
        }
        getByName("test") {
            kotlin.directories += "src/test/kotlin"
        }
    }

    buildTypes {
        getByName("debug") {
        }

        getByName("release") {
        }
    }
}

dependencies {
    implementation(libs.kotlin)
    implementation(libs.kotlin.coroutines.android)
    implementation(libs.kotlin.coroutines.core)

    api(libs.retrofit)
//  compileOnly("com.squareup.okhttp3:okhttp:${Versions.okhttpVersion}")
}
